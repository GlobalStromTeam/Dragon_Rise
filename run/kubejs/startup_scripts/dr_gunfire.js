// 服务端成功击发后才有 Post；卓越前线在所有弹丸及齐射位置处理完后只发一次。
let drShotVehicleClass = null
const DrShotIdentities = Java.loadClass('java.util.IdentityHashMap')
const drSeenShots = new DrShotIdentities()
// 同一组参数的重复通知只计算一次。不能按玩家或武器合并，同刻可能有多次独立击发。
ForgeEvents.onEvent('net.minecraftforge.event.TickEvent$ServerTickEvent', e => {
  if (e.phase.name() === 'END' && !drSeenShots.isEmpty()) drSeenShots.clear()
})
ForgeEvents.onEvent('com.atsuishio.superbwarfare.api.event.ShootEvent$Post', event => {
  let shooter = event.getShooter()
  if (!shooter || !shooter.isPlayer() || !global.drShot) return
  let shot = event.getParameters()
  // ShootParameters 的第一个分量是供弹者。手持枪和挂载枪均由操作者本人供弹。
  let source = shot.component1()
  if (source !== shooter) {
    // 自动炮塔可能把车主作为 shooter。只接受实际乘坐本车的操作员。
    // 不能在 startup 注册期初始化 VehicleEntity，其同步数据序列化器此时尚未注册。
    if (!drShotVehicleClass) drShotVehicleClass = Java.loadClass('com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity')
    if (!(source instanceof drShotVehicleClass) || source.getSeatIndex(shooter) < 0) return
    if (source.getAutomation() && source['getGunData(net.minecraft.world.entity.Entity)'](shooter) !== event.getData()) return
  }
  if (drSeenShots.containsKey(shot)) return
  drSeenShots.put(shot, true)
  global.drShot(shooter)
})
