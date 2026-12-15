package ao.ucan.energy.node;

import ao.ucan.energy.node.domain.Device;
import ao.ucan.energy.node.domain.DeviceStatus;
import ao.ucan.energy.node.domain.DeviceType;
import java.util.List;

/** Dispositivos iniciais, usados só quando a base de dados do nó está vazia. */
final class SeedDevices {
    private SeedDevices() {}

    static List<Device> of(String profile) {
        return switch (profile) {
            case "casa" -> List.of(load("fridge", "Frigorífico", 0.2, 1), load("tv", "Televisor", 0.1, 4),
                    solar("solar", 2), battery("battery", 5, 2.5, 1));
            case "escola" -> List.of(load("lights", "Iluminação", 1.5, 2), load("pcs", "Computadores", 2.0, 3),
                    solar("solar", 8), battery("battery", 10, 5, 2));
            case "saude" -> List.of(load("vaccines", "Frigorífico de vacinas", 0.8, 1),
                    load("ac", "Ar condicionado", 3.0, 3), solar("solar", 1));
            default -> List.of();
        };
    }

    private static Device load(String id, String name, double kw, int priority) {
        return new Device(id, name, DeviceType.CONSUMER, DeviceStatus.ACTIVE, kw, 0, priority, 0, 24, 1,
                0, 0, 0, 0, 0);
    }

    private static Device solar(String id, double kw) {
        return new Device(id, "Painel solar", DeviceType.PRODUCER, DeviceStatus.ACTIVE, kw, kw, 3, 0, 24, 1,
                0, 0, 0, 0, 0);
    }

    private static Device battery(String id, double capacity, double stored, double reserve) {
        return new Device(id, "Bateria", DeviceType.STORAGE, DeviceStatus.ACTIVE, 0, 0, 3, 0, 24, 1,
                capacity, stored, reserve, 3, 3);
    }
}
