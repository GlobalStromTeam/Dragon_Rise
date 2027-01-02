const DrBattle = Java.loadClass('com.redabysslucia.dragonrise_reforge.events.BattleScores')
const DrSupplySounds = Java.loadClass('com.atsuishio.superbwarfare.init.ModSounds')
const DrSupplySource = Java.loadClass('net.minecraft.sounds.SoundSource')
const DR_KILL_REWARD = 1
const DR_ENEMIES = ['terrorist', 'terrorist_sniper', 'terrorist_anti_tank', 'terrorist_anti_air', 'terrorist_driver']
EntityEvents.death(event => {
  if (!global.drMissionBomber(event.entity)&&!DR_ENEMIES.some(id => event.entity.type === 'dragonrise_reforge:' + id)) return
  let player = DrBattle.player(event.source.actual || event.source.immediate)
  if (!player || player.isFake()) return
  let balance = global.drPay(player, DR_KILL_REWARD)
  player.displayClientMessage(Text.gold('贡献点 +' + DR_KILL_REWARD + '   余额 ' + balance), true)
})

const DR_ROCKET_PACKS = {
  'superbwarfare:rpg_rocket_standard':{name:'普通火箭弹',count:1,price:2},
  'superbwarfare:javelin_missile':{name:'标枪导弹',count:1,price:4}
}

// 蓝队车载实物每次整份发放，数量与菜单共用；盒装弹药单独补充个人备弹。
const DR_BLUE_AMMO = [
  {id:'superbwarfare:large_shell_ap',name:'坦克穿甲弹',count:40,price:8},
  {id:'superbwarfare:large_shell_he',name:'坦克高爆弹',count:15,price:8},
  {id:'superbwarfare:small_shell_ap',name:'机炮穿甲弹',count:400,price:8},
  {id:'superbwarfare:small_shell_he',name:'机炮高爆弹',count:600,price:8},
  {id:'superbwarfare:heavy_ammo',name:'重型弹药',count:600,price:8},
  {id:'superbwarfare:rifle_ammo',name:'步枪子弹（散装）',count:600,price:8}
]

const DR_REFRESH_COSTS = [1, 2, 3, 4, 5]
const DR_STATION_GUNS=[
  {id:'superbwarfare:mk_14',name:'MK14 EBR 射手步枪',price:50,x:1},
  {id:'superbwarfare:m_60',name:'M60 通用机枪',price:80,x:7}
]
const DR_PARTS = [
  ['scope_coyote',3], ['vertical_grip',2], ['ar_silencer',4], ['ru_silencer',4],
  ['scope_acog',3], ['scope_aimpoint_t2',3], ['scope_eotech_551',3], ['scope_pso_1',3],
  ['triangle_grip',2], ['grip_cqr_gen2',2], ['grip_vertical_bipod',2],
  ['muzzle_brake_ar',3], ['muzzle_brake_ru',3], ['handgun_silencer',4]
]

// 仅限普通补给站。按 SBW 研究稀有度定基础价，核心组合上调一档，最高 40 点。
const DR_PERK_GROUPS = [
  ['子弹模组 · 普通',10,'flame_blade silver_blade aqua_bullet poisonous_bullet incendiary_bullet longer_wire riot_bullet silver_bullet'],
  ['子弹模组 · 普通 · 核心',20,'jhp_bullet'],
  ['子弹模组 · 稀有',20,'frostmourne cupid_arrow arrsow_discord he_bullet shatter_caps acid_bullet'],
  ['子弹模组 · 稀有 · 核心',40,'micro_missile ap_bullet super_heavy_bullet'],
  ['子弹模组 · 史诗',40,'blade_bullet homing_bullet chain_lightning phase_penetrating_bullet phosphorus_flame_bullet cluster_bomb rusted_blade'],
  ['子弹模组 · 传说',40,'irradiation_bullet'],
  ['功能模组 · 普通',10,'eager_edge field_doctor triple_tap powerful_attraction quickdraw snapshot_sights'],
  ['功能模组 · 稀有',20,'cast_no_shadows powerful_cooler subsistence fourth_times_charm regeneration'],
  ['功能模组 · 稀有 · 核心',40,'heal_clip'],
  ['功能模组 · 史诗',40,'backpack_linked_magazine adrenaline_rush turbo_charger striving_for_perfection shadows_of_sword'],
  ['功能模组 · 传说',40,'practice_makes_perfect intelligent_chip'],
  ['伤害模组 · 普通 · 核心',20,'brain_storm gutshot_straight'],
  ['伤害模组 · 普通',10,'desperado firefly head_seeker high_impact_reserves magnificent_howl volt_overload'],
  ['伤害模组 · 稀有',20,'crushing_force one_two_punch steady_resolve vorpal_weapon'],
  ['伤害模组 · 稀有 · 核心',40,'killing_tally kill_clip monster_hunter'],
  ['伤害模组 · 史诗',40,'fair_means target_lock battle_of_wits stop_gap invisible_blade_sharpness'],
  ['伤害模组 · 传说',40,'soul_reaver']
]
const DR_SHOP_EXCLUDED='beast_bullet'
const drShopCatalog={}
let drShopGoods=null
function drShopPools() {
  if (!drShopGoods) {
    let perks=[]
    DR_PERK_GROUPS.forEach(group=>group[2].split(' ').forEach(id=>perks.push([id,group[1],group[0]])))
    let available=g=>g[0]!==DR_SHOP_EXCLUDED && !Item.of('superbwarfare:'+g[0]).isEmpty()
    drShopGoods={part:DR_PARTS.filter(available),perk:perks.filter(available)}
  }
  return drShopGoods
}

const DR_STATION_TICKS = 180 * 20
const DR_STATION_WARNINGS = [60, 30, 15]
const DR_AIRDROP_WARNINGS = [30]
const DR_SHOP_TAG = 'dr_supply_shop'
if (!global.drStations) global.drStations = {}
const drStations = global.drStations

// 只清理该站个人商品缓存。旧四选项中仍有效的商品保留，刷新次数和玩家背包不动。
function drShopClearExcluded(tag) {
  let stale=[]
  tag.getAllKeys().forEach(key=>{
    if ((String(key).startsWith('dr_parts_') || String(key).startsWith('dr_perk_')) &&
        String(tag.getString(key)).includes(DR_SHOP_EXCLUDED))
      stale.push(String(key))
  })
  stale.forEach(key=>{
    let keep=String(tag.getString(key)).split(',').filter(id=>!id.includes(DR_SHOP_EXCLUDED))
    if (keep.length) tag.putString(key,keep.join(','))
    else tag.remove(key)
  })
}
// /reload 后旧窗口的点击闭包还持有旧商品及报价。先撤销查看资格，再关闭对应窗口。
function drShopCloseStale(entry) {
  Object.keys(entry.viewers).forEach(id=>{
    let v=entry.viewers[id]
    if (v.catalog===drShopCatalog) return
    delete entry.viewers[id]
    if (!v.player.hasDisconnected() && v.player.containerMenu===v.menu) v.player.closeMenu()
  })
}

function drTrackStation(station) {
  if (!station.getTags().contains(DR_SHOP_TAG)) return null
  let key = String(station.uuid), tag = station.persistentData
  let now = station.level.getTime()
  if(station.getTags().contains('dr_airdrop')){
    // 仅电台空投。按原落地刻换算旧站，不因重开菜单或加载区块延长寿命。
    let ticks=global.drRadioSupplyTicks(),old=tag.getInt('dr_station_duration')||120*20
    if(!tag.contains('dr_expires'))tag.putLong('dr_expires',now+ticks)
    else if(old>ticks){
      let end=tag.getLong('dr_expires')-old+ticks
      tag.putLong('dr_expires',end)
      let owner=String(tag.getString('dr_radio_key')),data=station.level.server.persistentData
      if(owner.startsWith('dr_radio_supply_')&&String(data.getString(owner+'_entity'))===key)
        data.putLong(owner+'_end',Math.min(end,data.getLong(owner+'_end')))
    }
    if(old!==ticks||!tag.contains('dr_station_duration'))tag.putInt('dr_station_duration',ticks)
  }else if (!tag.contains('dr_expires')) {
    tag.putLong('dr_expires', now + DR_STATION_TICKS)
  } else if (!tag.contains('dr_station_duration') && tag.getLong('dr_expires') > now) {
    // v3.4 的到期时间按落地后 120 秒计算。仅迁移一次，已过期的站不复活。
    tag.putLong('dr_expires', tag.getLong('dr_expires') + DR_STATION_TICKS - 120 * 20)
  }
  if (!tag.contains('dr_station_duration')) tag.putInt('dr_station_duration', DR_STATION_TICKS)
  if (!drStations[key] || drStations[key].station !== station) {
    drStations[key] = { station: station, viewers: {} }
  }
  let entry=drStations[key]
  if (entry.catalog!==drShopCatalog) {
    drShopCloseStale(entry)
    drShopClearExcluded(tag)
    entry.catalog=drShopCatalog
  }
  return entry
}

EntityEvents.spawned('dragonrise_reforge:ammo_supply_station', e => { drTrackStation(e.entity) })

function drStationOpen(station) {
  return station.isAlive() && station.getTags().contains(DR_SHOP_TAG) &&
    station.level.getTime() < station.persistentData.getLong('dr_expires')
}

// 重载时已在世界中的补给站不会重新触发 spawned，只在首刻补登记一次。
let drScanStations = true
ServerEvents.tick(e => {
  if (drScanStations) {
    drScanStations = false
    Object.keys(drStations).forEach(key=>drShopCloseStale(drStations[key]))
    e.server.players.forEach(p=>drBodyRestore(p,false))
    e.server.getEntities().forEach(entity => {
      if (entity.type === 'dragonrise_reforge:ammo_supply_station') drTrackStation(entity)
    })
    console.info('[Dragon Rise] supply-v4 dual pool active: tag=dr_supply_shop, rows=3, radio lifetime=60s, warning=30s')
  }
  Object.keys(drStations).forEach(key => {
    let entry = drStations[key], station = entry.station, tag = station.persistentData
    if (!drStationOpen(station)) {
      Object.keys(entry.viewers).forEach(id => {
        let view = entry.viewers[id]
        if (!view.player.hasDisconnected() && view.player.containerMenu === view.menu) view.player.closeMenu()
      })
      if (station.isAlive() && station.getTags().contains(DR_SHOP_TAG)) {
        if (!tag.getBoolean('dr_station_ended') && typeof global.drSupplyStationEnded === 'function') {
          tag.putBoolean('dr_station_ended', true)
          try {
            global.drSupplyStationEnded(station)
          } catch (err) {
            console.error('[Dragon Rise] station end callback failed for ' + key + ': ' + err)
          }
        }
        station.discard()
      }
      delete drStations[key]
    } else {
      Object.keys(entry.viewers).forEach(id=>{
        let v=entry.viewers[id]
        if (drShopValid(v.player,entry,v.menu)) return
        delete entry.viewers[id]
        if (!v.player.hasDisconnected() && v.player.containerMenu===v.menu) v.player.closeMenu()
      })
      let seconds = Math.ceil((tag.getLong('dr_expires') - station.level.getTime()) / 20)
      // 仅在对应秒内广播，区块重新加载时不补发已错过的旧提醒。
      let warnings=station.getTags().contains('dr_airdrop')?DR_AIRDROP_WARNINGS:DR_STATION_WARNINGS
      if (warnings.indexOf(seconds) < 0 || tag.getBoolean('dr_warned_' + seconds)) return
      let message = Text.yellow('补给站（X ' + Math.floor(station.getX()) + '，Z ' + Math.floor(station.getZ()) + '）将在 ' + seconds + ' 秒后消失！')
      e.server.players.forEach(p => p.tell(message))
      tag.putBoolean('dr_warned_' + seconds, true)
    }
  })
  drSwapTick(e.server)
})

// AmmoSupplierItem.use 的玩家分支。直接写入玩家能力，避免消耗背包物品或转存副手箱。
function drBuyAmmo(player, supplier, price) {
  if (player.getCooldowns().isOnCooldown(supplier)) {
    player.displayClientMessage(Text.yellow('弹药补给冷却中，请稍后再试。'), true)
    return false
  }
  if (global.drPoints(player) < price) {
    player.tell(Text.red('贡献点不足，需要 ' + price + ' 贡献点。'))
    return false
  }
  let ammo = supplier.getType(), amount = supplier.getAmmoToAdd()
  let before = ammo['get(net.minecraft.world.entity.player.Player)'](player)
  if (ammo.getLimit() - before < amount) {
    player.displayClientMessage(Text.translate('item.superbwarfare.ammo_supplier.fail'), true)
    return false
  }
  ammo['add(net.minecraft.world.entity.player.Player,int)'](player, amount)
  let after = ammo['get(net.minecraft.world.entity.player.Player)'](player)
  if (after !== before + amount) {
    if (after !== before) ammo['set(net.minecraft.world.entity.player.Player,int)'](player, before)
    player.tell(Text.red('弹药未能完整入账，未扣除贡献点。'))
    return false
  }
  let balance = global.drPay(player, -price)
  player.tell(Text.green('弹药已存入 +' + amount + ' 发' + global.drExpense(price,'，') + '，余额 ' + balance))
  console.info('[Dragon Rise] ammo ' + ammo.translationKey + ' ' + before + ' -> ' + after + ', cost=' + price)
  player.getCooldowns().addCooldown(supplier, 10)
  player.level.playSound(null, player.getX(), player.getY(), player.getZ(), DrSupplySounds.BULLET_SUPPLY.get(), DrSupplySource.PLAYERS, 1, 1)
  player.displayClientMessage(Text.translate('item.superbwarfare.ammo_supplier.supply', Text.translate(ammo.translationKey), amount), true)
  return true
}

// 轮次与该站原有个人刷新计数一致。用 1 开始标记，未购买时 getInt 返回 0。
function drSoldKey(kind,id){return 'dr_sold_'+kind+'_'+id}
function drSold(tag,kind,id,used){return tag.getInt(drSoldKey(kind,id))===used+1}

// 已关窗并恢复背包。成交、扣款和限购标记一起提交，任何一步失败都还原原格和余额。
function drPurchase(player,station,item,price,kind,used) {
  let gun=kind==='gun',id=String(player.uuid),tag=station.persistentData
  if(item.isEmpty()||item.getCount()!==1||String(item.id)==='superbwarfare:'+DR_SHOP_EXCLUDED)return false
  if(!drShopNearby(player,station)||player.containerMenu!==player.inventoryMenu)return false
  let key=drSoldKey(kind,id),previous=tag.getInt(key)
  if(!gun&&(tag.getInt('dr_refresh_count_'+id)!==used||drSold(tag,kind,id,used)))return false
  let before=global.drPoints(player),inv=player.getInventory()
  if(before<price){player.tell(Text.red('贡献点不足，需要 '+price+' 贡献点。'));return false}
  if(gun){
    if(global.drRadioSide(player)!=='red'||!global.drIsPrimary(item))return false
    if(!global.drCanBuyPrimary(player)){
      player.tell(Text.red('已携带两把主武器，请先存放一把。未扣除贡献点。'))
      return false
    }
  }
  let slot=-1
  // 配件和模组可并入同种堆叠，枪械必须有独立空格。
  if(!gun)for(let i=0;i<36;i++){
    let prior=inv.getItem(i)
    if(!prior.isEmpty()&&prior.getCount()<prior.getMaxStackSize()&&DrSwapStack.isSameItemSameTags(prior,item)){
      slot=i
      break
    }
  }
  if(slot<0)for(let i=0;i<36;i++)if(inv.getItem(i).isEmpty()){slot=i;break}
  if(slot<0){player.tell(Text.red('背包已满，未扣除贡献点。'));return false}
  let old=inv.getItem(slot),next=old.isEmpty()?item.copy():old.copy()
  next.setCount(old.getCount()+1)
  try{
    inv.setItem(slot,next)
    if(!DrSwapStack.matches(inv.getItem(slot),next))throw Error('写入背包失败')
    if(global.drPay(player,-price)!==before-price)throw Error('扣款异常')
    if(!gun){
      tag.putInt(key,used+1)
      if(!drSold(tag,kind,id,used))throw Error('限购记录写入失败')
    }
  }catch(err){
    inv.setItem(slot,old)
    if(!gun){
      if(previous)tag.putInt(key,previous)
      else tag.remove(key)
    }
    global.drRefund(player,before,price)
    console.error('[DR purchase] '+id+' '+err)
    player.tell(Text.red('购买失败，物品、余额及购买次数已还原。'))
    return false
  }finally{
    inv.setChanged()
    player.inventoryMenu.broadcastChanges()
    player.sendInventoryUpdate()
  }
  player.tell(Text.green('购买成功'+global.drExpense(price,'，')+'，余额 '+(before-price)+(gun?'。':'。本轮该商品已售罄。')))
  return true
}

function drBuyStationGun(job){
  let p=job.p,q=job.goods
  if(job.side!=='red'||global.drRadioSide(p)!=='red'||!q||q.catalog!==drShopCatalog||q.claimed)return
  let row=DR_STATION_GUNS.find(g=>g.id===q.id)
  if(!row||global.drCost(p,row.price)!==q.price)return
  q.claimed=true
  let item=Item.of(row.id).copy()
  if(item.isEmpty()||String(item.id)!==row.id||!global.drIsPrimary(item))
    return p.tell(Text.red('枪械暂不可用，未扣除贡献点。'))
  // 沿用高级补给站的原生弹匣规则。菜单图标及其显示名称不会交付给玩家。
  let gun=DrSwapGun.from(item),capacity=Number(DrSwapGun.getDefault(row.id).getMagazine().get(0))
  if(!(capacity>0))return p.tell(Text.red('枪械弹容量异常，未扣除贡献点。'))
  gun.ammo.set(capacity)
  gun.save()
  if(DrSwapGun.from(item).ammo.get()!==capacity)return p.tell(Text.red('装填失败，未扣除贡献点。'))
  drPurchase(p,job.station,item,q.price,'gun',0)
}

ItemEvents.entityInteracted(event => {
  if (event.target.type !== 'dragonrise_reforge:ammo_supply_station' || event.hand.name() !== 'MAIN_HAND') return
  let player = event.player, station = event.target
  let entry = drTrackStation(station)
  if (!entry) return
  if (drStationOpen(station)) drShopOpen(player,entry)
  event.success()
})

function drShopNearby(p,s) {
  if(global.drRoundLocked(p))return false
  return !p.hasDisconnected() && p.isAlive() && !p.isFake() && !p.isSpectator() &&
    drStationOpen(s) && p.level===s.level && p.distanceToEntitySqr(s)<=64
}
function drShopValid(p,entry,menu) {
  let v=entry.viewers[String(p.uuid)]
  return !!v && v.catalog===drShopCatalog && v.player===p && v.menu===menu && p.containerMenu===menu && p.getTeam()===v.team &&
    global.drRadioSide(p)===v.side && drShopNearby(p,entry.station) && global.drFeeValid(p,v.waived)
}
// 只有当前可用的蓝队补给站窗口能结算。价格和路线在点击时复核，不拿菜单里的旧车型直接写档。
const DrShopVehicles=Java.loadClass('net.minecraftforge.registries.ForgeRegistries').ENTITY_TYPES
const DrShopId=Java.loadClass('net.minecraft.resources.ResourceLocation')
const DrVehicleContainer=Java.loadClass('com.atsuishio.superbwarfare.item.container.ContainerBlockItem')
// 与模组创造栏使用同一集装箱工厂。只替换 display，保留 BlockEntityTag.EntityType 供客户端绘制车型。
global.drVehicleIcon=(id,title,lines)=>{
  let name=id.includes(':')?id:'dragonrise_reforge:'+id, key=new DrShopId(name)
  if (!DrShopVehicles.containsKey(key)) return null
  let stack=DrVehicleContainer.createInstance(DrShopVehicles.getValue(key))
  if (!stack || stack.isEmpty()) return null
  let tag=stack.getOrCreateTag()
  if (String(tag.getCompound('BlockEntityTag').getString('EntityType'))!==name) return null
  tag.put('display',drBodyIcon('minecraft:paper',title,lines).nbt.getCompound('display').copy())
  return stack
}

// 只写申请人的车库和贡献点。生成、装填、入座和冷却都留给电台直呼。
function drGarageChoose(p,shown) {
  let state=global.drVehicleShop(p)
  if (!state || !shown) return
  let live=state.offers.find(row=>row.id===shown.id)
  if (!live || live.id==='t72b3' || live.id==='amx56' || live.owned!==shown.owned || live.price!==shown.price ||
      !DrShopVehicles.containsKey(new DrShopId('dragonrise_reforge:'+shown.id)))
    return p.tell(Text.yellow('车型或报价已变化，请重新确认。'))
  if (live.id===state.chosen) return p.tell(Text.aqua('当前已选 '+live.name+'。'))
  let balance=global.drPoints(p),cost=live.price
  if (balance<cost) return p.tell(Text.red('贡献点不足，需要 '+cost+'，当前 '+balance+'。'))
  let data=p.server.persistentData, prior=data.getCompound(state.key),next=prior.copy()
  next.putBoolean(live.id,true)
  next.putString('selected',live.id)
  try {
    if (cost>0 && global.drPay(p,-cost)!==balance-cost) throw Error('余额异常')
    data.put(state.key,next)
    if (String(data.getCompound(state.key).getString('selected'))!==live.id ||
        !data.getCompound(state.key).getBoolean(live.id)) throw Error('车库写入失败')
  } catch (err) {
    data.put(state.key,prior)
    global.drRefund(p,balance,cost)
    console.error('[DR garage] '+err)
    return p.tell(Text.red('选购失败，原车型和余额已保留。'))
  }
  p.tell(Text.green((live.owned?'已切换至 ':'已解锁并选中 ')+live.name+
    global.drExpense(cost,' · ')+'。请使用便携电台呼叫。'))
}
function drShopOpen(player,entry) {
  let station=entry.station, viewerId=String(player.uuid), bought=false, menu
  let team=player.getTeam(),side=global.drRadioSide(player),blue=side==='blue'
  let ammo=blue?null:drLauncherAmmo(player),waived=global.drWaived(player)
  let view={player:player,team:team,side:side,waived:waived,catalog:drShopCatalog}
  function valid() {
    return !bought && entry.viewers[viewerId]===view && drShopValid(player,entry,menu)
  }
  // 火箭弹直接在当前窗口购买，其他实物交易仍等关窗还原后执行。
  function submit(type,goods) {
    if (!valid() || drSwapOrders[viewerId]) return
    bought=true
    player.closeMenu()
    drSwapOrders[viewerId]={type:type,waived:waived,p:player,station:station,team:team,side:side,
      tick:player.server.tickCount,goods:goods}
  }
  global.drMenuOpen(player,Text.translate('item.dragonrise_reforge.ammo_supply_station'),3,gui=>{
    gui.playerSlots=true
    gui.closed=()=>{if (entry.viewers[viewerId]===view) delete entry.viewers[viewerId]}
    let box=blue?gui.getSlot(3,0):gui.getSlot(1,0)
    let upgrade=blue?gui.getSlot(8,0):gui.getSlot(7,0)
    let supplier=Item.of('superbwarfare:rifle_ammo_box').getItem(),boxPrice=global.drCost(player,1)
    box.setItem(drBodyIcon('superbwarfare:rifle_ammo_box',Text.gold((blue?'盒装步兵弹药 · ':'盒装步枪弹药 · ')+global.drFeeText(1)),
      ['左键补充 '+supplier.getAmmoToAdd()+' 发步枪备弹','直接存入备弹，容量不足不扣费']))
    global.drMenuButton(player,box,()=>{
      if (!valid()) return
      try { drBuyAmmo(player,supplier,boxPrice) }
      catch (err) { console.error('[DR ammo] '+err); player.tell(Text.red('弹药交易异常，请核对弹药和余额。')) }
      draw()
    })
    if (blue) {
      // 首行连续七格按坦克、通用、机炮排列，第八格留空，第九格为人物升级。盒装只加个人备弹。
      let layout={
        large_shell_ap:[0,'坦克主炮 · 穿甲','大口径炮弹'],
        large_shell_he:[1,'坦克主炮 · 高爆','大口径炮弹'],
        small_shell_ap:[5,'步战机炮 · 穿甲','小口径炮弹'],
        small_shell_he:[6,'步战机炮 · 高爆','小口径炮弹'],
        heavy_ammo:[2,'重型弹药','重机枪用 · 豹一及本组步战车不使用'],
        rifle_ammo:[4,'散装步枪子弹','车载机枪用 · 适配步战车及部分坦克']
      }
      DR_BLUE_AMMO.forEach(pack=>{
        let pos=layout[pack.id.split(':')[1]],slot=gui.getSlot(pos[0],0),price=global.drCost(player,pack.price)
        let title=pos[1]+' ×'+pack.count+' · '+global.drFeeText(pack.price)
        let caption=pos[0]<=1?Text.gold(title):pos[0]>=5?Text.aqua(title):Text.green(title)
        slot.setItem(drBodyIcon(pack.id,caption,
          [pos[2],'左键购买 '+pack.count+' 发实物 · 放入背包后转入载具','空间不足不扣费，不增加个人备弹']))
        global.drMenuButton(player,slot,()=>submit('vehicleAmmo',{id:pack.id,price:price,catalog:drShopCatalog}))
      })
    } else {
      let rocket=gui.getSlot(2,0),bench=gui.getSlot(4,1)
      if (ammo.reason) {
        rocket.setItem(drBodyIcon('minecraft:barrier',Text.yellow('火箭筒弹药 · 暂不可购买'),
          [ammo.reason,'M72 LAW、AT4、RPG-7 使用普通火箭弹','标枪使用标枪导弹']))
      } else {
        let pack=DR_ROCKET_PACKS[ammo.id]
        rocket.setItem(drBodyIcon(ammo.id,Text.gold(pack.name+' ×'+pack.count+' · '+global.drFeeText(pack.price)),
          ['发射器 · '+ammo.name,'同时携带两种发射器时以主手为准','左键连续购买 · 直接入包，按原生方式装填']))
        let buying=false,lastClick=null
        global.drMenuButton(player,rocket,click=>{
          if(!valid()||drSwapOrders[viewerId]||buying||lastClick===click)return
          buying=true
          lastClick=click
          try{drBuyRocket(player,menu,ammo)}
          catch(err){console.error('[DR rocket] '+err);player.tell(Text.red('火箭弹交易异常，请核对背包和余额。'))}
          finally{buying=false}
          if(valid())draw()
        })
      }
      bench.setItem(drBodyIcon('superbwarfare:reforging_table',Text.aqua('枪械重塑台 · 武器改装'),
        ['左键进入 · 放入枪械和对应模组','确认重塑后取回成品，关闭时返还留在台内的物品']))
      global.drMenuButton(player,bench,()=>submit('bench'))
    }
    global.drMenuButton(player,upgrade,()=>{
      if (!valid()) return
      if (!side) return player.tell(Text.yellow('请先使用便携电台加入阵营。'))
      bought=true
      drUpgradeOpen(player,entry)
    })

    // 蓝队在同一个窗口完成选购，两排车型只共享一个选中标记。
    let redraw=[]
    function draw() {
      let balance='贡献点余额 · '+global.drPoints(player)
      upgrade.setItem(drBodyIcon('minecraft:golden_apple',Text.gold(blue?'人物升级':'升级'),
        [balance,side==='red'?'防弹插板、体魄强化、反坦克发射器':'防弹插板、体魄强化','左键查看等级与费用']))
      redraw.forEach(fn=>fn(balance))
    }
    if (blue) {
      let initial=global.drVehicleShop(player),readyAt=0
      let tanks=initial.offers.filter(o=>o.kind==='tank')
      let infantry=initial.offers.filter(o=>o.kind==='ifv')
      let cards=[]
      tanks.forEach((o,i)=>cards.push({id:o.id,slot:gui.getSlot(5-tanks.length+2*i,1)}))
      infantry.forEach((o,i)=>cards.push({id:o.id,slot:gui.getSlot(1+2*i,2)}))
      redraw.push(balance=>{
        let state=global.drVehicleShop(player)
        if (!state) return
        cards.forEach(card=>{
          let offer=state.offers.find(o=>o.id===card.id),icon=null
          if (offer) {
            let selected=offer.id===state.chosen
            let action=selected?'当前选中':offer.owned?'已解锁 · 免费切换':global.drFeeText(offer.base)
            let title=offer.name+' · '+action
            icon=global.drVehicleIcon(offer.id,selected?Text.green(title):offer.owned?Text.aqua(title):Text.gold(title),
              [balance,selected?'已选中此车型':offer.owned?'左键切换，不重复扣费':'左键购买并选中'+global.drExpense(offer.price,' · '),
               '选购不出车，使用便携电台直接呼叫','所有车型共用个人冷却，换车不重置'])
          }
          card.shown=icon?offer:null
          card.slot.setItem(icon || Item.of('minecraft:barrier').withName(Text.red('车型不可用')))
        })
      })
      cards.forEach(card=>global.drMenuButton(player,card.slot,()=>{
        if (!valid() || !card.shown || player.server.tickCount<readyAt) return
        readyAt=player.server.tickCount+6
        drGarageChoose(player,card.shown)
        draw()
      }))
    } else if (side==='red' || side==='green') {
      if(side==='red')DR_STATION_GUNS.forEach(gun=>{
        let slot=gui.getSlot(gun.x,1),price=global.drCost(player,gun.price)
        redraw.push(balance=>{
          slot.setItem(drBodyIcon(gun.id,Text.gold(gun.name+' · '+global.drFeeText(gun.price)),
            ['卓越前线 · 左键购买一把，含一匣弹药','不限购，不消耗配件或模组次数','非创造模式最多携带两把主武器',balance]))
        })
        global.drMenuButton(player,slot,()=>submit('stationGun',{id:gun.id,price:price,catalog:drShopCatalog}))
      })
      let tag=station.persistentData, countKey='dr_refresh_count_'+viewerId
      let partKey='dr_parts_'+viewerId, perkKey='dr_perk_'+viewerId
      let pools=drShopPools(), refresh=gui.getSlot(7,2), readyAt=0
      let used=tag.getInt(countKey)
      // 旧版共用 dr_parts_。按 ID 归入正确的池，只补抽缺失项，重开和迁移均不消耗刷新次数。
      let legacy=String(tag.getString(partKey)).split(',')
      // Rhino 在条件块里不会可靠地绑定函数声明，先初始化回调再创建两个商品位。
      let ready=offer=>{
        if (!valid() || player.server.tickCount<readyAt || !offer.item || offer.item[0]===DR_SHOP_EXCLUDED) return false
        if (String(tag.getString(offer.key))!==offer.item[0] || tag.getInt(countKey)!==used) {
          player.tell(Text.yellow('商品已变化，请重新打开补给站。'))
          return false
        }
        return true
      }
      let display=(kind,key,x,label,saved)=>{
        let pool=pools[kind], slot=gui.getSlot(x,2)
        let item=null
        for (let id of saved) {
          item=pool.find(row=>row[0]===id)
          if (item) break
        }
        if (!item) item=pool[Math.floor(Math.random()*pool.length)]
        if (item) tag.putString(key,item[0])
        else tag.remove(key)
        let offer={key:key,kind:kind,item:item}
        redraw.push(balance=>{
          let g=offer.item
          if (!g) {
            slot.setItem(Item.of('minecraft:barrier').withName(Text.red(label+'暂不可用')))
            return
          }
          if(drSold(tag,kind,viewerId,used)){
            let title=Text.red(label+' · 本轮已售罄')
            slot.setItem(drBodyIcon('superbwarfare:'+g[0],title,
              [g[2]||label,used>=DR_REFRESH_COSTS.length?'本站刷新次数已用尽':'成功刷新后可再次购买',balance]))
            return
          }
          let price=global.drCost(player,g[1])
          let title=Text.translate('item.superbwarfare.'+g[0]).append(Text.gold(' · '+global.drFeeText(g[1])))
          slot.setItem(drBodyIcon('superbwarfare:'+g[0],title,
            [g[2] || label,'左键购买当前商品 ×1'+global.drExpense(price,' · '),balance,'每人每轮限购一件 · 两种商品独立计次']))
        })
        global.drMenuButton(player,slot,()=>{
          if (!ready(offer)) return
          if(drSold(tag,kind,viewerId,used))return player.tell(Text.yellow('本轮该商品已售罄。'))
          let g=offer.item
          submit('goods',{kind:kind,id:g[0],price:global.drCost(player,g[1]),used:used,catalog:drShopCatalog})
        })
        return offer
      }
      let part=display('part',partKey,1,'枪械配件',legacy)
      let perk=display('perk',perkKey,4,'武器模组',[String(tag.getString(perkKey))].concat(legacy))
      redraw.push(balance=>{
        let fee=used>=DR_REFRESH_COSTS.length?'次数已用尽':global.drFeeText(DR_REFRESH_COSTS[used])
        refresh.setItem(drBodyIcon('minecraft:clock',Text.gold('刷新两件商品 · '+fee),
          ['左键同时更换两件商品，只扣一次费用','刷新成功后恢复两项购买次数','本站已刷新 '+used+'/'+DR_REFRESH_COSTS.length+' 次',balance]))
      })
      global.drMenuButton(player,refresh,()=>{
        if (!ready(part) || !ready(perk)) return
        if (used>=DR_REFRESH_COSTS.length) return player.tell(Text.yellow('本站刷新次数已用尽，仍可购买未售罄商品。'))
        let cost=global.drCost(player,DR_REFRESH_COSTS[used]),balance=global.drPoints(player)
        if (balance<cost) return player.tell(Text.red('贡献点不足，刷新需要 '+cost+'。'))
        let other=offer=>{
          let choices=pools[offer.kind].filter(g=>g[0]!==offer.item[0])
          return choices[Math.floor(Math.random()*choices.length)]
        }
        let nextPart=other(part), nextPerk=other(perk)
        if (!nextPart || !nextPerk) return player.tell(Text.yellow('可替换商品不足，未扣费。'))
        readyAt=player.server.tickCount+4
        try {
          if (global.drPay(player,-cost)!==balance-cost) throw Error('余额异常')
          tag.putString(partKey,nextPart[0])
          tag.putString(perkKey,nextPerk[0])
          tag.putInt(countKey,used+1)
          if(tag.getInt(countKey)!==used+1||String(tag.getString(partKey))!==nextPart[0]||
              String(tag.getString(perkKey))!==nextPerk[0])throw Error('商品轮次保存失败')
        } catch (err) {
          tag.putString(partKey,part.item[0])
          tag.putString(perkKey,perk.item[0])
          tag.putInt(countKey,used)
          global.drRefund(player,balance,cost)
          console.error('[DR refresh] '+err)
          return player.tell(Text.red('刷新失败，原商品和余额已保留。'))
        }
        part.item=nextPart
        perk.item=nextPerk
        used++
        draw()
      })
    } else {
      gui.getSlot(4,2).setItem(Item.of('minecraft:barrier').withName(Text.yellow('使用便携电台加入阵营后开放')))
    }
    draw()
  })
  menu=player.containerMenu
  view.menu=menu
  entry.viewers[viewerId]=view
}

const DrBodyUUID=Java.loadClass('java.util.UUID')
// 升级。价格从第一级开始，数组长度即等级上限。速度按百分点相加，再与其他倍率相乘。
const drBodyConfig = {
  plate: {name:'购买防弹插板', prices:[3,4,5,6,7,8,9,10,11,12], health:2, percent:-2},
  fitness: {name:'体魄强化', prices:[4,5,6,7,8,9], percent:5}
}
const DrBodyAttrs = Java.loadClass('net.minecraft.world.entity.ai.attributes.Attributes')
const DrBodyInstance = Java.loadClass('net.minecraft.world.entity.ai.attributes.AttributeInstance')
const DrBodyModifier = Java.loadClass('net.minecraft.world.entity.ai.attributes.AttributeModifier')
const DrBodyOp = Java.loadClass('net.minecraft.world.entity.ai.attributes.AttributeModifier$Operation')
const drBodyHealthId=DrBodyUUID.fromString('c7fd44d1-37d0-4862-9831-1950a5be7001')
const drBodySpeedId=DrBodyUUID.fromString('c7fd44d1-37d0-4862-9831-1950a5be7002')
function drBodyKey(p,kind) { return 'dr_body_'+kind+'_'+p.uuid }
function drBodyLevels(p) {
  let data=p.server.persistentData
  function read(kind) {
    return Math.min(drBodyConfig[kind].prices.length,Math.max(0,data.getInt(drBodyKey(p,kind))))
  }
  return {plate:read('plate'),fitness:read('fitness')}
}
function drBodyPercent(levels) {
  return levels.fitness*drBodyConfig.fitness.percent+levels.plate*drBodyConfig.plate.percent
}
function drBodySet(instance,id,name,amount,op) {
  let old=instance.getModifier(id)
  if (old) {
    if (String(old.getName())!==name) throw Error('Attribute UUID conflict '+id)
    if (old.getAmount()===amount && old.getOperation()===op && amount!==0) return
    instance['removeModifier(java.util.UUID)'](id)
  }
  if (amount!==0) instance.addPermanentModifier(new DrBodyModifier(id,name,amount,op))
}
// 在副本上预览，包含装备、药水和属性上下限。只在结算或恢复时写入真实属性。
function drBodyStats(p,levels,preview) {
  function attr(type) {
    let instance=p.getAttribute(type)
    if (!preview) return instance
    let copy=new DrBodyInstance(type,ignored=>{})
    copy.replaceFrom(instance)
    return copy
  }
  let hp=attr(DrBodyAttrs.MAX_HEALTH), speed=attr(DrBodyAttrs.MOVEMENT_SPEED)
  drBodySet(hp,drBodyHealthId,'dr_body_plate',levels.plate*drBodyConfig.plate.health,DrBodyOp.ADDITION)
  drBodySet(speed,drBodySpeedId,'dr_body_speed',drBodyPercent(levels)/100,DrBodyOp.MULTIPLY_TOTAL)
  return {health:hp.getValue(),speed:speed.getValue(),percent:drBodyPercent(levels)}
}
function drBodyRestore(p,respawn) {
  if (p.isFake()) return
  let levels=drBodyLevels(p)
  if (!levels.plate && !levels.fitness && !p.getAttribute(DrBodyAttrs.MAX_HEALTH).getModifier(drBodyHealthId)
      && !p.getAttribute(DrBodyAttrs.MOVEMENT_SPEED).getModifier(drBodySpeedId)) return
  let full=respawn && p.getHealth()>=p.getMaxHealth()
  drBodyStats(p,levels,false)
  if (full || p.getHealth()>p.getMaxHealth()) p.setHealth(p.getMaxHealth())
}
PlayerEvents.loggedIn(e=>drBodyRestore(e.player,false))
PlayerEvents.respawned(e=>drBodyRestore(e.player,!e.getKeepData()))

function drBodyNum(n) { return Math.round(n*10000)/10000 }
function drBodySummary(stats) {
  return '生命上限 '+drBodyNum(stats.health)+'  ·  移速 '+drBodyNum(stats.speed)+'  ·  升级合计移速 '+
    (stats.percent>0?'+':'')+stats.percent+'%'
}
function drBodyOffer(p,levels,kind,current) {
  let config=drBodyConfig[kind], level=levels[kind]
  let offer={level:level,price:global.drCost(p,config.prices[level]),name:config.name,reason:''}
  if (level>=config.prices.length) { offer.reason='已满级'; return offer }
  let next={plate:levels.plate,fitness:levels.fitness}
  next[kind]++
  offer.levels=next
  offer.stats=drBodyStats(p,next,true)
  if (kind==='plate' ? offer.stats.health<=current.health : offer.stats.speed<=current.speed)
    offer.reason='当前属性无法继续提高'
  return offer
}
function drBodyBuy(p,kind,shown) {
  let levels=drBodyLevels(p), current=drBodyStats(p,levels,false)
  let offer=drBodyOffer(p,levels,kind,current), balance=global.drPoints(p)
  let prefix=offer.name+' · '
  if (shown.level!==offer.level || shown.price!==offer.price || shown.reason!==offer.reason)
    return p.tell(Text.yellow(prefix+'状态已变化，请重新确认。'))
  if (offer.reason) return p.tell(Text.yellow(prefix+offer.reason+'，未扣除贡献点。'))
  if (balance<offer.price) return p.tell(Text.red(prefix+'贡献点不足，需要 '+offer.price+' 贡献点，当前 '+balance+' 贡献点。'))
  let key=drBodyKey(p,kind), data=p.server.persistentData, after
  try {
    after=drBodyStats(p,offer.levels,false)
    if (kind==='plate' ? after.health<=current.health : after.speed<=current.speed)
      throw Error('No attribute gain')
    if (global.drPay(p,-offer.price)!==balance-offer.price) throw Error('Unexpected balance')
    data.putInt(key,offer.level+1)
  } catch (error) {
    data.putInt(key,offer.level)
    global.drRefund(p,balance,offer.price)
    drBodyStats(p,levels,false)
    console.error('[Dragon Rise] '+offer.name+' '+p.uuid+' '+error)
    return p.tell(Text.red(prefix+'交易失败，未扣除贡献点。'))
  }
  p.tell(Text.green(prefix+'已升至 '+(offer.level+1)+' 级'+global.drExpense(offer.price,'，')+'，余额 '+(balance-offer.price)+' 贡献点。'))
  p.tell(Text.aqua(drBodySummary(after)))
}
function drBodyIcon(id,name,lines) {
  return Item.of(id,{display:{Lore:lines.map(line=>JSON.stringify({text:line,color:'gray',italic:false}))}}).withName(name)
}
function drUpgradeOpen(p,entry) {
  let station=entry.station, id=String(p.uuid), team=p.getTeam(), side=global.drRadioSide(p), menu, readyAt=0, spent=false
  let active=()=>!spent && team===p.getTeam() && side && drShopValid(p,entry,menu)
  let offer=side==="red" ? drLauncherOffer(p) : null
  global.drMenuOpen(p,Text.gold('升级'),1,gui=>{
    gui.playerSlots=true
    gui.closed=()=>{ if (entry.viewers[id] && entry.viewers[id].menu===menu) delete entry.viewers[id] }
    let shown={}
    function draw() {
      let levels=drBodyLevels(p), current=drBodyStats(p,levels,false)
      function button(x,id,kind) {
        let config=drBodyConfig[kind], offer=drBodyOffer(p,levels,kind,current)
        let lines=['当前 · '+drBodySummary(current)]
        if (offer.stats) lines.push('下一级 · '+drBodySummary(offer.stats))
        lines.push(kind==='plate' ? '每级生命上限 +'+config.health+'，移速 '+config.percent+'% · 不立即回血'
          : '每级移速 +'+config.percent+'% · 生命上限不变')
        if (offer.reason) lines.push(offer.reason+' · 不扣除贡献点')
        else lines.push('左键提升一级'+global.drExpense(offer.price,' · '))
        let slot=gui.getSlot(x,0)
        slot.setItem(drBodyIcon(offer.reason?id:'minecraft:lime_wool',Text.gold(config.name+' · '+offer.level+'/'+config.prices.length+
          (offer.reason ? ' · '+offer.reason : ' · '+global.drFeeText(config.prices[offer.level]))),lines))
        shown[kind]=offer
      }
      button(2,'minecraft:iron_ingot','plate')
      button(6,'minecraft:sugar','fitness')
      gui.getSlot(4,0).setItem(drBodyIcon('minecraft:emerald',Text.green('贡献点余额 · '+global.drPoints(p)),
        [drBodySummary(current),'移速显示当前属性值 · 升级合计仅统计两项升级','升级随角色保存，换队和重生保留']))
    }
    // ChestMenuSlot 会追加回调，刷新只更新报价和物品，按钮各绑定一次。
    function bind(x,kind) {
      global.drMenuButton(p,gui.getSlot(x,0),()=>{
        if (!active() || p.server.tickCount<readyAt) return
        readyAt=p.server.tickCount+5
        drBodyBuy(p,kind,shown[kind])
        draw()
      })
    }
    bind(2,'plate')
    bind(6,'fitness')
    draw()
    if (offer) drLauncherButton(p,gui,offer,()=>{
      if (!active() || global.drRadioSide(p)!=="red" || drSwapOrders[id]) return
      spent=true
      p.closeMenu()
      drSwapOrders[id]={p:p,waived:global.drWaived(p),team:team,station:station,offer:offer,tick:p.server.tickCount}
    })
    let back=gui.getSlot(8,0)
    back.setItem(Item.of('minecraft:red_wool').withName(Text.aqua('返回补给站')))
    global.drMenuButton(p,back,()=>{ if (active()) { spent=true; drShopOpen(p,entry) } })
  })
  menu=p.containerMenu
  entry.viewers[id]={player:p,menu:menu,upgrade:true,team:team,side:side,catalog:drShopCatalog,waived:global.drWaived(p)}
}


// 普通站发射器路线，price 为从当前级升到下一级的贡献点。
const DrSwapGun=Java.loadClass('com.atsuishio.superbwarfare.data.gun.GunData')
const DrSwapStack=Java.loadClass('net.minecraft.world.item.ItemStack')
const drSwapTiers=[
  {id:'coldwar:m72',name:'M72 LAW',price:6},
  {id:'coldwar:at4',name:'AT4',price:9},
  {id:'coldwar:lowpoly_rpg7',name:'RPG-7',price:14},
  {id:'superbwarfare:javelin',name:'FGM-148 标枪'}
]
let drSwapOrders={}
const DrItemChest=Java.loadClass('dev.latvian.mods.kubejs.gui.chest.CustomChestMenu')
const DrReforgeMenu=Java.loadClass('com.atsuishio.superbwarfare.inventory.menu.ReforgingTableMenu')
const DrStationProvider=Java.loadClass('net.minecraft.world.SimpleMenuProvider')
const DrStationAccess=Java.loadClass('net.minecraft.world.inventory.ContainerLevelAccess')
const DrStationOptional=Java.loadClass('java.util.Optional')

// 直接使用原生菜单和槽位。石台的距离与方块检查替换为当前补给站的有效性检查。
// 关闭时必须执行原生 removed 回调；ContainerLevelAccess.NULL 无法归还台内物品。
function drOpenReforge(p,s) {
  if (global.drRadioSide(p)==='blue') return
  let level=s.level, pos=s.blockPosition(), team=p.getTeam()
  let access=new DrStationAccess({evaluate:fn=>{
    // 原生 stillValid 和 removed 都经过 evaluate。前者返回布尔值，后者必须照常执行归还逻辑。
    let result=fn.apply(level,pos)
    if (result instanceof DrStationOptional) return result
    return DrStationOptional.of(p.getTeam()===team && global.drRadioSide(p)!=='blue' && drShopNearby(p,s))
  }})
  p.openMenu(new DrStationProvider((id,inv,user)=>new DrReforgeMenu(id,inv,access),
    Text.translate('container.superbwarfare.reforging_table')))
}

// 进入菜单前读真实背包；从升级页返回时 ChestGUI 仍持有快照，按实际行数定位。
function drLauncherChoices(p) {
  let menu=p.containerMenu, inv=p.getInventory(), choices=[]
  let rows=menu instanceof DrItemChest ? menu.slots.size()-36 : 0
  for (let i=0;i<=40;i++) {
    if (i>=36 && i<40) continue
    let stack=!rows || i===40 ? inv.getItem(i) : menu.getSlot(rows+(i<9 ? i+27 : i-9)).getItem()
    if (stack.isEmpty()) continue
    for (let j=0;j<drSwapTiers.length;j++) {
      if (String(stack.id)===drSwapTiers[j].id)
        choices.push({index:i,tier:j,snapshot:stack.copy()})
    }
  }
  return choices
}

function drLauncherAmmo(p) {
  let choices=drLauncherChoices(p)
  if (!choices.length) return {reason:'请携带 M72 LAW、AT4、RPG-7 或标枪'}
  let held=choices.find(c=>c.index===p.getInventory().selected)
  let id='',name=''
  for (let c of (held ? [held] : choices)) {
    let round=DrSwapGun.from(c.snapshot).selectedAmmoConsumer().stack()
    let next=String(round.id)
    if (!DR_ROCKET_PACKS[next]) return {reason:'发射器当前弹种不在本站供应范围内'}
    if (id && id!==next) return {reason:'携带多种弹种，请主手拿要配弹的发射器再打开'}
    id=next
    name+=(name?' / ':'')+drSwapTiers[c.tier].name
  }
  return {id:id,name:name}
}

// ChestGUI 将主背包清空，显示副本在 capturedInventory，关窗时还原 Integer 键的原件表。
// 只改这一份还原表和它的显示副本，绝不同时 give 或另写玩家的空背包。
const DrRocketIndex=Java.loadClass('java.lang.Integer')
const DrRocketMap=Java.loadClass('java.util.HashMap')
function drBuyRocket(p,menu,quote){
  if(!(menu instanceof DrItemChest)||p.containerMenu!==menu||!menu.data.playerSlots||
     !menu.getCarried().isEmpty()||p.server.getPlayerList().getPlayer(p.uuid)!==p)return
  let active=drLauncherAmmo(p)
  if(!active.id||active.id!==quote.id)return p.tell(Text.yellow('发射器或弹种已变化，请重新打开补给站。未扣除贡献点。'))
  let pack=DR_ROCKET_PACKS[active.id],cost=global.drCost(p,pack.price),balance=global.drPoints(p)
  if(balance<cost)return p.tell(Text.red('贡献点不足，需要 '+pack.price+' 贡献点。'))
  let shown=menu.data.capturedInventory,all=p.server.restoreInventories(),saved=all.get(p.uuid)
  let fresh=!saved,unit=Item.of(active.id)
  if(!shown||shown.getContainerSize()!==36||unit.isEmpty()||pack.count!==1)throw Error('火箭弹配置或背包异常')
  // 发射器可能只在副手，主背包原先全空时 KubeJS 不会创建还原表。
  if(fresh)saved=new DrRocketMap()
  let slot=-1,key=null,old=null
  // 先找背包主体，再找快捷栏。避免关窗时主武器归位把新弹药从首格换到副手。
  for(let n=0;n<36;n++){
    let i=(n+9)%36
    let k=new DrRocketIndex(String(i)),stack=saved.get(k),display=shown.getItem(i)
    if(!DrSwapStack.matches(stack||Item.empty,display))return p.tell(Text.yellow('背包状态已变化，请重新打开补给站。未扣费。'))
    if(!p.getInventory().getItem(i).isEmpty())continue
    if(display.isEmpty()){
      if(slot<0){slot=i;key=k;old=stack}
    }else if(DrSwapStack.isSameItemSameTags(display,unit)&&display.getCount()<unit.getMaxStackSize()){
      slot=i;key=k;old=stack;break
    }
  }
  if(slot<0)return p.tell(Text.red('背包已满，未扣除贡献点。'))
  let before=shown.getItem(slot),next=unit.copy()
  next.setCount(before.getCount()+pack.count)
  try{
    saved.put(key,next)
    if(fresh)all.put(p.uuid,saved)
    shown.setItem(slot,next.copy())
    if(!DrSwapStack.matches(all.get(p.uuid).get(key),next)||!DrSwapStack.matches(shown.getItem(slot),next))
      throw Error('火箭弹写入失败')
    if(global.drPay(p,-cost)!==balance-cost)throw Error('扣除贡献点失败')
  }catch(err){
    if(fresh)all.remove(p.uuid)
    else if(old)saved.put(key,old)
    else saved.remove(key)
    shown.setItem(slot,before)
    global.drRefund(p,balance,cost)
    throw err
  }
  p.tell(Text.green('已购买 '+pack.name+' ×'+pack.count+global.drExpense(cost,'，')+'，余额 '+(balance-cost)+'。'))
}
function drBuyVehicleAmmo(job) {
  let p=job.p, quote=job.goods
  if (job.side!=='blue' || global.drRadioSide(p)!=='blue' || !quote || quote.catalog!==drShopCatalog) return
  let pack=DR_BLUE_AMMO.find(row=>row.id===quote.id)
  if (!pack || global.drCost(p,pack.price)!==quote.price) return
  drBuyAmmoPack(p,pack.id,pack)
}
function drBuyAmmoPack(p,id,pack) {
  let balance=global.drPoints(p), inv=p.getInventory(), cost=global.drCost(p,pack.price)
  if (balance<cost) return p.tell(Text.red('贡献点不足，需要 '+pack.price+' 贡献点。'))
  let unit=Item.of(id), count=pack.count, plan=[]
  if (unit.isEmpty() || count<1 || count%1!==0) throw Error('弹药配置异常')
  // 先装入已有弹药堆，再用空位。整份装不下则原样退出，不调用会丢出物品的 give。
  for (let empty of [false,true]) for (let i=0;i<36 && count>0;i++) {
    let old=inv.getItem(i)
    if (old.isEmpty()!==empty || !empty && !DrSwapStack.isSameItemSameTags(old,unit)) continue
    let add=Math.min(count,unit.getMaxStackSize()-old.getCount())
    if (add<1) continue
    let next=unit.copy()
    next.setCount(old.getCount()+add)
    plan.push({slot:i,old:old,stack:next})
    count-=add
  }
  if (count>0) return p.tell(Text.red('背包已满，未扣除贡献点。'))
  try {
    plan.forEach(change=>{
      inv.setItem(change.slot,change.stack)
      if (!DrSwapStack.matches(inv.getItem(change.slot),change.stack)) throw Error('弹药写入失败')
    })
    if (global.drPay(p,-cost)!==balance-cost) throw Error('扣除贡献点失败')
  } catch(err) {
    plan.forEach(change=>inv.setItem(change.slot,change.old))
    global.drRefund(p,balance,cost)
    throw err
  } finally {
    inv.setChanged()
    p.inventoryMenu.broadcastChanges()
    p.sendInventoryUpdate()
  }
  p.tell(Text.green('已购买 '+pack.name+' ×'+pack.count+global.drExpense(cost,'，')+'，余额 '+(balance-cost)+'。'))
}

function drLauncherOffer(p) {
  let choices=drLauncherChoices(p), inv=p.getInventory()
  if (!choices.length) return {reason:'请携带 M72 LAW、AT4、RPG-7 或标枪'}
  let chosen=choices.length===1 ? choices[0] : choices.find(item=>item.index===inv.selected)
  if (!chosen) return {reason:'背包中有多把发射器，请手持要升级的一把'}
  return chosen
}
function drLauncherButton(p,gui,offer,buy) {
  let slot=gui.getSlot(0,0)
  if (offer.reason) {
    slot.setItem(drBodyIcon('minecraft:barrier',Text.yellow('反坦克发射器升级'),[offer.reason,'M72 LAW → AT4 → RPG-7 → 标枪']))
    return
  }
  let cur=drSwapTiers[offer.tier], next=drSwapTiers[offer.tier+1]
  let title=(offer.tier+1)+' 级 '+cur.name
  if (!next) {
    slot.setItem(Item.of(cur.id).withName(Text.green(title+' · 已满级')))
    return
  }
  let lines=['左键原位替换 · 仅升级所示发射器','保留等级和经验 · 请先卸下配件，改装品不自动替换',
    offer.tier===2 ? '标枪含 1 发导弹，原筒内旧弹退回背包' : '同种标准弹药沿用，空筒仍为空筒',
    '升级只替换当前发射器，不影响其他主武器']
  slot.setItem(drBodyIcon('minecraft:lime_wool',Text.gold(title+' → '+next.name+' · '+global.drFeeText(cur.price)),lines))
  global.drMenuButton(p,slot,()=>{
    if (global.drPoints(p)<global.drCost(p,cur.price)) return p.tell(Text.red('贡献点不足，需要 '+cur.price+' 贡献点。'))
    buy()
  })
}

// 仅转移原生等级和经验。未知自定义数据、改装、词条、皮肤及消耗中的状态都留给玩家处理。
function drSwapPlain(stack) {
  if (stack.getCount()!==1 || !global.drIsPrimary(stack)) return false
  let tag=stack.nbt
  if (!tag) return true
  let keys=tag.getAllKeys().iterator()
  while (keys.hasNext()) {
    let key=String(keys.next())
    if (key==='GunData') continue
    if (key==='Damage' && tag.getInt(key)===0) continue
    if ((key==='Attachments' || key==='Perks') && tag.getCompound(key).isEmpty()) continue
    return false
  }
  let inner=tag.getCompound('GunData'), fields=inner.getAllKeys().iterator()
  while (fields.hasNext()) {
    let key=String(fields.next())
    if (!/^(Ammo|BackupAmmoCount|SelectedFireMode|FireIndex|UUID|CreatedTime|Revision|Level|Exp|Zooming|IsEmpty|HoldOpen|Stopped|ForceStop|CloseHammer|CloseStrike|Heat|ShootTimer|weaponPitch|weaponYaw|ReloadTotalTime|ReloadFinishTotalTime|LoadIndex|Sensitivity)$/.test(key)) return false
  }
  return true
}
function drSwapCommit(job,adminStep) {
  let p=job.p, inv=p.getInventory(), offer=job.offer
  let cur=drSwapTiers[offer.tier], next=drSwapTiers[offer.tier+(adminStep||1)], source=inv.getItem(offer.index)
  let balance=global.drPoints(p), cost=adminStep?0:global.drCost(p,cur.price)
  if (!next || balance<cost || !DrSwapStack.matches(source,offer.snapshot))
    return p.tell(Text.yellow('发射器或贡献点余额已变化，未扣除贡献点。'))
  if (!drSwapPlain(source)) return p.tell(Text.yellow('发射器有改装、特殊数据或正在装填，请先检查装备。原物保留，未扣除贡献点。'))
  let old=DrSwapGun.from(source.copy()), stack=Item.of(next.id).copy()
  if (stack.isEmpty() || String(stack.id)!==next.id || !global.drIsPrimary(stack) ||
      Number(DrSwapGun.getDefault(next.id).getMagazine().get(0))!==1 || old.reloading())
    return p.tell(Text.red('发射器暂不可升级，未扣除贡献点。'))
  let target=DrSwapGun.from(stack), rounds=old.ammo.get()
  let prior=old.selectedAmmoConsumer().stack().copy(), into=target.selectedAmmoConsumer().stack()
  let roundId=tier=>tier===3?'superbwarfare:javelin_missile':'superbwarfare:rpg_rocket_standard'
  let destTier=offer.tier+(adminStep||1), change=roundId(offer.tier)!==roundId(destTier)
  if (rounds<0 || rounds>1 || String(prior.id)!==roundId(offer.tier) || String(into.id)!==roundId(destTier))
    return p.tell(Text.red('当前弹种不兼容，未扣除贡献点。'))
  let refund=-1
  if (change && rounds===1) {
    for (let i=0;i<36;i++) if (inv.getItem(i).isEmpty()) { refund=i; break }
    if (refund<0) return p.tell(Text.yellow('退回旧弹需要一个背包空位，未扣除贡献点。'))
    prior.setCount(1)
  }
  target.level.set(old.level.get())
  target.exp.set(old.exp.get())
  let loaded=change ? (adminStep ? 0 : 1) : rounds
  target.ammo.set(loaded)
  target.save()
  if (target.level.get()!==old.level.get() || target.exp.get()!==old.exp.get() ||
      target.ammo.get()!==loaded) throw Error('无法迁移原始等级或弹药')
  try {
    inv.setItem(offer.index,stack)
    if (refund>=0) inv.setItem(refund,prior)
    if (!DrSwapStack.matches(inv.getItem(offer.index),stack) ||
        (refund>=0 && !DrSwapStack.matches(inv.getItem(refund),prior))) throw Error('替换失败')
    if (global.drPay(p,-cost)!==balance-cost) throw Error('扣除贡献点失败')
  } catch(err) {
    inv.setItem(offer.index,source)
    if (refund>=0) inv.setItem(refund,Item.empty)
    global.drRefund(p,balance,cost)
    throw err
  } finally {
    inv.setChanged()
    p.inventoryMenu.broadcastChanges()
    p.sendInventoryUpdate()
  }
  if(adminStep){
    p.tell(Text.green('管理员已将 '+cur.name+' 调整为 '+next.name+(refund>=0?'，原弹已退回背包。':'。')))
    return true
  }
  p.tell(Text.green('已原位升级为 '+next.name+global.drExpense(cost,'，')+'，余额 '+(balance-cost)+'。'+
    (refund>=0 ? '原有标准火箭弹已退回背包。' : '')))
}
function drSwapTick(server) {
  Object.keys(drSwapOrders).forEach(id=>{
    let job=drSwapOrders[id], p=job.p
    if (job.tick===server.tickCount) return
    delete drSwapOrders[id]
    try {
      if (!drShopNearby(p,job.station) || p.getTeam()!==job.team || (!job.type && global.drRadioSide(p)!=='red') ||
          p.containerMenu!==p.inventoryMenu || !p.inventoryMenu.getCarried().isEmpty() ||
          server.getPlayerList().getPlayer(p.uuid)!==p) return
      if (server.restoreInventories().get(p.uuid)) {
        if (server.tickCount-job.tick<20) drSwapOrders[id]=job
        return
      }
      if (job.type!=='bench' && !global.drFeeValid(p,job.waived)) return
      if (job.type==='goods') {
        let side=global.drRadioSide(p)
        if (side!==job.side || (side!=='red' && side!=='green')) return
        let goods=job.goods, tag=job.station.persistentData
        if (!goods || goods.claimed || goods.catalog!==drShopCatalog || goods.id===DR_SHOP_EXCLUDED ||
            (goods.kind!=='part' && goods.kind!=='perk') || goods.used!==tag.getInt('dr_refresh_count_'+id)) return
        let key=(goods.kind==='part'?'dr_parts_':'dr_perk_')+id
        let current=String(tag.getString(key))
        let offer=drShopPools()[goods.kind].find(row=>row[0]===current)
        if (!offer || current!==goods.id || global.drCost(p,offer[1])!==goods.price) return
        if(drSold(tag,goods.kind,id,goods.used))return p.tell(Text.yellow('本轮该商品已售罄。'))
        goods.claimed=true
        if(drPurchase(p,job.station,Item.of('superbwarfare:'+current),goods.price,goods.kind,goods.used)){
          // 回到同一补给站显示售罄，另一池仍可独立购买。
          let entry=drStations[String(job.station.uuid)]
          if(entry&&entry.station===job.station&&entry.catalog===drShopCatalog&&
              p.containerMenu===p.inventoryMenu&&drShopNearby(p,job.station)&&global.drRadioSide(p)===side)
            drShopOpen(p,entry)
        }
      }
      else if (job.type==='stationGun') drBuyStationGun(job)
      else if (job.type==='vehicleAmmo') drBuyVehicleAmmo(job)
      else if (job.type==='bench') {
        if (job.side==='blue' || global.drRadioSide(p)==='blue' || global.drRadioSide(p)!==job.side) return
        drOpenReforge(p,job.station)
      } else if (!job.type) drSwapCommit(job)
    } catch(err) {
      console.error('[DR upgrade] '+id+' '+err)
      if (!p.hasDisconnected()) p.tell(Text.red('升级异常，请核对原装备和贡献点。'))
    }
  })
}

// 管理控制台仍用补给站的等级上限、属性 UUID 和原位换装校验。
global.drControlBody=p=>{
  let levels=drBodyLevels(p)
  return ['plate','fitness'].map(k=>({kind:k,name:k==='plate'?'防弹插板':'体魄强化',
    level:levels[k],max:drBodyConfig[k].prices.length}))
}
global.drControlLevel=(actor,p,kind,was,step)=>{
  if(!actor.hasPermissions(2)||['plate','fitness'].indexOf(kind)<0||Math.abs(step)!==1)return false
  let data=p.server.persistentData,levels=drBodyLevels(p),next=was+step
  if(levels[kind]!==was||next<0||next>drBodyConfig[kind].prices.length)return false
  let key=drBodyKey(p,kind)
  try {
    data.putInt(key,next)
    drBodyRestore(p,false)
    return true
  } catch(err) {
    data.putInt(key,was)
    drBodyStats(p,levels,false)
    throw err
  }
}
global.drControlLauncher=p=>{
  if(global.drRadioSide(p)!=='red')return null
  let offer=drLauncherOffer(p)
  if(!offer.reason)offer.names=drSwapTiers.map(t=>t.name)
  return offer
}
global.drControlSwap=(actor,p,shown,step)=>{
  if(!actor.hasPermissions(2)||Math.abs(step)!==1||!p.isAlive()||p.isSpectator()||
     p.containerMenu!==p.inventoryMenu||p.server.restoreInventories().get(p.uuid)||
     !p.inventoryMenu.getCarried().isEmpty()||drSwapOrders[String(p.uuid)])return false
  let live=global.drControlLauncher(p)
  if(!live||live.reason||live.tier!==shown.tier||live.index!==shown.index||
     !drSwapTiers[live.tier+step]||!DrSwapStack.matches(live.snapshot,shown.snapshot))return false
  return drSwapCommit({p:p,offer:live},step)===true
}

global.drRoundShopPlayer=p=>{
  let id=String(p.uuid),d=p.server.persistentData
  delete drSwapOrders[id]
  Object.keys(drStations).forEach(k=>{
    let entry=drStations[k]
    delete entry.viewers[id]
    let tag=entry.station.persistentData
    for(let prefix of ['dr_refresh_count_','dr_parts_','dr_perk_','dr_sold_part_','dr_sold_perk_'])tag.remove(prefix+id)
  })
  d.remove(drBodyKey(p,'plate'))
  d.remove(drBodyKey(p,'fitness'))
  drBodyRestore(p,false)
}

global.drBriefCancelShop=p=>{delete drSwapOrders[String(p.uuid)]}
