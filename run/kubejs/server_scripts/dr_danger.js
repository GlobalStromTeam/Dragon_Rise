const DR_RISK = 'dr_global_risk'
const DR_LIMITS = [50, 88, 125, 163, 200]
// 以 1/10 点每秒保存，20 刻累计 200 个单位为 1 点。兼容旧存档 0～199 的计时余量。
const DR_AUTO_TICKS=200
const DR_RATE='dr_raid_rate_tenths'
const DR_PAUSE='dr_raid_paused'
function drRaidPaused(server){return server.persistentData.getBoolean(DR_PAUSE)}
function drRaidRate(server){
  let tag=server.persistentData
  return tag.contains(DR_RATE)?Math.max(0,Math.min(DR_AUTO_TICKS,tag.getInt(DR_RATE))):1
}
const DR_TIMER = 'dr_danger_elapsed'
const DrOrders = Java.loadClass('com.redabysslucia.dragonrise_reforge.entities.BattleOrders')
const DrBoard = Java.loadClass('net.minecraft.world.scores.Scoreboard')
const DrCriteria = Java.loadClass('net.minecraft.world.scores.criteria.ObjectiveCriteria')
const DrObjectivePacket = Java.loadClass('net.minecraft.network.protocol.game.ClientboundSetObjectivePacket')
const drObjective = new DrBoard().addObjective('dr_risk', DrCriteria.DUMMY, Text.gold('危险等级'), DrCriteria.DUMMY.getDefaultRenderType())
// 仅在热重载时撤下本脚本曾向同一连接注册的私有目标，绝不清空其他侧栏。
const drPreviousView=global.drView||{}
global.drView={}
let drRetireSidebar=true

function drShots(server) {
  let tag = server.persistentData
  if (!tag.contains(DR_RISK)) {
    let highest = 0
    tag.getAllKeys().forEach(key => {
      if (String(key).startsWith('dr_risk_')) highest = Math.max(highest, tag.getInt(key))
    })
    tag.putInt(DR_RISK, highest)
  }
  return tag.getInt(DR_RISK)
}

// 兼容旧版累计数及分级存档。超出新上限时留到下一点触发，读档不补刷袭击。
function drProgress(server) {
  let tag = server.persistentData, shots = drShots(server)
  let legacyTier = Math.floor(shots / 100)
  let tier = tag.contains('dr_tier') ? tag.getInt('dr_tier') : legacyTier
  tier = Math.max(1, Math.min(tier, DR_LIMITS.length))
  let limit = DR_LIMITS[tier - 1]
  let start = tag.contains('dr_tier_start') ? tag.getInt('dr_tier_start') : legacyTier * 100
  let progress = Math.max(0, Math.min(shots - start, limit - 1))
  if (!tag.contains('dr_tier') || tag.getInt('dr_tier') !== tier) tag.putInt('dr_tier', tier)
  if (!tag.contains('dr_tier_start') || start !== shots - progress) tag.putInt('dr_tier_start', shots - progress)
  return { shots: shots, tier: tier, progress: progress, limit: limit }
}

// 管理员一次性指令：/scoreboard players set #level dr_admin 3
// dr_admin 使用原版服务端计分板，独立于下发给玩家的 dr_risk 侧栏。
function drAdminObjective(board) {
  return board.getObjective('dr_admin') || board.addObjective('dr_admin', DrCriteria.DUMMY,
    Text.gold('危险等级管理'), DrCriteria.DUMMY.getDefaultRenderType())
}

function drApplyAdmin(server) {
  let board = server.getScoreboard(), objective = drAdminObjective(board)
  if (!board.hasPlayerScore('#level', objective)) return false
  let tier = board.getOrCreatePlayerScore('#level', objective).getScore()
  board.resetPlayerScore('#level', objective)
  if (tier < 1 || tier > DR_LIMITS.length) {
    let error = '危险等级设置失败：' + tier + ' 超出范围，请输入 1 至 ' + DR_LIMITS.length + '。'
    console.warn('[Dragon Rise] ' + error)
    server.players.forEach(p => { if (p.hasPermissions(2)) p.tell(Text.red(error)) })
    return false
  }
  drSetTier(server,tier)
  return true
}
function drSetTier(server,tier){
  let tag = server.persistentData
  tag.putInt('dr_tier_start', drShots(server))
  tag.putInt('dr_tier', tier)
  tag.putInt(DR_TIMER, 0)
  console.info('[Dragon Rise] dr_admin set tier=' + tier + ', progress=0')
  server.players.forEach(p => {
    p.tell(Text.gold('管理员已将全服危险等级设为 ' + tier + ' 级，本级进度已清零。'))
  })
  return true
}

ServerEvents.loaded(e => { drAdminObjective(e.server.getScoreboard()) })
// 危险值全服共享，个人贡献点独立。
ServerEvents.tick(e => {
  if (!drApplyAdmin(e.server)) drTimeRisk(e.server)
  if(drRetireSidebar){
    drRetireSidebar=false
    e.server.players.forEach(p=>{
      let old=drPreviousView[String(p.uuid)]
      if(old&&old.connection===p.connection)p.connection.send(new DrObjectivePacket(drObjective,1))
    })
    Object.keys(drPreviousView).forEach(id=>{delete drPreviousView[id]})
  }
})

function drTimeRisk(server) {
  let tag = server.persistentData
  let rate=drRaidRate(server)
  if(!rate||global.drFinalTimed(server)||drRaidPaused(server)||global.drRoundBusy(server))return
  let elapsed = tag.getInt(DR_TIMER) + rate
  let active = false
  server.players.forEach(p => {
    if (!active && !p.isFake() && p.isAlive() && !p.hasDisconnected() && !p.isSpectator() && !p.isCreative()) active = true
  })
  if (!active) return
  tag.putInt(DR_TIMER,elapsed%DR_AUTO_TICKS)
  if (elapsed >= DR_AUTO_TICKS) drAdvance(server)
}

global.drHudRisk=server=>{
  let s=drProgress(server)
  return {tier:s.tier,progress:s.progress,limit:s.limit,top:s.tier===DR_LIMITS.length,paused:drRaidPaused(server)||global.drFinalTimed(server)}
}

global.drShot = player => {
  // 手持枪与车载武器共用此入口。待部署和作战中的所有袭击组都结束后，下一次击发才计分。
  if (drWaves.length>0||global.drRoundBusy(player.server)) return
  if (!player.isAlive() || player.isSpectator() || player.isFake()) return
  drAdvance(player.server)
}

// 与 dr_defense:internal/scan 使用同一口径。只在任务开场取一次人数，重试沿用原计划。
function drRealForce(server, armor) {
  let expected = armor ? 'dr_radio_blue' : 'dr_radio_red', count = 0
  server.players.forEach(p => {
    if (!p.isAlive() || p.isFake() || p.hasDisconnected() || p.isCreative() || p.isSpectator()) return
    let team = p.getTeam()
    if (!team || String(team.getName()) !== expected) return
    let dim = String(p.level.dimension)
    if (dim === 'minecraft:overworld' || dim === 'minecraft:the_nether' || dim === 'minecraft:the_end') count++
  })
  return count
}
// 持久化在现有 dr_admin，下发给防守函数的也是同一个分数。只增加有真人参加的编组。
const drExtraLimit=4
global.drForceExtra=server=>{
  let board=server.getScoreboard(),obj=drAdminObjective(board)
  if(!board.hasPlayerScore('#extra',obj))return 0
  let n=board.getOrCreatePlayerScore('#extra',obj).getScore()
  return n>=0&&n<=drExtraLimit?n:0
}
global.drForceSize=(server,armor)=>{
  let actual=drRealForce(server,armor)
  return actual?actual+global.drForceExtra(server):0
}
global.drForceInfo=server=>({red:drRealForce(server,false),blue:drRealForce(server,true),
  extra:global.drForceExtra(server),max:drExtraLimit})
global.drControlExtra=(actor,was,next)=>{
  if(!actor.hasPermissions(2)||next%1!==0||next<0||next>drExtraLimit||
     (next!==0&&Math.abs(next-was)!==1)||was!==global.drForceExtra(actor.server))return false
  let board=actor.server.getScoreboard()
  board.getOrCreatePlayerScore('#extra',drAdminObjective(board)).setScore(next)
  return true
}
function drRaidProtected(player) {
  return typeof global.drRescueBlocksTank === 'function' &&
    global.drRescueBlocksTank(player.level, player.getX(), player.getY(), player.getZ())
}
function drRaidSide(p) {
  if (!p.isAlive() || p.isRemoved() || p.isFake() || p.hasDisconnected() || p.isCreative() || p.isSpectator()) return ''
  let dim = String(p.level.dimension)
  if (dim !== 'minecraft:overworld' && dim !== 'minecraft:the_nether' && dim !== 'minecraft:the_end') return ''
  let team = p.getTeam(), name = team ? String(team.getName()) : ''
  return name === 'dr_radio_red' ? 'red' : name === 'dr_radio_blue' ? 'blue' : ''
}

// 同一次进度满只取一次名单。各组独立下达 attack 命令，不在选址重试时重新配对。
function drRaidPlan(server) {
  let red = [], blue = [], seen = new Set()
  server.players.forEach(p => {
    let side = drRaidSide(p)
    if (!side || server.getPlayerList().getPlayer(p.uuid) !== p || seen.has(String(p.uuid))) return
    seen.add(String(p.uuid))
    let group = {target:p, side:side, infantry:side === 'blue' ? 4 : 12, tanksLeft:0}
    if (side === 'blue') {
      if (!drRaidProtected(p)) group.tanksLeft = 2
      blue.push(group)
    } else red.push(group)
  })
  // 轮换配对起点，奇数时落单者也会轮替。每对至多一辆，在本对内优先选未受保护的一方。
  red.sort((a,b) => String(a.target.uuid).localeCompare(String(b.target.uuid)))
  if (red.length >= 2) {
    let start = server.persistentData.getInt('dr_raid_red_turn') % red.length
    for (let i = 0; i + 1 < red.length; i += 2) {
      let a = red[(start+i) % red.length], b = red[(start+i+1) % red.length]
      if (!drRaidProtected(a.target)) a.tanksLeft = 1
      else if (!drRaidProtected(b.target)) b.tanksLeft = 1
    }
    server.persistentData.putInt('dr_raid_red_turn', (start+1) % red.length)
  }
  // 虚拟人数只增加原编组的待生成配额，绝不创建虚拟玩家、目标或额外奖励组。
  let extra=global.drForceExtra(server)
  if(extra>0){
    let offset=server.persistentData.getInt('dr_raid_extra_turn')>>>0
    for(let i=0;i<extra;i++){
      if(red.length)red[(offset+i)%red.length].infantry+=12
      if(blue.length){
        let group=blue[(offset+i)%blue.length]
        group.infantry+=4
        if(!drRaidProtected(group.target))group.tanksLeft+=2
      }
    }
    let eligible=red.filter(g=>!drRaidProtected(g.target))
    let add=Math.floor((red.length+extra)/2)-Math.floor(red.length/2)
    for(let i=0;i<add && eligible.length;i++)eligible[(offset+i)%eligible.length].tanksLeft++
    if(red.length||blue.length)server.persistentData.putInt('dr_raid_extra_turn',(offset+1)%1000000)
  }
  return red.concat(blue)
}

function drAdvance(server) {
  if(global.drFinalTimed(server)||drRaidPaused(server))return
  let state = drProgress(server), tag = server.persistentData
  let due = state.progress + 1 >= state.limit
  let plan = due ? drRaidPlan(server) : null
  if (due && !plan.length) return
  tag.putInt(DR_RISK, state.shots + 1)
  if (!due) return
  let tier = Math.min(state.tier + 1, DR_LIMITS.length)
  tag.putInt('dr_tier', tier)
  tag.putInt('dr_tier_start', state.shots + 1)
  let message = tier > state.tier ? '全服危险等级升至 ' + tier + ' 级' : '全服危险等级已满，再次遭遇袭击'
  let batch=drStartRaid(server,plan,tier,message,true)
  if(global.dcSay)global.dcSay(server,tier===state.tier?'raid':['','','alert','middle','high','maximum'][tier],null,0,()=>!batch.stopped)
}

// 手动袭击复用当前编组、救援保护、轮换、波次和清理。保留自然升档进度。
global.drControlRaid=actor=>{
  if(!actor.hasPermissions(2)||drRaidPaused(actor.server)||global.drRoundBusy(actor.server))return 0
  let server=actor.server,plan=drRaidPlan(server)
  if(!plan.length)return 0
  drStartRaid(server,plan,drProgress(server).tier,'管理员触发危险值袭击')
  return plan.length
}
const DR_RAID_PREP=20*20
function drStartRaid(server,plan,tier,message,natural) {
  if(drRaidPaused(server)||!plan.length)return null
  if(natural&&global.simRaid)global.simRaid(server,plan)
  let names = plan.map(g => g.target.username).join('、')
  server.players.forEach(p => p.tell(Text.red(message + '，袭击目标：' + names+'。准备 20 秒后敌军开始部署。')))
  let batch = {natural:!!natural,remaining:plan.length, total:0, targets:{}}
  batch.bombers=global.drBomberPlan(plan,server.overworld().getRandom())
  plan.forEach((wave,i) => {
    let p = wave.target
    batch.targets[String(p.uuid)] = true
    wave.raidId = String(DrRaidUUID.randomUUID())
    wave.batch = batch
    wave.tier = tier
    wave.level = p.level
    wave.x = p.getX()
    wave.y = p.getY()
    wave.z = p.getZ()
    wave.title = '袭击 ' + tier + ' · ' + p.username
    wave.bar = new DrBar(Text.red(wave.title), DrColor.RED, DrOverlay.PROGRESS)
    wave.members = []
    wave.total = 0
    wave.spawned = 0
    wave.retry = 0
    wave.last = server.tickCount
    wave.assembling = true
    // 登记即属于正在进行的袭击，准备期同样不计算开枪加点。
    wave.preparing=true
    wave.prepTick=server.tickCount
    wave.nextSpawn=server.tickCount+DR_RAID_PREP
    drWaves.push(wave)
  })
  // 语音和音乐按整次袭击触发，不按人数反复播放。
  if (global.drDangerVoice) {
    try {
      global.drDangerVoice(plan[0],true)
      batch.musicKey = plan[0].musicKey
    } catch (err) { console.error('[DR voice] raid start '+err) }
  }
  return batch
}

function drRaidValid(server,wave) {
  let p = wave.target
  return p.level === wave.level && server.getPlayerList().getPlayer(p.uuid) === p && drRaidSide(p) === wave.side
}

function drRaidPreparing(wave,now,paused){
  // 截止时间随暂停顺延。直接沿用热重载保留的波次，不创建额外延时回调。
  if(!wave.preparing)return false
  if(paused)wave.nextSpawn+=Math.max(0,now-wave.prepTick)
  wave.prepTick=now
  let ticks=wave.nextSpawn-now
  if(ticks<=0&&!paused){
    wave.preparing=false
    wave.bar.removeAllPlayers()
    return false
  }
  let seconds=Math.max(1,Math.ceil(ticks/20))
  if(seconds!==wave.prepSeconds||paused!==wave.prepPaused){
    wave.prepSeconds=seconds
    wave.prepPaused=paused
    wave.bar.setName(Text.gold(wave.title+(paused?' · 准备已暂停 · ':' · 准备 · ')+seconds+' 秒'))
    wave.bar.setProgress(Math.max(0,Math.min(1,ticks/DR_RAID_PREP)))
  }
  return true
}
function drRaidBombers(wave){
  let p=wave.target,l=wave.level
  while(wave.bombersLeft>0){
    let pos=global.drRaidRing(p,wave,false,8)
    if(!pos)break
    let n=l.createEntity(global.drBomberType)
    n.setPositionAndRotation(pos.getX()+0.5,pos.getY(),pos.getZ()+0.5,0,0)
    n.setOnGround(true)
    n.addTag('dr_danger_raid')
    n.setPersistenceRequired()
    if(!l.addFreshEntity(n))break
    if(!DrOrders.issue(n,'attack',p,null,0)){
      n.discard()
      break
    }
    wave.bombersLeft--
    if(!wave.bomberIds)wave.bomberIds={}
    wave.bomberIds[String(n.uuid)]=true
    drJoin(wave,n)
    global.drBomberApproach(n,p.x,p.y,p.z)
  }
  // 额外兵力不能无限延长部署。普通兵仍在部署时继续借用原重试节奏。
  if(wave.bombersLeft>0&&wave.spawned===wave.infantry&&!wave.tanksLeft){
    wave.bomberRetries=(wave.bomberRetries||0)+1
    if(wave.bomberRetries>=5)wave.bombersLeft=0
  }
}
function drRaidBomberTick(wave,alive,left,paused,now){
  if(!wave.bomberIds||!wave.target||paused)return false
  let p=wave.target,only=!wave.assembling&&left>0
  for(let v of alive){
    if(!wave.bomberIds[String(v.uuid)]){only=false;continue}
    if(now%20===0)global.drBomberApproach(v,p.x,p.y,p.z)
  }
  if(only)for(let id of Object.keys(wave.unloaded))if(!wave.bomberIds[id])only=false
  // 仅余追加兵且整整一分钟没有减员（包括离开模拟区）时撤回，不能替普通敌军结算。
  wave.bomberWait=only&&left===wave.shown?(wave.bomberWait||0)+5:0
  return wave.bomberWait>=DR_STALL_TICKS
}
function drRaid(wave, now) {
  if(wave.closed||wave.stopped||wave.preparing||drRaidPaused(wave.target.server))return
  let player = wave.target, level = wave.level
  // 目标可能在寻找地面的重试间隙进入救援区。一次取消所有未生成的坦克，后续只重试步兵。
  if (wave.tanksLeft > 0 && drRaidProtected(player)) wave.tanksLeft = 0
  if (wave.tanksLeft > 0) {
    let pos = global.drRaidRing(player,wave,true,18)
    if (pos) {
      let tank = level.createEntity('dragonrise_reforge:t55a')
      tank.setPositionAndRotation(pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, 0, 0)
      tank.addTag('dr_danger_raid')
      let ready = level.addFreshEntity(tank) && DrOrders.crew(tank, false)
      let crew = []
      tank.getPassengers().forEach(npc => crew.push(npc))
      if (ready && crew.length === 2 && crew.every(npc => DrOrders.issue(npc,'attack',player,null,0))) {
        drRaidBind(wave,tank)
        crew.forEach(npc => drJoin(wave,npc))
        wave.tanksLeft--
      } else {
        crew.forEach(npc => npc.discard())
        tank.discard()
      }
    }
  }
  for (let n = 0; n < 3 && wave.spawned < wave.infantry; n++) {
    let pos = global.drRaidRing(player,wave,false,8)
    if (!pos) break
    let mob = level.createEntity('dragonrise_reforge:' + (wave.spawned % (wave.side==='blue'?4:12) === 2 ? 'terrorist_sniper' : 'terrorist'))
    mob.setPositionAndRotation(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0)
    mob.addTag('dr_danger_raid')
    if (!level.addFreshEntity(mob)) continue
    if (!DrOrders.issue(mob,'attack',player,null,0)) {
      mob.discard()
      continue
    }
    drJoin(wave,mob)
    wave.spawned++
  }
  if(wave.bombersLeft>0)drRaidBombers(wave)
  wave.assembling = wave.spawned < wave.infantry || wave.tanksLeft > 0 || wave.bombersLeft>0
  if (!wave.assembling) return
  if (wave.retry === 5) player.tell(Text.yellow('正在等待约 80 格外的安全袭击位置，请确保外围区块可以模拟。'))
  wave.nextSpawn = now + (wave.retry < 5 ? 10 : 40)
  wave.retry++
}

const DrBar = Java.loadClass('net.minecraft.server.level.ServerBossEvent')
const DrColor = Java.loadClass('net.minecraft.world.BossEvent$BossBarColor')
const DrOverlay = Java.loadClass('net.minecraft.world.BossEvent$BossBarOverlay')
const DR_STALL_TICKS = 60 * 20
const DR_RADIUS = 96
const DrRaidUUID = Java.loadClass('java.util.UUID')
if (!global.drWaves) global.drWaves = []
const drWaves = global.drWaves
// 袭击没有布点实体。保留原有人员进度，车体和乘员另外按波次登记，供清场和区块回载核对。
const drRaidLoaded = {}
let drRaidScan = true
function drRaidBind(wave,v) {
  if (!wave.raidId) wave.raidId=String(DrRaidUUID.randomUUID())
  if (!v.getTags().contains('dr_danger_raid')) v.addTag('dr_danger_crew')
  v.persistentData.putString('dr_raid_id',wave.raidId)
  drRaidLoaded[String(v.uuid)]=v
}
function drRaidTrack(v) {
  let tags=v.getTags()
  if (!tags.contains('dr_danger_raid') && !tags.contains('dr_danger_crew')) return
  let key=String(v.persistentData.getString('dr_raid_id'))
  if (!/^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/.test(key)) return
  if (!/^dragonrise_reforge:(t55a|terrorist(_driver|_sniper|_bomber)?)$/.test(String(v.type))) return
  let id=String(v.uuid)
  drRaidLoaded[id]=v
  if (String(v.type)==='dragonrise_reforge:t55a') return
  let wave=drWaves.find(w=>w.raidId===key && w.level===v.level)
  if (!wave) return
  if (wave.unloaded) delete wave.unloaded[id]
  let index=wave.members.findIndex(n=>String(n.uuid)===id)
  if (index<0) wave.members.push(v)
  else wave.members[index]=v
}
EntityEvents.spawned(e=>drRaidTrack(e.entity))
function drRaidSweep(only) {
  let active={}
  drWaves.forEach(w=>{active[w.raidId]=w.level})
  Object.keys(drRaidLoaded).forEach(id=>{
    let v=drRaidLoaded[id]
    if (v.isRemoved()) {delete drRaidLoaded[id]; return}
    let key=String(v.persistentData.getString('dr_raid_id'))
    if ((only&&!only[key])||active[key] === v.level) return
    delete drRaidLoaded[id]
    let tags=v.getTags(),type=String(v.type)
    if (!key || (!tags.contains('dr_danger_raid') && !tags.contains('dr_danger_crew')) ||
        tags.contains('dr_lm_unit') || tags.contains('dr_def_owned') || tags.contains('drc_unit') || tags.contains('drr_unit') ||
        tags.contains('dr_patrol') || tags.contains('dr_un_patrol') || tags.contains('dr_s75_enemy')) return
    if (type==='dragonrise_reforge:t55a') {
      let keep=v.persistentData.getBoolean('dr_tank_captured') ||
        v.getForgePersistentData().getBoolean('dr_tank_captured')
      v.getPassengers().forEach(p=>{if(p.isPlayer()) keep=true})
      // 残骸仍由 SBW 生成战利品，缴获车只解除任务归属。
      if (keep || v.isWreck() || v.getHealth()<=0) {
        v.removeTag('dr_danger_raid')
        v.persistentData.remove('dr_raid_id')
        return
      }
    } else if (!v.isAlive() || !/^dragonrise_reforge:terrorist(_driver|_sniper|_bomber)?$/.test(type)) return
    v.discard()
  })
}

function drJoin(wave, npc) {
  drRaidBind(wave,npc)
  wave.members.push(npc)
  wave.total++
  wave.batch.total++
  if(wave.batch.natural&&wave.batch.total===1&&global.dcSay)
    global.dcSay(wave.level.getServer(),'incoming',null,100,()=>wave.batch.remaining>0)
  wave.last = wave.target.server.tickCount
}

function drRaidClose(wave,i,cancelled) {
  if(wave.closed||drWaves[i]!==wave)return
  wave.closed = true
  wave.assembling = false
  wave.bar.removeAllPlayers()
  drWaves.splice(i,1)
  if (wave.batch) {
    if(!cancelled && wave.total>0)wave.batch.cleared=true
    wave.batch.remaining--
    if (wave.batch.remaining > 0) return
    wave.musicKey = wave.batch.musicKey
    wave.total = wave.batch.total
    if(!wave.batch.stopped&&wave.batch.natural&&wave.batch.cleared&&wave.tier>=4&&global.dcSay)
      global.dcSay(wave.level.getServer(),'repelled',null,85)
  }
  if(wave.stopped||(wave.batch&&wave.batch.stopped)){
    // 音频模块将零兵力结束视为取消，仅停止本批次的曲目。
    wave.total=0
    if(global.drDangerVoice){
      try{global.drDangerVoice(wave,false)}catch(err){console.error('[DR voice] raid cancel '+err)}
    }
    return
  }
  // 只在整批最后一组结束时结算。全员离线、失效或未生成敌人的取消不计通关。
  if((wave.batch?wave.batch.cleared:!cancelled && wave.total>0)&&global.drRaidRevive)
    global.drRaidRevive(wave.level.getServer())
  if (global.drDangerVoice) {
    try { global.drDangerVoice(wave,false) } catch (err) { console.error('[DR voice] raid end '+err) }
  }
}

ServerEvents.tick(e => {
  let now = e.server.tickCount
  let refresh = now % 5 === 0
  let sweep = refresh || drRaidScan
  drRaidIndex(e.server)
  let paused=drRaidPaused(e.server)||global.drRoundBusy(e.server)
  for (let i = drWaves.length - 1; i >= 0; i--) {
    let wave = drWaves[i], bar = wave.bar
    // 新波次只由本处推进，/reload 保留已完成数和下一次尝试时间，离线后不把余额转给别人。
    if (wave.target) {
      if (!drRaidValid(e.server,wave)) {
        drRaidClose(wave,i,true)
        sweep = true
        continue
      }
      if(drRaidPreparing(wave,now,paused)){
        if(refresh||now===wave.last)drRaidViewers(e.server,wave)
        continue
      }
      if (!paused && wave.assembling && now >= wave.nextSpawn) drRaid(wave,now)
    }
    if (!refresh) continue
    // 热重载前的旧波次仍用原有延迟回调。
    if (!paused && !wave.target && wave.assembling && now-(wave.pendingSince===undefined?wave.last:wave.pendingSince)>DR_STALL_TICKS)
      wave.assembling=false
    if (!wave.unloaded) wave.unloaded={}
    let alive = wave.members.filter(npc => {
      if (npc.isAlive() && npc.level === wave.level) return true
      let reason=npc.getRemovalReason()
      if (reason && !reason.shouldDestroy() && String(reason.name())!=='CHANGED_DIMENSION'
          && String(npc.persistentData.getString('dr_raid_id'))===wave.raidId)
        wave.unloaded[String(npc.uuid)]=true
      return false
    })
    let left = alive.length+Object.keys(wave.unloaded).length
    if(drRaidBomberTick(wave,alive,left,paused,now)){
      drRaidClose(wave,i)
      sweep=true
      continue
    }
    if (left !== wave.shown) wave.last = now
    wave.members = alive
    if (left !== wave.shown || wave.total !== wave.shownTotal) {
      wave.shownTotal = wave.total
      bar.setProgress(wave.total ? left / wave.total : 0)
      bar.setName(Text.red((wave.title || '袭击 ' + wave.tier) + '  ·  剩余 ' + left + '/' + wave.total))
      wave.shown = left
    }
    if (!left) {
      if (wave.assembling) bar.removeAllPlayers()
      else drRaidClose(wave,i)
      continue
    }
    drRaidViewers(e.server,wave)
    if (left * 4 <= wave.total && now - wave.last >= DR_STALL_TICKS && now % 20 === 0) {
      // 短时续亮，进度变化或袭击结束后自然熄灭，不覆盖其他来源的长期发光。
      alive.forEach(npc => npc.potionEffects.add('minecraft:glowing', 25, 0, true, false))
    }
  }
  if (sweep) drRaidSweep()
})


function drRaidViewers(server,wave){
  let bar=wave.bar
  let nearby = p => p.level === wave.level && (wave.batch && wave.batch.targets[String(p.uuid)]
    ? p === wave.target : p.getDistanceSq(wave.x, wave.y, wave.z) <= DR_RADIUS * DR_RADIUS)
  let leaving = []
  bar.getPlayers().forEach(p => {
    if (p.hasDisconnected() || !nearby(p)) leaving.push(p)
  })
  leaving.forEach(p => bar.removePlayer(p))
  server.players.forEach(p => {
    if (!p.isFake() && nearby(p)) bar.addPlayer(p)
  })
}

function drRaidIndex(server){
  if (drRaidScan) {
    drRaidScan=false
    // /reload 沿用原有波次。仅接管仍在内存名单中的旧乘组和其任务车。
    drWaves.forEach(w=>{
      if (w.raidId) return
      w.members.forEach(n=>{
        if (n.isRemoved()) return
        drRaidBind(w,n)
        let v=n.getVehicle()
        if (v && String(v.type)==='dragonrise_reforge:t55a' && v.getTags().contains('dr_danger_raid')) drRaidBind(w,v)
      })
    })
    server.getEntities().forEach(drRaidTrack)
  }
}

// 调整只接受服务端白名单。沿用 #level 命令的换级规则，保留总计数并重置本级进度。
global.drRaidInfo=server=>{
  let s=drProgress(server),batches=new Set(),pending=0
  drWaves.forEach(w=>{
    batches.add(w.batch||w)
    if(w.assembling)pending++
  })
  return {tier:s.tier,max:DR_LIMITS.length,progress:s.progress,limit:s.limit,
    rate:drRaidRate(server)/10,paused:drRaidPaused(server),batches:batches.size,groups:drWaves.length,pending:pending}
}
global.drManageRaid=(actor,op)=>{
  if(!actor||!actor.hasPermissions(2)||!actor.isAlive()||actor.isFake()||actor.hasDisconnected()||
     actor.server.getPlayerList().getPlayer(actor.uuid)!==actor)return false
  let server=actor.server,tag=server.persistentData
  if(op==='pause'||op==='resume'){
    let pause=op==='pause'
    if(pause===drRaidPaused(server))return pause?'袭击已经暂停。':'袭击已经运行。'
    tag.putBoolean(DR_PAUSE,pause)
    server.players.forEach(p=>p.tell(Text.gold(pause?'危险值袭击已暂停，已入场敌人仍会战斗。':'危险值袭击已恢复。')))
    return pause?'已暂停，原有进度保留。':'已恢复，继续原有进度。'
  }
  if(op==='end')return drRaidEnd(server)
  if(op==='up'||op==='down'){
    let s=drProgress(server),next=s.tier+(op==='up'?1:-1)
    if(next<1||next>DR_LIMITS.length)return '已到等级边界，进度不变。'
    drSetTier(server,next)
    return '袭击等级已调至 '+next+' 级，本级进度归零。'
  }
  let delta={minusOne:-10,minusTenth:-1,plusTenth:1,plusOne:10}[op]
  if(op!=='default'&&typeof delta!=='number')return false
  let next=op==='default'?1:Math.max(0,Math.min(DR_AUTO_TICKS,drRaidRate(server)+delta))
  tag.putInt(DR_RATE,next)
  return '自然增长已设为 '+(next/10)+' 点/秒'+(next===0?'，仅在未暂停且无袭击时开枪加点。':'。')
}

// 仅终止当前危险值袭击。先让所有相关批次失效，再关闭进度条及对应音乐。
// 主动终止不算击退，不能触发按波复活、胜利播报或任何战果。
function drRaidEnd(server){
  if(!drWaves.length)return '当前没有危险值袭击。'
  drRaidIndex(server)
  let ids={},batches=new Set()
  drWaves.forEach(w=>{
    if(w.raidId)ids[w.raidId]=true
    batches.add(w.batch||w)
    if(w.batch)w.batch.stopped=true
    w.stopped=true
    w.assembling=false
    w.members=[]
  })
  for(let i=drWaves.length-1;i>=0;i--)drRaidClose(drWaves[i],i,true)
  drRaidSweep(ids)
  return '已结束 '+batches.size+' 批危险值袭击，未触发击退结算，进度保留。'
}

global.drRoundDangerReset=server=>{
  drRaidEnd(server)
  let d=server.persistentData
  for(let k of [DR_RISK,'dr_tier_start',DR_TIMER,'dr_raid_red_turn','dr_raid_extra_turn'])d.putInt(k,0)
  d.putInt('dr_tier',1)
  for(let k of ['stage','deaths','last','prev','skip','until','next','decay','low'])d.remove('sim_'+k)
}
