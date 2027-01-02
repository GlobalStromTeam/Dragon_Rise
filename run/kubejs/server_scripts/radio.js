// 便携电台。计时使用存档游戏刻。蓝队地面载具个人直呼，AC-130 红蓝联合投票，其余支援保留全服投票。
const DrSmoke = Java.loadClass('com.redabysslucia.dragonrise_reforge.client.particle.SignalSmokeOption')
const drOrange = new DrSmoke(1, 0.36, 0.04)
const DrWords = Java.loadClass('com.mojang.brigadier.arguments.StringArgumentType')
const DrRadioUUID = Java.loadClass('java.util.UUID')
const DR_APPROACH = 60
const DR_FALL = 56
const drRadioKinds = {
  air: {label:'AC-130 空中支援', vehicle:'superbwarfare:ac_130h', duration:120, cooldown:240, price:30},
  supply: {label:'补给站空投', duration:60, cooldown:120, price:30},
  rescue: {label:'UN ZSL92 救援车', cooldown:360, price:50}
}
global.drRadioSupplyTicks=()=>drRadioKinds.supply.duration*20
let drBallot = null
let drFlights = {}
let drRestore = true

function drNow(server) { return server.overworld().getTime() }
function drAnnounce(server, msg) { server.players.forEach(p => p.tell(Text.gold(msg))) }
function drKey(type, owner) { return 'dr_radio_' + type + '_' + owner }

// 保留每架飞机原有的申请人键，供炮击语音和提前离场核验。全服只取一份可用时间。
// 首次读取时也纳入离线玩家的旧记录。免费结束取最晚值，付费只占用正在执行的时段。
const drAirEpoch=String(DrRadioUUID.randomUUID())
global.drAirRadioEpoch=drAirEpoch
let drAirServer=null,drAirKeys={}
function drAirWindow(server) {
  let data=server.persistentData,now=drNow(server),cool=drRadioKinds.air.cooldown*20
  if(drAirServer!==server){
    drAirServer=server
    drAirKeys={}
    data.getAllKeys().forEach(raw=>{
      let k=String(raw)
      if(k.startsWith('dr_radio_air_') && (k.endsWith('_end')||k.endsWith('_pending')))
        drAirKeys[k.slice(0,k.lastIndexOf('_'))]=true
    })
  }
  let end=0,busy=0,hasFree=false
  Object.keys(drAirKeys).forEach(key=>{
    let until=data.getLong(key+'_end'),pending=data.getLong(key+'_pending')
    let free=!key.startsWith('dr_radio_air_paid_') && data.contains(key+'_end') && until+cool>now
    if(free){end=Math.max(end,until);hasFree=true}
    busy=Math.max(busy,until,pending)
    if(!free && until<=now && pending<=now)delete drAirKeys[key]
  })
  return {end:end,busy:busy,hasFree:hasFree}
}
// 联合投票通过后仅保存原申请和到达刻。全服一个在途订单，热重载继续，不使用延时回调。
const drAirInboundKey='dr_radio_ac130_inbound'
const drAirTravel=200
let drAirDispatching=false
function drAirInbound(server){
  let d=server.persistentData
  if(!d.contains(drAirInboundKey))return null
  try{
    let rec=JSON.parse(String(d.getString(drAirInboundKey)))
    if(rec&&rec.id&&rec.owner&&typeof rec.due==='number'&&isFinite(rec.due))return rec
  }catch(err){console.error('[DR air] invalid inbound '+err)}
  d.remove(drAirInboundKey)
  return null
}
function drAirQueue(o){
  if(drAirDispatching||drAirInbound(o.server)||!drRadioAvailable(o.player)||!drAirVoter(o.player)||
     global.drRoundBusy(o.server)||o.server.persistentData.getBoolean('dr_lm_failed'))return false
  let rec={id:o.id,owner:o.owner,name:o.name,side:o.side,early:o.early,end:o.end,price:o.price,
    x:o.getX(),y:o.getY(),z:o.getZ(),dim:String(o.level.dimension),due:drNow(o.server)+drAirTravel}
  o.server.persistentData.putString(drAirInboundKey,JSON.stringify(rec))
  return true
}
function drAirCancel(server,reason){
  if(drAirDispatching||!server.persistentData.contains(drAirInboundKey))return
  server.persistentData.remove(drAirInboundKey)
  drRadioReport({server:server,type:'air'},'AC-130 请求已取消，'+reason+'。未扣费，未新增冷却。')
}
function drAirAdvance(server,now,checkOnly){
  if(drAirDispatching||String(global.drAirRadioEpoch)!==drAirEpoch)return
  let rec=drAirInbound(server)
  if(!rec)return
  if(global.drRoundBusy(server)||server.persistentData.getBoolean('dr_lm_failed'))return drAirCancel(server,'本局已结束')
  let p=server.getPlayerList().getPlayer(DrRadioUUID.fromString(rec.owner))
  if(!p||!drAirVoter(p)||!drRadioAvailable(p)||drRadioSide(p)!==rec.side)
    return drAirCancel(server,'申请人已离线、阵亡或离队')
  let window=drAirWindow(server),free=drKey('air',rec.owner)
  let o={id:rec.id,type:'air',server:server,player:p,owner:rec.owner,side:rec.side,name:rec.name,
    kind:drRadioKinds.air,early:rec.early,price:rec.price,end:rec.end,free:free,
    key:rec.early?drKey('air','paid_'+rec.owner):free,getX:()=>rec.x,getY:()=>rec.y,getZ:()=>rec.z}
  if(window.busy>now||window.end!==rec.end||!drPaidValid(o))return drAirCancel(server,'冷却、权限或余额发生变化')
  if(checkOnly||now<rec.due)return
  server.getAllLevels().forEach(l=>{if(String(l.dimension)===rec.dim)o.level=l})
  if(!o.level)return drAirCancel(server,'原支援维度不可用')
  // 在调用模组之前消费唯一订单；生成、装填及扣费期间保留同步重入锁。
  drAirDispatching=true
  server.persistentData.remove(drAirInboundKey)
  let ok=false
  try{ok=drLaunch(o)}
  catch(err){console.error('[DR air] launch failed '+err)}
  finally{drAirDispatching=false}
  if(!ok)return drRadioReport(o,'AC-130 无法进场，请检查空域。未扣费，未新增冷却。')
  drRadioReport(o,'AC-130 已抵达，支援 '+o.kind.duration+' 秒。'+(o.paid?'已扣申请人 '+o.price+' 贡献点。':''))
  if(global.drRadioVoice)try{global.drRadioVoice(o,'arrival')}catch(err){console.error('[DR voice] air '+err)}
}
function drAirVoter(p) {
  let side=drRadioSide(p)
  return (side==='red'||side==='blue')&&!p.isFake()&&!p.hasDisconnected()&&!p.isRemoved()&&
    p.server.getPlayerList().getPlayer(p.uuid)===p
}
function drRadioReport(order,msg) {
  if(order.type!=='air')return drAnnounce(order.server,msg)
  order.server.players.forEach(p=>{if(drAirVoter(p))p.tell(Text.gold(msg))})
}
// 联合名单锁定在开票时。中途离开红蓝阵营或离线会撤下该票和名额，红蓝互换不能重复投。
function drAirRecount(order) {
  let online={},yes=0,no=0,count=0,owner=null
  order.server.players.forEach(p=>{
    let id=String(p.uuid)
    if(order.votes[id]===undefined||!drAirVoter(p))return
    online[id]=order.votes[id]
    if(id===order.owner)owner=p
    count++
    if(online[id]===1)yes++
    if(online[id]===-1)no++
  })
  order.votes=online
  order.count=count
  order.yes=yes
  order.no=no
  return !!owner && drRadioSide(owner)===order.side
}
// 免费计时沿用原存档键。付费任务有独立的 pending/entity/end，只检查执行中状态，不启动新冷却。
function drSupportOffer(player,type) {
  let server=player.server, owner=String(player.uuid)
  let data=server.persistentData, now=drNow(server), kind=drRadioKinds[type]
  let free=drKey(type,owner), extra=drKey(type,'paid_'+owner)
  if(type==='air'){
    let pending=drAirInbound(server)
    let window=drAirWindow(server),remaining=Math.ceil((window.busy-now)/20)
    let left=window.hasFree&&window.end<=now?Math.max(0,Math.ceil((window.end+kind.cooldown*20-now)/20)):0
    let early=left>0
    return {early:early,price:early?global.drCost(player,kind.price):0,key:early?extra:free,free:free,end:window.end,left:left,
      blocked:drAirDispatching?'正在入场':pending?'正在飞往目标 · '+Math.max(0,Math.ceil((pending.due-now)/20))+' 秒后抵达':remaining>0?'全服执行中 · 剩余 '+remaining+' 秒':''}
  }
  let end=data.getLong(free+'_end'), ready=end+kind.cooldown*20
  let active=end>now, pending=data.getLong(free+'_pending')>now || data.getLong(extra+'_pending')>now
  let blocked=pending ? '补给机正在飞往落点' : active || data.getLong(extra+'_end')>now ? '正在执行中' : ''
  let left=data.contains(free+'_end') && !active ? Math.max(0,Math.ceil((ready-now)/20)) : 0
  // 冷却期的呼叫仍使用独立提前呼叫记录，不能重置免费时钟。
  let early=left>0, price=early ? global.drCost(player,kind.price) : 0
  return {early:early,price:price,key:early ? extra : free,free:free,end:end,left:left,blocked:blocked}
}
function drPaidValid(order) {
  if (!order.early) return true
  let p=order.player, data=order.server.persistentData, now=drNow(order.server)
  return order.server.getPlayerList().getPlayer(p.uuid)===p && drRadioAvailable(p) && !p.isRemoved() &&
    drRadioSide(p)===order.side && (order.type==='air'?drAirWindow(order.server).end:data.getLong(order.free+'_end'))===order.end &&
    now>=order.end && now<order.end+order.kind.cooldown*20 &&
    global.drCost(p,order.kind.price)===order.price && (!order.price || global.drPoints(p)>=order.price)
}
function drPaySupport(order) {
  if (!order.early) return
  if (order.paid || !drPaidValid(order)) throw Error('申请状态已变化')
  if (!order.price) return
  let player=order.player, before=global.drPoints(player)
  try {
    if (global.drPay(player,-order.price)!==before-order.price) throw Error('贡献点扣除失败')
    order.paid=true
  } catch (err) {
    global.drRefund(player,before,order.price)
    throw err
  }
}
function drStarted(entity,order) {
  let data=order.server.persistentData
  // 所有可失败的入场步骤完成后才结算。收费失败要清掉的也只有本次付费任务的数据。
  entity.persistentData.putString('dr_radio_key',order.key)
  data.putString(order.key+'_entity',String(entity.uuid))
  data.putLong(order.key+'_end',drNow(order.server)+order.kind.duration*20)
  data.remove(order.key+'_pending')
  if(order.type==='air')drAirKeys[order.key]=true
  try { drPaySupport(order) }
  catch (err) {
    data.remove(order.key+'_entity')
    data.remove(order.key+'_end')
    entity.persistentData.remove('dr_radio_key')
    throw err
  }
}
function drEnded(entity) {
  let key = String(entity.persistentData.getString('dr_radio_key'))
  if (!key) return
  let server = entity.level.server, data = server.persistentData
  if (String(data.getString(key+'_entity')) !== String(entity.uuid)) return
  data.remove(key+'_entity')
  data.putLong(key+'_end',Math.min(drNow(server),data.getLong(key+'_end')))
  if (key.indexOf('dr_radio_air_')===0 && global.drAirDeparture) {
    try { global.drAirDeparture(entity,key) }
    catch (err) { console.error('[DR voice] air departure '+err) }
  }
}
global.drSupplyStationEnded = station => drEnded(station)

// 原版 /team 是阵营和标记共享的唯一依据。管理员可用 team join dr_radio_red 玩家名、
// team join dr_radio_blue 玩家名 双向调队，team leave 玩家名 后下次右键重新选队。
const DrRadioColor = Java.loadClass('net.minecraft.ChatFormatting')
const drRadioTeams = {
  green: {id:'dr_radio_green', label:'近距离空中支援小组', color:DrRadioColor.GREEN},
  blue: {id:'dr_radio_blue', label:'装甲部队', color:DrRadioColor.BLUE},
  red: {id:'dr_radio_red', label:'救援小组', color:DrRadioColor.RED}
}
const DrRadioChest=Java.loadClass('dev.latvian.mods.kubejs.gui.chest.CustomChestMenu')
let drRadioMenus = {}
const DR_GREEN_LIMIT=2
const DrRadioHolders=Java.loadClass('net.minecraft.commands.arguments.ScoreHolderArgument')

// 直接使用原版队伍名单，离线仍占位。只校验本次新增成员，不清退旧存档中的超员。
function drGreenJoin(board,names) {
  let team=board.getPlayerTeam(drRadioTeams.green.id)
  if (!team) return '绿队尚未建立，请稍后重试。'
  let members=team.getPlayers(), added=new Set()
  names.forEach(name=>{ if (!members.contains(name)) added.add(String(name)) })
  if (added.size && members.size()+added.size>DR_GREEN_LIMIT)
    return '绿队名额不足（'+members.size()+'/'+DR_GREEN_LIMIT+'），请等待队员退队。'
  added.forEach(name=>board.addPlayerToTeam(name,team))
  return ''
}

// 只给原版 team join 增加精确的绿队分支。沿用上级权限、选择器与通配符，整批检查后再调队。
ServerEvents.commandRegistry(event=>{
  let team=event.dispatcher.getRoot().getChild('team')
  let join=team && team.getChild('join')
  if (!join) return
  let cmd=event.commands
  function apply(ctx,explicit) {
    let source=ctx.source, board=source.getServer().getScoreboard()
    let names=explicit?DrRadioHolders.getNamesWithDefaultWildcard(ctx,'members'):
      [source.getEntityOrException().getScoreboardName()]
    let error=drGreenJoin(board,names)
    if (error) { source.sendFailure(Text.red(error)); return 0 }
    let size=board.getPlayerTeam(drRadioTeams.green.id).getPlayers().size()
    source.sendSuccess(()=>Text.green('绿队 · '+drRadioTeams.green.label+'（'+size+'/'+DR_GREEN_LIMIT+'）'),true)
    return explicit?names.size():1
  }
  join.addChild(cmd.literal(drRadioTeams.green.id).executes(ctx=>apply(ctx,false))
    .then(cmd.argument('members',DrRadioHolders.scoreHolders()).suggests(DrRadioHolders.SUGGEST_SCORE_HOLDERS)
      .executes(ctx=>apply(ctx,true))).build())
})

function drRadioEnsureTeams(server) {
  let board=server.getScoreboard()
  Object.keys(drRadioTeams).forEach(side=>{
    let group=drRadioTeams[side]
    let existing=board.getPlayerTeam(group.id)
    if (existing) {
      // 红蓝队更名只同步显示名，保留旧存档队伍、成员、颜色和其他设置。
      if ((side==='red' || side==='blue') && String(existing.getDisplayName().getString())!==group.label)
        existing.setDisplayName(Text.of(group.label))
      return
    }
    let team=board.addPlayerTeam(group.id)
    team.setColor(group.color)
    team.setDisplayName(Text.of(group.label))
  })
}
function drRadioSide(p) {
  let team=p.getTeam()
  if (!team) return ''
  let id=String(team.getName())
  if (id===drRadioTeams.green.id) return 'green'
  return id===drRadioTeams.red.id ? 'red' : id===drRadioTeams.blue.id ? 'blue' : ''
}
global.drRadioSide=drRadioSide
// 旧职业记录仅供历史发装识别。实际权限只认原版队伍，不再根据运输车主记录发车。
global.drTransportMember=null
function drRadioAvailable(p) {
  if(global.drRoundLocked(p))return false
  return p.isAlive() && !p.isSpectator() && !p.hasDisconnected()
}
// ChestGUI 暂存玩家背包。右键时检查主手，开窗后检查该菜单显示的快捷栏快照。
function drRadioUsable(p) {
  return drRadioAvailable(p) && String(p.getMainHandItem().id)==='dragonrise_reforge:radio'
}
function drRadioRemember(p) {
  let view={player:p, menu:p.containerMenu, team:p.getTeam()}
  drRadioMenus[String(p.uuid)]=view
  return view
}
function drRadioValid(view) {
  if (!view) return false
  let p=view.player
  return drRadioMenus[String(p.uuid)]===view && p.containerMenu===view.menu &&
    p.getTeam()===view.team && drRadioAvailable(p) &&
    String(view.menu.getSlot(36+p.getInventory().selected).getItem().id)==='dragonrise_reforge:radio'
}
function drRadioCheckMenus() {
  Object.keys(drRadioMenus).forEach(id=>{
    let view=drRadioMenus[id], p=view.player
    if (drRadioValid(view)) {
      if (view.refresh && p.server.tickCount%20===0) view.refresh()
      return
    }
    delete drRadioMenus[id]
    if (!p.hasDisconnected() && p.containerMenu===view.menu) p.closeMenu()
  })
}
function drRadioAuthorized(order) {
  if(order.type==='air'){
    if(order.launching||String(global.drAirRadioEpoch)!==drAirEpoch)return false
    let valid=drAirRecount(order),quote=valid?drSupportOffer(order.player,'air'):null
    if(!valid||quote.blocked||quote.early!==order.early||quote.end!==order.end||quote.price!==order.price){
      drBallot=null
      drRadioReport(order,order.name+' 的 AC-130 申请已取消，发起人状态或全服冷却已变化。未扣除贡献点。')
      return false
    }
  }
  if (order.early && !drPaidValid(order)) {
    drBallot=null
    drRadioReport(order,order.name+' 的'+order.kind.label+'提前呼叫已失效，未扣除贡献点。')
    return false
  }
  if (order.type==='air') return true
  if (order.type==='rescue') {
    let p=order.player
    if (order.server.getPlayerList().getPlayer(p.uuid)===p && drRadioAvailable(p) && !p.isRemoved() &&
        drRadioSide(p)===order.side && !p.isPassenger()) return true
    drBallot=null
    drAnnounce(order.server,order.name+' 已离线、离队或无法驾驶，车辆请求取消。')
    return false
  }
  // 保留投票申请时的坐标和全服名单，换维度或重生后以当前玩家的队伍为准。
  let requester=order.player
  order.server.players.forEach(p=>{ if (String(p.uuid)===order.owner) requester=p })
  if (drRadioSide(requester)===order.side) return true
  drBallot=null
  drAnnounce(order.server,order.name+' 已离开'+drRadioTeams[order.side].label+'，请求取消。未进入冷却。')
  return false
}

function drAsk(player,type,shown,model) {
  let side=drRadioSide(player)
  if (type==='air' && (String(global.drAirRadioEpoch)!==drAirEpoch || !drAirVoter(player))) return
  if (!drRadioAvailable(player) || (side!=='red' && side!=='blue')) return
  if (type==='rescue' && player.isPassenger()) return player.tell(Text.yellow('请先离开当前载具。'))
  let server = player.server, owner = String(player.uuid), kind = drRadioKinds[type]
  // 车辆投票入口仅保留红队救援车。蓝队直呼不占用 drBallot。
  if (type==='rescue' && (side!=='red' || model!==drRescueCar)) return
  if (drBallot) return player.tell(Text.yellow('请等待当前电台投票结束。'))
  let quote=drSupportOffer(player,type)
  if (quote.blocked) return player.tell(Text.yellow(kind.label+' · '+quote.blocked))
  if (!shown || shown.early!==quote.early || shown.price!==quote.price || shown.blocked || shown.end!==quote.end)
    return player.tell(Text.yellow('费用或冷却已变化，请重新打开电台确认。未扣除贡献点。'))
  if (quote.price && global.drPoints(player)<quote.price)
    return player.tell(Text.red('贡献点不足，提前呼叫需要 '+quote.price+' 贡献点。'))
  let votes = {}, count = 0
  server.players.forEach(p => {
    if(type==='air'&&!drAirVoter(p))return
    votes[String(p.uuid)] = 0
    count++
  })
  if (!count || votes[owner] !== 0) return
  votes[owner] = 1
  let x = player.getX(), y = player.getY(), z = player.getZ()
  let order = drBallot = {id:String(DrRadioUUID.randomUUID()), player:player, owner:owner,
    server:server,type:type,side:side,model:model,key:quote.key,free:quote.free,end:quote.end,early:quote.early,price:quote.price,kind:kind,name:String(player.getGameProfile().getName()),
    level:player.level, getX:()=>x, getY:()=>y, getZ:()=>z,
    deadline:drNow(server)+400, votes:votes, count:count, yes:1, no:0}
  let command = '/dr_radio_vote ' + order.id
  // 原版聊天投票保留点击指令，只给对应的车型名附加原生物品悬停信息。
  let vehicleId=model?model.id:kind.vehicle
  let preview=vehicleId?global.drVehicleIcon(vehicleId,Text.gold(kind.label),['仅供预览 · 投票通过后呼叫']):null
  server.players.forEach(p => {
    if(type==='air'&&votes[String(p.uuid)]===undefined)return
    let text = Text.gold((type==='air'?'[红蓝联合投票] ':'')+order.name+' 请求').append(preview?preview.getDisplayName():Text.gold(kind.label))
    text.append(Text.gold('（'+(order.price?'申请人自费 '+order.price+' 贡献点':order.early?'提前呼叫':'免费')+'）。20 秒内投票，未投视为同意。'))
    if (String(p.uuid) !== owner) {
      text.append(Text.green(' [同意]').clickRunCommand(command+' yes'))
      text.append(Text.red(' [不同意]').clickRunCommand(command+' no'))
    } else text.append(Text.green('你已默认同意。'))
    p.tell(text)
  })
  drDecide(order,false)
}
// 在服务器处理下一条换队命令前也核验一次，避免同刻退队再加入继续执行旧请求。
ServerEvents.command('team',e=>{
  if(e.server)drAirAdvance(e.server,drNow(e.server),true)
  if (drBallot && (drBallot.early || drBallot.type==='rescue' || drBallot.type==='air')) drRadioAuthorized(drBallot)
})
PlayerEvents.loggedOut(event=>{
  let pending=drAirInbound(event.server)
  if(pending&&pending.owner===String(event.player.uuid))drAirCancel(event.server,'申请人已离线')
  if (!drBallot || drBallot.launching) return
  if (drBallot.type==='air' && drBallot.owner!==String(event.player.uuid)) {
    delete drBallot.votes[String(event.player.uuid)]
    return
  }
  if ((!drBallot.early && drBallot.type!=='rescue' && drBallot.type!=='air') || drBallot.owner!==String(event.player.uuid)) return
  let order=drBallot
  drBallot=null
  drRadioReport(order,order.name+' 已离线，'+order.kind.label+'请求取消。')
})

ServerEvents.commandRegistry(event => {
  let commands = event.commands
  let arg = commands.argument('request',DrWords.word())
  function option(choice) {
    return commands.literal(choice).executes(ctx => {
      let p = ctx.source.player, order = drBallot
      if (!p) return 0
      if (!order || order.id !== String(DrWords.getString(ctx,'request')) ||
          (order.type==='air' && (!drAirVoter(p) || !drRadioAuthorized(order))) ||
          order.votes[String(p.uuid)] !== 0 || drNow(p.server) >= order.deadline) {
        p.tell(Text.yellow('投票已结束、你已投过票或不在本轮名单中。'))
        return 0
      }
      order.votes[String(p.uuid)] = choice === 'yes' ? 1 : -1
      if (choice === 'yes') order.yes++
      else order.no++
      p.tell(Text.gold(choice === 'yes' ? '已投同意票。' : '已投不同意票。'))
      drDecide(order,false)
      return 1
    })
  }
  event.register(commands.literal('dr_radio_vote').then(arg.then(option('yes')).then(option('no'))))
})

function drDecide(order, timeout) {
  if (drBallot !== order || !drRadioAuthorized(order)) return
  let absent = timeout ? order.count-order.yes-order.no : 0
  let yes = order.yes+absent, passed = yes*2 > order.count
  if (!passed && order.no*2 < order.count) return
  // 出动与登记完成前保留同一个投票锁，避免实体入场回调重入。
  if (passed && order.type==='air') order.launching=true
  else drBallot = null
  if(!passed&&global.dcSay)global.dcSay(order.player.server,'denied',[order.player])
  let result = order.name + ' 的' + order.kind.label + '请求' + (passed ? '通过' : '未通过') +
    '（同意 '+yes+'，不同意 '+order.no+(timeout ? '，含超时同意 '+absent : '')+'）。'
  if (passed) {
    let ok = false
    try {
      ok = order.type==='rescue' ? drMotorGive(order.player,order.model,order) :
        order.type === 'air' ? drAirQueue(order) : drCall(order)
    } catch (err) {
      console.error('[Dragon Rise] radio request failed: '+err)
    } finally {
      if (drBallot===order) drBallot=null
    }
    if (ok && order.type==='air') {
      if(global.drRadioVoice)try{global.drRadioVoice(order,'request')}catch(err){console.error('[DR voice] air '+err)}
      result+='AC-130 正在飞往目标，预计 10 秒后抵达。'
    } else if (ok) result += order.type==='rescue' ? '车辆已部署，申请人已就座。' : '补给机已出发。'
    else {
      order.server.persistentData.remove(order.key+'_pending')
      result += '无法出动，请检查空域或落点。未进入冷却。'
    }
    if (ok && order.early && !order.price) result+='免费冷却不变。'
    if (order.price) result+=order.paid ? '已扣申请人 '+order.price+' 贡献点。' :
      (ok ? (order.type==='air'?'抵达成功':'落地成功')+'后扣申请人 '+order.price+' 贡献点。' : '未扣除贡献点。')
  }
  drRadioReport(order,result)
}


// 0 号驾驶员和 2 号 Bofors 炮手由现有 AirSupport 管理。这里只给电台支援机补上 1、3 号席。
const DrRadioAir = Java.loadClass('com.redabysslucia.dragonrise_reforge.entities.AirSupport')
const DrRadioRange = Java.loadClass('com.atsuishio.superbwarfare.tools.RangeTool')
const DrRadioEnemy = Java.loadClass('com.redabysslucia.dragonrise_reforge.entities.TerroristEntity')
const DrRadioAlly = Java.loadClass('com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity')
const DrRadioVehicle = Java.loadClass('com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity')
const DrRadioClip = Java.loadClass('net.minecraft.world.level.ClipContext')
const DrRadioBlocks = Java.loadClass('net.minecraft.world.level.ClipContext$Block')
const DrRadioFluids = Java.loadClass('net.minecraft.world.level.ClipContext$Fluid')
const DrRadioStandIn = Java.loadClass('net.minecraftforge.common.util.FakePlayer')
const drGuns = [
  {seat:1, name:'M61', turrets:['m61a','m61b'], delay:4, safe:8, reserve:600},
  {seat:3, name:'M102', turrets:['m102'], delay:100, safe:14, reserve:24}
]
function drArm(plane, m) {
  let level = plane.level
  let gunner = level.createEntity('dragonrise_reforge:peacekeeper_china')
  gunner.setPersistenceRequired()
  gunner.setPos(plane.getX(),plane.getY(),plane.getZ())
  // 机组归属由模组的 ForgeData 读取，和脚本自用的 KubeJSPersistentData 分开。
  gunner.getForgePersistentData().putUUID('DragonRiseSupportPlane',plane.uuid)
  gunner.addTag('dr_no_drop')
  if (!plane.boardSeat(gunner,m.seat) || !level.addFreshEntity(gunner)) {
    gunner.stopRiding()
    gunner.discard()
    throw Error('Seat '+m.seat+' unavailable')
  }
  plane.setWeaponIndex(m.seat,0)
  if (String(plane.getGunName(m.seat)) !== m.name) throw Error('Wrong gun at seat '+m.seat)
  let gun = plane.getGunData(m.name), inv = plane.getInventory(), left = m.reserve
  let stack = gun.selectedAmmoConsumer().stack().copy()
  if (stack.isEmpty()) throw Error('No ammunition type '+m.name)
  for (let i=1; left>0 && i<inv.getSlots(); i++) {
    if (!inv.getStackInSlot(i).isEmpty()) continue
    stack.setCount(Math.min(stack.getMaxStackSize(),left))
    inv.setStackInSlot(i,stack.copy())
    left -= stack.getCount()
  }
  if (left === m.reserve) throw Error('No ammunition space '+m.name)
}
function drLaunch(order) {
  // 只在申请者改变坐标或维度时构造不加入世界的同 UUID 定位对象。绝不移动玩家。
  let pilot = order.player
  if (pilot.level !== order.level || pilot.getX() !== order.getX() || pilot.getY() !== order.getY() ||
      pilot.getZ() !== order.getZ() || !pilot.isAlive() || pilot.hasDisconnected()) {
    pilot = new DrRadioStandIn(order.level,order.player.getGameProfile())
    pilot.setPos(order.getX(),order.getY(),order.getZ())
  }
  let plane = DrRadioAir.call(pilot,order.kind.duration)
  if (!plane) return false
  try {
    drGuns.forEach(m => drArm(plane,m))
    drStarted(plane,order)
    drTrackFlight(plane)
  } catch (err) {
    plane.getPassengers().forEach(p => { if (p instanceof DrRadioAlly) p.discard() })
    plane.discard()
    throw err
  }
  return true
}
function drTrackFlight(plane) {
  if (plane.persistentData.contains('dr_radio_key'))
    drFlights[String(plane.uuid)] = {plane:plane,next:[0,0,0,0],targets:[],scan:0}
}

function drUnsafe(plane, gunner, from, to, radius) {
  let box = AABB.of(Math.min(from.x,to.x)-radius-1,Math.min(from.y,to.y)-radius-1,Math.min(from.z,to.z)-radius-1,
    Math.max(from.x,to.x)+radius+1,Math.max(from.y,to.y)+radius+1,Math.max(from.z,to.z)+radius+1)
  let near = plane.level.getEntitiesWithin(box)
  for (let i=0;i<near.size();i++) {
    let p=near.get(i)
    if (!p.isAlive() || p.isSpectator() || p.getRootVehicle() == plane ||
        !(p.isPlayer() || p instanceof DrRadioAlly || gunner.isOnSameTeam(p))) continue
    let body=p.getRootVehicle()
    let bounds=body.getBoundingBox().expandTowards(body.getDeltaMovement().scale(5)).inflate(1)
    if (bounds.distanceToSqr(to)<radius*radius || bounds.clip(from,to).isPresent()) return true
  }
  return false
}
function drRadioTarget(plane,gunner,enemy,from,radius) {
  if (!enemy || !enemy.isAlive() || enemy.level != plane.level || enemy.isSpectator() || enemy.isFallFlying() ||
      !gunner.canAttack(enemy) || gunner.isOnSameTeam(enemy)) return null
  let body = enemy.getRootVehicle()
  if (body == plane || body.isPlayer() || (body instanceof DrRadioVehicle && (body.isAerialVehicle() || body.isWreck()))) return null
  let passengers=body.getPassengers()
  for (let i=0;i<passengers.size();i++) {
    let p=passengers.get(i)
    if (p.isPlayer() || p instanceof DrRadioAlly) return null
  }
  let point = body == enemy ? enemy.position().add(0,enemy.getBbHeight()*.69,0) : body.getBoundingBox().getCenter()
  if (point.y>=from.y-4 || point.distanceToSqr(from)>=90000) return null
  let delta = point.subtract(from)
  for (let i=1;i<=30;i++) {
    let pos=from.add(delta.scale(i/30))
    if (!plane.level.hasChunkAt(new BlockPos(Math.floor(pos.x),Math.floor(pos.y),Math.floor(pos.z)))) return null
  }
  let hit = plane.level.clip(new DrRadioClip(from,point,DrRadioBlocks.COLLIDER,DrRadioFluids.NONE,plane))
  if (String(hit.getType().name()) !== 'MISS' || drUnsafe(plane,gunner,from,point,radius)) return null
  return point
}
function drGunTick(f,m,now,contacts) {
  let plane=f.plane, gunner=plane.getNthEntity(m.seat)
  if (!gunner || !(gunner instanceof DrRadioAlly) || !gunner.isAlive() ||
      String(plane.getGunName(m.seat)) !== m.name) return
  let gun=plane.getGunData(m.name)
  if (gun.shouldStartReloading(plane)) gun.startReload()
  let muzzle=plane.getShootPos(m.name,1)
  let target=f.targets[m.seat], point=drRadioTarget(plane,gunner,target,muzzle,m.safe)
  if (contacts && !point) {
    for (let i=0;i<contacts.length;i++) {
      target=contacts[i]
      point=drRadioTarget(plane,gunner,target,muzzle,m.safe)
      if (point) break
    }
  }
  f.targets[m.seat]=point ? target : null
  if (!point) return
  let body = target.getRootVehicle()
  let aim=DrRadioRange.calculateFiringSolution(muzzle,point,body.getDeltaMovement(),
    plane.getProjectileVelocity(m.name),plane.getProjectileGravity(m.name)).normalize()
  for (let i=0;i<m.turrets.length;i++) {
    let id=m.turrets[i], turret=plane.turretRuntime(id)
    if (!turret || turret.getDamaged()) return
    plane.turretAutoAimFromVector(aim,id)
  }
  if (now<f.next[m.seat] || !gun.canShoot(plane.getAmmoSupplier())) return
  let barrel=plane.getShootVec(m.name,1).normalize()
  if (barrel.dot(aim)<.9999 || drUnsafe(plane,gunner,muzzle,muzzle.add(barrel.scale(muzzle.distanceTo(point))),m.safe)) return
  plane.vehicleShoot(gunner,m.name,body.uuid,point)
  f.next[m.seat]=now+m.delay
}
function drFlightTick(f,now) {
  let plane=f.plane
  if (!plane.isAlive() || !plane.getForgePersistentData().contains('DragonRiseSupportOwner') || plane.isWreck() ||
      plane.getHealth()<=0 || !plane.getLoiterActive()) {
    let reason=plane.getRemovalReason()
    if (!reason || reason.shouldDestroy()) drEnded(plane)
    delete drFlights[String(plane.uuid)]
    return
  }
  let contacts=null
  if (now>=f.scan) {
    let x=plane.getLoiterCenterX(), y=plane.getLoiterCenterY()-150, z=plane.getLoiterCenterZ()
    contacts=[]
    plane.level.getEntitiesWithin(AABB.of(x-88,y-128,z-88,x+88,y+128,z+88)).forEach(e=>{
      if (e instanceof DrRadioEnemy && e.isAlive()) contacts.push(e)
    })
    contacts.sort((a,b)=>a.getDistanceSq(x,y,z)-b.getDistanceSq(x,y,z))
    f.scan=now+8
  }
  drGunTick(f,drGuns[0],now,contacts)
  if (contacts) contacts.sort((a,b)=>(b.isPassenger()?1:0)-(a.isPassenger()?1:0))
  drGunTick(f,drGuns[1],now,contacts)
}

function drCall(origin) {
  let round=origin.server.persistentData.getInt('dr_round_sequence')
  let player = origin.player, level = origin.level, server = origin.server
  const pos = global.drSite(origin, 8, 16, 1, 36)
  if (!pos || pos.getY() + 48 >= level.getMaxBuildHeight()) return false
  const x = pos.getX() + 0.5, y = pos.getY(), z = pos.getZ() + 0.5
  server.persistentData.putLong(origin.key+'_pending',drNow(server)+300)
  if (origin.early) server.persistentData.putString(origin.key+'_request',origin.id)
  const yaw = level.getRandom().nextDouble() * 360
  const start = level.getTime()
  if (!player.hasDisconnected()) player.tell(Text.gold('补给机已出发  ·  落点 X ' + pos.getX() + '  Z ' + pos.getZ()))
  // 飞机、下降中的货物由各客户端绘制，只有落地时才创建真实补给站。
  level.players.forEach(viewer => {
    if (viewer.getDistanceSq(x,y,z) < 128*128) viewer.sendData('dr_airdrop', {
      x:x, y:y, z:z, yaw:yaw, start:start, approach:DR_APPROACH, fall:DR_FALL
    })
  })
  function abort(reason) {
    server.persistentData.remove(origin.key+'_pending')
    if (origin.early) server.persistentData.remove(origin.key+'_request')
    drAnnounce(server,(reason||'空投落点不可用')+'，任务已取消。'+(origin.early?'未扣除贡献点。':'未进入冷却。'))
  }
  function descend(t) {
    if(round!==server.persistentData.getInt('dr_round_sequence'))return
    if (origin.early) {
      if (String(server.persistentData.getString(origin.key+'_request'))!==origin.id) return
      if (!drPaidValid(origin)) return abort('提前呼叫条件已变化')
    }
    if (!level.hasChunkAt(pos)) return abort()
    if (t >= DR_FALL) {
      if (!global.drClear(level, pos, 1)) return abort()
      let station = level.createEntity('dragonrise_reforge:ammo_supply_station')
      station.setPositionAndRotation(x,y+0.05,z,0,0)
      station.addTag('dr_airdrop')
      station.addTag('dr_supply_shop')
      let duration=global.drRadioSupplyTicks()
      station.persistentData.putInt('dr_station_duration',duration)
      station.persistentData.putLong('dr_expires',level.getTime()+duration)
      try {
        if (!level.addFreshEntity(station) || !station.isAlive()) return abort()
        drStarted(station,origin)
      } catch (err) {
        station.discard()
        console.error('[DR supply] '+err)
        return abort('补给站部署失败')
      }
      if (origin.early) server.persistentData.remove(origin.key+'_request')
      drStationsInFlight[String(station.uuid)]=station
      let flare = level.createEntity('dragonrise_reforge:signal_flare')
      flare.setPos(x+1.35,y+0.1,z)
      flare.setSmokeColor(0xff5c0a)
      flare.setSmokeSeconds(20)
      level.addFreshEntity(flare)
      level.playSound(null,x,y,z,'minecraft:block.iron_door.close','blocks',1.8,0.65)
      if (!player.hasDisconnected()) player.tell(Text.green('补给站已落地，存在 60 秒，沿橙色信号烟寻找。'+
        (origin.paid ? '已扣除 '+origin.price+' 贡献点，免费冷却不变。' : origin.early?'免费冷却不变。':'')))
      return
    }
    let height = 38 * (1 - Math.pow(t/DR_FALL,1.4))
    level.players.forEach(viewer => {
      if (viewer.getDistanceSq(x,y,z)<128*128)
        level.sendParticles(viewer,drOrange,true,x,y+height+1,z,3,0.14,0.12,0.14,0.04)
    })
    server.scheduleInTicks(2, () => descend(t + 2))
  }
  server.scheduleInTicks(DR_APPROACH, () => descend(0))
  return true
}

let drStationsInFlight = {}
function drRadioLoaded(entity) {
  if (!entity.persistentData.contains('dr_radio_key')) return
  if (entity.type === 'superbwarfare:ac_130h') drTrackFlight(entity)
  else if (entity.type === 'dragonrise_reforge:ammo_supply_station') drStationsInFlight[String(entity.uuid)]=entity
}
EntityEvents.spawned('superbwarfare:ac_130h',e=>drRadioLoaded(e.entity))
EntityEvents.spawned('dragonrise_reforge:ammo_supply_station',e=>drRadioLoaded(e.entity))

ServerEvents.tick(e=>{
  let server=e.server, now=drNow(server)
  drRadioCheckMenus()
  drKitTick(server)
  if (drRestore) {
    drRestore=false
    drRadioEnsureTeams(server)
    // 热重载时关闭旧版车辆页，避免沿用旧车型和升级回调。
    server.players.forEach(p=>{
      drRestoreGarage(p)
      let menu=p.containerMenu
      if (menu instanceof DrRadioChest) {
        let title=String(menu.data.title.getString())
        if (/ · (车辆与升级|选择载具)$/.test(title) || ((title===drRadioTeams.blue.label+' · 便携电台' ||
            title===drRadioTeams.red.label+' · 便携电台' || title==='近距离空中支援小组 · 选机') && !drRadioMenus[String(p.uuid)])) p.closeMenu()
      }
    })
    // 仅撤销上次脚本未落地的付费订单。旧回调核对订单号后失效，已落地任务仍按实体记录恢复。
    let stale=[]
    server.persistentData.getAllKeys().forEach(k=>{
      let key=String(k)
      if (key.startsWith('dr_radio_supply_paid_') && key.endsWith('_request')) stale.push(key.slice(0,-8))
    })
    stale.forEach(k=>{
      server.persistentData.remove(k+'_request')
      server.persistentData.remove(k+'_pending')
    })
    server.getEntities().forEach(entity=>{
      drBlueTrack(entity)
      if (entity.type === 'superbwarfare:ac_130h' || entity.type === 'dragonrise_reforge:ammo_supply_station') drRadioLoaded(entity)
    })
  }
  drAirAdvance(server,now,false)
  if(now%10===0)drBlueSweep(server,null)
  let order=drBallot
  if (!global.drRoundBusy(server) && order && (order.type==='air' || drRadioAuthorized(order))) {
    let left=order.deadline-now
    if (order.type==='air' || left<=0) drDecide(order,left<=0)
    if (drBallot===order && left>0 && left%20===0) {
      let status=Text.gold(order.kind.label+'投票剩余 '+left/20+' 秒  同意 '+order.yes+'  不同意 '+order.no+'  共 '+order.count+' 人')
      server.players.forEach(p=>{ if (order.votes[String(p.uuid)]!==undefined) p.displayClientMessage(status,true) })
    }
  }
  Object.keys(drFlights).forEach(id=>{
    let f=drFlights[id]
    try {
      drFlightTick(f,now)
    } catch (err) {
      if (!f.error || now>=f.error) {
        f.error=now+200
        console.error('[Dragon Rise] AC-130H supplemental crew: '+err)
      }
    }
  })
  Object.keys(drStationsInFlight).forEach(id=>{
    let station=drStationsInFlight[id]
    if (!station.isAlive()) {
      let reason=station.getRemovalReason()
      if (!reason || reason.shouldDestroy()) drEnded(station)
      delete drStationsInFlight[id]
    }
  })
})

function drKitIcon(id,name,lines) {
  return Item.of(id,{display:{Lore:lines.map(line=>JSON.stringify({text:line,color:'gray',italic:false}))}}).withName(name)
}
// 红蓝两队只在玩家主动点击选队按钮后清包发装。管理员调队不会清包。
const DrKitData=Java.loadClass('com.atsuishio.superbwarfare.data.gun.GunData')
const DrKitStack=Java.loadClass('net.minecraft.world.item.ItemStack')
const DrKitSlot=Java.loadClass('net.minecraft.world.entity.EquipmentSlot')
const DrKitHelper=Java.loadClass('net.minecraft.world.item.enchantment.EnchantmentHelper')
const DrKitRifleAmmo=Java.loadClass('com.atsuishio.superbwarfare.data.gun.Ammo').RIFLE
const DrKitItems=Java.loadClass('net.minecraftforge.registries.ForgeRegistries').ITEMS
const DrKitId=Java.loadClass('net.minecraft.resources.ResourceLocation')
const drEngineer={rifle:'coldwar:lowpoly_m16a2',launcher:'coldwar:m72',reserve:180}
const drKitArmor=[
  {id:'dragonrise_reforge:fast_helmet',slot:DrKitSlot.HEAD},
  {id:'dragonrise_reforge:msv_chest',slot:DrKitSlot.CHEST},
  {id:'dragonrise_reforge:msv_pants',slot:DrKitSlot.LEGS}
]
const drRedKitArmor=[
  {id:'dragonrise_reforge:usmc_2001_helmet',slot:DrKitSlot.HEAD},
  {id:'dragonrise_reforge:usmc_2001_chest',slot:DrKitSlot.CHEST},
  {id:'dragonrise_reforge:usmc_2001_pants',slot:DrKitSlot.LEGS}
]
let drKitPending={}

function drKitItem(id) {
  let stack=Item.of(id).copy()
  if (stack.isEmpty() || String(stack.id)!==id || stack.getCount()!==1) throw Error('缺少装备 '+id)
  return stack
}
function drKitCapacity(id) {
  // 先查注册表，旧版冷战包缺少的物品不交给 KubeJS 构造。
  if (!DrKitItems.containsKey(new DrKitId(id))) return 0
  let config=DrKitData.getDefault(id)
  if (!config || config.getMagazine().isEmpty()) return 0
  let capacity=Number(config.getMagazine().get(0))
  return capacity>0 && global.drIsPrimary(Item.of(id)) ? capacity : 0
}
function drKitGun(id,rounds) {
  if (!rounds || drKitCapacity(id)!==rounds) throw Error('主武器配置异常 '+id)
  let stack=drKitItem(id)
  let gun=DrKitData.from(stack)
  gun.ammo.set(rounds)
  gun.save()
  if (gun.ammo.get()!==rounds) throw Error('装填失败 '+id)
  return stack
}
function drKitRepair() {
  let stack=drKitItem('superbwarfare:repair_tool')
  let power=DrKitData.from(stack).getEnergyProvider(null).orElse(null)
  if (!power || power.getMaxEnergyStored()<=0 || global.drIsPrimary(stack)) throw Error('维修工具配置异常')
  power.receiveEnergy(power.getMaxEnergyStored(),false)
  if (power.getEnergyStored()!==power.getMaxEnergyStored()) throw Error('维修工具充电失败')
  return stack
}

// 与普通补给站使用同一玩家能力。set(Player,int) 通过 PlayerVariable.modify 同步，不改副手弹药箱。
function drKitAmmo(p) { return DrKitRifleAmmo['get(net.minecraft.world.entity.player.Player)'](p) }
function drKitSetAmmo(p,count) {
  if (!DrKitRifleAmmo['set(net.minecraft.world.entity.player.Player,int)'](p,count) || drKitAmmo(p)!==count)
    throw Error('步枪备弹写入失败 '+count)
}
function drKitArmorItem(p,piece) {
  let stack=Item.of(piece.id,'{dr_engineer_armor:1b,Unbreakable:1b,Enchantments:[{id:"minecraft:binding_curse",lvl:1s}]}')
  if (stack.isEmpty() || !stack.nbt.getBoolean('Unbreakable') || !DrKitHelper.hasBindingCurse(stack) ||
      !stack.canEquip(piece.slot,p)) throw Error('护具配置异常 '+piece.id)
  return stack
}
function drKitJoin(p,side,role,capacity) {
  if (side!=='red' && side!=='blue') return
  let board=p.server.getScoreboard(), team=board.getPlayerTeam(drRadioTeams[side].id)
  let previous=p.getTeam(), name=String(p.getGameProfile().getName())
  if (!team || drRadioSide(p)) return p.tell(Text.yellow('队伍已变化，未入队或清空背包。'))
  if (capacity!==30 || DrKitRifleAmmo.getLimit()<role.reserve)
    return p.tell(Text.red('主枪弹容量或备弹上限不符，未清空背包。'))
  let inv=p.getInventory(), beforeAmmo=drKitAmmo(p), before=[], after=[]
  for (let i=0;i<=40;i++) {
    if (i===36) continue
    before[i]=inv.getItem(i).copy()
    after[i]=Item.empty
  }
  after[0]=drKitGun(role.rifle,capacity)
  if (side==='red') after[1]=drKitGun(role.launcher,1)
  after[2]=drKitRepair()
  // 保留原电台，仅发一枚专用指南针。
  let radio=before[inv.selected]
  if (String(radio.id)!=='dragonrise_reforge:radio')
    radio=before.find(stack=>stack && String(stack.id)==='dragonrise_reforge:radio')
  after[3]=radio ? radio.copy() : drKitItem('dragonrise_reforge:radio')
  after[3].setCount(1)
  after[4]=global.drTaskKitCompass(p)
  let armor=side==='red'?drRedKitArmor:drKitArmor
  armor.forEach(piece=>{ after[36+piece.slot.getIndex()]=drKitArmorItem(p,piece) })
  let selected=inv.selected
  try {
    for (let i=0;i<=40;i++) {
      if (i===36) continue
      inv.setItem(i,after[i])
      if (!DrKitStack.matches(inv.getItem(i),after[i])) throw Error('背包写入失败 '+i)
    }
    drKitSetAmmo(p,role.reserve)
    if (!board.addPlayerToTeam(name,team) || p.getTeam()!==team) throw Error('入队失败')
    inv.selected=0
    inv.setChanged()
    p.inventoryMenu.broadcastChanges()
    p.sendInventoryUpdate()
  } catch (err) {
    inv.selected=selected
    for (let i=0;i<=40;i++) if (i!==36) inv.setItem(i,before[i])
    if (drKitAmmo(p)!==beforeAmmo) drKitSetAmmo(p,beforeAmmo)
    if (p.getTeam()!==previous) {
      if (previous) board.addPlayerToTeam(name,previous)
      else if (p.getTeam()) board.removePlayerFromTeam(name,p.getTeam())
    }
    inv.setChanged()
    p.inventoryMenu.broadcastChanges()
    p.sendInventoryUpdate()
    throw err
  }
  global.drTaskEquipped(p)
  p.tell(Text.green('已加入'+drRadioTeams[side].label+'，初始配装已发放。步枪备弹 180 发，电台在第 4 格，任务指南针在第 5 格。'))
}
// 地面车朝南。只有红队的 ZSL92 写入救援标识。
const DrMotorUp=Java.loadClass('net.minecraft.core.Direction').UP
const DrMotorProp=Java.loadClass('com.atsuishio.superbwarfare.data.gun.GunProp')
const drRescueCar={id:'zsl92',name:'ZSL92 轮式步兵战车',skin:'un',halfWidth:1.8,rear:3.4,front:4.4,height:2.6,weapons:['Cannon','MachineGun']}
// 分类只决定补给站行位与乘坐权限。所有地面车型共用一个选中项和原有 rescue 呼叫计时。
const drMountainLines=[
  {id:'tank',models:[
    {id:'leopard_1',price:0,name:'豹一 · Leopard 1',skin:'un',halfWidth:1.96,rear:3.86,front:3.8,height:2.4},
    {id:'m1a1hc',price:25,name:'M1A1 HC',skin:'',halfWidth:2.11,rear:4.65,front:4.38,height:2.9},
    {id:'t80u',price:15,name:'T-80U',skin:'',halfWidth:2.0,rear:3.8,front:3.4,height:2.7}
  ]},
  {id:'ifv',models:[
    {id:'zsl92',price:0,name:'ZSL92 轮式步兵战车',skin:'un',halfWidth:1.8,rear:3.4,front:4.4,height:2.6,weapons:['Cannon','MachineGun']},
    {id:'luchs_a1',price:10,legacy:2,name:'山猫 A1 八轮装甲侦察车',skin:'',halfWidth:1.75,rear:4.3,front:4.52,height:3.2,
      weapons:['Cannon','MachineGun','PassengerMachineGun']},
    {id:'m3a3',price:20,legacy:3,name:'M3A3 布雷德利',skin:'green',halfWidth:1.8,rear:3.4,front:3.6,height:2.6,
      weapons:['Cannon','MainMachineGun','Missile']}
  ]}
]
// 退役车型只用于识别历史存档。补给站、管理员车库及电台均从上方可用车型表读取。
const drRetiredTanks=['t72b3','amx56']
function drRetiredTank(id){
  return drRetiredTanks.indexOf(String(id).replace(/^dragonrise_reforge:/,''))!==-1
}
function drGarageFallback(saved){
  let selected=String(saved.getString('selected'))
  if(!drRetiredTank(selected))return
  saved.putString('retiredSelected',selected)
  saved.putString('selected','leopard_1')
}
function drRestoreGarage(p){
  let data=p.server.persistentData,key='dr_vehicle_garage_'+p.uuid
  if(data.contains(key))drGarageFallback(data.getCompound(key))
}
PlayerEvents.loggedIn(e=>drRestoreGarage(e.player))
// 旧版每条路线各存一个 selected，没有时间戳。先继承有效手选，再取旧等级；同优先级按坦克在前。
// 仅首次读取时复制旧记录，后续选中和解锁只写个人统一车库。旧键保留用于回退。
function drGarageMigrate(player,key,preview) {
  let data=player.server.persistentData, merged=data.getCompound(key)
  let manual='', ranked=''
  drMountainLines.forEach(line=>{
    let old=data.getCompound('dr_'+line.id+'_garage_'+player.uuid)
    let rank=Math.min(3,data.getInt('dr_mountain_'+line.id+'_'+player.uuid))
    let selected=String(old.getString('selected'))
    if(line.id==='tank'){
      drRetiredTanks.forEach((id,i)=>{
        if(old.getBoolean(id)||rank>=i+2)merged.putBoolean(id,true)
      })
      if(drRetiredTank(selected)){
        merged.putString('retiredSelected',selected)
        manual='leopard_1'
      }
      if(rank>=2)ranked='leopard_1'
    }
    if (line.id==='ifv' && selected==='marder_1a1_milan_f1') selected='luchs_a1'
    line.models.forEach(model=>{
      let owned=model.price===0 || old.getBoolean(model.id) || (model.legacy && rank>=model.legacy) ||
        (model.id==='luchs_a1' && old.getBoolean('marder_1a1_milan_f1'))
      if (!owned) return
      merged.putBoolean(model.id,true)
      if (!manual && model.id===selected) manual=model.id
      if (!ranked && model.legacy===rank) ranked=model.id
    })
  })
  merged.putString('selected',manual || ranked || 'leopard_1')
  if(!preview)data.put(key,merged)
  return merged
}
function drGarageState(player,preview) {
  let data=player.server.persistentData,key='dr_vehicle_garage_'+player.uuid
  let saved=data.contains(key)?data.getCompound(key):drGarageMigrate(player,key,preview)
  if(!preview)drGarageFallback(saved)
  let selected=String(saved.getString('selected'))
  let active=drMountainLines[0].models[0],offers=[]
  drMountainLines.forEach(line=>line.models.forEach(model=>{
    let owned=model.price===0 || saved.getBoolean(model.id)
    if (owned && selected===model.id) active=model
    offers.push({id:model.id,kind:line.id,name:drMotorLabel(model),owned:owned,base:model.price,
      price:owned?0:global.drCost(player,model.price)})
  }))
  return {key:key,model:active,offers:offers}
}
global.drVehicleShop=p=>{
  if (drRadioSide(p)!=='blue') return null
  let state=drGarageState(p)
  return {key:state.key,chosen:state.model.id,offers:state.offers}
}
function drMountainCurrent(player,model) {
  return !!model && !drRetiredTank(model.id) && String(global.drAirRadioEpoch)===drAirEpoch &&
    drGarageState(player).model===model
}
function drMotorLabel(model) {
  return (model.skin==='un' ? 'UN ' : '')+model.name
}
// 乌鲁兹甘高地东南机场。跑道 18 在西侧，正南为 +Z；H 位在东侧。坐标是地表上方一格。
const DrAirTicket=Java.loadClass('net.minecraft.server.level.TicketType')
const DrAirChunk=Java.loadClass('net.minecraft.world.level.ChunkPos')
const drAirChoices=[
  {id:'emb314',name:'EMB-314 超级巨嘴鸟',slot:2,place:'18 号跑道',x:1858,z:1952,r:10,
    floor:'minecraft:gray_concrete',weapons:['MachineGun','Rocket','Missile']},
  {id:'mi24p',name:'米-24P 武装直升机',slot:6,place:'西北直升机坪',x:2131,z:2256,r:13,
    floor:'minecraft:white_concrete',weapons:['Rocket','Cannon','PassengerMissile']}
]
function drAirSelect(p) {
  let view, used=false
  global.drMenuOpen(p,Text.green('近距离空中支援小组 · 选机'),1,gui=>{
    gui.playerSlots=true
    drAirChoices.forEach(model=>{
      let slot=gui.getSlot(model.slot,0)
      let lines=['乌鲁兹甘高地 · '+model.place,'X '+model.x+'  Y 144  Z '+model.z+' · 朝南','左键前往机场并进入驾驶位 · 保留随身物品']
      slot.setItem(global.drVehicleIcon(model.id,Text.green(model.name),lines) || drKitIcon('minecraft:barrier',Text.yellow(model.name),lines))
      global.drMenuButton(p,slot,()=>{
        if (used || String(global.drAirRadioEpoch)!==drAirEpoch || !drRadioValid(view) || drRadioSide(p)!=='green') return
        if (p.isPassenger()) return p.tell(Text.yellow('请先离开当前载具。'))
        if (p.level!==p.server.overworld()) return p.tell(Text.yellow('请在乌鲁兹甘高地主世界使用。'))
        used=true
        drKitQueue(p,model)
      })
    })
  })
  view=drRadioRemember(p)
}
function drAirfieldReady(p,job) {
  let level=p.level, model=job.role, pos=new BlockPos(model.x,144,model.z), source=level.getChunkSource()
  if (level!==p.server.overworld() || p.isPassenger()) return false
  if (!job.loadAt) {
    if (!level.getWorldBorder().isWithinBounds(model.x,model.z)) return false
    // 使用会自行过期的短时区块票，避免永久强载和在实体尚未加载时误判空位。
    source.addRegionTicket(DrAirTicket.PORTAL,new DrAirChunk(pos),4,pos)
    job.loadAt=p.server.tickCount
    p.tell(Text.green('正在检查'+model.place+'，请保持手持电台。'))
  }
  let waited=p.server.tickCount-job.loadAt
  if (waited>200) {
    p.tell(Text.yellow('机场区块暂未就绪，请稍后重试。'))
    return false
  }
  for (let dx of [-16,0,16]) for (let dz of [-16,0,16]) {
    let corner=pos.offset(dx,0,dz)
    if (waited<3 || !level.isPositionEntityTicking(corner) ||
        !level.areEntitiesLoaded(new DrAirChunk(corner).toLong())) {
      drKitPending[String(p.uuid)]=job
      return false
    }
  }
  return true
}
function drAirfieldGive(p,model) {
  let level=p.level, x=model.x, z=model.z, r=model.r, pos=new BlockPos(x,144,z)
  let box=AABB.of(x-r,144,z-r,x+r+1,153,z+r+1)
  let clear=String(level.getBlock(pos.below()).id)===model.floor && level.getWorldBorder().isWithinBounds(x-r,z-r)
    && level.getWorldBorder().isWithinBounds(x+r+1,z+r+1) && level.noCollision(box) &&
    !level.containsAnyLiquid(box) && level.getEntitiesWithin(box.inflate(2,0,2)).isEmpty()
  for (let dx=-4;dx<=4 && clear;dx++) for (let dz=-6;dz<=6;dz++) {
    let b=pos.offset(dx,-1,dz)
    if (!level.getBlockState(b).isFaceSturdy(level,b,DrMotorUp) || !level.canSeeSky(b.above())) { clear=false; break }
  }
  if (!clear) return p.tell(Text.yellow(model.place+'暂被占用或地面不符，请清空场地后重试。'))
  let plane=level.createEntity('dragonrise_reforge:'+model.id)
  let px=p.getX(), py=p.getY(), pz=p.getZ(), yaw=Number(p.yaw)||0, pitch=Number(p.pitch)||0, moved=false
  try {
    plane.setPositionAndRotation(x+0.5,144.15,z+0.5,0,0)
    plane.setEnergy(plane.getMaxEnergy())
    drPrimeVehicle(plane,model.weapons)
    if (plane.getEnergy()<=0 || !level.noCollision(plane,plane.getBoundingBox()) ||
        !level.addFreshEntity(plane) || !plane.isAlive() || plane.isVehicle() || p.isPassenger())
      throw Error('机场部署失败')
    moved=true
    p.connection.teleport(x+0.5,145.5,z+0.5,0,0)
    if (!plane.boardSeat(p,0) || plane.getActiveDriver()!==p || plane.getSeatIndex(p)!==0)
      throw Error('驾驶位不可用')
  } catch(err) {
    if (plane && p.getVehicle()===plane) p.stopRiding()
    if (plane && !plane.isVehicle()) plane.discard()
    if (moved && !p.hasDisconnected()) p.connection.teleport(px,py,pz,yaw,pitch)
    console.error('[DR airfield] '+model.id+' '+err)
    return p.tell(Text.red('部署失败，请重新打开电台。'))
  }
  global.drTaskEquipped(p)
  p.tell(Text.green('已进入'+model.name+'驾驶位 · '+model.place+'，机头朝南。'))
}
function drPrimeVehicle(vehicle,names) {
  names.forEach(name=>{
    let gun=vehicle.getGunData(name)
    if (!gun || gun.useBackpackAmmo()) return
    let capacity=gun.get(DrMotorProp.MAGAZINE)
    if (capacity>0) vehicle.modifyGunData(name,g=>g.ammo.set(capacity))
  })
}
// 只随机 X/Z，使用选车玩家或复活参照点的精确脚部 Y。车体落地交给原生物理。
const DrMotorLiving=Java.loadClass('net.minecraft.world.entity.LivingEntity')
function drMotorSite(anchor,model) {
  let level=anchor.level, y=anchor.getY(), border=level.getWorldBorder()
  let rng=level.getRandom(), phase=rng.nextDouble()*6.283185307179586
  if (y<level.getMinBuildHeight() || y+model.height>level.getMaxBuildHeight()) return null
  // 随机起角后交错探查周围方向。仅检查车体所在的已加载区块，不要求下方有平台。
  for (let i=0;i<24;i++) {
    let angle=phase+i*2.39996323, distance=7+7*rng.nextDouble()
    let x=anchor.getX()+Math.cos(angle)*distance, z=anchor.getZ()+Math.sin(angle)*distance
    let x0=x-model.halfWidth, x1=x+model.halfWidth, z0=z-model.rear, z1=z+model.front
    if (!border.isWithinBounds(x0,z0) || !border.isWithinBounds(x1,z1) ||
        !level.hasChunksAt(new BlockPos(Math.floor(x0),Math.floor(y),Math.floor(z0)),
          new BlockPos(Math.floor(x1),Math.floor(y+model.height),Math.floor(z1)))) continue
    // 中心不能埋在实心方块里。车身边缘留出一格给台阶、薄雪与斜坡，不检测地面或炮管外的净空。
    if (!level.noCollision(AABB.of(x-.24,y+.76,z-.24,x+.24,y+1.1,z+.24)) ||
        !level.noCollision(AABB.of(x0,y+1.01,z0,x1,y+model.height,z1))) continue
    let near=level.getEntitiesWithin(AABB.of(x0,y,z0,x1,y+model.height,z1)), occupied=false
    for (let j=0;j<near.size();j++) {
      let e=near.get(j)
      if ((e instanceof DrRadioVehicle || e instanceof DrMotorLiving) && e.isAlive() && !e.isSpectator()) {
        occupied=true
        break
      }
    }
    if (!occupied) return {x:x,y:y,z:z}
  }
  return null
}
// 每个申请人只登记最近一次交付的车辆 UUID。首次成功换车前，不猜测多辆旧车的先后。
const drBlueVehicles={},drBlueTypes={}
const DrBlueCargo=Java.loadClass('net.minecraft.world.entity.item.ItemEntity')
const drBlueTankOwner='DragonRiseBlueRadioTankRequester',drBlueIfvOwner='DragonRiseBlueRadioIfvRequester'
const drBlueVehicleStamp='DragonRiseBlueRadioVehicle'
drMountainLines.forEach(line=>line.models.forEach(model=>{
  drBlueTypes['dragonrise_reforge:'+model.id]=line.id==='tank'?drBlueTankOwner:drBlueIfvOwner
}))
drRetiredTanks.forEach(id=>{drBlueTypes['dragonrise_reforge:'+id]=drBlueTankOwner})
drBlueTypes['dragonrise_reforge:marder_1a1_milan_f1']=drBlueIfvOwner
function drBlueLatest(owner){return 'dr_blue_radio_latest_'+owner}
function drBlueOwner(v){
  let marker=drBlueTypes[String(v.type)]
  if(!marker||!(v instanceof DrRadioVehicle))return ''
  let data=v.getForgePersistentData(),tags=v.getTags()
  if(!data.hasUUID(marker)||data.contains(marker===drBlueTankOwner?drBlueIfvOwner:drBlueTankOwner))return ''
  if(data.contains(drBlueVehicleStamp)&&(!data.hasUUID(drBlueVehicleStamp)||
     String(data.getUUID(drBlueVehicleStamp))!==String(v.uuid)))return ''
  if(tags.contains('drr_transport')||v.persistentData.contains('drr_transport_owner')||
     tags.contains('dr_def_owned')||tags.contains('drc_unit')||tags.contains('dr_patrol')||
     tags.contains('dr_un_patrol')||tags.contains('dr_danger_raid')||tags.contains('dr_s75_enemy'))return ''
  let owner=String(data.getUUID(marker))
  return owner==='00000000-0000-0000-0000-000000000000'?'':owner
}
function drBlueTrack(v){
  let owner=drBlueOwner(v)
  if(!owner)return
  drBlueVehicles[String(v.uuid)]={vehicle:v,owner:owner,next:0}
}
EntityEvents.spawned(e=>drBlueTrack(e.entity))

// 使用原生静默移除，不触发击毁、爆炸或战果。SBW 的 discard 不掉储物格，先交还实际物品。
function drBlueUnload(v,spot){
  let inv=v.getInventory()
  for(let i=0;i<inv.getSlots();i++){
    let stack=inv.getStackInSlot(i)
    if(stack.isEmpty())continue
    let drop=new DrBlueCargo(v.level,spot.getX()+0.5,spot.getY()+0.2,spot.getZ()+0.5,stack.copy())
    drop.setPickUpDelay(10)
    inv.setStackInSlot(i,Item.empty)
    try{
      if(v.level.addFreshEntity(drop))continue
    }catch(err){
      if(v.level.getEntity(drop.uuid)!==drop)inv.setStackInSlot(i,stack)
      throw err
    }
    inv.setStackInSlot(i,stack)
    return false
  }
  return true
}
global.drRetireRescue=(v,valid)=>valid()&&drBlueRetire(v,null,valid)
function drBlueRetire(v,owner,redCheck){
  if(v.isPassenger())return false
  let riders=[],inv=v.getInventory(),cargo=false
  v.getPassengers().forEach(q=>riders.push(q))
  for(let q of riders){
    if(!q.isPlayer()||q.isFake()||!q.isAlive()||q.hasDisconnected()||q.level!==v.level||
       q.getVehicle()!==v||q.isVehicle()||q.getBbWidth()>0.74||q.getBbHeight()>1.95)return false
  }
  for(let i=0;i<inv.getSlots();i++)if(!inv.getStackInSlot(i).isEmpty()){cargo=true;break}
  let needed=riders.length+(cargo?1:0)
  let spots=needed?global.drBlueExitSpots(v.level,v.blockPosition(),needed):[]
  if(spots.length<needed)return false
  for(let i=0;i<riders.length;i++){
    let q=riders[i],pos=spots[i]
    q.stopRiding()
    if(q.isPassenger())return false
    q.connection.teleport(pos.getX()+0.5,pos.getY(),pos.getZ()+0.5,Number(q.yaw)||0,Number(q.pitch)||0)
    q.setMotionX(0)
    q.setMotionY(0)
    q.setMotionZ(0)
    q.fallDistance=0
    q.tell(Text.yellow(redCheck?'红队已呼叫新救援车，你已在旧车旁安全下车。':'车主已召唤新载具，你已在旧车旁安全下车。'))
  }
  if(v.isVehicle()||v.isRemoved()||(redCheck?!redCheck():drBlueOwner(v)!==owner))return false
  if(cargo&&!drBlueUnload(v,spots[riders.length]))return false
  v.getMounts().dropAll()
  v.discard()
  return v.isRemoved()
}
function drBlueSweep(server,onlyOwner){
  let now=server.tickCount,data=server.persistentData
  Object.keys(drBlueVehicles).forEach(id=>{
    let row=drBlueVehicles[id],v=row.vehicle
    if(onlyOwner&&row.owner!==onlyOwner)return
    if(v.isRemoved()){delete drBlueVehicles[id];return}
    if(!onlyOwner&&now<row.next)return
    let key=drBlueLatest(row.owner)
    if(!data.hasUUID(key)||String(data.getUUID(key))===id)return
    // 只核对确实已在该维度入场的实体。区块回载后由 spawned 重新登记，无需强载。
    try{
      if(v.level.getEntity(v.uuid)!==v||String(v.uuid)!==id)return
      row.next=now+40
      if(drBlueOwner(v)!==row.owner||drBlueRetire(v,row.owner))delete drBlueVehicles[id]
    }catch(err){
      if(!row.warned)console.error('[DR blue return] '+id+' '+err)
      row.warned=true
    }
  })
}
function drBlueCommit(p,tank){
  let owner=String(p.uuid),data=p.server.persistentData,key=drBlueLatest(owner),clock=drBlueVehicleKey(p)
  if(drBlueOwner(tank)!==owner||tank.isRemoved()||drRadioSide(p)!=='blue')throw Error('车辆归属校验失败')
  let had=data.contains(clock),old=data.getLong(clock),payTime=!p.hasPermissions(2)
  drBlueTrack(tank)
  try{
    if(payTime)data.putLong(clock,drNow(p.server))
    data.putUUID(key,tank.uuid)
  }catch(err){
    if(payTime){
      if(had)data.putLong(clock,old)
      else data.remove(clock)
    }
    throw err
  }
}
// 沿用原有个人出车时间戳，坦克和步战车共用。
function drBlueVehicleKey(p) { return drKey('rescue',String(p.uuid))+'_end' }
function drBlueVehicleLeft(p) {
  // 每次展示、点击和交车都按当前权限判断，不清除原有时间戳。
  if (p.hasPermissions(2)) return 0
  let data=p.server.persistentData,key=drBlueVehicleKey(p)
  if (!data.contains(key)) return 0
  return Math.max(0,Math.ceil((data.getLong(key)+drRadioKinds.rescue.cooldown*20-drNow(p.server))/20))
}
function drMotorGive(p,model,order) {
  let side=drRadioSide(p), transport=model===drRescueCar
  if (transport) {
    if (side!=='red' || !order) return false
  } else {
    if (order || side!=='blue' || !drRadioAvailable(p) || p.isRemoved() || p.isFake() ||
        p.server.getPlayerList().getPlayer(p.uuid)!==p || !drMountainCurrent(p,model)) return false
    let left=drBlueVehicleLeft(p)
    if (left>0) {
      p.tell(Text.yellow('个人载具冷却剩余 '+left+' 秒。'))
      return false
    }
  }
  if (p.isPassenger()) { p.tell(Text.yellow('请先离开当前载具。')); return false }
  let pos=drMotorSite(p,model)
  if (!pos) { p.tell(Text.yellow('附近落点被挡或占用，请换个位置重试。')); return false }
  let level=p.level, tank=level.createEntity('dragonrise_reforge:'+model.id)
  if (!tank) { p.tell(Text.red('车型暂不可用，请重试。')); return false }
  try {
    // 只标记蓝队通过电台部署的载具。同型号红队救援车与普通车辆不受影响。
    if (side==='blue') {
      let line=drMountainLines.find(route=>route.models.indexOf(model)>=0)
      let marker=line.id==='tank'?drBlueTankOwner:drBlueIfvOwner
      tank.getForgePersistentData().putUUID(marker,p.uuid)
      tank.getForgePersistentData().putUUID(drBlueVehicleStamp,tank.uuid)
    }
    tank.setPositionAndRotation(pos.x,pos.y,pos.z,0,0)
    if (model.skin) tank.setSkinId(model.skin)
    tank.setEnergy(tank.getMaxEnergy())
    // 只装填原生弹匣一次，绝不设置 NPC 巡逻或无限弹药标签。
    drPrimeVehicle(tank,model.weapons || ['Cannon','MachineGun','PassengerMachineGun'])
    if ((model.skin && String(tank.getSkinId())!==model.skin) || tank.getEnergy()<=0 ||
        !level.addFreshEntity(tank) || !tank.isAlive() || tank.isVehicle() || p.isPassenger())
      throw Error('无法安全部署车辆')

    if (!tank.boardSeat(p,0) || tank.getActiveDriver()!==p || tank.getSeatIndex(p)!==0)
      throw Error('无法安全进入驾驶位')
    if (transport) {
      tank.persistentData.putString('drr_transport_owner',String(p.uuid))
      tank.persistentData.putString('drr_car_self',String(tank.uuid))
      if (!tank.addTag('drr_transport') && !tank.getTags().contains('drr_transport')) throw Error('救援车标记失败')
    }
    // 落点、入场、驾驶座校验全部成功后，才开始个人冷却。
    if (!transport) {
      drBlueCommit(p,tank)
    } else if (order.early) drPaySupport(order)
    else order.server.persistentData.putLong(order.free+'_end',drNow(order.server))
    if(transport)p.server.persistentData.putUUID('drr_team_zsl92',tank.uuid)
  } catch(err) {
    if (p.getVehicle()===tank) p.stopRiding()
    if (!tank.isVehicle()) tank.discard()
    console.error('[DR motor] '+model.id+' '+err)
    p.tell(Text.red('未能部署载具，请重新打开电台。'))
    return false
  }
  // 新车成功后才处理旧车。下车或卸货暂时受阻时只延后收车，不回滚已交付的新车。
  if(!transport)drBlueSweep(p.server,String(p.uuid))
  else try{global.drRescueDelivered(tank)}catch(err){console.error('[DR rescue] '+err)}
  global.drTaskEquipped(p)
  if(global.dcSay)global.dcSay(p.server,transport?'truck':'vehicle',drRadioSide(p)||[p])
  p.tell(transport ? Text.green('已进入 UN 涂装 '+model.name+' 救援车驾驶位。') : Text.blue('已进入 '+drMotorLabel(model)+' 驾驶位。'))
  return true
}

function drKitQueue(p,role,joinSide) {
  let id=String(p.uuid)
  if (drKitPending[id]) return
  drKitPending[id]={p:p,tick:p.server.tickCount,side:drRadioSide(p),team:p.getTeam(),role:role,joinSide:joinSide}
  p.closeMenu()
}
function drKitTick(server) {
  Object.keys(drKitPending).forEach(id=>{
    let job=drKitPending[id], p=job.p
    if (server.tickCount===job.tick) return
    delete drKitPending[id]
    try {
      if (!drRadioAvailable(p) || server.getPlayerList().getPlayer(p.uuid)!==p || p.isFake()) return
      if (drRadioSide(p)!==job.side || p.getTeam()!==job.team)
        return p.tell(Text.yellow('队伍或领取状态已变化，请重新打开电台。'))
      if (server.restoreInventories().get(p.uuid) && server.tickCount-job.tick<20) {
        drKitPending[id]=job
        return
      }
      if (p.containerMenu!==p.inventoryMenu || server.restoreInventories().get(p.uuid) ||
          !p.inventoryMenu.getCarried().isEmpty() || !drRadioUsable(p))
        return p.tell(Text.yellow('背包或电台状态已变化，请手持电台重试。'))
      if (job.role===drEngineer && !job.side) drKitJoin(p,job.joinSide,job.role,drKitCapacity(job.role.rifle))
      else if (job.side==='green') {
        if (drAirfieldReady(p,job)) drAirfieldGive(p,job.role)
      }
    } catch(err) {
      console.error('[DR kit] '+id+' '+err)
      p.tell(Text.red(job.role===drEngineer ? '装备发放失败，已保留原装备与备弹。' : '载具部署失败，请重试。'))
    }
  })
}

function drRadioSelect(player) {
  let view, chosen=false, refreshGreen
  global.drMenuOpen(player,Text.gold('便携电台 · 选择阵营'),1,gui=>{
    gui.playerSlots=true
    function choose(side) {
      if (chosen || !drRadioValid(view) || drRadioSide(player)) return
      if (side==='red' || side==='blue') {
        chosen=true
        return drKitQueue(player,drEngineer,side)
      }
      let group=drRadioTeams.green
      let error=drGreenJoin(player.server.getScoreboard(),[String(player.getGameProfile().getName())])
      if (error) {
        refreshGreen()
        return player.tell(Text.yellow(error))
      }
      if (drRadioSide(player)!=='green')
        return player.tell(Text.red('加入队伍失败，请重新打开电台。'))
      chosen=true
      player.tell(Text.green('已加入绿队 · '+group.label))
      drAirSelect(player)
    }
    function kitButton(x,side,teamName) {
      let slot=gui.getSlot(x,0), label=teamName+' · '+drRadioTeams[side].label+' · 点击立即清包发装！'
      slot.setItem(drKitIcon('minecraft:'+side+'_banner',side==='red'?Text.red(label):Text.blue(label),[
        '警告！清空快捷栏、背包、副手和头胸腿装备','原有强化枪械和配件将永久丢失，点击后不再确认',
        '保留鞋子和一台电台，末影箱和贡献点不变',
        'M16A2（30 发）· 步枪备弹设为 180 发'+(side==='red'?' · M72 LAW（1 发）':''),
        side==='red'?'满电维修工具 · 任务指南针 · USMC 2001 头盔、背心和作战裤':
          '满电维修工具 · 任务指南针 · FAST 头盔 · MSV 背心和作战裤',
        '护具无限耐久，绑定诅咒 I，生存模式穿上后无法手动脱下'
      ]))
      global.drMenuButton(player,slot,()=>choose(side))
    }
    kitButton(2,'blue','蓝队')
    kitButton(6,'red','红队')
    let green=gui.getSlot(4,0), lastCount=-1
    refreshGreen=()=>{
      let team=player.server.getScoreboard().getPlayerTeam(drRadioTeams.green.id)
      let count=team?team.getPlayers().size():0
      if (count===lastCount) return
      lastCount=count
      let full=count>=DR_GREEN_LIMIT
      let title='绿队 · '+drRadioTeams.green.label+' · '+count+'/'+DR_GREEN_LIMIT
      green.setItem(drKitIcon('minecraft:green_banner',full?Text.red(title+' · 已满员'):Text.green(title),
        [full?'名额已满，请等待队员退队':'左键加入绿队','离线保留名额，退队后释放']))
      if (view) view.menu.broadcastChanges()
    }
    refreshGreen()
    global.drMenuButton(player,green,()=>choose('green'))
    gui.getSlot(8,0).setItem(Item.of('minecraft:paper').withName(Text.gold(
      player.getTeam() ? '左键选队 · 选择后将离开当前原版队伍' : '左键选队 · 选定后由管理员调队')))
  })
  view=drRadioRemember(player)
  view.refresh=refreshGreen
}

// 蓝队只在补给站选车。电台展示并直接申请当前车型，交车时再次校验。
function drRadioOpen(player) {
  drRadioEnsureTeams(player.server)
  let side=drRadioSide(player)
  if (!side) return drRadioSelect(player)
  if (side==='green') return drAirSelect(player)
  let blue=side==='blue', view,refresh,ordered=false
  let title=drRadioTeams[side].label+' · 便携电台'
  global.drMenuOpen(player,blue?Text.blue(title):Text.red(title),1,gui=>{
    gui.playerSlots=true
    let buttons=[
      {x:2,type:'supply',icon:'dragonrise_reforge:ammo_supply_station'},
      {x:6,type:'air',icon:'minecraft:barrier'},
      {x:8,type:'rescue',icon:'minecraft:barrier',model:blue?null:drRescueCar}
    ]
    function draw(button) {
      let type=button.type, kind=drRadioKinds[type]
      if (blue && type==='rescue') {
        let model=drGarageState(player).model,left=drBlueVehicleLeft(player)
        button.model=model
        let label='呼叫 · '+drMotorLabel(model)
        let title=left?Text.yellow(label+' · '+left+' 秒'):Text.green(label)
        let lines=[left?'个人冷却剩余 '+left+' 秒':'左键直接呼叫，在附近部署并自动入座']
        if (!player.hasPermissions(2)) lines.push('所有车型共用个人冷却 '+kind.cooldown+' 秒')
        lines.push('交付后回收本人旧车，乘员安全下车','车内储物留在旧车旁 · 购车请前往补给站')
        gui.getSlot(button.x,0).setItem(global.drVehicleIcon(model.id,title,lines) || drKitIcon(button.icon,title,lines))
        return
      }
      let quote=drSupportOffer(player,type)
      let cost=quote.price ? '自费 '+quote.price+' 贡献点' : quote.early ? '提前呼叫 · '+global.drFeeText(kind.price) : '免费'
      let air=type==='air',voting=air && drBallot && drBallot.type==='air'
      let label=kind.label+' · '+(voting?'红蓝联合投票中':quote.blocked || cost)
      if (quote.left) label+=(air?' · 全服免费冷却剩余 ':' · 免费冷却剩余 ')+quote.left+' 秒'
      let lines=[(air?'红蓝联合投票':'全服投票')+' 20 秒 · 未投视为同意','个人贡献点 '+global.drPoints(player)]
      if (air) lines.push('投票通过约 10 秒后抵达，抵达后开始计时','全服共用 · 支援 '+kind.duration+' 秒 · 免费支援结束后冷却 '+kind.cooldown+' 秒')
      else if (type==='supply') lines.push('落地后存在 '+kind.duration+' 秒 · 剩余 30 秒提醒','免费站消失后冷却 '+kind.cooldown+' 秒')
      else lines.push('免费发车后冷却 360 秒 · 在你附近部署并自动入座','用于平民救援交接，保留随身物品')
      lines.push('提前呼叫标价 '+global.drFeeText(kind.price)+'，不改变原冷却')
      if (voting) lines.push('请等待当前投票结束')
      else if (quote.blocked) lines.push('执行期间不可重复申请')
      else lines.push(quote.price ? (type==='supply'?'落地成功':'出动成功')+'后由申请人支付，免费恢复时未完成则取消' : quote.early?(air?'左键提前呼叫 · 仍需红蓝联合投票':'左键提前呼叫 · 仍需全服投票'):'左键请求免费支援')
      button.quote=quote
      let caption=quote.blocked||voting ? Text.yellow(label) : quote.price ? Text.gold(label) : Text.green(label)
      let previewId=button.model?button.model.id:kind.vehicle
      let icon=previewId?global.drVehicleIcon(previewId,caption,lines):null
      gui.getSlot(button.x,0).setItem(icon || drKitIcon(button.icon,caption,lines))
    }
    function valid(){ return !ordered && drRadioValid(view) && drRadioSide(player)===side }
    buttons.forEach(button=>{
      draw(button)
      global.drMenuButton(player,gui.getSlot(button.x,0),()=>{
        if (!valid()) return
        if (blue && button.type==='rescue') {
          if (!drMountainCurrent(player,button.model)) {
            refresh()
            return player.tell(Text.yellow('当前车型已变化，请核对后重新点击。'))
          }
          let left=drBlueVehicleLeft(player)
          if (left>0) {
            refresh()
            return player.tell(Text.yellow('个人载具冷却剩余 '+left+' 秒。'))
          }
          ordered=true
          player.closeMenu()
          drMotorGive(player,button.model,null)
          return
        }
        ordered=true
        player.closeMenu()
        drAsk(player,button.type,button.quote,button.model)
      })
    })
    let support=gui.getSlot(4,0)
    support.setItem(drKitIcon('minecraft:emerald',Text.green('请求绿队支援'),
      ['仅本队投票 10 秒 · 至少半数同意即通过','发起人自动同意，超时未投按同意计',
       '通过时将你所在的维度和坐标发送给绿队','每队每 10 秒可发起一次 · 不消耗贡献点']))
    global.drMenuButton(player,support,()=>{
      if(!valid() || String(global.drAirRadioEpoch)!==drAirEpoch)return
      ordered=true
      player.closeMenu()
      global.drRequestGreenSupport(player,side)
    })
    refresh=()=>{
      buttons.forEach(draw)
      if (view && view.menu===player.containerMenu) view.menu.broadcastChanges()
    }
  })
  view=drRadioRemember(player)
  view.refresh=refresh
}
ItemEvents.rightClicked('dragonrise_reforge:radio', event => {
  if (event.hand.name() !== 'MAIN_HAND') return
  if (drRadioUsable(event.player)) drRadioOpen(event.player)
  event.success()
})

// 检查个人车库时沿用原等级迁移。只管理当前可购买车型，默认车和历史权益均不改写。
global.drControlCars=p=>{
  let state=drGarageState(p,true)
  return state.offers.map(o=>({id:o.id,name:o.name,kind:o.kind,owned:o.owned,current:o.id===state.model.id,
    editable:o.base>0}))
}
global.drControlCar=(actor,p,id,expected,current)=>{
  if(!actor.hasPermissions(2)||drRetiredTank(id))return false
  let state=drGarageState(p),o=state.offers.find(row=>row.id===id)
  if(!o||!(o.base>0)||o.owned!==expected||(state.model.id===id)!==current)return false
  let data=p.server.persistentData,next=data.getCompound(state.key).copy()
  next.putBoolean(id,!expected)
  if(expected && state.model.id===id)next.putString('selected',o.kind==='tank'?'leopard_1':'zsl92')
  data.put(state.key,next)
  return data.getCompound(state.key).getBoolean(id)===!expected
}

// Louis 只用现有免费档，点击时再次核对执行中状态和投票锁。
global.louisDispatch=(p,type,commit)=>{
  if((type!=='air'&&type!=='supply')||drBallot||!drRadioAvailable(p)||!drAirVoter(p)||
    String(global.drAirRadioEpoch)!==drAirEpoch)return false
  let q=drSupportOffer(p,type)
  if(q.blocked||q.early||q.price)return false
  if(!commit)return true
  let x=p.getX(),y=p.getY(),z=p.getZ()
  let order={id:String(DrRadioUUID.randomUUID()),player:p,owner:String(p.uuid),server:p.server,
    type:type,side:drRadioSide(p),kind:drRadioKinds[type],key:q.free,free:q.free,early:false,price:0,
    name:String(p.username),level:p.level,getX:()=>x,getY:()=>y,getZ:()=>z}
  if(type==='supply')return drCall(order)
  if(!drLaunch(order))return false
  // Louis 主动邀约由 ack_air 应答，避免同一次出动重复播放电台请求。
  return true
}

global.drRoundRadioPlayer=p=>{
  let id=String(p.uuid),data=p.server.persistentData
  delete drKitPending[id]
  delete drRadioMenus[id]
  for(let prefix of ['dr_vehicle_garage_','dr_tank_garage_','dr_ifv_garage_','dr_mountain_tank_','dr_mountain_ifv_'])data.remove(prefix+id)
  for(let kind of ['supply','rescue','air'])for(let prefix of ['','paid_']){
    let key=drKey(kind,prefix+id)
    data.remove(key+'_pending')
    data.remove(key+'_request')
    if(data.getLong(key+'_end')<=drNow(p.server))data.remove(key+'_end')
  }
}
global.drRoundRadioReset=server=>{drBallot=null;drAirCancel(server,'本局重开')}

global.drBriefCancelRadio=p=>{delete drKitPending[String(p.uuid)];delete drRadioMenus[String(p.uuid)]}
