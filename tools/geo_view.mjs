#!/usr/bin/env node
/**
 * geo 模型离线渲染器（不依赖 Blockbench / 不依赖任何图像库）
 *
 *   node tools/geo_view.mjs --ids=m10booker,t72b3 --out=build/geoimg
 *   node tools/geo_view.mjs --all --sheets=1 --out=build/geoimg
 *
 * 输出：每张 sheet 竖排 4 台车，每台车一条横排 [侧视][俯视][前视]，
 *       左上角是序号（3x5 点阵数字，字体见 DIGITS）；
 *       另外写一份 <sheet>.json 记录「序号 → 载具 id → 当前 EngineSmoke pivot」。
 *
 * 坐标：geo(Blockbench 像素)。侧视：右=+Z(车尾)、上=+Y；俯视：右=+Z、上=-X；前视：右=+X、上=+Y。
 *       红色十字 = 当前引擎排气骨骼 pivot；青色短线 = 车体顶面高度参考（可选）。
 */
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..');
const RES = path.join(ROOT, 'src', 'main', 'resources');

const argv = process.argv.slice(2);
const arg = (k, d) => {
  const hit = argv.find((a) => a.startsWith(`--${k}=`));
  return hit ? hit.slice(k.length + 3) : d;
};
const OUT = path.join(ROOT, arg('out', 'build/geoimg'));
const PASSES = Number(arg('passes', '4'));
const SCALE = Number(arg('scale', '1'));

// ───────────────────────────────────────── PNG 解码 / 编码

function decodePng(buf) {
  if (buf.readUInt32BE(0) !== 0x89504e47) throw new Error('not png');
  let off = 8;
  let ihdr = null;
  const idat = [];
  let palette = null;
  let trns = null;
  while (off < buf.length) {
    const len = buf.readUInt32BE(off);
    const type = buf.toString('ascii', off + 4, off + 8);
    const data = buf.subarray(off + 8, off + 8 + len);
    if (type === 'IHDR') {
      ihdr = {
        width: data.readUInt32BE(0), height: data.readUInt32BE(4),
        depth: data[8], color: data[9], interlace: data[12],
      };
    } else if (type === 'PLTE') palette = Buffer.from(data);
    else if (type === 'tRNS') trns = Buffer.from(data);
    else if (type === 'IDAT') idat.push(Buffer.from(data));
    else if (type === 'IEND') break;
    off += 12 + len;
  }
  if (!ihdr) throw new Error('no IHDR');
  if (ihdr.interlace) throw new Error('interlaced png unsupported');
  if (ihdr.depth !== 8) throw new Error('bit depth ' + ihdr.depth + ' unsupported');

  const raw = zlib.inflateSync(Buffer.concat(idat));
  const { width, height, color } = ihdr;
  const channels = { 0: 1, 2: 3, 3: 1, 4: 2, 6: 4 }[color];
  if (!channels) throw new Error('color type ' + color + ' unsupported');

  const stride = width * channels;
  const out = Buffer.alloc(width * height * 4);
  const prev = Buffer.alloc(stride);
  let pos = 0;

  for (let y = 0; y < height; y += 1) {
    const filter = raw[pos++];
    const line = Buffer.from(raw.subarray(pos, pos + stride));
    pos += stride;
    for (let i = 0; i < stride; i += 1) {
      const a = i >= channels ? line[i - channels] : 0;
      const b = prev[i];
      const c = i >= channels ? prev[i - channels] : 0;
      let v = line[i];
      if (filter === 1) v += a;
      else if (filter === 2) v += b;
      else if (filter === 3) v += (a + b) >> 1;
      else if (filter === 4) {
        const p = a + b - c;
        const pa = Math.abs(p - a);
        const pb = Math.abs(p - b);
        const pc = Math.abs(p - c);
        v += pa <= pb && pa <= pc ? a : pb <= pc ? b : c;
      }
      line[i] = v & 0xff;
    }
    line.copy(prev);
    for (let x = 0; x < width; x += 1) {
      const d = (y * width + x) * 4;
      if (color === 6) {
        out[d] = line[x * 4]; out[d + 1] = line[x * 4 + 1]; out[d + 2] = line[x * 4 + 2]; out[d + 3] = line[x * 4 + 3];
      } else if (color === 2) {
        out[d] = line[x * 3]; out[d + 1] = line[x * 3 + 1]; out[d + 2] = line[x * 3 + 2]; out[d + 3] = 255;
      } else if (color === 0) {
        const g = line[x]; out[d] = g; out[d + 1] = g; out[d + 2] = g; out[d + 3] = 255;
      } else if (color === 4) {
        const g = line[x * 2]; out[d] = g; out[d + 1] = g; out[d + 2] = g; out[d + 3] = line[x * 2 + 1];
      } else if (color === 3) {
        const idx = line[x];
        if (palette) {
          out[d] = palette[idx * 3]; out[d + 1] = palette[idx * 3 + 1]; out[d + 2] = palette[idx * 3 + 2];
          out[d + 3] = trns && idx < trns.length ? trns[idx] : 255;
        }
      }
    }
  }
  return { width, height, data: out };
}

const CRC_TABLE = (() => {
  const t = new Int32Array(256);
  for (let n = 0; n < 256; n += 1) {
    let c = n;
    for (let k = 0; k < 8; k += 1) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    t[n] = c;
  }
  return t;
})();
const crc32 = (buf) => {
  let c = -1;
  for (let i = 0; i < buf.length; i += 1) c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  return (c ^ -1) >>> 0;
};

function chunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length);
  const body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(body));
  return Buffer.concat([len, body, crc]);
}

function encodePng(width, height, rgba) {
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8; ihdr[9] = 6; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0;
  const raw = Buffer.alloc((width * 4 + 1) * height);
  for (let y = 0; y < height; y += 1) {
    raw[y * (width * 4 + 1)] = 0;
    rgba.copy(raw, y * (width * 4 + 1) + 1, y * width * 4, (y + 1) * width * 4);
  }
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', ihdr),
    chunk('IDAT', zlib.deflateSync(raw, { level: 9 })),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

// ───────────────────────────────────────── 画布

class Canvas {
  constructor(w, h, bg = [22, 24, 28]) {
    this.w = w; this.h = h;
    this.buf = Buffer.alloc(w * h * 4);
    for (let i = 0; i < w * h; i += 1) {
      this.buf[i * 4] = bg[0]; this.buf[i * 4 + 1] = bg[1]; this.buf[i * 4 + 2] = bg[2]; this.buf[i * 4 + 3] = 255;
    }
  }
  put(x, y, r, g, b, a = 255) {
    if (x < 0 || y < 0 || x >= this.w || y >= this.h) return;
    const i = (y * this.w + x) * 4;
    if (a >= 255) {
      this.buf[i] = r; this.buf[i + 1] = g; this.buf[i + 2] = b; this.buf[i + 3] = 255;
      return;
    }
    const t = a / 255;
    this.buf[i] = this.buf[i] * (1 - t) + r * t;
    this.buf[i + 1] = this.buf[i + 1] * (1 - t) + g * t;
    this.buf[i + 2] = this.buf[i + 2] * (1 - t) + b * t;
  }
  line(x0, y0, x1, y1, r, g, b) {
    let x = Math.round(x0); let y = Math.round(y0);
    const dx = Math.abs(Math.round(x1) - x); const dy = Math.abs(Math.round(y1) - y);
    const sx = x < x1 ? 1 : -1; const sy = y < y1 ? 1 : -1;
    let err = dx - dy;
    for (let guard = 0; guard < 4000; guard += 1) {
      this.put(x, y, r, g, b);
      if (x === Math.round(x1) && y === Math.round(y1)) break;
      const e2 = 2 * err;
      if (e2 > -dy) { err -= dy; x += sx; }
      if (e2 < dx) { err += dx; y += sy; }
    }
  }
  disc(cx, cy, radius, r, g, b) {
    for (let dy = -radius; dy <= radius; dy += 1) {
      for (let dx = -radius; dx <= radius; dx += 1) {
        if (dx * dx + dy * dy <= radius * radius) this.put(Math.round(cx) + dx, Math.round(cy) + dy, r, g, b);
      }
    }
  }
}

// 3x5 点阵数字（画序号用）
const DIGITS = {
  0: ['111', '101', '101', '101', '111'],
  1: ['010', '110', '010', '010', '111'],
  2: ['111', '001', '111', '100', '111'],
  3: ['111', '001', '111', '001', '111'],
  4: ['101', '101', '111', '001', '001'],
  5: ['111', '100', '111', '001', '111'],
  6: ['111', '100', '111', '101', '111'],
  7: ['111', '001', '010', '010', '010'],
  8: ['111', '101', '111', '101', '111'],
  9: ['111', '101', '111', '001', '111'],
};

function drawNumber(canvas, value, x, y, scale, color = [255, 220, 60]) {
  const text = String(value);
  let cursor = x;
  for (const ch of text) {
    const glyph = DIGITS[ch];
    if (glyph) {
      for (let row = 0; row < 5; row += 1) {
        for (let col = 0; col < 3; col += 1) {
          if (glyph[row][col] !== '1') continue;
          for (let sy = 0; sy < scale; sy += 1) {
            for (let sx = 0; sx < scale; sx += 1) {
              canvas.put(cursor + col * scale + sx, y + row * scale + sy, color[0], color[1], color[2]);
            }
          }
        }
      }
    }
    cursor += 4 * scale;
  }
}

// ───────────────────────────────────────── 模型读取

function loadGeo(file) {
  const json = JSON.parse(fs.readFileSync(file, 'utf8'));
  const geo = Array.isArray(json['minecraft:geometry']) ? json['minecraft:geometry'][0] : json[Object.keys(json).find((k) => k.startsWith('geometry.'))];
  return { bones: geo.bones ?? [], description: geo.description ?? {} };
}

function loadTexture(ref) {
  const [ns, p] = String(ref).split(':');
  const file = path.join(RES, 'assets', ns, p);
  if (!fs.existsSync(file)) return null;
  try {
    return decodePng(fs.readFileSync(file));
  } catch {
    return null;
  }
}

function modelRefOf(json) {
  const list = Array.isArray(json.Models) ? json.Models : [];
  const main = list.find((m) => m && m.Model && !(m.Distance > 0));
  return { model: main?.Model ?? list[0]?.Model ?? json.Model?.Model ?? null, texture: main?.Texture ?? list[0]?.Texture ?? json.Model?.Texture ?? null };
}

// ───────────────────────────────────────── 几何

const mul = (a, b) => {
  const o = new Array(16).fill(0);
  for (let r = 0; r < 4; r += 1) for (let c = 0; c < 4; c += 1) for (let k = 0; k < 4; k += 1) o[r * 4 + c] += a[r * 4 + k] * b[k * 4 + c];
  return o;
};
const ident = () => [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1];
const translate = (x, y, z) => [1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z, 0, 0, 0, 1];
const scaleM = (x, y, z) => [x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1];
function rotXYZ(rx, ry, rz) {
  // bedrock：度，绕 Y 再 X 再 Z（与 simplebedrockmodel 一致：rotateZYX(z,y,x)）
  const d = Math.PI / 180;
  const cx = Math.cos(rx * d); const sx = Math.sin(rx * d);
  const cy = Math.cos(ry * d); const sy = Math.sin(ry * d);
  const cz = Math.cos(rz * d); const sz = Math.sin(rz * d);
  const Rx = [1, 0, 0, 0, 0, cx, -sx, 0, 0, sx, cx, 0, 0, 0, 0, 1];
  const Ry = [cy, 0, sy, 0, 0, 1, 0, 0, -sy, 0, cy, 0, 0, 0, 0, 1];
  const Rz = [cz, -sz, 0, 0, sz, cz, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1];
  return mul(mul(Rz, Ry), Rx);
}
const apply = (m, p) => [
  m[0] * p[0] + m[1] * p[1] + m[2] * p[2] + m[3],
  m[4] * p[0] + m[5] * p[1] + m[6] * p[2] + m[7],
  m[8] * p[0] + m[9] * p[1] + m[10] * p[2] + m[11],
];

/** 骨骼 bind 变换（pivot 为绝对坐标，与 v2 的 globalBindMatrix 同构） */
function boneMatrices(bones) {
  const byName = new Map(bones.map((b) => [b.name, b]));
  const cache = new Map();
  const get = (bone) => {
    if (cache.has(bone.name)) return cache.get(bone.name);
    let m = ident();
    if (bone.parent && byName.has(bone.parent)) m = get(byName.get(bone.parent));
    const p = bone.pivot ?? [0, 0, 0];
    const r = bone.rotation ?? [0, 0, 0];
    m = mul(m, mul(translate(p[0], p[1], p[2]), mul(rotXYZ(r[0], r[1], r[2]), translate(-p[0], -p[1], -p[2]))));
    cache.set(bone.name, m);
    return m;
  };
  for (const bone of bones) get(bone);
  return cache;
}

const FACES = [
  // key, 4 个顶点(用 0/1 取 min/max), 法线
  { key: 'north', idx: [[0, 1, 0], [1, 1, 0], [1, 0, 0], [0, 0, 0]], n: [0, 0, -1] },
  { key: 'south', idx: [[1, 1, 1], [0, 1, 1], [0, 0, 1], [1, 0, 1]], n: [0, 0, 1] },
  { key: 'east', idx: [[1, 1, 0], [1, 1, 1], [1, 0, 1], [1, 0, 0]], n: [1, 0, 0] },
  { key: 'west', idx: [[0, 1, 1], [0, 1, 0], [0, 0, 0], [0, 0, 1]], n: [-1, 0, 0] },
  { key: 'up', idx: [[0, 1, 1], [1, 1, 1], [1, 1, 0], [0, 1, 0]], n: [0, 1, 0] },
  { key: 'down', idx: [[0, 0, 1], [1, 0, 1], [1, 0, 0], [0, 0, 0]], n: [0, -1, 0] },
];

function boxFaceUv(uv, size, key) {
  const [u, v] = uv;
  const [sx, sy, sz] = size.map(Math.abs);
  switch (key) {
    case 'north': return [[u + sz, v + sz], [u + sz + sx, v + sz], [u + sz + sx, v + sz + sy], [u + sz, v + sz + sy]];
    case 'east': return [[u, v + sz], [u + sz, v + sz], [u + sz, v + sz + sy], [u, v + sz + sy]];
    case 'south': return [[u + sz + sx, v + sz], [u + sz + sx + sz, v + sz], [u + sz + sx + sz, v + sz + sy], [u + sz + sx, v + sz + sy]];
    case 'west': return [[u + sz + sx + sz, v + sz], [u + sz + sx + sz + sz, v + sz], [u + sz + sx + sz + sz, v + sz + sy], [u + sz + sx + sz, v + sz + sy]];
    case 'up': return [[u + sz + sx, v], [u + sz, v], [u + sz, v + sz], [u + sz + sx, v + sz]];
    case 'down': return [[u + sz, v + sy + sz], [u + sz + sx, v + sy + sz], [u + sz + sx, v + sy + sz + sz], [u + sz, v + sy + sz + sz]];
    default: return [[u, v], [u, v], [u, v], [u, v]];
  }
}

function collectQuads(model) {
  const mats = boneMatrices(model.bones);
  const quads = [];
  for (const bone of model.bones) {
    const bm = mats.get(bone.name) ?? ident();
    for (const cube of bone.cubes ?? []) {
      const inf = cube.inflate ?? 0;
      const o = cube.origin;
      const s = cube.size;
      const lo = [Math.min(o[0], o[0] + s[0]) - inf, Math.min(o[1], o[1] + s[1]) - inf, Math.min(o[2], o[2] + s[2]) - inf];
      const hi = [Math.max(o[0], o[0] + s[0]) + inf, Math.max(o[1], o[1] + s[1]) + inf, Math.max(o[2], o[2] + s[2]) + inf];
      let cm = bm;
      if (cube.rotation && cube.rotation.some((v) => v)) {
        // 立方体自转的枢轴：bedrock 里默认是"骨骼枢轴"，Blockbench 也允许每 cube 自带 pivot
        const mode = process.env.ROTMODE || 'bone';
        let cp;
        if (mode === 'cube') cp = cube.pivot ?? [(lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2];
        else if (mode === 'origin') cp = [0, 0, 0];
        else cp = bone.pivot ?? [0, 0, 0];
        if (cube.pivot) cp = cube.pivot;
        cm = mul(bm, mul(translate(cp[0], cp[1], cp[2]), mul(rotXYZ(...cube.rotation), translate(-cp[0], -cp[1], -cp[2]))));
      }
      for (const face of FACES) {
        let uvs;
        if (cube.uv && !Array.isArray(cube.uv) && cube.uv[face.key]) {
          const f = cube.uv[face.key];
          const [u, v] = f.uv;
          const [w, h] = f.uv_size ?? [Math.abs(s[0]), Math.abs(s[1])];
          uvs = [[u, v + h], [u + w, v + h], [u + w, v], [u, v]];
        } else if (Array.isArray(cube.uv)) {
          uvs = boxFaceUv(cube.uv, s, face.key);
        } else {
          uvs = null;
        }
        const pts = face.idx.map(([ix, iy, iz]) => apply(cm, [ix ? hi[0] : lo[0], iy ? hi[1] : lo[1], iz ? hi[2] : lo[2]]));
        quads.push({ pts, uvs, normal: apply(cm, [face.n[0], face.n[1], face.n[2], 0]).slice(0, 3), bone: bone.name });
      }
    }
  }
  return quads;
}

// ───────────────────────────────────────── 视图

const VIEWS = {
  side: { right: [0, 0, 1], up: [0, 1, 0], label: 'side (+Z=rear)' },
  top: { right: [0, 0, 1], up: [-1, 0, 0], label: 'top' },
  front: { right: [1, 0, 0], up: [0, 1, 0], label: 'front' },
  iso: { right: [Math.SQRT1_2, 0, Math.SQRT1_2], up: [-0.35, 0.94, -0.35], label: 'iso' },
};

const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
const norm = (v) => {
  const l = Math.hypot(v[0], v[1], v[2]) || 1;
  return [v[0] / l, v[1] / l, v[2] / l];
};

function renderView(model, texture, viewName, w, h, marker, engineBox) {
  const view = VIEWS[viewName];
  const right = norm(view.right);
  const up = norm(view.up);
  const toward = norm(cross(right, up)); // 指向观察者
  const canvas = new Canvas(w, h);
  const depth = new Float32Array(w * h).fill(-Infinity);

  const quads = model.quads;

  // 适配：用 2%~98% 分位裁剪（防个别离群 cube 把整车缩小），留 10% 边距
  const ss = [];
  const ts = [];
  for (const q of quads) {
    for (const p of q.pts) {
      ss.push(dot(p, right));
      ts.push(dot(p, up));
    }
  }
  ss.sort((a, b) => a - b);
  ts.sort((a, b) => a - b);
  const pick = (arr, q) => arr[Math.min(arr.length - 1, Math.max(0, Math.floor(arr.length * q)))];
  const minS = pick(ss, 0.01);
  const maxS = pick(ss, 0.99);
  const minT = pick(ts, 0.01);
  const maxT = pick(ts, 0.99);
  const pad = 0.1;
  const sx = (w * (1 - pad * 2)) / Math.max(1e-6, maxS - minS);
  const sy = (h * (1 - pad * 2)) / Math.max(1e-6, maxT - minT);
  const sc = Math.min(sx, sy);
  const cx = w / 2 - ((minS + maxS) / 2) * sc;
  const cy = h / 2 + ((minT + maxT) / 2) * sc;
  const project = (p) => [cx + dot(p, right) * sc, cy - dot(p, up) * sc, dot(p, toward)];

  const light = norm([0.4, 0.85, 0.5]);
  const tex = texture;

  for (const quad of quads) {
    const vs = quad.pts.map(project);
    const n = norm(quad.normal);
    const facing = Math.abs(dot(n, toward));
    const shade = 0.62 + 0.38 * Math.max(0, Math.abs(dot(n, light)));
    const flat = [140, 150, 160];
    // 两个三角形
    for (const tri of [[0, 1, 2], [0, 2, 3]]) {
      const a = vs[tri[0]]; const b = vs[tri[1]]; const c = vs[tri[2]];
      const minX = Math.max(0, Math.floor(Math.min(a[0], b[0], c[0])));
      const maxX = Math.min(w - 1, Math.ceil(Math.max(a[0], b[0], c[0])));
      const minY = Math.max(0, Math.floor(Math.min(a[1], b[1], c[1])));
      const maxY = Math.min(h - 1, Math.ceil(Math.max(a[1], b[1], c[1])));
      const area = (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1]);
      if (Math.abs(area) < 1e-9) continue;
      for (let y = minY; y <= maxY; y += 1) {
        for (let x = minX; x <= maxX; x += 1) {
          const px = x + 0.5;
          const py = y + 0.5;
          const w0 = ((b[0] - px) * (c[1] - py) - (c[0] - px) * (b[1] - py)) / area;
          const w1 = ((c[0] - px) * (a[1] - py) - (a[0] - px) * (c[1] - py)) / area;
          const w2 = 1 - w0 - w1;
          if (w0 < -0.001 || w1 < -0.001 || w2 < -0.001) continue;
          const z = w0 * a[2] + w1 * b[2] + w2 * c[2];
          const d = y * w + x;
          if (z <= depth[d]) continue;
          let r; let g; let bl;
          if (tex && quad.uvs) {
            const uvA = quad.uvs[tri[0]]; const uvB = quad.uvs[tri[1]]; const uvC = quad.uvs[tri[2]];
            const u = (w0 * uvA[0] + w1 * uvB[0] + w2 * uvC[0]) / tex.width;
            const v = (w0 * uvA[1] + w1 * uvB[1] + w2 * uvC[1]) / tex.height;
            let tx = Math.floor(u * tex.width);
            let ty = Math.floor(v * tex.height);
            tx = ((tx % tex.width) + tex.width) % tex.width;
            ty = ((ty % tex.height) + tex.height) % tex.height;
            const ti = (ty * tex.width + tx) * 4;
            const alpha = tex.data[ti + 3];
            if (alpha < 24) continue; // 透明像素不写深度
            r = tex.data[ti] * shade;
            g = tex.data[ti + 1] * shade;
            bl = tex.data[ti + 2] * shade;
          } else {
            r = flat[0] * shade; g = flat[1] * shade; bl = flat[2] * shade;
          }
          depth[d] = z;
          canvas.put(x, y, Math.min(255, r) | 0, Math.min(255, g) | 0, Math.min(255, bl) | 0);
        }
      }
    }
    // 面边框（浅色描线，帮助看结构）
    for (let i = 0; i < 4; i += 1) {
      const p0 = vs[i]; const p1 = vs[(i + 1) % 4];
      canvas.line(p0[0], p0[1], p1[0], p1[1], 40, 46, 56);
    }
  }

  // 地面网格：y = 0 平面，每 16px 一条
  const gridY = 0;
  for (let z = -256; z <= 256; z += 16) {
    const p0 = project([-256, gridY, z]); const p1 = project([256, gridY, z]);
    canvas.line(p0[0], p0[1], p1[0], p1[1], 34, 40, 50);
  }
  for (let x = -256; x <= 256; x += 16) {
    const p0 = project([x, gridY, -256]); const p1 = project([x, gridY, 256]);
    canvas.line(p0[0], p0[1], p1[0], p1[1], 34, 40, 50);
  }

  // 发动机 OBB 线框（青色）：看工具认定的发动机舱范围
  if (engineBox && engineBox.center && engineBox.half) {
    const c = engineBox.center;
    const hh = engineBox.half;
    const corners = [];
    for (const sx of [-1, 1]) for (const sy of [-1, 1]) for (const sz of [-1, 1]) {
      corners.push(project([c.x + sx * hh.x, c.y + sy * hh.y, c.z + sz * hh.z]));
    }
    const edges = [[0, 1], [0, 2], [1, 3], [2, 3], [4, 5], [4, 6], [5, 7], [6, 7], [0, 4], [1, 5], [2, 6], [3, 7]];
    for (const [a, b] of edges) canvas.line(corners[a][0], corners[a][1], corners[b][0], corners[b][1], 60, 200, 220);
  }

  // 标记：当前排气骨骼 pivot
  if (marker) {
    const m = project(marker);
    canvas.line(m[0] - 10, m[1], m[0] + 10, m[1], 255, 60, 60);
    canvas.line(m[0], m[1] - 10, m[0], m[1] + 10, 255, 60, 60);
    canvas.disc(m[0], m[1], 2, 255, 255, 255);
    // 垂直参考线（看它离地多高）
    const foot = project([marker[0], 0, marker[2]]);
    for (let i = 0; i < 40; i += 1) {
      const t = i / 40;
      canvas.put(m[0] * (1 - t) + foot[0] * t, m[1] * (1 - t) + foot[1] * t, 255, 120, 60);
    }
  }

  return canvas;
}

// ───────────────────────────────────────── 主流程

function vehicleMap() {
  const out = new Map();
  const walk = (dir) => {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, entry.name);
      if (entry.isDirectory()) walk(full);
      else if (entry.name.endsWith('.json') && /[\\/]sbw[\\/]vehicles[\\/]/.test(full)) {
        let json;
        try {
          json = JSON.parse(fs.readFileSync(full, 'utf8'));
        } catch {
          continue;
        }
        if (!json.ID || !Array.isArray(json.OBB)) continue;
        const id = String(json.ID).split(':').pop();
        if (!out.has(id)) out.set(id, { id, json, dir: path.dirname(full) });
      }
    }
  };
  walk(path.join(RES, 'data'));
  return out;
}

function resolveModel(id, json) {
  const ns = String(json.ID).split(':')[0];
  const shell = path.join(RES, 'assets', ns, 'sbw', 'vehicles', `${id}.json`);
  const refs = [];
  if (fs.existsSync(shell)) {
    try {
      refs.push(modelRefOf(JSON.parse(fs.readFileSync(shell, 'utf8'))));
    } catch { /* ignore */ }
  }
  refs.push(modelRefOf(json));
  const candidates = [];
  for (const ref of refs) if (ref.model) candidates.push(ref);
  candidates.push({ model: `${ns}:models/bedrock/vehicle/${id}.geo.json`, texture: `${ns}:textures/entity/${id}.png` });
  for (const dir of fs.readdirSync(path.join(RES, 'assets'))) {
    candidates.push({ model: `${dir}:models/bedrock/vehicle/${id}.geo.json`, texture: `${dir}:textures/entity/${id}.png` });
  }
  for (const cand of candidates) {
    const [rns, p] = String(cand.model).split(':');
    const file = path.join(RES, 'assets', rns, p);
    if (fs.existsSync(file)) return { file, textureRef: cand.texture, modelRef: cand.model };
  }
  return null;
}

const plan = JSON.parse(fs.readFileSync(path.join(ROOT, 'build', 'enginesmoke_plan.json'), 'utf8'));
const byId = new Map(plan.map((p) => [p.id, p]));
const vehicles = vehicleMap();

let ids = arg('ids', '');
let targets;
if (ids) targets = ids.split(',').map((s) => s.trim()).filter(Boolean);
else {
  // 默认：需要复核的 + 需人工的
  const REVIEW = new Set(['DECK_FAR_ABOVE_ENGINE', 'AIR_REVIEW', 'PROP_FRONT_REVIEW', 'AIRCRAFT_TAIL_REVIEW', 'USED_SUB_ENGINE', 'NO_MAIN_ENGINE_OBB', 'NO_DECK_OVER_ENGINE']);
  targets = plan.filter((p) => p.flags.some((f) => REVIEW.has(f))).map((p) => p.id);
}

fs.mkdirSync(OUT, { recursive: true });
const PANEL = Math.round(340 * SCALE);
const VIEW_W = PANEL;
const VIEW_H = Math.round(230 * SCALE);
const ROW_H = VIEW_H + Math.round(22 * SCALE);
const VIEW_LIST = (arg('views', 'side,top,front')).split(',').map((s) => s.trim());
const SHEET_W = VIEW_W * VIEW_LIST.length;

const info = [];
let sheetIndex = 0;
for (let i = 0; i < targets.length; i += PASSES) {
  const slice = targets.slice(i, i + PASSES);
  const sheet = new Canvas(SHEET_W, ROW_H * slice.length + 6, [16, 18, 22]);
  slice.forEach((id, row) => {
    const vehicle = vehicles.get(id);
    const entry = byId.get(id);
    const marker = entry?.emitters?.[0] ? entry.emitters[0].pivot : null;
    const resolved = vehicle ? resolveModel(id, vehicle.json) : null;
    if (!resolved) {
      drawNumber(sheet, i + row, 6, row * ROW_H + 6, Math.round(4 * SCALE), [255, 90, 90]);
      info.push({ index: i + row, id, error: 'model-missing' });
      return;
    }
    let model;
    try {
      const geo = loadGeo(resolved.file);
      model = { bones: geo.bones };
      model.quads = collectQuads(model);
    } catch (error) {
      drawNumber(sheet, i + row, 6, row * ROW_H + 6, Math.round(4 * SCALE), [255, 90, 90]);
      info.push({ index: i + row, id, error: String(error.message) });
      return;
    }
    const texture = resolved.textureRef ? loadTexture(resolved.textureRef) : null;
    VIEW_LIST.forEach((viewName, col) => {
      const eng = entry?.evidence?.engines?.[0];
      const canvas = renderView(
        model, texture, viewName, VIEW_W, VIEW_H, marker,
        eng ? { center: eng.geoCenter, half: eng.geoHalf } : null,
      );
      for (let y = 0; y < VIEW_H; y += 1) {
        for (let x = 0; x < VIEW_W; x += 1) {
          const si = (y * VIEW_W + x) * 4;
          const dx = col * VIEW_W + x;
          const dy = row * ROW_H + y;
          sheet.buf[(dy * SHEET_W + dx) * 4] = canvas.buf[si];
          sheet.buf[(dy * SHEET_W + dx) * 4 + 1] = canvas.buf[si + 1];
          sheet.buf[(dy * SHEET_W + dx) * 4 + 2] = canvas.buf[si + 2];
        }
      }
    });
    drawNumber(sheet, i + row, 6, row * ROW_H + 6, Math.round(4 * SCALE));
    info.push({
      index: i + row,
      id,
      engineType: entry?.engineType,
      flags: entry?.flags,
      pivot: marker,
      parent: entry?.emitters?.[0]?.parent,
      texture: texture ? `${texture.width}x${texture.height}` : 'none',
      quads: model.quads.length,
    });
  });
  const file = path.join(OUT, `sheet_${String(sheetIndex).padStart(2, '0')}.png`);
  fs.writeFileSync(file, encodePng(SHEET_W, ROW_H * slice.length + 6, sheet.buf));
  fs.writeFileSync(file.replace(/\.png$/, '.json'), JSON.stringify(slice.map((id, row) => info.find((x) => x.index === i + row && x.id === id)), null, 2));
  console.log(`${path.relative(ROOT, file)}  ← ${slice.join(', ')}`);
  sheetIndex += 1;
}
