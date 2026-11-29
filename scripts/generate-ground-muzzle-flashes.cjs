// Run without arguments for an audit; --write updates only the relevant JSON members.
const fs = require('node:fs');
const path = require('node:path');
const assets = 'src/main/resources/assets';
const namespace = 'dragonrise_reforge';
const configs = `${assets}/${namespace}/sbw/vehicles`;
const data = `src/main/resources/data/${namespace}/sbw/vehicles`;
const writes = new Map();
const issues = [];
const read = f => writes.get(f) ?? fs.readFileSync(f, 'utf8').replace(/^\uFEFF/, '');
const exists = f => writes.has(f) || fs.existsSync(f);
const file = id => typeof id === 'string' && id.includes(':') ? `${assets}/${id.replace(':', '/')}` : null;
const list = p => fs.readdirSync(p).filter(f => f.endsWith('.json')).sort();

// Parse JSON with Gson-style comments and retain source spans for surgical edits.
function parse(source) {
    const tokens = [...source.matchAll(/"(?:\\.|[^"\\])*"|\/\/[^\r\n]*|\/\*[\s\S]*?\*\/|[{}\[\]:,]|[^\s{}\[\]:,/" ]+/g)]
        .filter(m => !m[0].startsWith('/'));
    let i = 0;
    function node() {
        const t = tokens[i++];
        const n = { start: t.index, end: t.index + t[0].length };
        if (t[0] !== '{' && t[0] !== '[') {
            n.value = JSON.parse(t[0]);
            return n;
        }
        const object = t[0] === '{';
        const end = object ? '}' : ']';
        n.items = [];
        n.value = object ? Object.create(null) : [];
        while (tokens[i][0] !== end) {
            const key = object ? JSON.parse(tokens[i++][0]) : n.items.length;
            if (object && tokens[i++][0] !== ':') throw Error('expected colon');
            const item = node();
            n.items.push([key, item]);
            n.value[key] = item.value;
            if (tokens[i][0] === ',') i++;
            else if (tokens[i][0] !== end) throw Error('expected comma');
        }
        n.end = tokens[i++].index + 1;
        return n;
    }
    return node();
}
function locate(root, keys) {
    return keys.reduce((n, key) => n?.items?.find(([k]) => k === key)?.[1], root);
}
function add(source, keys, additions) {
    const n = locate(parse(source), keys);
    if (!n) throw Error(`missing ${keys.join('.')}`);
    const last = n.items.at(-1)?.[1]?.end ?? n.start + 1;
    const closing = n.end - 1;
    const eol = source.includes('\r\n') ? '\r\n' : '\n';
    const lineIndent = pos => /^[ \t]*/.exec(source.slice(source.lastIndexOf('\n', pos - 1) + 1))[0];
    const indent = lineIndent(closing) + (source.includes('\n\t') ? '\t' : '  ');
    const object = source[n.start] === '{';
    const payload = additions.map(([key, val]) =>
        indent + (object ? JSON.stringify(key) + ': ' : '') + JSON.stringify(val)).join(',' + eol);
    // Keep comments and trailing whitespace (including an existing trailing comma) in place.
    const tail = source.slice(last, closing);
    const separator = n.items.length && !/^\s*,/.test(tail) ? ',' : '';
    if (/^\s*,/.test(tail)) {
        const comma = last + tail.indexOf(',') + 1;
        return source.slice(0, comma) + eol + payload + source.slice(comma);
    }
    return source.slice(0, last) + separator + eol + payload +
        (tail.includes('\n') ? tail : eol + lineIndent(closing)) + source.slice(closing);
}

const isVec = p => Array.isArray(p) && p.length === 3 && p.every(Number.isFinite);
const snake = s => s[0].toLowerCase() + s.slice(1).replace(/[A-Z]/g, x => '_' + x.toLowerCase());
const norm = s => (s ?? '').toLowerCase().replace(/[^a-z0-9]/g, '');
const vec = ([x, y, z]) => [16 * x, 16 * y, -16 * z];
const sum = (a, b) => a.map((x, i) => x + b[i]);
const distance = (a, b) => Math.hypot(...a.map((x, i) => x - b[i]));
const scale = n => [n, n, n];
const particle = new Set(['9m133:Missile', 'hj8:Missile']);
function usesMainGunParticles(w) {
    return w.Projectile === 'superbwarfare:cannon_shell' &&
        [w.AmmoType].flat().some(a => (typeof a === 'string' ? a : a?.Ammo)?.startsWith('superbwarfare:large_shell_'));
}
module.exports = { parse, add, locate, usesMainGunParticles };
if (require.main === module) {
// Old client ID for the same T90 model; only t90mh is registered.
const aliasesOf = new Map([['t90mh', ['t90mhigh']]]);
const configPaths = new Map();
const owners = new Map();
for (const folder of [configs, `${assets}/superbwarfare/sbw/vehicles`]) {
    for (const f of list(folder)) {
        const cfg = `${folder}/${f}`;
        const c = parse(read(cfg)).value;
        if (!c.ID?.startsWith(namespace + ':')) continue;
        if (!configPaths.has(c.ID)) configPaths.set(c.ID, []);
        configPaths.get(c.ID).push(cfg);
        const primary = file(c.Models?.[0]?.Model ?? c.Model?.Model);
        if (primary) {
            if (!owners.has(primary)) owners.set(primary, new Set());
            owners.get(primary).add(c.ID);
        }
    }
}

function parentAndPivot(bones, vehicle, name, weapon, pos, index) {
    const t = weapon.ShootPos.Transform ?? 'Vehicle';
    const named = name => bones.find(b => norm(b.name) === norm(name));
    const aliases = {
        Barrel: ['barrel', 'gun', 'barrel1'],
        Turret: ['turret'],
        WeaponStationBarrel: ['passengerWeaponStationPitch', 'passengerWeaponStation'],
        WeaponStation: ['passengerWeaponStationYaw', 'passengerWeaponStation'],
        Tow: ['move_towPitch', 'move_tow', 'tow'],
        MissileRack: ['move_missileRack', 'missileRack'],
        Vehicle: ['base', 'root']
    };
    const bound = [weapon.BoundBonesPitch, weapon.BoundBones].flat().filter(x => typeof x === 'string');
    const parent = [...bound, ...(aliases[t] ?? []), t].map(named).find(Boolean);
    const root = named('base') ?? named('root') ?? bones.find(b => !b.parent);
    if (!parent && !['Barrel', 'Turret', 'Vehicle', 'WeaponStationBarrel'].includes(t)) return null;
    const p = parent ?? root;
    if (!p) return null;
    // A muzzle marker is in model space. Otherwise invert the game's 16 px/block and +Z forward.
    const markers = bones.filter(b => isVec(b.pivot) && new RegExp(
        '^' + norm(name) + '(?:muzzle|shootpos|pos)(?:[0-9]+)?$').test(norm(b.name)))
        .sort((a, b) => a.name.localeCompare(b.name, undefined, { numeric: true }));
    let origin = t === 'Vehicle' ? [0, 0, 0] : p.pivot;
    if (!parent && ['Barrel', 'Turret'].includes(t) && isVec(vehicle.TurretPos)) {
        origin = vec(t === 'Barrel' && isVec(vehicle.BarrelPos)
            ? sum(vehicle.TurretPos, vehicle.BarrelPos) : vehicle.TurretPos);
    }
    if (!parent && t === 'WeaponStationBarrel') {
        const offsets = [vehicle.TurretPos, vehicle.PassengerWeaponStationPos, vehicle.PassengerWeaponStationBarrelPos];
        if (!offsets.every(isVec) || bones.length !== 1) return null;
        // The experimental TEST model is one rigid bone; it has no animated gun geometry.
        origin = vec(offsets.reduce(sum));
    }
    if (!isVec(origin)) return null;
    const pivot = sum(origin, vec(pos));
    const marker = !vehicle.TurretCustomPitch && markers.length === weapon.ShootPos.Positions.length
        ? markers[index] : undefined;
    const selected = marker && distance(marker.pivot, pivot) <= 8 ? marker.pivot : pivot;
    return { parent: p.name, pivot: selected.map(x => Number(x.toFixed(5))) };
}

const changes = [];
const verified = new Set();
let nativeParticles = 0;
let verifiedClips = 0;
for (const f of list(data)) {
    const id = path.basename(f, '.json');
    const v = parse(read(`${data}/${f}`)).value;
    if (!['Track', 'Wheel', 'Fixed', 'Mass', 'WheelChair'].includes(v.EngineType) || !v.Weapons) continue;
    const selectable = new Set(Object.values(v.Seats ?? {}).flatMap(s => s?.Weapons ?? []));
    const candidates = Object.entries(v.Weapons).filter(([name]) => !selectable.size || selectable.has(name));
    if (!candidates.length) continue;
    const client = configPaths.get(`${namespace}:${id}`)?.concat(
        (aliasesOf.get(id) ?? []).flatMap(alias => configPaths.get(`${namespace}:${alias}`) ?? []));
    if (!client) { issues.push(`${id}: no client config`); continue; }
    const c = parse(read(client[0])).value;
    const geo = file(c.Models?.[0]?.Model ?? c.Model?.Model);
    if (!geo || !exists(geo)) { issues.push(`${id}: missing model ${geo}`); continue; }
    const expectedOwners = new Set([id, ...(aliasesOf.get(id) ?? [])].map(i => `${namespace}:${i}`));
    if ([...(owners.get(geo) ?? [])].some(owner => !expectedOwners.has(owner))) {
        issues.push(`${id}: shared model ${geo}`); continue;
    }
    const geoValue = parse(read(geo)).value['minecraft:geometry'];
    if (geoValue?.length !== 1 || !geoValue[0].bones) { issues.push(`${id}: unsupported geometry`); continue; }
    const bones = geoValue[0].bones;
    const stem = path.basename(geo, '.geo.json');
    const animId = `${geo.split('/')[4]}:animations/bedrock/vehicle/${stem}.animation.json`;
    const anim = file(animId);
    const oldAnim = file(c.Animation ?? c.Model?.Animation);
    const baseAnim = exists(anim) ? anim : oldAnim && exists(oldAnim) ? oldAnim : null;
    let g = read(geo);
    let a = baseAnim ? read(baseAnim) : '{\n  "format_version": "1.8.0",\n  "animations": {}\n}\n';
    const geoAdds = [];
    // These rigs have a selectable weapon station but no station skeleton to
    // attach geometry to. Add animation-only pivots; no existing mesh is reparented.
    if (['leopard2a4', 'test'].includes(id) &&
        [v.TurretPos, v.PassengerWeaponStationPos, v.PassengerWeaponStationBarrelPos].every(isVec)) {
        const attach = (name, parent, pivot) => {
            if (bones.some(b => b.name === name)) return;
            const bone = { name, parent, pivot };
            bones.push(bone);
            geoAdds.push([null, bone]);
        };
        attach('turret', bones.find(b => b.name === 'base')?.name ?? bones.find(b => !b.parent).name, vec(v.TurretPos));
        if (isVec(v.BarrelPos)) attach('barrel', 'turret', vec(sum(v.TurretPos, v.BarrelPos)));
        const station = sum(v.TurretPos, v.PassengerWeaponStationPos);
        attach('passengerWeaponStationYaw', 'turret', vec(station));
        attach('passengerWeaponStationPitch', 'passengerWeaponStationYaw', vec(sum(station, v.PassengerWeaponStationBarrelPos)));
    }
    let count = 0;
    for (const [name, w] of candidates) {
        if (particle.has(`${id}:${name}`) || usesMainGunParticles(w)) {
            nativeParticles++;
            verified.add(id);
            continue;
        }
        const positions = w.ShootPos?.Positions;
        if (!Array.isArray(positions) || !positions.length || !positions.every(isVec)) {
            issues.push(`${id}:${name}: no supported position`); continue;
        }
        if (Array.isArray(w.AmmoType) && w.AmmoType.some(x => x?.Override?.ShootPos &&
            JSON.stringify(x.Override.ShootPos.Positions) !== JSON.stringify(positions))) {
            issues.push(`${id}:${name}: ammo overrides require review`); continue;
        }
        const key = snake(name);
        const size = /:cannon_shell$/.test(w.Projectile) ? 14 :
            /(?:small_cannon_shell|grenade|rocket|missile)/.test(w.Projectile ?? '') ? 9 :
            /heavy|50cal|12_7|kord|qjz/i.test(JSON.stringify([w.AmmoType, w.Name, w.Icon])) ? 8 : 4;
        for (const [index, pos] of positions.entries()) {
            const suffix = index ? '.' + index : '';
            const fire = `animation.${key}.fire${suffix}`;
            const idle = `animation.${key}.idle${suffix}`;
            let animations = parse(a).value.animations;
            const existing = Object.keys(animations[fire]?.bones ?? {}).filter(n =>
                n.startsWith('flare') && bones.some(b => b.name === n));
            if (existing.length) {
                for (const n of existing.filter(n => n.startsWith(`flare_${norm(id)}_`))) {
                    const bone = bones.find(b => b.name === n);
                    const scale = animations[fire].bones[n].scale;
                    if (!bones.some(b => b.name === bone.parent) || !isVec(bone.pivot) ||
                        animations[idle]?.bones?.[n]?.scale !== 0 ||
                        !scale?.['0.0917']?.every(x => x === 0) ||
                        !scale?.['0.05']?.every(x => x > 0) ||
                        (animations[fire].animation_length ?? Infinity) < 0.0917) {
                        issues.push(`${id}:${name}.${index}: invalid generated animation or parent`);
                    }
                }
                verifiedClips++;
                verified.add(id);
                continue;
            }
            const anchor = parentAndPivot(bones, v, name, w, pos, index);
            if (!anchor) { issues.push(`${id}:${name}.${index}: unresolved parent ${w.ShootPos.Transform}`); continue; }
            const bone = `flare_${norm(id)}_${key}_${index}`;
            if (!bones.some(b => b.name === bone)) geoAdds.push([null, { name: bone, ...anchor }]);
            const track = { scale: {
                '0.0': scale(0), '0.0083': scale(size), '0.05': scale(size * 1.25),
                '0.075': scale(size / 8), '0.0917': scale(0)
            } };
            for (const [clip, channel, defaults] of [
                [fire, track, { loop: 'hold_on_last_frame', animation_length: 0.15 }],
                [idle, { scale: 0 }, { loop: true }]
            ]) {
                animations = parse(a).value.animations;
                if (!animations[clip]) a = add(a, ['animations'], [[clip, { ...defaults, bones: { [bone]: channel } }]]);
                else if (!animations[clip].bones) a = add(a, ['animations', clip], [['bones', { [bone]: channel }]]);
                else if (!animations[clip].bones[bone]) a = add(a, ['animations', clip, 'bones'], [[bone, channel]]);
            }
            count++;
        }
    }
    if (!count) continue;
    if (geoAdds.length) writes.set(geo, add(g, ['minecraft:geometry', 0, 'bones'], geoAdds));
    writes.set(anim, a);
    for (const cfg of client) {
        const s = read(cfg);
        const n = locate(parse(s), ['Animation']);
        if (!n) writes.set(cfg, add(s, [], [['Animation', animId]]));
        else if (n.value !== animId) writes.set(cfg, s.slice(0, n.start) + JSON.stringify(animId) + s.slice(n.end));
    }
    changes.push([`${id}`, count]);
}
for (const [f, s] of writes) {
    parse(s);
    if (process.argv.includes('--write')) fs.writeFileSync(f, s);
}
console.log(JSON.stringify({ vehicles: changes.length, clips: changes.reduce((n, x) => n + x[1], 0),
    files: writes.size, verifiedVehicles: verified.size, verifiedClips, nativeParticles, issues }, null, 2));
if (issues.length) process.exitCode = 1;
}
