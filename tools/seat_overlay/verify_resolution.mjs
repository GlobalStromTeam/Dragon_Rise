#!/usr/bin/env node
/**
 * 回归核对（游戏侧最终语义）：
 *   按座位号读取每个座位自己的 OverlayTexture，不再读取 EngineInfo.SeatOverlays。
 * 飞行载具（Aircraft / Helicopter / AirShip / Drone）允许手动配置 OverlayTexture，但默认不生成；
 * 当前存量核对飞行载具的配置数量，并自检显式配置能被正确解析。
 * 核对保留的观瞄贴图和开放式车载机枪位的无遮罩规则。
 */
import fs from 'node:fs';
import path from 'node:path';
import { isOpenMachineGunSeat } from './open_machine_gun.mjs';

const ROOT = path.resolve(import.meta.dirname, '..', '..');
const DIR = path.join(ROOT, 'src/main/resources/data/dragonrise_reforge/sbw/vehicles');
const HUD = 'dragonrise_reforge:textures/overlay/vehicle/hud/';
const HUD_PATH = 'textures/overlay/vehicle/hud/';
const ALIASES = ['OverlayTexture', 'overlay_texture', 'OverlayTex', 'BackgroundOverlay', 'Overlay'];
const TEST2 = HUD + 'testcroos2.png';

const FLIGHT_ENGINE_TYPES = new Set(['Aircraft', 'Helicopter', 'AirShip', 'Drone']);
const FLIGHT_VEHICLE_TYPES = new Set(['Airplane', 'Helicopter', 'AirShip']);
const FLIGHT_HUD_TYPES = new Set(['@Aircraft', '@Helicopter']);

function isFlightVehicle(json) {
  return FLIGHT_ENGINE_TYPES.has(json?.EngineType)
      || FLIGHT_VEHICLE_TYPES.has(json?.Type)
      || FLIGHT_HUD_TYPES.has(json?.HudType);
}

/** 保留的老车瞄具。ZTZ-99A 和 T-80 的开放机枪位不再使用车长镜遮罩。 */
const EXPECTED = {
  ztz99a: (seat, turret) => (seat === turret ? HUD + 'testcroos3.png' : null),
  t80: (seat) => (seat === 0 ? HUD + 'testcroos1.png' : null),
  m113: (seat) => (seat === 0 ? TEST2 : null),
  m4a2_105: (seat) => (seat === 0 ? TEST2 : seat === 1 ? HUD + 'shermancroos.png' : null),
  pak40: (seat) => (seat === 1 ? HUD + 'zf3x8.png' : null),
};

const hasWeapon = (seat) => Array.isArray(seat?.Weapons) && seat.Weapons.length > 0;

function seatListOf(json) {
  const raw = json.Seats ?? json.seats;
  if (Array.isArray(raw)) return raw;
  if (raw && typeof raw === 'object') return [raw];
  return [];
}

function rawOverlay(seat) {
  for (const key of ALIASES) if (typeof seat?.[key] === 'string') return seat[key];
  return undefined;
}

function simulate(json) {
  return seatListOf(json).map((seat) => {
    const value = rawOverlay(seat)?.trim();
    if (!value || ['none', 'off', 'false', 'null', '-'].includes(value.toLowerCase())) return null;
    const colon = value.indexOf(':');
    const namespace = colon >= 0 ? (value.slice(0, colon) || 'dragonrise_reforge') : 'dragonrise_reforge';
    let texture = colon >= 0 ? value.slice(colon + 1) : value;
    if (!texture.includes('/')) texture = HUD_PATH + texture;
    if (!texture.startsWith('textures/')) texture = 'textures/' + texture;
    return namespace + ':' + texture + (texture.endsWith('.png') ? '' : '.png');
  });
}

const files = fs.readdirSync(DIR).filter((f) => f.endsWith('.json')).sort();
let mismatches = 0;
let seats = 0;
let configuredSeats = 0;
let configuredFiles = 0;
let flightFiles = 0;
let flightConfiguredFiles = 0;
let flightConfiguredSeats = 0;
const unfilledWithWeapons = [];

for (const f of files) {
  const key = f.replace(/\.json$/, '');
  const json = JSON.parse(fs.readFileSync(path.join(DIR, f), 'utf8'));
  const list = seatListOf(json);
  const got = simulate(json);
  const flight = isFlightVehicle(json);
  const configuredHere = list.filter((seat) => rawOverlay(seat) !== undefined).length;
  if (flight) {
    flightFiles++;
    if (configuredHere > 0) {
      flightConfiguredFiles++;
      flightConfiguredSeats += configuredHere;
    }
  }
  seats += got.length;
  configuredSeats += configuredHere;
  if (configuredHere) configuredFiles++;

  if (json.EngineInfo && Object.hasOwn(json.EngineInfo, 'SeatOverlays')) {
    mismatches++;
    console.log('✗ ' + f + ' 仍在使用 EngineInfo.SeatOverlays，应写进对应座位的 OverlayTexture');
  }
  list.forEach((seat, index) => {
    for (const alias of ALIASES) {
      if (Object.hasOwn(seat ?? {}, alias) && typeof seat[alias] !== 'string') {
        mismatches++;
        console.log('✗ ' + f + ' 座位 ' + index + ' 的 ' + alias + ' 不是字符串');
      }
    }
  });

  // 1) 核对老车的各席瞄具
  if (EXPECTED[key]) {
    const main = list.findIndex((seat) => seat?.Turrets?.includes('main'));
    const turret = main >= 0 ? main : (json.TurretControllerIndex ?? 0);
    got.forEach((value, seat) => {
      const expected = EXPECTED[key](seat, turret);
      if ((value ?? null) !== (expected ?? null)) {
        mismatches++;
        console.log('✗ ' + f + ' 座位 ' + seat + ': 预期=' + (expected ?? '无') + ' 实际=' + (value ?? '无'));
      }
    });
  }

  // 2) fav_a / sx1：全座位必须无贴图
  if (key === 'fav_a' || key === 'sx1') {
    got.forEach((value, seat) => {
      if (value !== null) {
        mismatches++;
        console.log('✗ ' + f + ' 座位 ' + seat + ': 应当无贴图，实际=' + value);
      }
    });
  }

  // 3) 统计：非飞行载具有武器位但没手填字段的（飞行载具默认不生成，不计入）
  if (!flight) {
    list.forEach((s, i) => {
      if (isOpenMachineGunSeat(json, s)) {
        if (got[i] !== null) {
          mismatches++;
          console.log('✗ ' + f + ' 座位 ' + i + ' 开放机枪位不应显示遮罩');
        }
      } else if (hasWeapon(s) && rawOverlay(s) === undefined) {
        unfilledWithWeapons.push(key + '#' + i);
      }
    });
  }
}

console.log('核对 ' + files.length + ' 个文件 / ' + seats + ' 个座位；已配置 ' + configuredFiles + ' 辆载具 / ' + configuredSeats + ' 个座位；飞行载具 ' + flightFiles + ' 辆（显式配置 ' + flightConfiguredFiles + ' 辆 / ' + flightConfiguredSeats + ' 个座位，默认不生成）；不一致 ' + mismatches + ' 处');
console.log('有武器位但没填字段：' + unfilledWithWeapons.length + ' 个座位' + (unfilledWithWeapons.length ? ' → ' + unfilledWithWeapons.join(', ') : ''));

const sample = ['ztz99a.json', 't80.json', 'm113.json', 'm4a2_105.json', 'pak40.json', 'fav_a.json', 'sx1.json', '2s38.json', 'aav7a1.json', 'ac130.json', 'f14.json', 'ah64.json', 'dgsw_mk_l2.json'];
for (const f of sample) {
  const json = JSON.parse(fs.readFileSync(path.join(DIR, f), 'utf8'));
  const label = simulate(json).map((v, i) => '#' + i + '=' + (v ? v.replace(HUD, '') : '无')).join(' ');
  console.log('  ' + f.padEnd(16) + ' ' + label);
}
// 自检：飞行载具手动写 OverlayTexture 必须能被正常解析（允许配置）
const syntheticFlight = { EngineType: 'Aircraft', Seats: [{ OverlayTexture: HUD + 'normalcroos1.png' }] };
if (simulate(syntheticFlight)[0] !== HUD + 'normalcroos1.png') {
  mismatches++;
  console.log('✗ 飞行载具显式 OverlayTexture 未被正确解析');
}
process.exit(mismatches === 0 ? 0 : 1);

