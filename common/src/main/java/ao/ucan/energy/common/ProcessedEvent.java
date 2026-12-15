package ao.ucan.energy.common;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("processed_events")
public record ProcessedEvent(@Id String eventId,
                             @Indexed(expireAfter = "1h") Instant processedAt) {}
