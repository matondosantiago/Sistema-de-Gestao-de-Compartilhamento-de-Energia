package ao.ucan.energy.node.domain;

/**
 * powerKw: potência de consumo (CONSUMER) ou capacidade de produção (PRODUCER).
 * currentKw: produção actual. startHour/endHour: perfil de utilização [início, fim[.
 * dutyFactor: fracção do tempo em que o consumo está realmente a puxar potência.
 */
public record Device(String id, String name, DeviceType type, DeviceStatus status,
                     double powerKw, double currentKw, int priority,
                     int startHour, int endHour, double dutyFactor,
                     double capacityKwh, double storedKwh, double minReserveKwh,
                     double maxChargeKw, double maxDischargeKw) {

    public Device {
        if (type == DeviceType.STORAGE && (storedKwh > capacityKwh || minReserveKwh > capacityKwh)) {
            throw new IllegalArgumentException("Energia armazenada/reserva acima da capacidade");
        }
        if (type == DeviceType.PRODUCER && currentKw > powerKw) {
            throw new IllegalArgumentException("Produção actual acima da capacidade");
        }
    }

    public boolean runsAt(int hour) {
        if (startHour == endHour || (startHour == 0 && endHour == 24)) {
            return true;
        }
        return startHour < endHour ? hour >= startHour && hour < endHour
                : hour >= startHour || hour < endHour; // atravessa a meia-noite
    }

    public Device withStatus(DeviceStatus next) {
        return new Device(id, name, type, next, powerKw, currentKw, priority, startHour, endHour,
                dutyFactor, capacityKwh, storedKwh, minReserveKwh, maxChargeKw, maxDischargeKw);
    }

    public Device withStored(double kwh) {
        return new Device(id, name, type, status, powerKw, currentKw, priority, startHour, endHour,
                dutyFactor, capacityKwh, kwh, minReserveKwh, maxChargeKw, maxDischargeKw);
    }
}
