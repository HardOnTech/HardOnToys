import { at, targets, type Point } from "./motion";
import { checkTemperature } from "./health";
export const examples = {
  sweep: Array.from(
    { length: 301 },
    (_, i) => 0.2 + 0.6 * (1 - Math.abs(i - 150) / 150),
  ),
  hold: Array.from(
    { length: 201 },
    (_, i) => 0.25 + 0.5 * Math.min(1, i / 50, (200 - i) / 50),
  ),
  turn: Array.from(
    { length: 151 },
    (_, i) => 0.5 - 0.3 * Math.cos((i * Math.PI) / 75),
  ),
};
// Deliberately independent of the Bluetooth transport. All times are virtual ms.
export class Simulator {
  readonly firmware = "Simulation";
  readonly supportsOptions = false;
  readonly charge = NaN;
  motorTemperature = 24;
  delay = 120;
  active = false;
  origin = 0;
  sent: Point[] = [];
  measured: Point[] = [];
  elapsed = 0;
  sessionTime = 0;
  onLoss = (message: string) => {};
  private sample?: (t: number) => number;
  private gap = () => 80;
  private measure = () => true;
  private history: Point[] = [];
  private tail = 0;
  private pending: Point[] = [];
  async run(
    sample: (t: number) => number,
    gap: () => number,
    measure: () => boolean,
  ) {
    this.stop();
    this.sent = [];
    this.measured = [];
    this.history = [];
    this.pending = [];
    this.tail = 0;
    this.elapsed = 0;
    this.sample = sample;
    this.gap = gap;
    this.measure = measure;
    this.active = true;
  }
  advance(dt: number) {
    if (!this.active || !this.sample) return;
    if (!Number.isFinite(dt) || dt < 0 || dt > 1000) {
      this.fail("Clock interrupted");
      return;
    }
    this.elapsed += dt;
    this.sessionTime += dt;
    while (this.active && this.tail + 20 <= this.elapsed) {
      this.tail += 20;
      let y: number;
      try {
        y = this.sample(this.tail);
      } catch (error) {
        this.fail(String(error));
        return;
      }
      this.history.push({ t: this.tail, y });
      if (this.history.length > 100) this.history.shift();
      this.pending.push({ t: this.tail, y });
      const reduced = targets(this.pending, this.gap());
      if (!this.sent.length)
        this.sent.push({ t: this.tail, y: Math.round(y * 100) });
      if (reduced.length > 2 || this.tail - this.pending[0].t >= this.gap()) {
        const p = reduced[1];
        this.sent.push({ t: p.t, y: Math.round(p.y * 100) });
        this.pending = this.pending.slice(this.pending.indexOf(p));
      }
      if (this.measure())
        this.measured.push({
          t: this.tail,
          y: at(this.history, this.tail - this.delay) * 100,
        });
    }
    this.sent = this.sent.slice(-250);
    this.measured = this.measured.slice(-200);
  }
  async stop() {
    this.active = false;
    this.sample = undefined;
    this.pending = [];
  }
  close() {
    void this.stop();
  }
  async refresh() {
    checkTemperature(this.motorTemperature);
  }
  async option() {
    throw Error("Firmware controls require hardware");
  }
  fail(message: string) {
    this.close();
    this.onLoss("Simulation · " + message);
  }
  heat() {
    this.motorTemperature = 60;
    try {
      checkTemperature(this.motorTemperature);
    } catch (e) {
      this.fail(String(e));
    }
  }
}
