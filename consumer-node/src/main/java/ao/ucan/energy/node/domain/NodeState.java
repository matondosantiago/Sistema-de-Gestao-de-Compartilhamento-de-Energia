package ao.ucan.energy.node.domain;

import ao.ucan.energy.common.Messages.*;
import java.util.*;

/** Documento único por nó: dispositivos e último ciclo aplicado mudam atomicamente. */
public record NodeState(String id, List<Device> devices, long lastCycle) {

    public NodeSnapshot snapshot(String name, int hour) {
        var active = devices.stream()
                .filter(d -> d.status() == DeviceStatus.ACTIVE).toList();
        double production = active.stream()
                .filter(d -> d.type() == DeviceType.PRODUCER && d.runsAt(hour))
                .mapToDouble(Device::currentKw).sum();
        var loads = active.stream()
                .filter(d -> d.type() == DeviceType.CONSUMER && d.runsAt(hour))
                .map(d -> new Load(d.id(), d.name(), d.powerKw() * d.dutyFactor(), d.priority())).toList();
        var batteries = active.stream()
                .filter(d -> d.type() == DeviceType.STORAGE)
                .map(d -> new BatteryState(d.id(), d.capacityKwh(), d.storedKwh(), d.minReserveKwh(),
                        d.maxChargeKw(), d.maxDischargeKw())).toList();
        return new NodeSnapshot(id, name, production, loads, batteries);
    }

    /** Idempotente: um ciclo antigo ou repetido não altera nada. */
    public NodeState apply(NodeAllocation allocation) {
        if (allocation.cycle() <= lastCycle) {
            return this;
        }
        Map<String, Double> delta = new HashMap<>();
        allocation.batteryDeltas().forEach(d -> delta.merge(d.batteryId(), d.kwh(), Double::sum));
        var updated = devices.stream().map(d -> {
            Double kwh = delta.get(d.id());
            if (kwh == null || d.type() != DeviceType.STORAGE || d.status() != DeviceStatus.ACTIVE) {
                return d;
            }
            double next = kwh >= 0
                    ? Math.min(d.capacityKwh(), d.storedKwh() + kwh)
                    : Math.max(Math.min(d.storedKwh(), d.minReserveKwh()), d.storedKwh() + kwh);
            return d.withStored(next);
        }).toList();
        return new NodeState(id, updated, allocation.cycle());
    }
}
