package ao.ucan.energy.coordinator;

import ao.ucan.energy.common.*;
import ao.ucan.energy.common.Messages.*;
import ao.ucan.energy.coordinator.Documents.Cycle;
import ao.ucan.energy.coordinator.Documents.Operation;
import ao.ucan.energy.coordinator.domain.Allocator;
import ao.ucan.energy.coordinator.domain.ParticipantRegistry;
import ao.ucan.energy.coordinator.domain.ParticipantRegistry.Participant;
import jakarta.annotation.PostConstruct;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class CoordinatorService {
    private static final String ME = "coordinator";

    private final ParticipantRegistry registry = new ParticipantRegistry();
    private final EventBus bus;
    private final Deduplicator dedup;
    private final MongoTemplate mongo;
    private final Duration timeout;
    private final double intervalHours;
    private final Map<String, Long> confirmations = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile Allocator.Result preview;
    private volatile Allocator.Result lastCycle;

    public CoordinatorService(EventBus bus, Deduplicator dedup, MongoTemplate mongo,
                              @Value("${energy.node-timeout}") Duration timeout,
                              @Value("${energy.interval-hours}") double intervalHours) {
        this.bus = bus;
        this.dedup = dedup;
        this.mongo = mongo;
        this.timeout = timeout;
        this.intervalHours = intervalHours;
    }

    @PostConstruct
    void restore() {
        mongo.findAll(Participant.class, "participants").forEach(registry::restore);
    }

    @KafkaListener(topics = "energy.inbox.coordinator", groupId = ME, concurrency = "3")
    public void onEvent(String json) {
        EventEnvelope event = bus.read(json);
        if (event.olderThan(Duration.ofSeconds(30))) {
            return; // demasiado antigo para representar o estado actual
        }
        if (event.type() == EventType.NODE_HEARTBEAT) {
            apply(event); // idempotente pela sequência
        } else {
            dedup.once(event.eventId(), () -> apply(event));
        }
    }

    private void apply(EventEnvelope event) {
        String source = event.source();
        switch (event.type()) {
            case NODE_HEARTBEAT, ENERGY_PRODUCTION_UPDATED, ENERGY_CONSUMPTION_UPDATED, ENERGY_STORAGE_UPDATED -> {
                boolean isCentral = "central".equals(source);
                var update = registry.accept(source, event.sequence(), Instant.now(),
                        isCentral ? null : bus.payload(event, NodeSnapshot.class),
                        isCentral ? bus.payload(event, CentralSnapshot.class) : null);
                if (update == ParticipantRegistry.Update.STALE) {
                    return;
                }
                persist(source);
                if (update == ParticipantRegistry.Update.RECOVERED) {
                    log("NODE_RECOVERED", source, source + " voltou a estar disponível");
                }
                if (event.type() != EventType.NODE_HEARTBEAT) {
                    log(event.type().name(), source, "estado actualizado");
                }
                if (event.type() != EventType.NODE_HEARTBEAT || update == ParticipantRegistry.Update.RECOVERED) {
                    reevaluate();
                }
            }
            case ENERGY_SURPLUS_DETECTED, ENERGY_DEFICIT_DETECTED, ENERGY_OFFER_CREATED, ENERGY_REQUEST_CREATED ->
                    log(event.type().name(), source,
                            bus.payload(event, EnergyAmount.class).kwh() + " kWh por intervalo");
            case ENERGY_ALLOCATION_CONFIRMED -> {
                var c = bus.payload(event, Confirmation.class);
                if (c.applied()) {
                    confirmations.merge(source, c.cycle(), Math::max); // último ciclo confirmado
                } else {
                    log(event.type().name(), source, "ciclo " + c.cycle() + " não aplicado");
                }
            }
            default -> log("IGNORED", source, "evento inesperado: " + event.type());
        }
    }

    private void persist(String id) {
        Participant p = registry.get(id);
        if (p != null) {
            mongo.save(p, "participants");
        }
    }

    private Allocator.Result compute(long cycle) {
        return Allocator.allocate(cycle, registry.availableNodes(), registry.availableCentral(), intervalHours);
    }

    /** Recalcula a previsão sem mexer nas baterias. */
    private void reevaluate() {
        preview = compute(0);
    }

    /** Um ciclo = um intervalo simulado: propõe a alocação a cada participante. */
    @Scheduled(fixedRateString = "${energy.cycle-ms}", initialDelay = 8000)
    public synchronized void runCycle() {
        if (registry.availableNodes().isEmpty()) {
            return;
        }
        var result = compute(Sequence.next());
        for (NodeAllocation a : result.nodes()) {
            bus.publish(ME, a.nodeId(), EventType.ENERGY_ALLOCATION_PROPOSED, a);
        }
        var order = result.central();
        if (order != null) {
            double requested = order.fromProductionKwh() + order.fromStorageKwh();
            if (requested > 0) {
                bus.publish(ME, "central", EventType.ENERGY_REQUEST_CREATED, new EnergyAmount(requested));
            }
            bus.publish(ME, "central", EventType.ENERGY_ALLOCATION_PROPOSED, order);
        }
        lastCycle = result;
        preview = result;
        mongo.save(new Cycle(result.cycle(), Instant.now(), result));
        if (result.unmetKwh() > 0) {
            log("ENERGY_SHORTAGE", ME, "energia não satisfeita: " + result.unmetKwh() + " kWh");
        }
    }

    @Scheduled(fixedRate = 2000)
    public void detectFailures() {
        for (String id : registry.expire(Instant.now(), timeout)) {
            persist(id);
            log(EventType.ENERGY_NODE_UNAVAILABLE.name(), id, id + " deixou de responder");
            registry.all().stream().filter(Participant::available).forEach(p ->
                    bus.publish(ME, p.id(), EventType.ENERGY_NODE_UNAVAILABLE, new NodeUnavailable(id)));
            reevaluate();
        }
    }

    private void log(String type, String source, String message) {
        mongo.insert(new Operation(UUID.randomUUID().toString(), Instant.now(), type, source, message));
    }

    public void forget(String id) {
        registry.remove(id);
        mongo.remove(Query.query(org.springframework.data.mongodb.core.query.Criteria.where("_id").is(id)),
                "participants");
        reevaluate();
    }

    public NetworkView network() {
        var operations = mongo.find(new Query().with(Sort.by(Sort.Direction.DESC, "at")).limit(40),
                Operation.class);
        return new NetworkView(registry.all(), preview, lastCycle, Map.copyOf(confirmations), operations);
    }

    public record NetworkView(List<Participant> participants, Allocator.Result preview,
                              Allocator.Result lastCycle, Map<String, Long> confirmations,
                              List<Operation> operations) {}
}
