// FW4 subset mirrored from Android Rpc.kt
function v(n: number): number[] {
  return n < 128 ? [n] : [(n & 127) | 128, ...v(n >>> 7)];
}
export const int = (k: number, n: number) => [...v(k * 8), ...v(n)];
export function float(k: number, n: number) {
  const b = new DataView(new ArrayBuffer(4));
  b.setFloat32(0, n, true);
  return [...v(k * 8 + 5), ...new Uint8Array(b.buffer)];
}
const msg = (k: number, b: number[]) => [...v(k * 8 + 2), ...v(b.length), ...b];
export const request = (id: number, m: number, b: number[]) =>
  new Uint8Array([...int(1, 1), ...msg(2, [...int(2, id), ...msg(m, b)])]);
export const add = (pts: { t: number; y: number }[], tail: number) => [
  ...pts.flatMap((p) => msg(1, [...int(1, p.t), ...int(2, p.y)])),
  ...int(3, tail),
];
export function fields(b: Uint8Array = new Uint8Array()) {
  const map = new Map<number, number | Uint8Array>();
  let i = 0;
  function read() {
    let n = 0;
    for (let shift = 0; shift < 70 && i < b.length; shift += 7) {
      const x = b[i++];
      n += (x & 127) * 2 ** shift;
      if (x < 128) return n;
    }
    throw Error("Invalid RPC integer");
  }
  while (i < b.length) {
    const tag = read(),
      key = Math.floor(tag / 8);
    switch (tag & 7) {
      case 0:
        map.set(key, read());
        break;
      case 2: {
        const len = read();
        map.set(key, b.slice(i, i + len));
        i += len;
        break;
      }
      case 5:
        map.set(
          key,
          new DataView(b.buffer, b.byteOffset + i, 4).getFloat32(0, true),
        );
        i += 4;
        break;
      case 1:
        i += 8;
        break;
      default:
        throw Error("Unknown RPC encoding");
    }
    if (i > b.length) throw Error("Short RPC packet");
  }
  return {
    bytes: (k: number) => {
      const value = map.get(k);
      return value instanceof Uint8Array ? value : new Uint8Array();
    },
    empty: map.size === 0,
    num: (k: number) => Number(map.get(k) ?? 0),
    has: (k: number) => map.has(k),
    body: (k: number) => {
      const a = map.get(k);
      return fields(a instanceof Uint8Array ? a : undefined);
    },
  };
}
