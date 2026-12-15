package ao.ucan.energy.node.dto;

import ao.ucan.energy.common.Messages.NodeAllocation;
import ao.ucan.energy.node.domain.Device;
import java.util.List;

public record NodeView(String id, String name, int hour, double productionKw, double consumptionKw,
                       double balanceKw, double storedKwh, double capacityKwh,
                       List<Device> devices, NodeAllocation lastAllocation,
                       List<String> unavailablePeers) {}
