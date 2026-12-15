package ao.ucan.energy.node;

import static org.junit.jupiter.api.Assertions.*;

import ao.ucan.energy.common.Messages.*;
import ao.ucan.energy.node.domain.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class NodeStateTest {

    static Device load(double kw, int start, int end, double duty, DeviceStatus status) {
        return new Device("l", "Ar condicionado", DeviceType.CONSUMER, status, kw, 0, 2, start, end, duty,
                0, 0, 0, 0, 0);
    }

    static final Device BATTERY = new Device("b", "Bateria", DeviceType.STORAGE, DeviceStatus.ACTIVE, 0, 0, 3,
            0, 24, 1, 5, 3, 1, 2, 2);

    @Test
    void consumoDependeDoEstadoEDoPerfil() {
        var state = new NodeState("n", List.of(load(2, 8, 18, 0.5, DeviceStatus.ACTIVE)), 0);
        assertEquals(1, state.snapshot("N", 12).consumptionKw(), 1e-9);
        assertEquals(0, state.snapshot("N", 20).consumptionKw(), 1e-9);
        var off = new NodeState("n", List.of(load(2, 0, 24, 1, DeviceStatus.INACTIVE)), 0);
        assertEquals(0, off.snapshot("N", 12).consumptionKw(), 1e-9);
    }

    @Test
    void alocacaoRepetidaOuAtrasadaNaoMudaABateria() {
        var state = new NodeState("n", List.of(BATTERY), 0);
        var allocation = new NodeAllocation(5, 1, "n", "N", 0, 0, 1, 0, 0, 0, 0, 0, 0, List.of(),
                List.of(new BatteryDelta("b", -1)));
        var once = state.apply(allocation);
        assertEquals(2, once.devices().get(0).storedKwh(), 1e-9);
        assertSame(once, once.apply(allocation));
    }

    @Test
    void rejeitaBateriaAcimaDaCapacidade() {
        assertThrows(IllegalArgumentException.class, () -> BATTERY.withStored(9));
    }
}
