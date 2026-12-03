package com.redabysslucia.dragonrise_reforge.entities.atmg;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

public final class MilanF1Entity extends VehicleEntity {
    public MilanF1Entity(EntityType<MilanF1Entity> type, Level level) {
        super(type, level);
    }

    @Override
    public List<ItemStack> getRetrieveItems() {
        var launcher = new ItemStack(ModItems.MILAN_F1_DEPLOYER.get());
        var gun = getGunData(0);
        if (gun == null || gun.ammo.get() <= 0) return List.of(launcher);
        var rounds = gun.selectedAmmoConsumer().stack().copyWithCount(gun.withdrawAmmoCount());
        return rounds.isEmpty() ? List.of(launcher) : List.of(launcher, rounds);
    }
}
