export class LoopEase {
  private start = 0;
  private duration = 0;
  private initial = 0;
  pausing = false;

  begin(t: number, ms: number) {
    this.start = t;
    this.duration = ms;
    this.pausing = false;
  }

  pause(t: number, ms: number) {
    if (this.pausing) return;
    this.initial = this.rate(t);
    this.start = t;
    this.duration = ms;
    this.pausing = true;
  }

  rate(t: number) {
    const x = this.duration
      ? Math.max(0, Math.min(1, (t - this.start) / this.duration))
      : 1;
    const fraction = x * x * (3 - 2 * x);
    return this.pausing ? this.initial * (1 - fraction) : fraction;
  }

  complete(t: number) {
    return this.pausing && t - this.start >= this.duration;
  }
}
