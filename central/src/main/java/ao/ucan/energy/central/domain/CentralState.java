package ao.ucan.energy.central.domain;

import ao.ucan.energy.common.Messages.CentralOrder;
import ao.ucan.energy.common.Messages.CentralSnapshot;

/** Estado da central (um único documento MongoDB, logo actualizado de forma atómica). */
public record CentralState(String id, double productionCapacityKw, double productionKw,
                           double storageCapacityKwh, double storedKwh, double minReserveKwh,
                           double supplyLimitKw, long lastCycle) {

    public CentralState {
        if (productionKw > productionCapacityKw || storedKwh > storageCapacityKwh
                || minReserveKwh > storageCapacityKwh) {
            throw new IllegalArgumentException("Valores acima da capacidade da central");
        }
    }

    /** Aplica uma ordem uma única vez, sem violar reserva nem capacidade. */
    public CentralState apply(CentralOrder order) {
        if (order.cycle() <= lastCycle) {
            return this;
        }
        double supplied = Math.max(0, Math.min(order.fromStorageKwh(), storedKwh - minReserveKwh));
        double stored = Math.min(storageCapacityKwh, storedKwh - supplied + order.storeKwh());
        return new CentralState(id, productionCapacityKw, productionKw, storageCapacityKwh, stored,
                minReserveKwh, supplyLimitKw, order.cycle());
    }

    public CentralSnapshot snapshot() {
        return new CentralSnapshot(productionCapacityKw, productionKw, storageCapacityKwh, storedKwh,
                minReserveKwh, supplyLimitKw);
    }
}
