// 只在收到服务端空投通知后绘制。使用负实体 ID，不生成可驾驶的服务端飞机。
const drFlights = []
let drNextId = -16000000
const DrRemoval = Java.loadClass('net.minecraft.world.entity.Entity$RemovalReason')

function drPreview(level, type, x, y, z, yaw) {
  const entity = level.createEntity('dragonrise_reforge:' + type)
  entity.setNoGravity(true)
  entity.noPhysics = true
  entity.setPositionAndRotation(x,y,z,yaw,0)
  entity.setId(drNextId--)
  level.putNonPlayerEntity(entity.getId(),entity)
  return entity
}

function drRemove(entity) {
  if (entity && !entity.isRemoved()) entity.level.removeEntity(entity.getId(), DrRemoval.DISCARDED)
}

NetworkEvents.dataReceived('dr_airdrop', event => {
  const d = event.data
  const level = Client.level
  if (!level) return
  const x = d.getDouble('x'), y = d.getDouble('y'), z = d.getDouble('z')
  const yaw = d.getFloat('yaw'), a = yaw * Math.PI / 180
  const start = d.getLong('start'), approach = d.getInt('approach'), fall = d.getInt('fall')
  const dx = -Math.sin(a), dz = Math.cos(a)
  const plane = drPreview(level,'mv22b',x-72*dx,y+45,z-72*dz,yaw)
  plane.setGearUp(true)
  plane.setPower(1)
  drFlights.push({level:level,x:x,y:y,z:z,yaw:yaw,start:start,approach:approach,fall:fall,
    dx:dx,dz:dz,plane:plane,cargo:null})
})

ClientEvents.tick(() => {
  for (let i = drFlights.length - 1; i >= 0; i--) {
    let f = drFlights[i]
    let t = f.level.getTime() - f.start - f.approach
    if (Client.level !== f.level || t >= f.approach) {
      drRemove(f.cargo)
      drRemove(f.plane)
      drFlights.splice(i,1)
      continue
    }
    // 进场减速，投放后拉起离场。
    let u = Math.max(-1, t/f.approach)
    let along = 42*u + 30*u*u*u
    f.plane.setPos(f.x + along*f.dx, f.y + 40 + 5*u*u, f.z + along*f.dz)
    f.plane.setYaw(f.yaw)
    f.plane.setPitch(-8*u)
    f.plane.setPower(1)
    if (t < 0) continue
    if (t >= f.fall) {
      drRemove(f.cargo)
      f.cargo = null
      continue
    }
    if (!f.cargo) f.cargo = drPreview(f.level,'ammo_supply_station',f.x,f.y+38,f.z,0)
    f.cargo.setPos(f.x, f.y + 38*(1-Math.pow(t/f.fall,1.4)), f.z)
  }
})
ClientEvents.loggedOut(() => { drFlights.length = 0 })
