package ao.ucan.energy.coordinator.domain;

import ao.ucan.energy.common.Messages.*;
import java.util.*;

/**
 * Algoritmo de alocação (puro, sem Spring), para um intervalo de tempo:
 * 1) cada nó usa a sua produção e depois a sua bateria acima da reserva;
 * 2) excedentes: repõem primeiro a reserva própria e o resto é oferecido;
 * 3) o que falta é servido por prioridade (1 primeiro): outros nós, depois a central;
 * 4) sobras: baterias próprias, depois central.
 */
public final class Allocator {

    public record Transfer(String from, String to, double kwh) {}

    public record Result(long cycle, List<NodeAllocation> nodes, CentralOrder central,
                         List<Transfer> transfers, double surplusKwh, double deficitKwh,
                         double unmetKwh) {}

    private static final double EPS = 1e-9;

    private static final class Node {
        NodeSnapshot snap;
        double production, consumption, offer, fromBattery, fromPeers, fromCentral,
                shared, toBattery, toCentral, unmetTotal;
        final Map<String, Double> delta = new LinkedHashMap<>();
        final List<UnmetLoad> unmet = new ArrayList<>();
    }

    private static final class Need {
        final Node node;
        final Load load;
        double kwh;

        Need(Node node, Load load, double kwh) {
            this.node = node;
            this.load = load;
            this.kwh = kwh;
        }
    }

    private Allocator() {}

    public static Result allocate(long cycle, List<NodeSnapshot> snapshots,
                                  CentralSnapshot central, double hours) {
        List<Node> nodes = new ArrayList<>();
        List<Need> needs = new ArrayList<>();
        double surplusTotal = 0;
        double deficitTotal = 0;

        for (NodeSnapshot s : snapshots.stream().sorted(Comparator.comparing(NodeSnapshot::nodeId)).toList()) {
            Node n = new Node();
            n.snap = s;
            n.production = s.productionKw() * hours;
            n.consumption = s.consumptionKw() * hours;
            nodes.add(n);

            double local = n.production;
            if (n.consumption > n.production) {
                for (BatteryState b : s.batteries()) {
                    double take = Math.min(dischargeable(b, hours), n.consumption - local);
                    if (take > EPS) {
                        n.delta.merge(b.id(), -take, Double::sum);
                        n.fromBattery += take;
                        local += take;
                    }
                }
            } else {
                double surplus = n.production - n.consumption;
                for (BatteryState b : s.batteries()) { // repor a reserva mínima
                    double gap = Math.max(0, b.minReserveKwh() - b.storedKwh());
                    surplus -= charge(n, b, Math.min(gap, surplus), hours);
                }
                n.offer = surplus;
                surplusTotal += surplus;
            }
            // recursos locais cobrem primeiro os dispositivos mais prioritários
            for (Load load : s.loads().stream()
                    .sorted(Comparator.comparingInt(Load::priority).thenComparing(Load::deviceId)).toList()) {
                double wanted = load.kw() * hours;
                double covered = Math.min(wanted, local);
                local -= covered;
                if (wanted - covered > EPS) {
                    needs.add(new Need(n, load, wanted - covered));
                    deficitTotal += wanted - covered;
                }
            }
        }

        double centralProduction = central == null ? 0 : central.productionKw() * hours;
        double centralReserve = central == null ? 0
                : Math.max(0, central.storedKwh() - central.minReserveKwh());
        double supplyLeft = central == null ? 0 : central.supplyLimitKw() * hours;
        double fromProduction = 0;
        double fromStorage = 0;
        List<Transfer> transfers = new ArrayList<>();

        needs.sort(Comparator.<Need>comparingInt(x -> x.load.priority())
                .thenComparing(x -> x.node.snap.nodeId())
                .thenComparing(x -> x.load.deviceId()));
        for (Need need : needs) {
            for (Node donor : nodes) {
                double give = Math.min(donor.offer, need.kwh);
                if (give > EPS) {
                    donor.offer -= give;
                    donor.shared += give;
                    need.node.fromPeers += give;
                    need.kwh -= give;
                    transfers.add(new Transfer(donor.snap.nodeId(), need.node.snap.nodeId(), give));
                }
            }
            double p = Math.max(0, Math.min(Math.min(need.kwh, centralProduction - fromProduction), supplyLeft));
            fromProduction += p;
            supplyLeft -= p;
            double r = Math.max(0, Math.min(Math.min(need.kwh - p, centralReserve - fromStorage), supplyLeft));
            fromStorage += r;
            supplyLeft -= r;
            need.node.fromCentral += p + r;
            need.kwh -= p + r;
            if (need.kwh > EPS) {
                need.node.unmetTotal += need.kwh;
                need.node.unmet.add(new UnmetLoad(need.load.deviceId(), need.load.name(),
                        need.load.priority(), round(need.kwh)));
            }
        }

        double toCentral = 0;
        for (Node n : nodes) {
            for (BatteryState b : n.snap.batteries()) {
                if (n.offer > EPS) {
                    n.offer -= charge(n, b, n.offer, hours);
                }
            }
            n.toCentral = n.offer;
            toCentral += n.offer;
        }

        CentralOrder order = null;
        if (central != null) {
            double leftover = toCentral + centralProduction - fromProduction;
            double room = central.storageCapacityKwh() - central.storedKwh() + fromStorage;
            double store = Math.max(0, Math.min(leftover, room));
            order = new CentralOrder(cycle, round(fromProduction), round(fromStorage), round(store));
        }

        List<NodeAllocation> result = nodes.stream().map(n -> new NodeAllocation(cycle, hours,
                n.snap.nodeId(), n.snap.name(), round(n.production), round(n.consumption),
                round(n.fromBattery), round(n.fromPeers), round(n.fromCentral), round(n.shared),
                round(n.toBattery), round(n.toCentral), round(n.unmetTotal), List.copyOf(n.unmet),
                n.delta.entrySet().stream()
                        .map(e -> new BatteryDelta(e.getKey(), round(e.getValue()))).toList())).toList();

        return new Result(cycle, result, order, List.copyOf(transfers), round(surplusTotal),
                round(deficitTotal), round(nodes.stream().mapToDouble(n -> n.unmetTotal).sum()));
    }

    private static double dischargeable(BatteryState b, double hours) {
        return Math.max(0, Math.min(b.maxDischargeKw() * hours, b.storedKwh() - b.minReserveKwh()));
    }

    /** Carrega respeitando capacidade e potência máxima; devolve a energia aceite. */
    private static double charge(Node n, BatteryState b, double wanted, double hours) {
        double already = n.delta.getOrDefault(b.id(), 0.0);
        double room = Math.min(b.maxChargeKw() * hours - already, b.capacityKwh() - b.storedKwh() - already);
        double accepted = Math.max(0, Math.min(wanted, room));
        if (accepted > EPS) {
            n.delta.merge(b.id(), accepted, Double::sum);
            n.toBattery += accepted;
        }
        return accepted;
    }

    private static double round(double v) {
        return Math.round(v * 1_000_000d) / 1_000_000d;
    }
}
