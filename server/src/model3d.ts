// ============================================================================
// מודלים לתלת־ממד: Claude מתאר את החפץ כעץ של צורות פרמטריות (בלי קוד שרץ בשרת),
// והשרת בונה ממנו גוף מוצק בעזרת JSCAD ומייצא STL בינארי להדפסה.
// ============================================================================
import * as jscad from "@jscad/modeling";
import { serialize } from "@jscad/stl-serializer";

const { primitives: P, booleans: B, transforms: T, measurements: M, geometries: G } = jscad as any;

export interface ShapeNode {
  type: string;
  size?: number[];
  radius?: number;
  radius_top?: number;
  height?: number;
  inner_radius?: number;
  outer_radius?: number;
  segments?: number;
  children?: ShapeNode[];
  translate?: number[];
  rotate?: number[];
  scale?: number[];
}

const MAX_NODES = 300;
const MAX_DIM = 1000; // מ"מ

class ModelError extends Error {}

function num(v: unknown, name: string, min = 0.01, max = MAX_DIM): number {
  const n = Number(v);
  if (!isFinite(n) || n < min || n > max) throw new ModelError(`${name}: ערך לא חוקי (${v}). טווח ${min}–${max}`);
  return n;
}
function vec(v: unknown, name: string, min: number, max: number): [number, number, number] {
  if (!Array.isArray(v) || v.length !== 3) throw new ModelError(`${name}: צריך שלושה מספרים [x,y,z]`);
  return [num(v[0], name, min, max), num(v[1], name, min, max), num(v[2], name, min, max)];
}

function build(n: ShapeNode, count: { n: number }): any {
  if (!n || typeof n !== "object") throw new ModelError("צומת ריק במודל");
  if (++count.n > MAX_NODES) throw new ModelError(`יותר מ-${MAX_NODES} צורות`);
  const seg = Math.round(num(n.segments ?? 64, "segments", 8, 128));
  let g: any;
  switch (n.type) {
    case "cube": case "cuboid": case "box":
      g = P.cuboid({ size: vec(n.size, "size", 0.01, MAX_DIM) }); break;
    case "rounded_box":
      g = P.roundedCuboid({ size: vec(n.size, "size", 0.01, MAX_DIM), roundRadius: num(n.radius ?? 1, "radius", 0.01, MAX_DIM), segments: Math.min(seg, 32) }); break;
    case "cylinder": {
      const h = num(n.height, "height"); const r = num(n.radius, "radius");
      g = n.radius_top !== undefined
        ? P.cylinderElliptic({ height: h, startRadius: [r, r], endRadius: [num(n.radius_top, "radius_top", 0.001), num(n.radius_top, "radius_top", 0.001)], segments: seg })
        : P.cylinder({ height: h, radius: r, segments: seg });
      break;
    }
    case "sphere": g = P.sphere({ radius: num(n.radius, "radius"), segments: seg }); break;
    case "torus": g = P.torus({ innerRadius: num(n.inner_radius, "inner_radius"), outerRadius: num(n.outer_radius, "outer_radius"), innerSegments: Math.min(seg, 48), outerSegments: seg }); break;
    case "union": case "difference": case "intersection": {
      const kids = (n.children || []).map((c) => build(c, count));
      if (kids.length === 0) throw new ModelError(`${n.type} בלי children`);
      g = kids.length === 1 ? kids[0]
        : n.type === "union" ? B.union(...kids)
        : n.type === "difference" ? B.subtract(kids[0], ...kids.slice(1))
        : B.intersect(...kids);
      break;
    }
    default: throw new ModelError(`סוג צורה לא מוכר: ${n.type}`);
  }
  if (n.scale) g = T.scale(vec(n.scale, "scale", 0.001, 1000), g);
  if (n.rotate) g = T.rotate(vec(n.rotate, "rotate", -360, 360).map((d) => (d * Math.PI) / 180), g);
  if (n.translate) g = T.translate(vec(n.translate, "translate", -MAX_DIM, MAX_DIM), g);
  return g;
}

export function buildStl(shape: ShapeNode): { ok: true; stl: Uint8Array; triangles: number; size: number[] } | { ok: false; error: string } {
  try {
    const g = build(shape, { n: 0 });
    const polys = G.geom3.toPolygons(g);
    if (!polys.length) return { ok: false, error: "המודל יצא ריק (אולי החסרה מחקה הכול)" };
    const box = M.measureBoundingBox(g);
    const parts = serialize({ binary: true }, g) as ArrayBuffer[];
    const total = parts.reduce((a, p) => a + p.byteLength, 0);
    if (total > 20 * 1024 * 1024) return { ok: false, error: "הקובץ גדול מדי (מעל 20MB). כדאי פחות segments" };
    const out = new Uint8Array(total); let o = 0;
    for (const p of parts) { out.set(new Uint8Array(p), o); o += p.byteLength; }
    const tri = new DataView(out.buffer).getUint32(80, true);
    return { ok: true, stl: out, triangles: tri, size: [0, 1, 2].map((i) => Math.round((box[1][i] - box[0][i]) * 100) / 100) };
  } catch (e: any) {
    return { ok: false, error: e instanceof ModelError ? e.message : "שגיאה בבניית המודל: " + String(e?.message || e).slice(0, 200) };
  }
}
