package ao.ucan.energy.central;

import ao.ucan.energy.central.domain.CentralState;
import ao.ucan.energy.common.*;
import ao.ucan.energy.common.Messages.*;
import jakarta.annotation.PostConstruct;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class CentralService {
    private static final Logger LOG = LoggerFactory.getLogger(CentralService.class);
    private static final String ME = "central";

    private final EventBus bus;
    private final Deduplicator dedup;
    private final MongoTemplate mongo;
    private CentralState state;

    public CentralService(EventBus bus, Deduplicator dedup, MongoTemplate mongo) {
        this.bus = bus;
        this.dedup = dedup;
        this.mongo = mongo;
    }

    @PostConstruct
    synchronized void load() {
        state = mongo.findById(ME, CentralState.class, "central");
        if (state == null) {
            save(new CentralState(ME, 10, 6, 50, 30, 10, 12, 0));
        }
    }

    private void save(CentralState next) {
        mongo.save(next, "central");
        state = next;
    }

    public synchronized CentralState current() {
        return state;
    }

    public synchronized CentralState configure(CentralConfigRequest r) {
        save(new CentralState(ME, r.productionCapacityKw(), r.productionKw(), r.storageCapacityKwh(),
                r.storedKwh(), r.minReserveKwh(), r.supplyLimitKw(), state.lastCycle()));
        bus.publish(ME, "coordinator", EventType.ENERGY_PRODUCTION_UPDATED, state.snapshot());
        return state;
    }

    @KafkaListener(topics = "energy.inbox.central", groupId = ME)
    public void onEvent(String json) {
        EventEnvelope event = bus.read(json);
        if (event.olderThan(Duration.ofSeconds(15))) {
            LOG.info("Evento atrasado ignorado: {}", event.type());
            return;
        }
        dedup.once(event.eventId(), () -> {
            if (event.type() == EventType.ENERGY_ALLOCATION_PROPOSED) {
                apply(bus.payload(event, CentralOrder.class));
            } else {
                LOG.debug("{}: {}", event.type(), event.payload());
            }
        });
    }

    private synchronized void apply(CentralOrder order) {
        boolean fresh = order.cycle() > state.lastCycle();
        save(state.apply(order));
        bus.publish(ME, "coordinator", EventType.ENERGY_ALLOCATION_CONFIRMED,
                new Confirmation(order.cycle(), fresh, state.storedKwh()));
        bus.publish(ME, "coordinator", EventType.ENERGY_STORAGE_UPDATED, state.snapshot());
    }

    @Scheduled(fixedRate = 2000)
    public synchronized void heartbeat() {
        bus.publish(ME, "coordinator", EventType.NODE_HEARTBEAT, state.snapshot());
    }
}
