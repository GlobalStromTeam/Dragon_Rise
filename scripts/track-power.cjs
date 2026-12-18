// node scripts/track-power.cjs [--apply] — only edits drivetrain settings and damping.
const fs=require('node:fs'), assert=require('node:assert/strict');
const dir='src/main/resources/data/dragonrise_reforge/sbw/vehicles/';
const refs=new Map(`ztz99a 1500 55 cn_ztz_99a
m1a1hc 1500 64.2 us_m1a1_hc_abrams
m1a2sepv1 1500 65.5 us_m1a2_sep_abrams
m1a2sepv2 1500 68.7 us_m1a2_sep2_abrams
m3a3 600 29.9 us_m3a3_bradley
m3stuart 262 12.7 us_m3_stuart
m4a2 410 32.5 us_m4a2_sherman
pershing 500 41.6 us_m26_pershing
leopard2a4 1500 58.1 germ_leopard_2a4
leopard2a7 1500 66.3 germ_leopard_2a7v
marder_1a1_milan_f1 600 29.2 germ_marder_1a1
tiger 700 57.3 germ_pzkpfw_VI_ausf_e_tiger
maus 1200 188 germ_pzkpfw_maus
comet 600 33.5 uk_a_34_comet
amx56 1500 53.7 fr_leclerc_s1
merkava_mk4 1500 65.5 il_merkava_mk_4m
bkan1c 600 53 sw_bkan_1c
type97 120 7.5 jp_type_95_ha_go
type97q 200 15.3 jp_type_97_chi_ha
type3 240 28.8 jp_type_3_ka_chi
2s38 500 21.5 ussr_2s38
2s25m 500 18 ussr_2s25m
bmp3 500 18.7 ussr_bmp_3
bmd4m 500 15 ussr_bmd_4m
is2 520 46 ussr_is_2_1943
kv1 600 46 ussr_kv_1_L_11
kv2 600 52.4 ussr_kv_2_1939
t26b 91 9.8 ussr_t_26_1940
t3476 500 30 ussr_t_34_1942
t3485 500 32.4 ussr_t_34_85_zis_53
t72b3 1130 47 ussr_t_72b3_2011
t80 1250 47 ussr_t_80bvm
t80b 1100 43 ussr_t_80b
t90mh 1130 51 ussr_t_90m_2020
ztz96a 800 42.8 cn_ztz_96a
zsu234 280 20.7 ussr_zsu_23_4
zbd04a 600 22.9 cn_zbd_04a
bmpt72 1000 44 ussr_bmpt_72
challenger_ds 1314 63.7 uk_challenger_1_mk_3_gulf
puma 1088 43 germ_schutzenpanzer_puma
flarakpz1 600 32.5 germ_flarakpz_1
tunguska 840 34 ussr_zprk_2s6
markv 150 30 uk_mark_v
m10booker 816 38.1 us_m10_booker_late
vt4a1 1300 52 cn_vt_4b
churchill_vii 355 42.2 uk_a_22f_mk_7_churchill_1944
l1a2 830 47.5 germ_flakpz_1a2_gepard
ztz59a 520 36 cn_type_59
panzer4 300 26.4 germ_pzkpfw_IV_ausf_H
lvt 250 14.9 us_lvt_a_1
marder_1a2_milan_f1 600 29.2 germ_marder_1a1
ztq15 884 33 cn_vt_5
cv90 1000 37 sw_cv_90_mk4`.split('\n').map(line=>{
  const [id,hp,mass,page]=line.split(' ');
  return [id,{hp:+hp,mass:+mass,page}];
}));
const groups={
  m3a3:['m113','m270','aav7a1','aavc7c1'],
  zbd04a:['zbd05','zsd05','zsd89a','zsd89a_covered','ztd05'],
  ztz99a:['type100','vt4b','ztz99ah','ztz99bh'],
  t72b3:['chonmaho5'], leopard2a4:['k1a1'], t80:['project640']
};
const templates=new Map();
for(const [base,ids] of Object.entries(groups)){
  assert(refs.has(base),base);
  for(const id of ids){
    assert(!refs.has(id),id);
    refs.set(id,refs.get(base));
    templates.set(id,base);
  }
}
const rows=[], edits=new Map(), skipped=[];
const round=(x,n=10)=>Number(x.toFixed(n));
function run(v,a,d,seconds){
  let s=0;
  for(let i=0;i<seconds*60;i++) s+=(Math.min(a,(v-s)*60)-d*s*(1+s))/60;
  return s;
}
function fit(v,a){
  let lo=0,hi=a/(v*(1+v));
  for(let i=0;i<60;i++){
    const d=(lo+hi)/2;
    if(run(v,a,d,15)<v*.997)hi=d;
    else lo=d;
  }
  return round(lo);
}
// Shared drivetrains had identical torques, but different sprockets. Keep each
// vehicle's pre-restoration torque/radius ratio when updating its rolling radius.
const originalRadius={
  m3a3:.3707672,m113:.2963781,m270:.3220088,aav7a1:.32294445,aavc7c1:.3229445,
  zbd04a:.327783,zbd05:.2997762,zsd05:.2997762,zsd89a:.3226314,zsd89a_covered:.3226314,ztd05:.2997762,
  ztz99a:.3854261,type100:.2922053,vt4b:.3813127,ztz99ah:.3952545,ztz99bh:.3313348,
  t72b3:.4557468,chonmaho5:.2943727,leopard2a4:.3987462,k1a1:.4714089,t80:.3363963,project640:.3222503
};
function tune(id,t,ref,r){
  const m=round(t.MassKg/1000,4);
  const mass=Math.abs(m/ref.mass-1)>.15?ref.mass:m;
  const sep=id.startsWith('m1a2sep');
  const drive=Math.round(sep?275000*r/.4760071:223000*ref.hp/1500*r/.3854261);
  const brake=Math.round(sep?522000*r/.4760071:360000*m/55*r/.3854261);
  const accel=sep?1.2594:round(1.4791945223*ref.hp/1500*55/mass);
  return {mass,drive,brake,accel};
}
function radius(t,id){
  const radii=[t.Left,t.Right].map(side=>side.Wheels.find(w=>w.Role==='DriveGuide').Radius);
  assert(Math.abs(radii[0]-radii[1])<0.01,id);
  return (radii[0]+radii[1])/2;
}
for(const file of fs.readdirSync(dir).filter(x=>x.endsWith('.json')).sort()){
  const original=fs.readFileSync(dir+file,'utf8'), obj=JSON.parse(original);
  const p=obj.Physics, t=p?.Tracked;
  if(!t)continue;
  const id=file.slice(0,-5),ref=refs.get(id);
  // Steering applies even to vehicles excluded from the engine calibration.
  const steering={PivotSpeed:3.5,SteerTime:0.35,Brake:3};
  assert(t.Drivetrain?.Accel>0,id);
  Object.assign(t.Drivetrain,steering);
  function queue(){
    const out=original.replace(/"LinearDamping":\s*[\d.eE+-]+/,'"LinearDamping": '+p.LinearDamping)
      .replace(/^( *)"Drivetrain":\s*\{[^{}]*\}/m,(_,indent)=>indent+'"Drivetrain": '+JSON.stringify(t.Drivetrain,null,2).replaceAll('\n',(original.includes('\r\n')?'\r\n':'\n')+indent));
    assert.deepEqual(JSON.parse(out),obj,id);
    if(out!==original)edits.set(file,out);
  }
  if(!ref){skipped.push(id);queue();continue;}
  const a=t.Drivetrain,v=a.MaxSpeed,m=round(t.MassKg/1000,4);
  const base=templates.get(id)??id;
  const source=base===id?t:JSON.parse(fs.readFileSync(dir+base+'.json','utf8')).Physics.Tracked;
  const r=radius(t,id);
  const ratio=base===id?1:originalRadius[base]/originalRadius[id];
  const {mass,drive,brake,accel}=tune(base,source,ref,r*ratio);
  const damping=id==='ztz99a'?p.LinearDamping:fit(v,accel);
  Object.assign(a,{MaxDriveTorque:drive,MaxBrakeTorque:brake,RollingResistance:.015,Accel:accel});
  p.LinearDamping=damping;
  queue();
  const pct=run(v,accel,damping,15)/v;
  assert(pct>=.99699 || damping===0,id);
  assert(a.MaxDriveTorque===drive && a.MaxBrakeTorque===brake && accel>0 && v>0 && damping>=0,id);
  rows.push('| '+[id,'['+ref.hp+'](https://wiki.warthunder.com/unit/'+ref.page+')',m,ref.mass,mass,round(r,5),drive,brake,round(accel,4),damping,round(v*3.6,2),round(run(v,accel,damping,2)*3.6,2),round(pct*100,2),damping===0?round(v*.997/accel,2):15].join(' | ')+' |');
}
assert.equal(rows.length,refs.size);
console.log({power:rows.length,steering:rows.length+skipped.length,changed:edits.size,skippedPower:skipped});
const report='docs/track-power.md';
const result=`# 履带车功率标定

全部 ${rows.length+skipped.length} 套履带传动采用 PivotSpeed 3.5、SteerTime 0.35 秒、Brake 3.0 m/s²。此配置仍为对称差速，也会减慢正常制动响应。

仅跳过功率标定（${skipped.length}）：${skipped.join('、')}。

- ZTQ15 参照 VT5，CV90 参照 CV90 Mk.IV。M4A2 105 未指定参照，其余未调整项为架空或特殊车辆。
- 下列分组沿用参照车原标定和 Accel；表中游戏质量、半径与极速为本车值，Wiki 功率、资料吨位、计算吨位为参照值。M113、M270 仍为 0.8 t。
${Object.entries(groups).map(([base,ids])=>'  - '+base+' → '+ids.join('、')).join('\n')}
- 点击功率查看 War Thunder Wiki。取 Engine power 第一值、Weight 第一值；M1 系列按约定将页面 1519 统一为 1500。以同系配置参考：黄鼠狼 1A2 取 A1，59A 取 Type 59，四号取 H，LVT 取 LVT(A)(1)，KV1 取 L-11，T-34/76 取 1942，豹 2A7 取 2A7V，梅卡瓦取 4M。type97 在本包为九五式。Bkan 仅配置标定，不代表已注册。
- 以 99A 原始标定为基准，r 为两侧主动轮平均半径。驱动扭矩 = 223000 × hp/1500 × r/0.3854261；制动扭矩 = 360000 × 游戏吨位/55 × r/0.3854261。分组车型按参照车旧扭矩 × 本车新旧半径比换算，以保持恢复轮径前的牵引力和制动力上限。Accel = 1.4791945223 × hp/1500 × 55/计算吨位。游戏质量偏离资料超过 15% 时，仅 Accel 改按资料吨位算。两款 SEP 以 0.4760071 m 对应 275000、522000、1.2594 为基准。
- 平地 60 Hz 估算：每步加速度 = min(Accel, 60 × 剩余速度) − 阻尼 × v × (1+v)，v 单位 m/s。反求 15 秒到 99.7% 的非负阻尼；若无解取零并列出更长用时。不是实际驾驶数据，不含打滑、坡度或接触求解。表中参数优先于旧 tank-mobility 表，极速和倒车未改。
- node scripts/track-power.cjs 检查，附 --apply 重新生成。

|ID|hp|游戏 t|Wiki t|计算 t|r m|驱动 Nm|制动 Nm|Accel|阻尼|极速 km/h|2s km/h|15s %|99.7% 秒|
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
`+rows.join('\n')+'\n';
if(process.argv.includes('--apply')){
  for(const [file,out] of edits)fs.writeFileSync(dir+file,out);
  fs.writeFileSync(report,result);
}else{
  assert.equal(edits.size,0);
  assert.equal(fs.readFileSync(report,'utf8').replaceAll('\r\n','\n'),result.replaceAll('\r\n','\n'));
}
