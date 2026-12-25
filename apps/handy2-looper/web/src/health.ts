// The warning threshold also stops app-controlled playback.
export const motorStopC = 60;
export function motorLevel(c: number) {
  if (!Number.isFinite(c)) return "Unavailable";
  return c >= 70 ? "Critical" : c >= motorStopC ? "Warning" : "Normal";
}

export class ThermalStop extends Error {}

export function checkTemperature(c: number) {
  const level = motorLevel(c);
  if (level === "Unavailable")
    throw new ThermalStop("Motor temperature unavailable");
  if (level !== "Normal")
    throw new ThermalStop(level + " · Motor " + c.toFixed(1) + " °C");
}

export function chargeLevel(percent: number) {
  if (!Number.isFinite(percent) || percent < 0 || percent > 100)
    return "Unavailable";
  return percent < 10 ? "Critical" : percent <= 20 ? "Warning" : "Normal";
}
