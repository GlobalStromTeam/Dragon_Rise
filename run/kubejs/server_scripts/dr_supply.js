// priority: 50
const DrPointCriteria = Java.loadClass('net.minecraft.world.scores.criteria.ObjectiveCriteria')
const DR_POINT_LABEL = '贡献点'
function drPointObjective(board) {
  return board.getObjective('dr_points') || board.addObjective('dr_points', DrPointCriteria.DUMMY,
    Text.gold(DR_POINT_LABEL), DrPointCriteria.DUMMY.getDefaultRenderType())
}

// UUID 存档负责首次迁移及改名。平时先读取原版分数，保证命令与同刻购买按执行顺序结算。
function drSyncPoints(player, delta) {
  let server = player.server, tag = server.persistentData, board = server.getScoreboard()
  let objective = drPointObjective(board)
  let id = String(player.uuid), name = String(player.username)
  let key = 'dr_kp_' + id, nameKey = 'dr_kp_name_' + id, ownerKey = 'dr_kp_owner_' + name
  let previous = String(tag.getString(nameKey)), owner = String(tag.getString(ownerKey))
  let balance = tag.getInt(key)
  if (previous && previous !== name && String(tag.getString('dr_kp_owner_' + previous)) === id) {
    // 改名时也保留离线期间对旧名所做的原版计分板调整。
    if (board.hasPlayerScore(previous, objective)) {
      balance = board.getOrCreatePlayerScore(previous, objective).getScore()
      board.resetPlayerScore(previous, objective)
    }
    tag.remove('dr_kp_owner_' + previous)
  }
  let exists = board.hasPlayerScore(name, objective)
  let score = board.getOrCreatePlayerScore(name, objective)
  if (exists && ((previous === name && owner === id) || (!owner && !tag.contains(key)))) {
    balance = score.getScore()
  }
  balance = Math.max(0, Math.min(2147483647, Math.max(0, balance) + delta))
  if (score.getScore() !== balance) score.setScore(balance)
  if (!tag.contains(key) || tag.getInt(key) !== balance) tag.putInt(key, balance)
  if (previous !== name) tag.putString(nameKey, name)
  if (owner !== id) tag.putString(ownerKey, id)
  return balance
}
global.drPoints = player => drSyncPoints(player, 0)
// 只豁免玩家的贡献点费用。仅创造模式免付，不影响奖励、管理调账或载具冷却。
global.drWaived = p => p.isCreative()
global.drCost = (p,base) => base>0 && global.drWaived(p) ? 0 : base
// 菜单显示原价；成交信息仅在实际扣款时显示金额和前导分隔符。
global.drFeeText = base => base+' 贡献点'
global.drExpense = (cost,sep) => cost===0 ? '' : (sep || '')+'消耗 '+cost+' 贡献点'
global.drFeeValid = (p,wasFree) => {
  if (global.drWaived(p)===wasFree) return true
  p.tell(Text.yellow('游戏模式已变化，原报价失效。请重新打开菜单。'))
  return false
}
global.drPay = (player,delta) => drSyncPoints(player,delta<0 && global.drWaived(player) ? 0 : delta)
global.drRefund = (p,before,cost) => {
  if (!(cost>0)) return
  let paid=Math.min(cost,before-global.drPoints(p))
  if (paid>0) global.drPay(p,paid)
}
ServerEvents.loaded(e => { drPointObjective(e.server.getScoreboard()) })
PlayerEvents.loggedIn(e => { if (!e.player.isFake()) global.drPoints(e.player) })
PlayerEvents.loggedOut(e => { if (!e.player.isFake()) global.drPoints(e.player) })
// /reload 不会触发登录。即便没有玩家在线，也要创建控制目标。
let drInitPoints = true
ServerEvents.tick(e => {
  if (!drInitPoints) return
  drInitPoints = false
  // 旧存档只改目标显示名，保留在线、离线玩家分数和所有原版引用。
  let objective = drPointObjective(e.server.getScoreboard())
  if (String(objective.getDisplayName().getString()) !== DR_POINT_LABEL)
    objective.setDisplayName(Text.gold(DR_POINT_LABEL))
  e.server.players.forEach(p => { if (!p.isFake()) global.drPoints(p) })
})

const DrHeight = Java.loadClass('net.minecraft.world.level.levelgen.Heightmap$Types')
const DrDirection = Java.loadClass('net.minecraft.core.Direction')

// 只查询已加载区块。要求地面坚实、头顶露天、空间没有方块或其他实体占用。
global.drSite = (player, near, far, radius, attempts, tank, raid) => {
  // 兼容热重载前仍在等待的袭击回调，禁止使用旧参数回退到内圈。
  if(raid)return global.drRaidRing(player,{},tank,attempts)
  const level = player.level
  for (let i = 0; i < attempts; i++) {
    let angle = level.getRandom().nextDouble() * 6.283185307179586
    let r = near + level.getRandom().nextDouble() * (far - near)
    let x = Math.floor(player.getX() + r * Math.cos(angle))
    let z = Math.floor(player.getZ() + r * Math.sin(angle))
    let col = new BlockPos(x, 0, z)
    if (!level.getWorldBorder().isWithinBounds(x,z) || !level.hasChunkAt(col)) continue
    let y = level.getHeight(DrHeight.MOTION_BLOCKING_NO_LEAVES, x, z)
    if (Math.abs(y - player.getY()) > 15 || y + 4 >= level.getMaxBuildHeight()) continue
    let pos = new BlockPos(x, y, z)
    if (tank) {
      let site = drTankSite(level, pos)
      if (site) return site
      continue
    }
    if (global.drClear(level, pos, radius)) return pos
  }
  return null
}

// 坦克只要求中心落脚点，周围 5×7 格仅检查车体净空。
const drTerrain = ['minecraft:sand','minecraft:red_sand','minecraft:coarse_dirt','minecraft:dirt',
  'minecraft:grass_block','minecraft:gravel','minecraft:rooted_dirt','minecraft:podzol',
  'minecraft:sandstone','minecraft:red_sandstone']
global.drRaidTankFloor=(level,pos)=>drTerrain.indexOf(String(level.getBlock(pos.below()).id))>=0
function drTankSite(level, pos) {
  const x = pos.getX(), y = pos.getY(), z = pos.getZ()
  const border = level.getWorldBorder()
  if (!border.isWithinBounds(x-2,z-3) || !border.isWithinBounds(x+3,z+4)
      || !level.hasChunksAt(pos.offset(-2,0,-3),pos.offset(2,0,3))) return null
  if (!global.drRaidTankFloor(level,pos)) return null
  const box = AABB.of(x-2,y,z-3,x+3,y+4,z+4)
  if (y+4 >= level.getMaxBuildHeight() || !level.noCollision(box) || !level.getEntitiesWithin(box).isEmpty()) return null
  return pos
}

global.drClear = (level, pos, radius) => {
  const x = pos.getX(), y = pos.getY(), z = pos.getZ()
  if (!level.hasChunksAt(pos.offset(-radius,0,-radius), pos.offset(radius,0,radius))) return false
  const box = AABB.of(x-radius,y,z-radius,x+radius+1,y+3,z+radius+1)
  if (!level.getWorldBorder().isWithinBounds(x-radius,z-radius) || !level.getWorldBorder().isWithinBounds(x+radius+1,z+radius+1) || !level.noCollision(box)) return false
  if (!level.getEntitiesWithin(box).isEmpty()) return false
  const grid = radius ? [-radius,0,radius] : [0]
  for (const dx of grid) for (const dz of grid) {
    let foot = pos.offset(dx,0,dz)
    let ground = foot.below()
    let state = level.getBlockState(ground)
    if (!state.isFaceSturdy(level,ground,DrDirection.UP) || !state.getFluidState().isEmpty()
        || !level.getFluidState(foot).isEmpty() || !level.canSeeSky(foot)) return false
  }
  return true
}

// 管理调账与正常消费分开，负数也应用到管理员的真实余额。
global.drControlPoints=(actor,p,delta)=>{
  if(!actor.hasPermissions(2)||[-100,-10,-1,1,10,100].indexOf(delta)<0)return null
  return drSyncPoints(p,delta)
}
