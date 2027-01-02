package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunState;
import com.atsuishio.superbwarfare.init.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** The active stack and its reserve stay in SBW. A stowed stack is never a second equipment drop. */
final class TerroristWeapons {
    private static final String SKS = "sks";
    private final TerroristEntity npc;
    private ItemStack stowed = ItemStack.EMPTY;
    private int reserve;
    private double stowedUntil;
    double readyAt;

    TerroristWeapons(TerroristEntity npc) { this.npc = npc; }

    boolean rifle() { return npc.getMainHandItem().is(ModItems.SKS.get()); }

    boolean holdingLauncher() { return launcher(npc.getMainHandItem()); }

    private boolean launcher(ItemStack stack) {
        return stack.is(npc.role == TerroristEntity.Role.ANTI_AIR ? ModItems.IGLA_9K38.get() : ModItems.RPG.get());
    }

    boolean launcherAvailable() {
        if (launcher(stowed)) {
            var gun = GunData.from(stowed);
            return reserve > 0 || gun.ammo.get() > 0 || gun.reloading();
        }
        if (!holdingLauncher()) return false;
        var gun = GunData.from(npc.getMainHandItem());
        return gun.hasEnoughAmmoToShoot(npc) || gun.countBackupAmmo(npc) > 0 || gun.reloading();
    }

    // Run in the target selector, before iterating the movement goals. Both bind
    // and equipNew replace SBW's GunShootGoal, so neither belongs in Goal.tick on that selector.
    void select(boolean wantRifle) {
        var held = npc.getMainHandItem();
        if (wantRifle == rifle() || !rifle() && !launcher(held)) return;
        var data = MobGunData.from(npc);
        if (data == null || data.getSelection() == null) return;
        String key = wantRifle ? SKS : npc.role == TerroristEntity.Role.ANTI_AIR ? "igla" : "rpg";
        MobGunData.Selection desired = null;
        for (int i = 0; i < data.data.guns.size(); i++) {
            var spawn = data.data.guns.get(i).value;
            if (key.equals(spawn.key)) {
                desired = new MobGunData.Selection(i, key, spawn);
                break;
            }
        }
        if (desired == null) return;
        var state = MobGunState.INSTANCE;
        int oldAmmo = state.ammo(npc);
        double oldTime = readyAt;
        data.gunData().save();
        if (stowed.isEmpty()) {
            // Only the first request for the secondary may issue a loaded gun.
            if (!wantRifle) return;
            data.equipNew(desired);
            readyAt = 0;
        } else {
            if (!(wantRifle ? stowed.is(ModItems.SKS.get()) : launcher(stowed))) return;
            npc.setItemInHand(InteractionHand.MAIN_HAND, stowed);
            state.setSelectionKey(npc, key);
            state.setAmmo(npc, reserve);
            data.bind(false);
            readyAt = stowedUntil;
        }
        stowed = held;
        reserve = oldAmmo;
        stowedUntil = oldTime;
    }

    void save(CompoundTag tag) {
        if (readyAt > npc.tickCount) tag.putDouble("DrFireDelay", readyAt - npc.tickCount);
        if (stowed.isEmpty()) return;
        var slot = new CompoundTag();
        slot.put("Stack", stowed.save(new CompoundTag()));
        slot.putInt("Reserve", reserve);
        slot.putDouble("Delay", Math.max(0, stowedUntil - npc.tickCount));
        tag.put("DrStowedWeapon", slot);
    }

    private double deadline(double remaining) {
        return Double.isFinite(remaining) && remaining > 0 ? npc.tickCount + remaining : 0;
    }

    void load(CompoundTag tag) {
        readyAt = deadline(tag.getDouble("DrFireDelay"));
        if (!npc.role.launcher()) return;
        var slot = tag.getCompound("DrStowedWeapon");
        stowed = slot.contains("Stack") ? ItemStack.of(slot.getCompound("Stack")) : ItemStack.EMPTY;
        reserve = Math.max(0, slot.getInt("Reserve"));
        stowedUntil = deadline(slot.getDouble("Delay"));
    }
}
