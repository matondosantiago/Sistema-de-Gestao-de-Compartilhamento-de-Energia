package ao.ucan.energy.coordinator;

import static org.junit.jupiter.api.Assertions.*;

import ao.ucan.energy.common.Messages.NodeSnapshot;
import ao.ucan.energy.coordinator.domain.ParticipantRegistry;
import ao.ucan.energy.coordinator.domain.ParticipantRegistry.Update;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ParticipantRegistryTest {
    final ParticipantRegistry registry = new ParticipantRegistry();
    final Instant now = Instant.now();

    NodeSnapshot snapshot(String id, double production) {
        return new NodeSnapshot(id, id, production, List.of(), List.of());
    }

    @Test
    void ignoraDuplicadosEForaDeOrdem() {
        assertEquals(Update.ACCEPTED, registry.accept("a", 10, now, snapshot("a", 1), null));
        assertEquals(Update.STALE, registry.accept("a", 10, now, snapshot("a", 2), null));
        assertEquals(Update.STALE, registry.accept("a", 9, now, snapshot("a", 3), null));
        assertEquals(1, registry.get("a").node().productionKw());
    }

    @Test
    void detectaFalhaERecuperacao() {
        registry.accept("a", 1, now, snapshot("a", 1), null);
        assertEquals(List.of("a"), registry.expire(now.plusSeconds(20), Duration.ofSeconds(8)));
        assertTrue(registry.availableNodes().isEmpty());
        assertEquals(Update.RECOVERED, registry.accept("a", 2, now.plusSeconds(21), snapshot("a", 1), null));
        assertEquals(1, registry.availableNodes().size());
    }

    @Test
    void concorrencia() throws Exception {
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var tasks = IntStream.range(0, 5000).mapToObj(i -> pool.submit(() -> {
                String id = "n" + (i % 20);
                registry.accept(id, i, now, snapshot(id, i), null);
            })).toList();
            for (var task : tasks) {
                task.get();
            }
        }
        assertEquals(20, registry.all().size());
        registry.all().forEach(p -> assertEquals(p.sequence(), (long) p.node().productionKw()));
        assertTrue(registry.all().stream().allMatch(p -> p.sequence() >= 4980));
    }
}
