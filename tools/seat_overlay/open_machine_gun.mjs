/** 开放式车载机枪位不使用观瞄遮罩。兼顾旧车把机枪登记为 Cannon 的情况。 */
export function isOpenMachineGunSeat(vehicle, seat) {
  if (!seat || seat.HidePassenger || seat.IsEnclosed) return false;
  if (seat.Pose === 'MachineGunStand') return true;
  if (!['Track', 'Wheel'].includes(vehicle.EngineType)) return false;

  // 同轴机枪和舱内多武器站共用其他瞄具，不能仅凭武器列表含机枪就删掉遮罩。
  const weapons = Array.isArray(seat.Weapons) ? seat.Weapons : [seat.Weapons];
  if (weapons.length !== 1) return false;
  const [key] = weapons;
  if (key === 'MachineGun' || key === 'PassengerMachineGun') return true;
  if (key !== 'Cannon') return false;
  const name = vehicle.Weapons?.[key]?.Name;
  return typeof name === 'string' && ['88c', 'qjz89', 'm2hb'].includes(name.split(':').pop().toLowerCase());
}
