/** Same single-use envelope as Android Slowdown. No queued callbacks. */
export class Slowdown {
  private start = 0;
  private goal = 25;
  private anchor = 0;
  original = 100;
  mode: "idle" | "waiting" | "slowing" | "slow" | "finishing" = "idle";
  arm(now: number, speed: number, low: number, high: number, goal: number) {
    if (!(low >= 1 && high >= low && high <= 300 && goal >= 25 && goal <= 100))
      throw Error("Invalid slowdown");
    this.original = speed;
    this.goal = Math.min(speed, goal);
    this.start =
      now + low * 1000 + Math.floor(Math.random() * ((high - low) * 1000 + 1));
    this.mode = "waiting";
  }
  finish(now: number, speed: number, position: number) {
    this.original = speed;
    this.goal = 25;
    this.start = now;
    this.anchor = position;
    this.mode = "finishing";
  }
  private fraction(now: number) {
    const u = Math.min(
      1,
      Math.max(
        0,
        (now - this.start) / (this.mode === "finishing" ? 4000 : 2000),
      ),
    );
    return u * u * (3 - 2 * u);
  }
  speed(now: number) {
    const f = this.fraction(now);
    if (this.mode !== "finishing" && now >= this.start)
      this.mode = f >= 1 ? "slow" : "slowing";
    return Math.round(this.original + (this.goal - this.original) * f);
  }
  position(now: number, y: number) {
    return this.mode === "finishing"
      ? this.anchor + (y - this.anchor) * (1 - this.fraction(now))
      : y;
  }
  complete(now: number) {
    return this.mode === "finishing" && now - this.start >= 4000;
  }
  cancel() {
    this.mode = "idle";
  }
}
