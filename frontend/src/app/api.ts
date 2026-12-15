import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { CentralConfig, DeviceRequest, DeviceStatus, Network, NodeView } from './models';

@Injectable({ providedIn: 'root' })
export class Api {
  private http = inject(HttpClient);
  private node(id: string) { return `/api/node/${id}`; }

  network() { return this.http.get<Network>('/api/coordinator/network'); }
  forget(id: string) { return this.http.delete(`/api/coordinator/network/participants/${id}`); }
  central() { return this.http.get<CentralConfig>('/api/central'); }
  saveCentral(c: CentralConfig) { return this.http.put<CentralConfig>('/api/central', c); }
  view(id: string) { return this.http.get<NodeView>(`${this.node(id)}/node`); }
  add(id: string, d: DeviceRequest) { return this.http.post<NodeView>(`${this.node(id)}/devices`, d); }
  update(id: string, deviceId: string, d: DeviceRequest) {
    return this.http.put<NodeView>(`${this.node(id)}/devices/${deviceId}`, d);
  }
  status(id: string, deviceId: string, status: DeviceStatus) {
    return this.http.patch<NodeView>(`${this.node(id)}/devices/${deviceId}/status`, { status });
  }
  remove(id: string, deviceId: string) { return this.http.delete<NodeView>(`${this.node(id)}/devices/${deviceId}`); }
}
