package ao.ucan.energy.coordinator;

import static org.junit.jupiter.api.Assertions.*;

import ao.ucan.energy.common.Messages.*;
import ao.ucan.energy.coordinator.domain.Allocator;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class AllocatorTest {

    static NodeSnapshot node(String id, double production, double consumption, int priority,
                             BatteryState... batteries) {
        return new NodeSnapshot(id, id, production,
                List.of(new Load(id + "-load", "carga", consumption, priority)), List.of(batteries));
    }

    static CentralSnapshot central(double production, double stored, double reserve, double limit) {
        return new CentralSnapshot(20, production, 100, stored, reserve, limit);
    }

    @Test
    void exemploDoEnunciado() {
        var r = Allocator.allocate(1, List.of(node("a", 8, 3, 3), node("b", 2, 5, 3),
                node("escola", 10, 6, 3), node("saude", 1, 4, 3)), central(0, 10, 10, 50), 1);
        assertEquals(9, r.surplusKwh(), 1e-6);
        assertEquals(6, r.deficitKwh(), 1e-6);
        assertEquals(0, r.unmetKwh(), 1e-6);
        assertEquals(6, r.transfers().stream().mapToDouble(Allocator.Transfer::kwh).sum(), 1e-6);
        assertEquals(3, r.central().storeKwh(), 1e-6);
    }

    @Test
    void recorreACentralQuandoOsExcedentesNaoChegam() {
        var r = Allocator.allocate(1, List.of(node("a", 3, 1, 3), node("b", 0, 8, 3)),
                central(4, 30, 10, 50), 1);
        assertEquals(4, r.central().fromProductionKwh(), 1e-6);
        assertEquals(2, r.central().fromStorageKwh(), 1e-6);
        assertEquals(0, r.unmetKwh(), 1e-6);
    }

    @Test
    void insuficienciaRespeitaPrioridades() {
        var r = Allocator.allocate(1, List.of(node("loja", 0, 5, 4), node("saude", 0, 5, 1)),
                central(6, 10, 10, 50), 1);
        var loja = r.nodes().get(0);
        var saude = r.nodes().get(1);
        assertEquals(0, saude.unmetKwh(), 1e-6);
        assertEquals(4, loja.unmetKwh(), 1e-6);
    }

    @Test
    void bateriaNuncaDesceAbaixoDaReservaNemPassaOsLimites() {
        var battery = new BatteryState("bat", 10, 6, 2, 3, 2);
        var r = Allocator.allocate(1, List.of(node("a", 0, 20, 3, battery)), null, 1);
        assertEquals(2, r.nodes().get(0).fromBatteryKwh(), 1e-6); // limite de descarga 2 kW
        var low = new BatteryState("bat", 10, 2.5, 2, 3, 2);
        r = Allocator.allocate(2, List.of(node("a", 0, 20, 3, low)), null, 1);
        assertEquals(0.5, r.nodes().get(0).fromBatteryKwh(), 1e-6); // só o que está acima da reserva
        r = Allocator.allocate(3, List.of(node("a", 20, 0, 3, battery)), null, 1);
        assertEquals(3, r.nodes().get(0).toBatteryKwh(), 1e-6); // limite de carga 3 kW
    }

    @Test
    void reservaPropriaERepostaAntesDePartilhar() {
        var empty = new BatteryState("bat", 10, 0, 2, 5, 5);
        var r = Allocator.allocate(1, List.of(node("a", 5, 0, 3, empty), node("b", 0, 5, 3)), null, 1);
        assertEquals(2, r.nodes().get(0).toBatteryKwh(), 1e-6);
        assertEquals(3, r.nodes().get(0).sharedKwh(), 1e-6);
    }

    @Test
    void distingueKwDeKwh() {
        var r = Allocator.allocate(1, List.of(node("a", 0, 4, 3)), null, 1);
        assertEquals(4, r.nodes().get(0).consumptionKwh(), 1e-6);
    }

    @Test
    void cargaDoisMilNosConservaEnergia() {
        var random = new Random(7);
        var nodes = IntStream.range(0, 2000)
                .mapToObj(i -> node("n" + i, random.nextDouble(10), random.nextDouble(10), 1 + random.nextInt(5)))
                .toList();
        long start = System.nanoTime();
        var r = Allocator.allocate(1, nodes, central(500, 100, 10, 500), 1);
        assertTrue((System.nanoTime() - start) < 5_000_000_000L);
        for (var n : r.nodes()) {
            double in = n.productionKwh() + n.fromBatteryKwh() + n.fromPeersKwh() + n.fromCentralKwh() + n.unmetKwh();
            double out = n.consumptionKwh() + n.sharedKwh() + n.toBatteryKwh() + n.toCentralKwh();
            assertEquals(out, in, 1e-4);
        }
    }
}
