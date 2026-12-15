package ao.ucan.energy.coordinator.domain;

import ao.ucan.energy.common.Messages.CentralSnapshot;
import ao.ucan.energy.common.Messages.NodeSnapshot;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Estado distribuído visto pelo coordenador. Thread-safe. */
public class ParticipantRegistry {

    /** node é null no caso da central; central é null no caso de um nó. */
    public record Participant(String id, long sequence, Instant lastSeen, boolean available,
                              NodeSnapshot node, CentralSnapshot central) {}

    public enum Update { STALE, ACCEPTED, RECOVERED }

    private final Map<String, Participant> participants = new ConcurrentHashMap<>();

    public Update accept(String id, long sequence, Instant now, NodeSnapshot node, CentralSnapshot central) {
        Update[] outcome = {Update.ACCEPTED};
        participants.compute(id, (key, old) -> {
            if (old != null && sequence <= old.sequence()) {
                outcome[0] = Update.STALE; // atrasado ou fora de ordem
                return old;
            }
            if (old != null && !old.available()) {
                outcome[0] = Update.RECOVERED;
            }
            return new Participant(id, sequence, now, true, node, central);
        });
        return outcome[0];
    }

    /** Marca como indisponíveis os que não dão sinal há mais de timeout. */
    public List<String> expire(Instant now, Duration timeout) {
        List<String> lost = new ArrayList<>();
        participants.replaceAll((id, p) -> {
            if (p.available() && p.lastSeen().isBefore(now.minus(timeout))) {
                lost.add(id);
                return new Participant(id, p.sequence(), p.lastSeen(), false, p.node(), p.central());
            }
            return p;
        });
        return lost;
    }

    public void restore(Participant p) {
        participants.put(p.id(), p);
    }

    public Participant get(String id) {
        return participants.get(id);
    }

    public void remove(String id) {
        participants.remove(id);
    }

    public List<Participant> all() {
        return participants.values().stream().sorted(Comparator.comparing(Participant::id)).toList();
    }

    public List<NodeSnapshot> availableNodes() {
        return all().stream().filter(p -> p.available() && p.node() != null).map(Participant::node).toList();
    }

    public CentralSnapshot availableCentral() {
        return all().stream().filter(p -> p.available() && p.central() != null)
                .map(Participant::central).findFirst().orElse(null);
    }
}
