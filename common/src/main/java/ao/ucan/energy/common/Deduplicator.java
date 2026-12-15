package ao.ucan.energy.common;

import java.time.Instant;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

/** Ignora eventos já processados (o Kafka entrega "pelo menos uma vez"). */
@Component
public class Deduplicator {
    private final MongoTemplate mongo;

    public Deduplicator(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    /** Executa a acção e só depois marca o evento; devolve false se for duplicado. */
    public boolean once(String eventId, Runnable action) {
        if (mongo.findById(eventId, ProcessedEvent.class) != null) {
            return false;
        }
        action.run();
        mongo.save(new ProcessedEvent(eventId, Instant.now()));
        return true;
    }
}
