// Run from the project root with node src/test/js/supply-raid.cjs
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ticks = [], packets = []
let open, slots, received, spawn, time=0
class Mock {
  static BULLET_SUPPLY = {get:()=> 'bullet_supply'}
  static PLAYERS = 'players'
  static DUMMY = { getDefaultRenderType() {} }
  static REMOVE = 'REMOVE'
  static issue() {}
  static crew() { return true }
  constructor(...args) { this.args = args; this.players = new Set() }
  addObjective() {}
  setName(name) { this.name = name }
  setProgress(value) { this.progress = value }
  getPlayers() { return this.players }
  addPlayer(p) { this.players.add(p) }
  removePlayer(p) { this.players.delete(p) }
  removeAllPlayers() { this.players.clear() }
}
const noop = () => {}
const ctx = vm.createContext({
  Java: { loadClass: () => Mock }, global: {},
  PlayerEvents: {loggedOut:noop}, EntityEvents:{death:noop,spawned:(id,f)=>spawn=f},
  ServerEvents:{tick:f=>ticks.push(f)}, ItemEvents:{entityInteracted:f=>open=f},
  Text:{gold:String,red:String,green:String,yellow:String,translate:id=>({append:s=>id+s})},
  Item:{exists:()=>true,of:id=>({id,getItem:()=>suppliers[id],isEmpty:()=>false,withName(name){this.name=name;return this}})}
})
for (const name of ['dr_supply','ammo_supply_station','dr_danger']) {
  vm.runInContext(fs.readFileSync('run/kubejs/server_scripts/'+name+'.js','utf8'),ctx)
}
const tag = {
  contains(k){return k in this}, getAllKeys:()=>[], getInt(k){return this[k]||0},
  getString(k){return this[k]||''}, putInt(k,v){this[k]=v}, putString(k,v){this[k]=v}
}
const server = {getEntities:()=>[legacyStation,target,ordinary],persistentData:tag,tickCount:0,scheduleInTicks:(n,f)=>f()}
const level = {getTime:()=>time,addFreshEntity:()=>true,createEntity:()=>({
  level, isAlive(){return !this.dead},setPositionAndRotation:noop,addTag:noop,
  getPassengers:()=>[level.createEntity()],potionEffects:{add(){this.lit=true}}
})}
const player = {
  uuid:'p', server,level,isFake:()=>false,isSpectator:()=>false,isAlive:()=>true,
  hasDisconnected:()=>false,distanceToEntitySqr:()=>1,getDistanceSq:()=>1,
  getX:()=>0,getY:()=>0,getZ:()=>0,tell:noop,connection:{send:p=>packets.push(p.args)},
  inventory:{insertItem(i,item){received=item.id;return {isEmpty:()=>true}}},
  closeMenu(){this.containerMenu=this.inventoryMenu},sendInventoryUpdate:noop,
  openChestGUI(title,rows,f){
    this.containerMenu={}
    assert.equal(rows,3)
    slots={}
    f({getSlot(x,y){return slots[9*y+x] ??= {
      setItem(item){this.item=item},resetClickHandlers(){delete this.click},
      setLeftClicked(cb){assert(!this.click);this.click=cb}
    }}})
  }
}
server.players=[player]
const tick = n => {server.tickCount=n;ticks.forEach(f=>f({server}))}
function station(uuid,shopTag=true){
  const entity={uuid,level,server,type:'dragonrise_reforge:ammo_supply_station',
    tags:shopTag?['dr_supply_shop']:[],getTags(){return {contains:id=>this.tags.includes(id)}},
    getX:()=>10,getZ:()=>15,isAlive(){return !this.removed},discard(){this.removed=true},
    persistentData:{...tag,getLong:tag.getInt,putLong:tag.putInt,getBoolean:tag.getInt,putBoolean:tag.putInt}}
  spawn({entity})
  return entity
}
let target=station('one')
const ordinary=station('ordinary',false)
const legacyStation={...target,uuid:'legacy',persistentData:{...target.persistentData}}
delete legacyStation.persistentData.dr_expires
tick(0)
assert(!ordinary.persistentData.contains('dr_expires'))
open({player,target:ordinary,hand:{name:()=>'MAIN_HAND'},success:()=>assert.fail('native interaction intercepted')})
assert.equal(slots,undefined)
assert.equal(legacyStation.persistentData.dr_expires,3600)
assert.equal(target.persistentData.dr_expires,3600)
delete legacyStation.persistentData.dr_station_duration
legacyStation.persistentData.dr_expires=2400
spawn({entity:legacyStation})
spawn({entity:legacyStation})
assert.equal(legacyStation.persistentData.dr_expires,3600)
legacyStation.removed=true
const shop = ()=>open({player,target,hand:{name:()=>'MAIN_HAND'},success:noop})
const ids = keys=>keys.map(k=>slots[k].item.id)
const parts = ()=>ids([10,12,14,16])
shop()
const fixed = [1,3,5,7,19,21,23,25], before=ids(fixed)
let old=parts()
slots[26].click()
assert.deepEqual(parts(),old)
assert.equal(ctx.global.drPoints(player),0)
ctx.global.drPay(player,25)
for(let i=0;i<5;i++){
  assert(slots[26].item.name.includes('已用 '+i+'/5 · 下次 '+(i+1)+' 击杀点'))
  const balance=ctx.global.drPoints(player)
  slots[26].click()
  assert.equal(ctx.global.drPoints(player),balance-i-1)
  assert(slots[26].item.name.includes('已用 '+(i+1)+'/5'))
  assert.equal(new Set([...parts(),...old]).size,8)
  assert.deepEqual(ids(fixed),before)
  old=parts()
  shop()
  assert.deepEqual(parts(),old)
}
assert(slots[26].item.name.includes('5/5 · 次数已用尽'))
slots[26].click()
assert.equal(ctx.global.drPoints(player),10)
assert.deepEqual(parts(),old)
player.uuid='other'
shop()
assert(slots[26].item.name.includes('0/5 · 下次 1 击杀点'))
ctx.global.drPay(player,2)
slots[26].click()
const once=parts()
slots[26].click()
assert.equal(ctx.global.drPoints(player),1)
assert.deepEqual(parts(),once)
assert(slots[26].item.name.includes('1/5 · 下次 2 击杀点'))
player.uuid='p'
shop()
assert.deepEqual(parts(),old)
assert(slots[26].item.name.includes('5/5 · 次数已用尽'))
const cost=Number(slots[10].item.name.match(/(\d+) 点/)[1])
slots[10].click()
tick(0)
assert.equal(received,parts()[0])
assert.equal(ctx.global.drPoints(player),10-cost)
ctx.global.drSite=()=>player
const waves=ctx.global.drWaves
for(let i=1;i<=450;i++){
  ctx.global.drShot(player)
  assert.equal(waves.length,Number(i>=100)+Number(i>=250)+Number(i>=450))
}
tick(5)
assert(packets.some(a=>a[2]==='§e升档进度 / 250' && a[3]===0))
assert(packets.some(a=>a[0]==='REMOVE' && a[2]==='§e升档进度 / 100'))
const [a,b,c]=waves
assert.deepEqual([a.total,b.total,c.total],[5,6,7])
a.members.slice(1).forEach(m=>m.dead=true)
tick(20)
assert.equal(a.bar.progress,0.2)
assert.equal(b.bar.progress,1)
tick(1200)
assert(!a.members[0].potionEffects.lit)
tick(1220)
assert(a.members[0].potionEffects.lit)
assert(!b.members[0].potionEffects.lit)
a.members[0].dead=true
tick(1225)
assert.equal(a.bar.progress,0)
assert.equal(a.bar.players.size,0)
assert.equal(waves.length,2)
assert(b.bar.players.has(player))
console.log('Shop, thresholds, raids and BossBar passed')
for(let i=451;i<=1350;i++) ctx.global.drShot(player)
tick(1240)
const last=waves[waves.length-1]
assert.equal(last.tier,6)
assert.equal(last.total,9)
last.members.slice(2).forEach(m=>m.dead=true)
tick(1260)
last.members[1].dead=true
tick(2400)
tick(2460)
assert(!last.members[0].potionEffects.lit)
tick(3600)
assert(last.members[0].potionEffects.lit)
player.getDistanceSq=()=>97*97
tick(3605)
assert.equal(last.bar.players.size,0)
delete tag.dr_tier
delete tag.dr_tier_start
tag.dr_global_risk=342
ctx.global.drShot(player)
const legacy=ctx.drProgress(server)
assert.deepEqual([legacy.tier,legacy.progress,legacy.limit],[3,43,250])
console.log('Spawn cap, timer reset, range and legacy save passed')
const suppliers={}, cooldowns=new Map(), sounds=[]
player.getCooldowns=()=>({
  isOnCooldown:item=>cooldowns.has(item),
  addCooldown:(item,ticks)=>cooldowns.set(item,ticks)
})
player.blockPosition=()=>123
player.displayClientMessage=noop
level.playSound=(...args)=>sounds.push(args)
shop()
const priorItem=received
const ammoMenu=player.containerMenu
for(const [index,name,amount,price] of [[1,'rifle',30,1],[3,'handgun',30,1],[5,'shotgun',12,1],[7,'sniper',12,2]]){
  let count=100-amount, mode='ok'
  const ammo={get:()=>count,getLimit:()=>100,set:(p,n)=>count=n,
    add(p,n){assert.equal(p,player);count+=mode==='partial'?1:mode==='fail'?0:n}}
  ammo['get(net.minecraft.world.entity.player.Player)']=ammo.get
  ammo['add(net.minecraft.world.entity.player.Player,int)']=ammo.add
  ammo['set(net.minecraft.world.entity.player.Player,int)']=ammo.set
  const supplier={getType:()=>ammo,getAmmoToAdd:()=>amount}
  suppliers['superbwarfare:'+name+'_ammo_box']=supplier
  const initial=ctx.global.drPoints(player), plays=sounds.length
  slots[index].click()
  slots[index].click()
  assert.equal(cooldowns.get(supplier),10)
  assert.equal(count,100)
  assert.equal(player.containerMenu,ammoMenu)
  assert.deepEqual(sounds[plays],[null,0,0,0,'bullet_supply','players',1,1])
  cooldowns.clear()
  count=101-amount
  slots[index].click()
  assert.equal(count,101-amount)
  count=0
  for(mode of ['fail','partial']) {
    slots[index].click()
    assert.equal(count,0)
  }
  assert.equal(ctx.global.drPoints(player),initial-price)
  assert.equal(sounds.length,plays+1)
  assert.equal(received,priorItem)
}
const funds=ctx.global.drPoints(player)
ctx.global.drPay(player,-funds)
slots[1].click()
assert.equal(sounds.length,4)
assert.equal(ctx.global.drPoints(player),0)
ctx.global.drPay(player,funds)
console.log('Four ammo types, cooldown, full capacity, failed and partial writes passed')
const first=target, notices=[]
player.tell=m=>notices.push(m)
server.players.push({tell:m=>notices.push(m),isFake:()=>true})
const ended=[]
ctx.global.drSupplyStationEnded=station=>{
  assert(station.isAlive())
  ended.push(station.uuid)
}
function reloadStation(){
  // Re-evaluate the real shop script with a fresh registry and the same entity NBT.
  const callbacks=[]
  const fresh=vm.createContext({
    Java:ctx.Java, global:{...ctx.global,drStations:{}}, Text:ctx.Text, Item:ctx.Item,
    ItemEvents:{entityInteracted:noop}, EntityEvents:{spawned:noop,death:noop},
    ServerEvents:{tick:f=>callbacks.push(f)}
  })
  vm.runInContext(fs.readFileSync('run/kubejs/server_scripts/ammo_supply_station.js','utf8'),fresh)
  callbacks.forEach(f=>f({server}))
}
for(const seconds of [60,30,15]){
  const previous=notices.length
  time=3600-seconds*20-1
  tick(3611)
  assert.equal(notices.length,previous)
  time++
  tick(3612)
  reloadStation()
  tick(3613)
  assert.equal(first.persistentData.dr_expires,3600)
  assert.equal(notices.length,previous+2)
  assert(notices.slice(previous).every(m=>m.includes('X 10，Z 15') && m.includes(seconds+' 秒')))
}
time=3400
tick(3613)
assert.equal(notices.length,6)
target=station('same-position')
shop()
assert(slots[26].item.name.includes('0/5 · 下次 1 击杀点'))
const replacement=target, menu=player.containerMenu
time=3599
tick(3614)
assert(first.isAlive())
time=3600
tick(3614)
assert(first.removed && replacement.isAlive())
assert.deepEqual(ended,['one'])
assert.equal(player.containerMenu,menu)
time=6999
const cash=ctx.global.drPoints(player)
slots[19].click()
shop()
time=7000
slots[1].click()
assert.equal(sounds.length,4)
slots[26].click()
tick(3616)
assert(replacement.removed)
reloadStation()
assert.deepEqual(ended,['one','same-position'])
assert.equal(player.containerMenu,player.inventoryMenu)
assert.equal(ctx.global.drPoints(player),cash)
assert.equal(replacement.persistentData.getInt('dr_refresh_count_p'),0)
console.log('Expiry, warning, station isolation and stale orders passed')
assert(ordinary.isAlive())
target=station('revoked')
shop()
target.tags.length=0
slots[26].click()
assert.equal(ctx.global.drPoints(player),cash)
tick(3617)
assert.equal(player.containerMenu,player.inventoryMenu)
time+=3700
tick(3618)
assert(target.isAlive() && ordinary.isAlive())
assert.equal(notices.length,6)
assert.deepEqual(ended,['one','same-position'])
delete ctx.global.drSupplyStationEnded
target=station('without-callback')
time+=3600
tick(3619)
assert(target.removed)
console.log('Untagged native interaction and tag revocation passed')
// Run the real radio landing path and inspect tags at insertion, before spawned fires.
const radioLevel={
  getTime:()=>time,getMaxBuildHeight:()=>320,getRandom:()=>({nextDouble:()=>0}),
  hasChunkAt:()=>true,players:[],playSound:noop,
  createEntity:type=>({type,tags:[],addTag(t){this.tags.push(t)},setPositionAndRotation:noop,
    setPos:noop,setSmokeColor:noop,setSmokeSeconds:noop}),
  addFreshEntity(entity){landed.push(entity);return true}
}
const landed=[]
let openRadio, supportApi, calls=0
const radio=vm.createContext({
  Java:{loadClass:id=>id.endsWith('.AirSupport')?supportApi:Mock},ItemEvents:{rightClicked:(id,f)=>openRadio=f},Text:{...ctx.Text,aqua:String},Item:ctx.Item,
  global:{drSite:()=>player,drClear:()=>true,drPoints:ctx.global.drPoints,drPay:ctx.global.drPay}
})
vm.runInContext(fs.readFileSync('run/kubejs/server_scripts/radio.js','utf8'),radio)
radio.drCall({...player,level:radioLevel,server:{...server,persistentData:{getLong:()=>0,putLong:noop}}})
assert.equal(landed[0].type,'dragonrise_reforge:ammo_supply_station')
assert.deepEqual(landed[0].tags,['dr_airdrop','dr_supply_shop'])
assert.deepEqual(landed[1].tags,[])
console.log('Radio landing tags passed')

const radioPlayer={...player,uuid:'radio-user',openChestGUI(title,rows,setup){
  assert.equal(rows,1)
  slots={}
  setup({getSlot(x,y){assert.equal(y,0);return slots[x]={setItem(item){this.item=item},setLeftClicked(cb){this.click=cb}}}})
}}
function orderSupport(){
  openRadio({player:radioPlayer,hand:{name:()=>'MAIN_HAND'},success:noop})
  assert(slots[2].click)
  assert(slots[6].item.name.includes('12 点 / 60 秒'))
  slots[6].click()
  slots[6].click()
}
orderSupport()
assert.equal(ctx.global.drPoints(radioPlayer),0)
ctx.global.drPay(radioPlayer,25)
orderSupport()
assert.equal(ctx.global.drPoints(radioPlayer),25)
supportApi={call:()=>null}
orderSupport()
assert.equal(ctx.global.drPoints(radioPlayer),25)
supportApi={call:(p,t)=>{assert.equal(p,radioPlayer);assert.equal(t,60);calls++;return {}}}
orderSupport()
assert.equal(calls,1)
assert.equal(ctx.global.drPoints(radioPlayer),13)
console.log('Radio support: unavailable, rejected, low funds and single charge passed')
