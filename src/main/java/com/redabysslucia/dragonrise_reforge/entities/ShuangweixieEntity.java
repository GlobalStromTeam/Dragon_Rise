package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.client.animation.AnimationPlayType;
import com.atsuishio.superbwarfare.entity.vehicle.base.RCEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** 双尾蝎通过 SBW 的 Aircraft 配置驱动，遥控状态由 RCEntity 管理。 */
public class ShuangweixieEntity extends AbstractRemotePilotDrone {
    private static final String GEAR_UP_ANIM = "animation.shuangweixie.gear_up";

    /** 起落架放下动画 */
    private static final String GEAR_DOWN_ANIM = "animation.shuangweixie.gear_down";

    public ShuangweixieEntity(EntityType<? extends RCEntity> type, Level world) {
        super(type, world);
    }

    @Override
    protected EntityType<?> dr$containerType() {
        return ModEntities.SHUANGWEIXIE.get();
    }

    @Override
    public void baseTick() {
        super.baseTick();
        dr$tickGearAnimation();
    }

    private void dr$tickGearAnimation() {
        if (!this.level().isClientSide()) {
            return;
        }
        // SBW 已播放配置的 GearAnimations，仅旧数据包需要本地回退。
        var gear = computed().getGearAnimations();
        if ((gear.getUp() != null && !gear.getUp().isBlank())
                || (gear.getDown() != null && !gear.getDown().isBlank())) return;
        var ani = this.getAnimationInstance();
        if (ani == null) {
            return;
        }
        var ctx = ani.getContext();

        boolean gearUp = (this.getGearUp() && this.getSynchedGearRot() > 0 && this.getSynchedGearRot() < 1)
                || this.getSynchedGearRot() == 1f;
        boolean gearDown = (!this.getGearUp() && this.getSynchedGearRot() > 0 && this.getSynchedGearRot() < 1)
                || this.getSynchedGearRot() == 0f;

        if (gearUp && !getWasGearUp()) {
            ctx.stopAnimation(GEAR_DOWN_ANIM, 0);
            ctx.playAnimation(GEAR_UP_ANIM, AnimationPlayType.PLAY_ONCE_HOLD, 0);
        } else if (gearDown && getWasGearUp()) {
            ctx.stopAnimation(GEAR_UP_ANIM, 0);
            ctx.playAnimation(GEAR_DOWN_ANIM, AnimationPlayType.PLAY_ONCE_HOLD, 0);
        }
        setWasGearUp(gearUp);
    }
}
