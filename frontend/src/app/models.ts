export type DeviceType = 'CONSUMER' | 'PRODUCER' | 'STORAGE';
export type DeviceStatus = 'ACTIVE' | 'INACTIVE' | 'UNAVAILABLE';

export interface DeviceRequest {
  name: string; type: DeviceType; status: DeviceStatus;
  powerKw: number; currentKw: number; priority: number;
  startHour: number; endHour: number; dutyFactor: number;
  capacityKwh: number; storedKwh: number; minReserveKwh: number;
  maxChargeKw: number; maxDischargeKw: number;
}
export interface Device extends DeviceRequest { id: string; }

export interface NodeView {
  id: string; name: string; hour: number;
  productionKw: number; consumptionKw: number; balanceKw: number;
  storedKwh: number; capacityKwh: number;
  devices: Device[]; unavailablePeers: string[];
}

export interface Allocation {
  nodeId: string; name: string; productionKwh: number; consumptionKwh: number;
  fromBatteryKwh: number; fromPeersKwh: number; fromCentralKwh: number;
  sharedKwh: number; toBatteryKwh: number; toCentralKwh: number; unmetKwh: number;
  unmet: { name: string; priority: number; kwh: number }[];
}
export interface Plan {
  nodes: Allocation[];
  transfers: { from: string; to: string; kwh: number }[];
  surplusKwh: number; deficitKwh: number; unmetKwh: number;
}
export interface Participant {
  id: string; available: boolean;
  node: { name: string; productionKw: number; loads: { kw: number }[]; batteries: { storedKwh: number; capacityKwh: number }[] } | null;
}
export interface Operation { id: string; at: string; type: string; source: string; message: string; }
export interface Network {
  participants: Participant[]; preview: Plan | null; lastCycle: Plan | null; operations: Operation[];
}
export interface CentralConfig {
  productionCapacityKw: number; productionKw: number; storageCapacityKwh: number;
  storedKwh: number; minReserveKwh: number; supplyLimitKw: number;
}
