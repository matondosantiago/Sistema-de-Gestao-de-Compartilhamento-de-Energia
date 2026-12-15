package ao.ucan.energy.central;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record CentralConfigRequest(@NotNull @PositiveOrZero Double productionCapacityKw,
                                   @NotNull @PositiveOrZero Double productionKw,
                                   @NotNull @PositiveOrZero Double storageCapacityKwh,
                                   @NotNull @PositiveOrZero Double storedKwh,
                                   @NotNull @PositiveOrZero Double minReserveKwh,
                                   @NotNull @PositiveOrZero Double supplyLimitKw) {}
