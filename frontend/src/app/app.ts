import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { DecimalPipe, DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Api } from './api';
import { CentralConfig, Device, DeviceRequest, DeviceStatus, Network, NodeView } from './models';

const emptyDevice = (): DeviceRequest => ({
  name: '', type: 'CONSUMER', status: 'ACTIVE', powerKw: 1, currentKw: 1, priority: 3,
  startHour: 0, endHour: 24, dutyFactor: 1, capacityKwh: 5, storedKwh: 2, minReserveKwh: 1,
  maxChargeKw: 2, maxDischargeKw: 2,
});

@Component({
  selector: 'app-root',
  imports: [FormsModule, DecimalPipe, DatePipe],
  templateUrl: './app.html',
})
export class App {
  private api = inject(Api);

  readonly types = { CONSUMER: 'Consumo', PRODUCER: 'Produção', STORAGE: 'Armazenamento' };
  readonly statuses = { ACTIVE: 'Activo', INACTIVE: 'Desligado', UNAVAILABLE: 'Indisponível' };

  network = signal<Network | null>(null);
  selected = signal('node-casa');
  node = signal<NodeView | null>(null);
  central = signal<CentralConfig | null>(null);
  error = signal('');
  editing: string | null = null;
  form = emptyDevice();
  centralForm: CentralConfig | null = null;

  plan = computed(() => this.network()?.preview ?? this.network()?.lastCycle ?? null);
  nodes = computed(() => (this.network()?.participants ?? []).filter(p => p.node));
  centralUp = computed(() => this.network()?.participants.find(p => p.id === 'central')?.available ?? false);
  /** Balanço (kW) de cada nó, para as barras em torno do eixo zero. */
  balances = computed(() => {
    const rows = this.nodes().map(p => {
      const production = p.node!.productionKw;
      const consumption = p.node!.loads.reduce((sum, l) => sum + l.kw, 0);
      return { id: p.id, name: p.node!.name, available: p.available, production, consumption,
               balance: production - consumption };
    });
    const max = Math.max(1, ...rows.map(r => Math.abs(r.balance)));
    return rows.map(r => ({ ...r, width: (Math.abs(r.balance) / max) * 50 }));
  });

  /** Linhas da tabela de balanço por ciclo (15 min) + potência instantânea. */
  summaryRows = computed(() => {
    const byId = new Map((this.plan()?.nodes ?? []).map(a => [a.nodeId, a]));
    return this.balances().map(b => {
      const a = byId.get(b.id);
      const prodKwh = a?.productionKwh ?? b.production * 1;
      const consKwh = a?.consumptionKwh ?? b.consumption * 1;
      return {
        ...b,
        prodKwh,
        consKwh,
        balKwh: prodKwh - consKwh,
        fromBatteryKwh: a?.fromBatteryKwh ?? 0,
        fromPeersKwh: a?.fromPeersKwh ?? 0,
        fromCentralKwh: a?.fromCentralKwh ?? 0,
        sharedKwh: a?.sharedKwh ?? 0,
        unmetKwh: a?.unmetKwh ?? 0,
      };
    });
  });

  /** Todos os fluxos do ciclo: transferências entre nós + fornecimento da Central. */
  flows = computed(() => {
    const p = this.plan();
    if (!p) return [];
    const names = new Map(p.nodes.map(n => [n.nodeId, n.name]));
    const peerFlows = p.transfers.map(t => ({
      from: names.get(t.from) ?? t.from,
      to: names.get(t.to) ?? t.to,
      kwh: t.kwh,
      central: false,
    }));
    const centralFlows = p.nodes
      .filter(n => n.fromCentralKwh > 0)
      .map(n => ({
        from: 'Central de produção e reserva',
        to: n.name,
        kwh: n.fromCentralKwh,
        central: true,
      }));
    return [...centralFlows, ...peerFlows];
  });

  constructor() {
    this.refresh();
    const timer = setInterval(() => this.refresh(), 2000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  refresh() {
    this.api.network().subscribe({ next: n => this.network.set(n), error: () => this.network.set(null) });
    const id = this.selected();
    this.api.view(id).subscribe({
      next: v => { if (id === this.selected()) this.node.set(v); },
      error: () => { if (id === this.selected()) this.node.set(null); },
    });
    this.api.central().subscribe({
      next: c => { this.central.set(c); this.centralForm ??= { ...c }; },
      error: () => this.central.set(null),
    });
  }

  select(id: string) {
    this.selected.set(id);
    this.node.set(null);
    this.cancel();
    this.refresh();
  }

  submit() {
    const id = this.selected();
    const request = { ...this.form };
    this.run(this.editing ? this.api.update(id, this.editing, request) : this.api.add(id, request),
      () => this.cancel());
  }

  edit(d: Device) {
    const { id, ...rest } = d;
    this.editing = id;
    this.form = { ...rest };
  }

  cancel() {
    this.editing = null;
    this.form = emptyDevice();
  }

  toggle(d: Device) {
    const next: DeviceStatus = d.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
    this.run(this.api.status(this.selected(), d.id, next));
  }

  unavailable(d: Device) { this.run(this.api.status(this.selected(), d.id, 'UNAVAILABLE')); }
  remove(d: Device) { this.run(this.api.remove(this.selected(), d.id)); }
  forget(id: string) { this.run(this.api.forget(id)); }

  saveCentral() {
    this.run(this.api.saveCentral(this.centralForm!), () => (this.centralForm = null));
  }

  private run(call: Observable<unknown>, done?: () => void) {
    this.error.set('');
    call.subscribe({
      next: () => { done?.(); this.refresh(); },
      error: (e: HttpErrorResponse) =>
        this.error.set(e.error?.detail ?? 'Não foi possível guardar. Verifique os valores e se o nó está ligado.'),
    });
  }
}
