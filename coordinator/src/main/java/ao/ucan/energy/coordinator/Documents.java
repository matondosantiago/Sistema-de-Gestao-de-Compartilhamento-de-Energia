package ao.ucan.energy.coordinator;

import ao.ucan.energy.coordinator.domain.Allocator;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

public final class Documents {
    private Documents() {}

    @Document("operations")
    public record Operation(@Id String id, @Indexed(expireAfter = "1d") Instant at,
                            String type, String source, String message) {}

    @Document("cycles")
    public record Cycle(@Id long id, @Indexed(expireAfter = "1d") Instant at, Allocator.Result result) {}
}
