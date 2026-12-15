package ao.ucan.energy.common;

import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** Cada destinatário tem um tópico próprio (energy.inbox.{id}), lido apenas por ele. */
@Component
public class EventBus {
    private static final Logger LOG = LoggerFactory.getLogger(EventBus.class);

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper mapper;

    public EventBus(KafkaTemplate<String, String> kafka, ObjectMapper mapper) {
        this.kafka = kafka;
        this.mapper = mapper;
    }

    public static String inbox(String id) {
        return "energy.inbox." + id;
    }

    public void publish(String source, String target, EventType type, Object payload) {
        var event = new EventEnvelope(UUID.randomUUID().toString(), type, source, target,
                Sequence.next(), Instant.now(), mapper.valueToTree(payload));
        // chave = origem: mensagens da mesma origem ficam na mesma partição, por ordem
        kafka.send(inbox(target), source, mapper.writeValueAsString(event))
                .whenComplete((result, error) -> {
                    if (error != null) {
                        LOG.warn("Falha ao enviar {} para {}: {}", type, target, error.getMessage());
                    }
                });
    }

    public EventEnvelope read(String json) {
        return mapper.readValue(json, EventEnvelope.class);
    }

    public <T> T payload(EventEnvelope event, Class<T> type) {
        return mapper.treeToValue(event.payload(), type);
    }
}
