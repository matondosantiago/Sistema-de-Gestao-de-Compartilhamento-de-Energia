package ao.ucan.energy.node.dto;

import ao.ucan.energy.node.domain.Device;
import ao.ucan.energy.node.domain.DeviceStatus;
import ao.ucan.energy.node.domain.DeviceType;
import jakarta.validation.constraints.*;

/** Campos numéricos opcionais: o que não se aplica ao tipo pode ser omitido. */
public record DeviceRequest(@NotBlank String name, @NotNull DeviceType type, DeviceStatus status,
                            @PositiveOrZero Double powerKw, @PositiveOrZero Double currentKw,
                            @Min(1) @Max(5) Integer priority,
                            @Min(0) @Max(23) Integer startHour, @Min(0) @Max(24) Integer endHour,
                            @DecimalMin("0") @DecimalMax("1") Double dutyFactor,
                            @PositiveOrZero Double capacityKwh, @PositiveOrZero Double storedKwh,
                            @PositiveOrZero Double minReserveKwh, @PositiveOrZero Double maxChargeKw,
                            @PositiveOrZero Double maxDischargeKw) {

    public Device toDevice(String id) {
        return new Device(id, name, type, status == null ? DeviceStatus.ACTIVE : status, orZero(powerKw),
                currentKw == null ? orZero(powerKw) : currentKw, priority == null ? 3 : priority,
                startHour == null ? 0 : startHour, endHour == null ? 24 : endHour,
                dutyFactor == null ? 1 : dutyFactor, orZero(capacityKwh), orZero(storedKwh),
                orZero(minReserveKwh), orZero(maxChargeKw), orZero(maxDischargeKw));
    }

    private static double orZero(Double value) {
        return value == null ? 0 : value;
    }
}
