package ao.ucan.energy.node.dto;

import ao.ucan.energy.node.domain.DeviceStatus;
import jakarta.validation.constraints.NotNull;

public record StatusRequest(@NotNull DeviceStatus status) {}
