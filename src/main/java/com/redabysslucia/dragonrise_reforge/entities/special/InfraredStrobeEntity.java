package com.redabysslucia.dragonrise_reforge.entities.special;

import com.redabysslucia.dragonrise_reforge.events.InfraredSignals;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/** 弹体用普通实体追踪，红外脉冲独立同步。绝对时间可避免区块重载后续期。 */
public final class InfraredStrobeEntity extends Entity implements ItemSupplier {
    public static final int DURATION = 30 * 20;
    public static final double LENS_HEIGHT = 0.23;
    private long started;

    public InfraredStrobeEntity(EntityType<? extends InfraredStrobeEntity> type, Level level) {
        super(type, level);
        started = level.getGameTime();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (level().getGameTime() - started >= DURATION) {
            discard();
            return;
        }
        setDeltaMovement(getDeltaMovement().add(0, -0.045, 0));
        move(MoverType.SELF, getDeltaMovement());
        if (isRemoved()) return;
        setDeltaMovement(onGround() ? Vec3.ZERO : getDeltaMovement().scale(isInWater() ? 0.8 : 0.98));
        InfraredSignals.update(this, started);
    }

    @Override
    public ItemStack getItem() {
        return ModItems.IR_STROBE.get().getDefaultInstance();
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putLong("Started", started);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Started")) started = Math.min(tag.getLong("Started"), level().getGameTime());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
