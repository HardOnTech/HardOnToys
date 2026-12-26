// The warning threshold also stops app-controlled playback.
export const motorStopC = 60;
// Unicode locale temperature and region overrides take precedence over region defaults.
export function motorReading(c: number, tag = navigator.language) {
  const locale = new Intl.Locale(tag);
  const extensions =
    locale
      .toString()
      .split("-u-")[1]
      ?.split(/-[a-z0-9]-/)[0] ?? "";
  const unit = extensions.match(/(?:^|-)mu-(fahrenhe|celsius)(?:-|$)/)?.[1];
  const region =
    extensions.match(/(?:^|-)rg-([a-z]{2})zzzz(?:-|$)/)?.[1].toUpperCase() ??
    locale.region;
  const fahrenheit = unit ? unit === "fahrenhe" : region === "US";
  const value = fahrenheit ? c * 1.8 + 32 : c;
  return (
    value.toLocaleString(tag, {
      minimumFractionDigits: 1,
      maximumFractionDigits: 1,
    }) + (fahrenheit ? "°F" : "°C")
  );
}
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
    throw new ThermalStop(level + " · Motor " + motorReading(c));
}

export function chargeLevel(percent: number) {
  if (!Number.isFinite(percent) || percent < 0 || percent > 100)
    return "Unavailable";
  return percent < 10 ? "Critical" : percent <= 20 ? "Warning" : "Normal";
}
