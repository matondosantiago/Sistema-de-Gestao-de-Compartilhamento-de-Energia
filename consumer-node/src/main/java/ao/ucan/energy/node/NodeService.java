package ao.ucan.energy.node;

import ao.ucan.energy.common.*;
import ao.ucan.energy.common.Messages.*;
import ao.ucan.energy.node.domain.Device;
import ao.ucan.energy.node.domain.DeviceType;
import ao.ucan.energy.node.domain.NodeState;
import ao.ucan.energy.node.dto.*;
import jakarta.annotation.PostConstruct;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class NodeService {
    private static final Logger LOG = LoggerFactory.getLogger(NodeService.class);
    private static final String COORDINATOR = "coordinator";

    private final EventBus bus;
    private final Deduplicator dedup;
    private final MongoTemplate mongo;
    private final String id;
    private final String name;
    private final String profile;
    private final long secondsPerHour;
    private final double intervalHours;
    private final Map<String, Instant> unavailablePeers = new ConcurrentHashMap<>();
    private NodeState state;
    private NodeAllocation lastAllocation;
    private int lastHour = -1;

    public NodeService(EventBus bus, Deduplicator dedup, MongoTemplate mongo,
                       @Value("${node.id}") String id, @Value("${node.name}") String name,
                       @Value("${node.profile}") String profile,
                       @Value("${energy.seconds-per-hour}") long secondsPerHour,
                       @Value("${energy.interval-hours}") double intervalHours) {
        this.bus = bus;
        this.dedup = dedup;
        this.mongo = mongo;
        this.id = id;
        this.name = name;
        this.profile = profile;
        this.secondsPerHour = secondsPerHour;
        this.intervalHours = intervalHours;
    }

    @PostConstruct
    synchronized void load() {
        state = mongo.findById(id, NodeState.class, "node");
        if (state == null) {
            save(new NodeState(id, SeedDevices.of(profile), 0));
        }
    }

    private void save(NodeState next) {
        mongo.save(next, "node");
        state = next;
    }

    private NodeSnapshot snapshot() {
        return state.snapshot(name, SimClock.hour(secondsPerHour));
    }

    public synchronized NodeView view() {
        var s = snapshot();
        var batteries = state.devices().stream().filter(d -> d.type() == DeviceType.STORAGE).toList();
        return new NodeView(id, name, SimClock.hour(secondsPerHour), s.productionKw(), s.consumptionKw(),
                s.productionKw() - s.consumptionKw(),
                batteries.stream().mapToDouble(Device::storedKwh).sum(),
                batteries.stream().mapToDouble(Device::capacityKwh).sum(),
                state.devices(), lastAllocation,
                unavailablePeers.entrySet().stream()
                        .filter(e -> e.getValue().isAfter(Instant.now().minusSeconds(60)))
                        .map(Map.Entry::getKey).sorted().toList());
    }

    public synchronized NodeView add(DeviceRequest request) {
        Device device = request.toDevice(UUID.randomUUID().toString().substring(0, 8));
        change(devices -> devices.add(device), device.type());
        return view();
    }

    public synchronized NodeView update(String deviceId, DeviceRequest request) {
        Device next = request.toDevice(deviceId);
        Device old = find(deviceId);
        change(devices -> devices.set(devices.indexOf(old), next), next.type());
        return view();
    }

    public synchronized NodeView status(String deviceId, StatusRequest request) {
        Device old = find(deviceId);
        change(devices -> devices.set(devices.indexOf(old), old.withStatus(request.status())), old.type());
        return view();
    }

    public synchronized NodeView delete(String deviceId) {
        Device old = find(deviceId);
        change(devices -> devices.remove(old), old.type());
        return view();
    }

    private Device find(String deviceId) {
        return state.devices().stream().filter(d -> d.id().equals(deviceId)).findFirst()
                .orElseThrow(() -> new NoSuchElementException("Dispositivo não encontrado: " + deviceId));
    }

    private void change(Consumer<List<Device>> edit, DeviceType type) {
        var devices = new ArrayList<>(state.devices());
        edit.accept(devices);
        save(new NodeState(id, List.copyOf(devices), state.lastCycle()));
        announce(switch (type) {
            case PRODUCER -> EventType.ENERGY_PRODUCTION_UPDATED;
            case CONSUMER -> EventType.ENERGY_CONSUMPTION_UPDATED;
            case STORAGE -> EventType.ENERGY_STORAGE_UPDATED;
        });
    }

    /** Publica o novo estado e, se houver, o excedente/oferta ou défice/pedido. */
    private void announce(EventType type) {
        var s = snapshot();
        bus.publish(id, COORDINATOR, type, s);
        double balance = (s.productionKw() - s.consumptionKw()) * intervalHours;
        if (balance == 0) {
            return;
        }
        var amount = new EnergyAmount(Math.round(Math.abs(balance) * 1000) / 1000.0);
        bus.publish(id, COORDINATOR, balance > 0 ? EventType.ENERGY_SURPLUS_DETECTED
                : EventType.ENERGY_DEFICIT_DETECTED, amount);
        bus.publish(id, COORDINATOR, balance > 0 ? EventType.ENERGY_OFFER_CREATED
                : EventType.ENERGY_REQUEST_CREATED, amount);
    }

    @Scheduled(fixedRate = 2000)
    public synchronized void heartbeat() {
        int hour = SimClock.hour(secondsPerHour);
        if (hour != lastHour) { // os perfis de utilização podem ter mudado
            lastHour = hour;
            announce(EventType.ENERGY_CONSUMPTION_UPDATED);
        }
        bus.publish(id, COORDINATOR, EventType.NODE_HEARTBEAT, snapshot());
    }

    @KafkaListener(topics = "energy.inbox.${node.id}", groupId = "${node.id}")
    public void onEvent(String json) {
        EventEnvelope event = bus.read(json);
        if (event.olderThan(Duration.ofSeconds(15))) {
            LOG.info("Evento atrasado ignorado: {}", event.type());
            return;
        }
        dedup.once(event.eventId(), () -> {
            switch (event.type()) {
                case ENERGY_ALLOCATION_PROPOSED -> apply(bus.payload(event, NodeAllocation.class));
                case ENERGY_NODE_UNAVAILABLE ->
                        unavailablePeers.put(bus.payload(event, NodeUnavailable.class).nodeId(), Instant.now());
                default -> LOG.debug("Evento ignorado: {}", event.type());
            }
        });
    }

    private synchronized void apply(NodeAllocation allocation) {
        boolean fresh = allocation.cycle() > state.lastCycle();
        if (fresh) {
            save(state.apply(allocation));
            lastAllocation = allocation;
        }
        double stored = state.devices().stream().mapToDouble(Device::storedKwh).sum();
        bus.publish(id, COORDINATOR, EventType.ENERGY_ALLOCATION_CONFIRMED,
                new Confirmation(allocation.cycle(), fresh, stored));
        bus.publish(id, COORDINATOR, EventType.ENERGY_STORAGE_UPDATED, snapshot());
    }
}
