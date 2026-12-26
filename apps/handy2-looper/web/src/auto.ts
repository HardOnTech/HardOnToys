export function connectionSpeed(manual: number, auto: boolean) {
  return auto ? Math.min(manual, 100) : manual;
}
export class AutoRamp {
  private segment?: { start: number; speed: number; duration: number };
  reset() {
    this.segment = undefined;
  }
  advance(now: number, speed: number, playing: boolean) {
    if (!playing) {
      this.reset();
      return speed;
    }
    const s = (this.segment ??= {
      start: now,
      speed,
      duration: 300000 + Math.random() * 420000,
    });
    return Math.floor(
      s.speed +
        (200 - s.speed) *
          Math.min(1, Math.max(0, (now - s.start) / s.duration)),
    );
  }
}
