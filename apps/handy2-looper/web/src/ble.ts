import { checkTemperature } from "./health";

import { fields, request, int, float, add } from "./rpc";
import { TouchClock, targets, type Point } from "./motion";
const uuid = (part: string) => "7783" + part + "-40f7-11ee-be56-0242ac120002";
const service = uuid("4d26");
const now = () => performance.now();
type Packet = ReturnType<typeof fields>;
class MissingCapabilities extends Error {}
export class Handy {
  device?: BluetoothDevice;
  private tx?: BluetoothRemoteGATTCharacteristic;
  private id = 0;
  private pending?: {
    resolve: (r: Packet) => void;
    reject: (e: Error) => void;
  };
  private closed = false;
  private queue = Promise.resolve();
  active = false;
  private generation = 0;
  origin = 0;
  sent: Point[] = [];
  measured: Point[] = [];
  onLoss = (message: string) => {};

  charge = NaN;
  packTemperature = NaN;
  private packSensor = false;
  private motorC = NaN;
  private lastRead = -Infinity;
  firmware = "";
  get motorTemperature() {
    return now() - this.lastRead < 3000 ? this.motorC : NaN;
  }
  private readBattery(b: Packet) {
    if (b.has(1)) {
      const state = b.body(1);
      this.charge = state.empty ? NaN : state.num(1);
      this.packTemperature =
        this.packSensor && state.has(8) ? state.num(8) : NaN;
    }
  }
  private notifications = 0;
  private receive = (event: Event) => {
    this.notifications++;
    const view = (event.target as BluetoothRemoteGATTCharacteristic).value!;
    this.packet(new Uint8Array(view.buffer, view.byteOffset, view.byteLength));
  };
  private packet = (bytes: Uint8Array) => {
    try {
      const packet = fields(bytes);
      if (packet.has(4)) {
        const r = packet.body(4);
        if (r.num(1) === this.id) this.pending?.resolve(r);
      } else if (packet.num(1) === 4) {
        const n = packet.body(5);
        if (n.has(705)) this.readBattery(n.body(705));
        if (n.has(1000)) throw Error("Critical · Motor overheating");
        if (n.has(1002)) throw Error("Critical · Slider blocked");
        if ([706, 707, 1004].some(n.has)) throw Error("Device safety event");
      }
    } catch (e) {
      this.active = false;
      this.onLoss(String(e));
    }
  };
  private lost = () => {
    this.active = false;
    this.generation++;
    this.pending?.reject(Error("Disconnected"));
    this.onLoss("Bluetooth disconnected");
  };
  close() {
    this.active = false;

    this.closed = true;
    this.generation++;
    this.pending?.reject(Error("Disconnected"));
    this.device?.removeEventListener("gattserverdisconnected", this.lost);
    this.device?.gatt?.disconnect();
  }
  async connect(report: (stage: string) => void) {
    report("Select your Handy");
    const device = (this.device = await navigator.bluetooth.requestDevice({
      filters: [
        { services: [service] },
        { namePrefix: "Handy" },
        { namePrefix: "The Handy" },
      ],
      optionalServices: [service],
    }));
    if (this.closed) throw Error("Connection cancelled");
    device.addEventListener("gattserverdisconnected", this.lost);
    report("Connecting to Bluetooth GATT");
    const gatt = device.gatt!;
    const server = await gatt.connect().catch(async (error) => {
      if (error.name !== "NetworkError") throw error;
      report("Retrying Bluetooth GATT connection");
      await new Promise((resolve) => setTimeout(resolve, 1000));
      return gatt.connect();
    });
    if (this.closed) {
      gatt.disconnect();
      throw Error("Connection cancelled");
    }
    report("Finding Handy FW4 service");
    const s = await server.getPrimaryService(service);
    report("Finding Handy characteristics");
    this.tx = await s.getCharacteristic(uuid("5032"));
    const rx = await s.getCharacteristic(uuid("5410"));
    rx.addEventListener("characteristicvaluechanged", this.receive);
    report("Enabling Bluetooth notifications");
    await rx.startNotifications();
    await this.capabilities(report, rx);
    await this.stop();
    this.firmware = new TextDecoder()
      .decode((await this.call(718)).bytes(3))
      .trim();
    await this.initial();
    if (gatt.connected === false) throw Error("Disconnected during setup");
    return device.name || "Handy";
  }
  private async capabilities(
    report: (stage: string) => void,
    rx: BluetoothRemoteGATTCharacteristic,
  ) {
    report("Reading Handy capabilities");
    const token = this.generation;
    const valid = () =>
      !this.closed && token === this.generation && this.device?.gatt?.connected;
    let caps: Packet;
    try {
      caps = await this.call(713);
    } catch (error) {
      // Only retry a read whose write completed. Never overlap a stalled GATT write.
      if (!(error instanceof MissingCapabilities) || !valid()) throw error;
      report("Retrying capability read");
      let timer = 0;
      const renew = async () => {
        await rx.stopNotifications();
        if (valid()) await rx.startNotifications();
      };
      try {
        await Promise.race([
          renew(),
          new Promise<never>((_, reject) => {
            timer = window.setTimeout(
              () => reject(Error("RPC 713: notification reset timed out")),
              3000,
            );
          }),
        ]);
      } finally {
        clearTimeout(timer);
      }
      if (!valid()) throw Error("Connection cancelled");
      try {
        caps = await this.call(713);
      } catch (retryError) {
        if (retryError instanceof MissingCapabilities) {
          throw new Error(
            this.notifications === 0
              ? "RPC 713: no Bluetooth notifications. Disconnect other controllers or try another browser."
              : "RPC 713: notifications received but no matching capability reply.",
          );
        }
        throw retryError;
      }
    }
    this.packSensor = caps.num(19) === 1;
    if (!caps.num(3)) throw Error("Slider capability missing");
    if (caps.num(2)) {
      try {
        report("Reading battery");
        this.readBattery(await this.call(710));
      } catch (e) {
        console.warn("Battery unavailable", e);
      }
    }
  }
  private call(m: number, b: number[] = []) {
    const token = this.generation;
    const task = this.queue.then(async () => {
      if (this.closed || (token !== this.generation && m !== 715))
        throw Error("Cancelled");
      const bytes = request(++this.id, m, b);
      let timer = 0;
      const reply = new Promise<Packet>((resolve, reject) => {
        this.pending = { resolve, reject };
      });
      let written = false;
      const deadline = new Promise<never>((_, reject) => {
        timer = window.setTimeout(
          () =>
            reject(
              m === 713 && written
                ? new MissingCapabilities("RPC 713: no reply after retry")
                : Error(
                    "RPC " +
                      m +
                      (written ? ": reply timed out" : ": write timed out"),
                  ),
            ),
          m === 713 || m === 710 ? 4000 : 1200,
        );
      });
      try {
        const [r] = await Promise.race([
          deadline,
          Promise.all([
            reply,
            this.tx!.writeValueWithResponse(bytes).then(() => {
              written = true;
            }),
          ]),
        ]);
        if (r.has(2) && !r.body(2).empty)
          throw Error("Handy error " + r.body(2).num(1) + " on RPC " + m);
        if (m !== 715 && m !== 847 && !r.has(m))
          throw Error("Missing reply for " + m);
        return r.body(m);
      } finally {
        clearTimeout(timer);
        this.pending = undefined;
      }
    });
    this.queue = task.then(
      () => {},
      () => {},
    );
    return task;
  }
  async stop() {
    this.active = false;
    this.generation++;
    await this.call(715);
  }
  get supportsOptions() {
    return /^v?4\.(?:[4-9]|[1-9]\d+)(?:[.\-+].*)?$/i.test(this.firmware);
  }
  private async enableOption(method: 873 | 874) {
    const r = await this.call(method, int(1, 1));
    if (!r.has(1) || r.body(1).num(method === 874 ? 16 : 14) !== 1)
      throw Error(
        "Device setting was not confirmed. Reconnect and disable the option in Advanced before retrying.",
      );
  }
  private async position() {
    const s = await this.call(842);
    this.lastRead = now();
    this.motorC = s.has(3) ? s.num(3) : NaN;
    checkTemperature(this.motorTemperature);
    return s.num(1);
  }
  private async initial() {
    const token = this.generation;
    for (let i = 0; i < 11; i++) {
      if (i) await delay(60);
      if (token !== this.generation) throw Error("Cancelled");
      const y = await this.position();
      if (y >= 0 && y <= 1) return y;
    }
    throw Error("Invalid startup position");
  }
  async refresh() {
    if (!this.active && now() - this.lastRead > 1200) await this.position();
  }
  async run(
    sample: (t: number, sourceTime: number, position: number) => number,
    gap: () => number,
    measure: () => boolean,
    options = { script: false, jitter: false },
  ) {
    const token = ++this.generation;
    const current = () => this.active && this.generation === token;
    this.active = true;
    this.sent = [];
    this.measured = [];
    this.origin = 0;
    await this.call(715);
    if (!current()) return;
    await this.call(701, int(1, 4));
    if (!current()) return;
    await this.call(841, [...float(1, 0), ...float(2, 100)]);
    if (!current()) return;
    await this.call(860, int(1, Date.now() & 65535));
    if (!current()) return;
    // HSP setup resets both flags. Never write these before setup or while pairing.
    if (this.supportsOptions) {
      if (options.script) await this.enableOption(874);
      if (!current()) return;
      if (options.jitter) await this.enableOption(873);
      if (!current()) return;
    }
    let y = await this.initial(),
      tail = 0,
      index = -1,
      v = 0;
    const clock = new TouchClock();
    while (current()) {
      checkTemperature(this.motorTemperature);
      const available = now();
      const elapsed = this.origin ? available - this.origin : 0;
      if (this.origin && elapsed >= tail) throw Error("Motion queue ran dry");
      if (tail - elapsed < 220) {
        const frame: Point[] = [{ t: tail, y }];
        const maxGap = gap();
        const horizon = Math.max(300, maxGap);
        while (
          tail - elapsed < horizon &&
          (frame.length < 12 || targets(frame, maxGap).length < 11)
        ) {
          tail += 20;
          const sourceTime = clock.time(
            available - elapsed + tail - horizon,
            available,
          );
          const goal = sample(tail, sourceTime, y);
          if (!(goal >= 0 && goal <= 1)) throw Error("Invalid target");
          // Bound travel and change of velocity across switches and range changes.
          const before = y;
          v = Math.max(-0.2, v - 0.1, Math.min(0.2, v + 0.1, goal - y));
          y = Math.max(0, Math.min(1, y + v));
          v = y - before;
          frame.push({ t: tail, y });
        }
        const batch = targets(frame, maxGap)
          .slice(index < 0 ? 0 : 1)
          .map((p) => ({ t: p.t, y: Math.round(100 * p.y) }));
        if (!current()) return;
        index += batch.length;
        const before = now(),
          state = (await this.call(861, add(batch, index))).body(1);
        if (!current()) return;
        this.sent.push(...batch);
        this.sent = this.sent.slice(-250);
        if (!this.origin) {
          checkTemperature(this.motorTemperature);
          this.origin = now();
          await this.call(863, [...int(1, 0), ...float(3, 1)]);
        } else if (state.has(5) && Number.isFinite(state.num(5)))
          this.origin = (before + now()) / 2 - state.num(5);
      } else if (now() - this.lastRead >= (measure() ? 60 : 500)) {
        const pos = await this.position();
        if (!current()) return;
        if (!(pos >= 0 && pos <= 1)) throw Error("Invalid slider position");
        if (measure())
          this.measured = [
            ...this.measured.slice(-100),
            { t: now() - this.origin, y: 100 * pos },
          ];
      } else await delay(12);
    }
  }
}
const delay = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));
