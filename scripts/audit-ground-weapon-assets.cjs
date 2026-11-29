// Usage: node scripts/audit-ground-weapon-assets.cjs [--write] [--sbw-manifest path]
const fs = require('node:fs');
const path = require('node:path');
const { parse, add, locate, usesMainGunParticles } = require('./generate-ground-muzzle-flashes.cjs');
const root = 'src/main/resources';
const own = `${root}/assets/dragonrise_reforge`;
const dir = `${root}/data/dragonrise_reforge/sbw/vehicles`;
const registry = fs.readFileSync('src/main/java/com/redabysslucia/dragonrise_reforge/init/ModSounds.java', 'utf8');
const defs = parse(fs.readFileSync(`${own}/sounds.json`, 'utf8')).value;
const writes = new Map();
const read = f => writes.get(f) ?? fs.readFileSync(f, 'utf8').replace(/^\uFEFF/, '');
const get = f => parse(read(f)).value;
const option = name => process.argv.includes(name) ? process.argv[process.argv.indexOf(name) + 1] : null;
const manifest = option('--sbw-manifest');
const upstream = manifest ? JSON.parse(fs.readFileSync(manifest, 'utf8').replace(/^\uFEFF/, '')) : null;
const upstreamPaths = new Set(upstream?.paths ?? []);
const langPaths = ['en_us', 'zh_cn'].map(lang => `${own}/lang/${lang}.json`);
const langs = langPaths.map(get);
const sbwIcon = name => `superbwarfare:textures/overlay/vehicle/weapon/icons/${name}.png`;
const ownIcon = name => `dragonrise_reforge:textures/overlay/vehicle/weapon/icons/${name}.png`;
const issues = new Set();
const verifiedSounds = new Set();
const visitedVehicles = new Set();
const heavy = new Set();
let variants = 0;
let removedFlashes = 0;
let addedMissiles = 0;

function replace(src, keys, value) {
    const n = locate(parse(src), keys);
    if (!n) return add(src, keys.slice(0, -1), [[keys.at(-1), value]]);
    if (JSON.stringify(n.value) === JSON.stringify(value)) return src;
    if (Array.isArray(value)) {
        const eol = src.includes('\r\n') ? '\r\n' : '\n';
        const line = src.slice(src.lastIndexOf('\n', n.start - 1) + 1, n.start);
        const indent = (/^[ \t]*/.exec(line)[0] || '  ');
        return src.slice(0, n.start) + '[' + eol +
            value.map(item => indent + '  ' + JSON.stringify(item)).join(',' + eol) +
            eol + indent + ']' + src.slice(n.end);
    }
    return src.slice(0, n.start) + JSON.stringify(value) + src.slice(n.end);
}

function remove(src, keys) {
    const parent = locate(parse(src), keys.slice(0, -1));
    const i = parent?.items?.findIndex(([k]) => k === keys.at(-1));
    if (i == null || i < 0) return src;
    const [key, node] = parent.items[i];
    let start = node.start;
    let end = node.end;
    if (typeof key === 'string') {
        const gap = src.slice(parent.items[i - 1]?.[1]?.end ?? parent.start + 1, node.start);
        const m = /"(?:\\.|[^"\\])*"\s*:\s*$/.exec(gap);
        if (!m) throw Error(`Cannot remove member ${key}`);
        start = node.start - m[0].length;
    }
    if (i > 0) {
        const previous = parent.items[i - 1][1].end;
        const comma = /^\s*,\s*$/.exec(src.slice(previous, start));
        if (!comma) throw Error(`Unexpected separator for ${key}`);
        start = previous;
    } else if (i + 1 < parent.items.length) {
        end += /^\s*,/.exec(src.slice(end, parent.end))[0].length;
    }
    return src.slice(0, start) + src.slice(end);
}

const ammoLabels = {
    ap: ['Armor-piercing shell', '穿甲弹', 'ap_shell'],
    he: ['High-explosive shell', '高爆弹', 'he_shell'],
    gs: ['Canister shell', '霰弹', 'grape_shell'],
    cm: ['Cluster shell', '子母弹', 'cm_shell'],
    wp: ['White-phosphorus shell', '白磷弹', 'wp_shell'],
    missile: ['Anti-tank guided missile', '反坦克导弹', 'missile_9m119']
};
function translation(key, en, zh) {
    for (const [i, label] of [en, zh].entries()) {
        if (langs[i][key] != null) continue;
        writes.set(langPaths[i], add(read(langPaths[i]), [], [[key, label]]));
        langs[i][key] = label;
    }
    return key;
}
const local = (suffix, en, zh) => translation('dragonrise_reforge:' + suffix, en, zh);
const missileByVehicle = {
    t72b3: '9m119m1', t80: '9m119m1', t80b: '9m112', t90mh: '9m119m1', '2s25m': '9m119m1'
};
const missileItem = 'superbwarfare:medium_anti_ground_missile';
const missileIcon = ownIcon('missile_gp_125');

function resolveIcon(value, location) {
    if (typeof value !== 'string' || !value.includes(':')) {
        issues.add(`${location}: no concrete HUD icon`);
        return;
    }
    const [ns, ...parts] = value.split(':');
    const asset = `assets/${ns}/${parts.join(':')}`;
    if (fs.existsSync(`${root}/${asset}`)) return;
    if (ns === 'superbwarfare' && (!upstream || upstreamPaths.has(asset))) return;
    issues.add(`${location}: missing icon ${value}`);
}

function verifyName(name, location) {
    if (!name || langs.some((lang, i) => !Object.hasOwn(lang, name) &&
            (upstream ? !upstream.lang?.[i]?.includes(name) : name.startsWith('dragonrise_reforge:')))) {
        issues.add(`${location}: missing translation ${name ?? '(none)'}`);
    }
}

function verifySound(event, location, seen = new Set()) {
    if (!event?.startsWith('dragonrise_reforge:') || verifiedSounds.has(event)) return;
    const name = event.split(':')[1];
    if (seen.has(event)) { issues.add(`${location}: circular sound event ${event}`); return; }
    if (!defs[name]?.sounds?.length || !registry.includes(JSON.stringify(name))) {
        issues.add(`${location}: undefined or unregistered fire sound ${event}`);
        return;
    }
    for (const sample of defs[name].sounds) {
        const raw = typeof sample === 'string' ? sample : sample.name;
        if (sample.type === 'event') {
            verifySound(raw, location, new Set([...seen, event]));
            continue;
        }
        const [ns, file] = raw.includes(':') ? raw.split(':') : ['minecraft', raw];
        const asset = `assets/${ns}/sounds/${file}.ogg`;
        if (!fs.existsSync(`${root}/${asset}`) && !(ns === 'superbwarfare' &&
                (!upstream || upstreamPaths.has(asset)))) issues.add(`${event}: missing ${asset}`);
    }
    verifiedSounds.add(event);
}
const fireFields = ['Fire1P', 'Fire3P', 'Fire3PFar', 'Fire3PVeryFar'];
function inspectSounds(w, where) {
    for (const role of fireFields) verifySound(w.SoundInfo?.[role], where);
}

function stripHeavyFlash(id, key) {
    const cfg = `${own}/sbw/vehicles/${id}.json`;
    if (!fs.existsSync(cfg)) return;
    const c = get(cfg);
    const toFile = s => s && `${root}/assets/${s.replace(':', '/')}`;
    const animPath = toFile(c.Animation);
    const modelPath = toFile(c.Models?.[0]?.Model ?? c.Model?.Model);
    if (!animPath || !modelPath || !fs.existsSync(animPath) || !fs.existsSync(modelPath)) return;
    let anim = read(animPath);
    let model = read(modelPath);
    const k = key[0].toLowerCase() + key.slice(1).replace(/[A-Z]/g, x => '_' + x.toLowerCase());
    const clips = Object.entries(get(animPath).animations)
        .filter(([name]) => name.startsWith(`animation.${k}.`) && /\.(idle|fire)(\.\d+)?$/.test(name));
    const removed = new Set();
    for (const [clip, info] of clips) {
        for (const bone of Object.keys(info.bones ?? {})) {
            if (!bone.startsWith('flare_')) continue;
            anim = remove(anim, ['animations', clip, 'bones', bone]);
            removed.add(bone);
        }
    }
    const remaining = new Set(Object.values(parse(anim).value.animations).flatMap(a => Object.keys(a.bones ?? {})));
    for (const name of removed) {
        if (remaining.has(name)) continue;
        const shapes = parse(model).value['minecraft:geometry'];
        for (const [i, shape] of shapes.entries()) {
            const j = shape.bones.findIndex(b => b.name === name);
            if (j < 0) continue;
            if (shape.bones.some(b => b.parent === name) || shape.bones[j].cubes?.length) {
                issues.add(`${id}:${name}: no automatic removal of a geometry-bearing or parent bone`);
                continue;
            }
            model = remove(model, ['minecraft:geometry', i, 'bones', j]);
            removedFlashes++;
        }
    }
    if (anim !== read(animPath)) writes.set(animPath, anim);
    if (model !== read(modelPath)) writes.set(modelPath, model);
}

local('DM63', '120 mm DM63 APFSDS', '120 毫米 DM63 尾翼稳定脱壳穿甲弹');
local('DM11', '120 mm DM11 HE', '120 毫米 DM11 高爆弹');
local('pktm_rcws', '7.62 mm PKTM Remote Weapon Station', '7.62 毫米 PKTM 遥控武器站');
local('9m119m1', '9M119M1 Invar-M Gun-Launched Missile', '9M119M1 因瓦尔-M 炮射导弹');
local('9m112', '9M112 Kobra Gun-Launched Missile', '9M112 眼镜蛇炮射导弹');
const spikeEntity = local('spike_lr_entity', 'Spike-LR — Target Lock', '长钉-LR — 目标锁定');
const spikePoint = local('spike_lr_point', 'Spike-LR — Point Lock', '长钉-LR — 点位锁定');
const serviceGun = local('generic_vehicle_mg', 'Vehicle Machine Gun', '车载机枪');
const zblAp = 'dragonrise_reforge:30mm_dtc04_30_apds';
const zblHe = 'dragonrise_reforge:30mm_dtb02_30_he';
for (const f of fs.readdirSync(dir).filter(f => f.endsWith('.json')).sort()) {
    const file = `${dir}/${f}`;
    let source = read(file);
    const v = parse(source).value;
    if (!['Track', 'Wheel', 'Fixed', 'Mass', 'WheelChair'].includes(v.EngineType)) continue;
    const id = path.basename(f, '.json');
    const seatWeapons = new Set(Object.values(v.Seats ?? {}).flatMap(seat => seat?.Weapons ?? []));
    for (const [key, w] of Object.entries(v.Weapons ?? {})) {
        if (seatWeapons.size && !seatWeapons.has(key)) continue;
        visitedVehicles.add(id);
        const where = `${id}:${key}`;
        const wPath = ['Weapons', key];
        inspectSounds(w, where);
        if (usesMainGunParticles(w)) {
            heavy.add(where);
            stripHeavyFlash(id, key);
        }

        if (id === 'cv90' && key === 'Missile') {
            source = replace(source, [...wPath, 'Name'], spikeEntity);
            w.Name = spikeEntity;
        }
        if (!w.Name && /^MG\d+$/i.test(key)) {
            w.Name = serviceGun;
            source = replace(source, [...wPath, 'Name'], w.Name);
        }
        verifyName(w.Name, where);
        if (w.Icon) resolveIcon(w.Icon, where);
        let options = w.AmmoType;
        if (!Array.isArray(options) || options.length < 2) continue;
        if (key === 'Cannon' && missileByVehicle[id] &&
                !options.some(o => (typeof o === 'string' ? o : o.Ammo) === missileItem)) {
            // Reuse the existing in-game wire-guide projectile and GP125 balance baseline.
            const reference = get(`${dir}/ztz99a.json`).Weapons.Cannon.AmmoType.find(o => o.Ammo === missileItem);
            const { SoundInfo, ShootDelayTime, ...balanced } = reference.Override;
            options = options.concat([{
                Ammo: missileItem, Icon: missileIcon,
                Override: { ...balanced, Name: `dragonrise_reforge:${missileByVehicle[id]}`, Icon: missileIcon }
            }]);
            addedMissiles++;
        }
        const patched = options.map((entry, index) => {
            const o = typeof entry === 'string' ? { Ammo: entry } : { ...entry };
            const override = { ...o.Override };
            const tail = o.Ammo === missileItem ? 'missile' : o.Ammo?.split('_').at(-1);
            const label = ammoLabels[tail];
            if (id === 'cv90' && key === 'Missile') {
                override.Name = index ? spikePoint : spikeEntity;
                if (Object.hasOwn(override, 'SeekWea  ponInfo')) {
                    override.SeekWeaponInfo = override['SeekWea  ponInfo'];
                    delete override['SeekWea  ponInfo'];
                }
            }
            if (id === 'zbl08' && key === 'Cannon') {
                if (tail === 'ap') override.Name = zblAp;
                if (tail === 'he') override.Name = zblHe;
            }
            override.Name ??= index === 0 ? w.Name : label && local(`ammo_${tail}`, label[0], label[1]);
            const fallback = tail === 'missile' ? w.Icon ?? missileIcon : label && sbwIcon(label[2]);
            override.Icon ??= o.Icon ?? (index === 0 ? w.Icon : null) ?? fallback;
            o.Icon ??= override.Icon;
            if (!override.Name || !override.Icon) issues.add(`${where}: cannot classify ${o.Ammo}`);
            verifyName(override.Name, `${where} [${o.Ammo}]`);
            resolveIcon(override.Icon, `${where} [${o.Ammo}]`);
            if (o.Icon !== override.Icon) resolveIcon(o.Icon, `${where} selector [${o.Ammo}]`);
            inspectSounds(override, `${where} [${o.Ammo}]`);
            variants++;
            o.Override = override;
            return o;
        });
        source = replace(source, [...wPath, 'AmmoType'], patched);
    }
    if (source !== read(file)) writes.set(file, source);
}
for (const [file, contents] of writes) parse(contents);
if (process.argv.includes('--write') && !issues.size) {
    for (const [file, contents] of writes) fs.writeFileSync(file, contents);
}
console.log(JSON.stringify({ vehicles: visitedVehicles.size, variants, heavyGuns: heavy.size,
    removedFlashes, addedMissiles, verifiedLocalFireEvents: verifiedSounds.size, changedFiles: writes.size,
    issues: [...issues] }, null, 2));
if (issues.size) process.exitCode = 1;
