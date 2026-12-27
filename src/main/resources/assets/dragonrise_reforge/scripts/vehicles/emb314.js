// SBW uses the remaining round count to select the next mount, last slot first.
function transformCustomModelPart(vehicle, model) {
    const missile = vehicle.getGunData("Missile")
    if (missile == null) return

    const ammo = missile.ammo.get()
    const first = model.getBone("move_maverick_art_r")
    const second = model.getBone("move_maverick_art_l")
    if (first != null) first.visible = ammo >= 1
    if (second != null) second.visible = ammo >= 2
}
