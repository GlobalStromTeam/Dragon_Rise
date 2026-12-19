package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;

/** 进阶驾驶的损伤计时与扣血。熄火保护期独立于高转和超转累计。 */
public final class EngineWear {
    static final float HOT_RATIO = 0.90f;
    public static final float OVERSPEED_RATIO = 1.05f;
    private int damageGrace;
    private int hotTicks;
    private int overTicks;

    float tick(boolean hardcore, boolean justStalled, boolean running, boolean hot, boolean over) {
        if (damageGrace > 0) damageGrace--;
        // 超转优先，不能同时积累两条损伤进度。
        boolean wear = hardcore && running;
        overTicks = wear && over ? overTicks + 1 : 0;
        hotTicks = wear && !over && hot ? hotTicks + 1 : 0;
        if (hardcore && justStalled && damageGrace == 0) {
            damageGrace = 40;
            return 0.50f;
        }
        if (overTicks >= 60 || hotTicks >= 100) {
            hotTicks = overTicks = 0;
            return 0.25f;
        }
        return 0;
    }

    private static void playDamageSound(VehicleEntity vehicle) {
        if (!(vehicle.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return;
        }
        var event = net.minecraftforge.registries.ForgeRegistries.SOUND_EVENTS.getValue(
                net.minecraft.resources.ResourceLocation.tryParse("dragonrise_reforge:engine_damage"));
        if (event == null) {
            return;
        }
        level.playSound(null, vehicle.getX(), vehicle.getY() + 0.5, vehicle.getZ(),
                event, net.minecraft.sounds.SoundSource.NEUTRAL, 1.0f,
                0.9f + level.getRandom().nextFloat() * 0.2f);
    }

    static void damageEngine(VehicleEntity vehicle, float fraction) {
        // 判定"有没有发动机部位"用引擎血量本身，而不是 OBB：
        // OBB 检测在部分载具上拿不到 MAIN_ENGINE（甚至返回空列表），一旦漏判就会退回
        // vehicle.hurt()，而载具伤害要过一遍装甲减伤 —— 25% 被削到 2%，看起来就是"没掉血"。
        float engineMax = vehicle.getMainEngineMaxHealth();
        if (engineMax > 0.1f) {
            float current = vehicle.getMainEngineHealth();
            // 扣的是**最大血量**的百分比，不是当前值 —— 满血 50 时熄火一次就掉 25，两次报废
            float health = Math.max(0f, current - engineMax * fraction);
            vehicle.setMainEngineHealth(health);
            if (health <= 0f) {
                vehicle.setMainEngineDamaged(true);
            }
            Dragonrise_reforge.LOGGER.info("[DR-WEAR] 扣引擎血 id={} {}->{} /{}",
                    vehicle.getId(), current, health, engineMax);
            playDamageSound(vehicle);
            return;
        }
        // 真·没有发动机部位的载具：转成主血量（同样按最大血量比例）
        float maxHealth = Math.max(1f, vehicle.getMaxHealth());
        vehicle.hurt(vehicle.damageSources().generic(), maxHealth * fraction);
        playDamageSound(vehicle);
    }
}
