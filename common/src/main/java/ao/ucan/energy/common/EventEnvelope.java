package ao.ucan.energy.common;

import java.time.Duration;
import java.time.Instant;
import tools.jackson.databind.JsonNode;

/** Contrato comum a todas as mensagens. */
public record EventEnvelope(String eventId, EventType type, String source, String target,
                            long sequence, Instant timestamp, JsonNode payload) {

    public boolean olderThan(Duration maxAge) {
        return timestamp.isBefore(Instant.now().minus(maxAge));
    }
}
