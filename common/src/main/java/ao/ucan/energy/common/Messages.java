package ao.ucan.energy.common;

import java.util.List;

/** DTOs transportados no payload dos eventos Kafka. Potência em kW, energia em kWh. */
public final class Messages {
    private Messages() {}

    public record BatteryState(String id, double capacityKwh, double storedKwh, double minReserveKwh,
                               double maxChargeKw, double maxDischargeKw) {}

    /** Consumo efectivo de um dispositivo. Prioridade 1 = mais importante, 5 = menos. */
    public record Load(String deviceId, String name, double kw, int priority) {}

    public record NodeSnapshot(String nodeId, String name, double productionKw,
                               List<Load> loads, List<BatteryState> batteries) {
        public double consumptionKw() {
            return loads.stream().mapToDouble(Load::kw).sum();
        }
    }

    public record CentralSnapshot(double productionCapacityKw, double productionKw,
                                  double storageCapacityKwh, double storedKwh,
                                  double minReserveKwh, double supplyLimitKw) {}

    public record EnergyAmount(double kwh) {}

    /** kwh positivo = carregar; negativo = descarregar. */
    public record BatteryDelta(String batteryId, double kwh) {}

    public record UnmetLoad(String deviceId, String name, int priority, double kwh) {}

    public record NodeAllocation(long cycle, double intervalHours, String nodeId, String name,
                                 double productionKwh, double consumptionKwh,
                                 double fromBatteryKwh, double fromPeersKwh, double fromCentralKwh,
                                 double sharedKwh, double toBatteryKwh, double toCentralKwh,
                                 double unmetKwh, List<UnmetLoad> unmet,
                                 List<BatteryDelta> batteryDeltas) {}

    public record CentralOrder(long cycle, double fromProductionKwh, double fromStorageKwh,
                               double storeKwh) {}

    public record Confirmation(long cycle, boolean applied, double storedKwh) {}

    public record NodeUnavailable(String nodeId) {}
}
