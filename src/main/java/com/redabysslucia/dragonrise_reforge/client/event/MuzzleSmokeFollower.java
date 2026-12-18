package com.redabysslucia.dragonrise_reforge.client.event;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.github.mcmodderanchor.simplebedrockmodel.v1.particle.runtime.ParticleEmitterInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v1.particle.world.WorldEmitterManager;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 让"炮口烟"这种持续发射的发射器贴着炮管走。
 *
 * <p>SBM 的 {@link WorldEmitterManager#addEmitter} 只接受<b>一个</b>世界坐标，之后每 tick 只做
 * {@code worldX += velocityX * dt} 的直线平移，炮塔一转发射器就留在原地，烟会从旧炮口吐出来。
 *
 * <p>这里不改 SBM，只做两件事：
 * <ol>
 *   <li>开火时记住 {@code addEmitter} 返回的 {@link ParticleEmitterInstance} 和载具 id / 武器名；</li>
 *   <li>每 tick 把 {@link WorldEmitterManager.ActiveWorldEmitter} 的 {@code worldX/Y/Z} 改写成
 *       <b>当前</b>的 {@code vehicle.getShootPos(weaponName, 1f)}。</li>
 * </ol>
 *
 * <p>为什么改字段就够了：{@code WorldEmitterManager.tick()} 每 tick 都会先
 * {@code updateEmitterTransform(active)}（用 worldX/Y/Z 重建发射器的 worldTransform）再
 * {@code emitter.tick()}，所以只要在它跑之前把坐标写好，这一 tick 新生成的粒子就落在新炮口。
 * 我们的 tick 用 {@link EventPriority#HIGHEST}，保证排在 SBM 的默认优先级之前；
 * 就算顺序反过来也只是晚一 tick（50ms），视觉上无感。
 *
 * <p>已经喷出去的粒子是独立的 {@code SnowStormParticle}，不会被拖着走 —— 这正是想要的
 * "炮管扫过去，烟在炮口连成一条弧"。
 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class MuzzleSmokeFollower {

    /** 保险丝：超过这个 tick 数还没被 SBM 回收就强制放手（正常 2 秒就结束了） */
    private static final long MAX_LIFETIME_TICKS = 200L;

    private static final List<Follower> FOLLOWERS = new ArrayList<>();

    private MuzzleSmokeFollower() {
    }

    /**
     * 让某个发射器跟随某辆载具的炮口。
     *
     * @param emitter      {@code WorldEmitterManager.addEmitter} 的返回值
     * @param vehicleId    载具 entityId
     * @param weaponName   开火时的武器名（{@code GunProp.SHOOT_POS} 按它选）
     * @param muzzleIndex  武器名为空时的兜底 seat/炮口序号
     * @param nowGameTime  当前客户端 gameTime
     */
    public static void follow(ParticleEmitterInstance emitter, int vehicleId,
                              @Nullable String weaponName, int muzzleIndex, long nowGameTime) {
        FOLLOWERS.add(new Follower(emitter, vehicleId, weaponName, muzzleIndex, nowGameTime + MAX_LIFETIME_TICKS));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START || FOLLOWERS.isEmpty()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            FOLLOWERS.clear();
            return;
        }

        List<WorldEmitterManager.ActiveWorldEmitter> active = WorldEmitterManager.getInstance().getEmitters();
        long now = level.getGameTime();

        for (Iterator<Follower> it = FOLLOWERS.iterator(); it.hasNext(); ) {
            Follower follower = it.next();
            if (now > follower.expireAt) {
                it.remove();
                continue;
            }

            WorldEmitterManager.ActiveWorldEmitter emitter = findEmitter(active, follower.emitter);
            if (emitter == null) {
                // 发射器已经结束（active_time 到点，SBM 自己回收了）
                it.remove();
                continue;
            }

            if (!(level.getEntity(follower.vehicleId) instanceof VehicleEntity vehicle) || vehicle.isRemoved()) {
                it.remove();
                continue;
            }

            Vec3 muzzle = shotPos(vehicle, follower.weaponName, null, follower.muzzleIndex, 1.0F);
            if (muzzle == null) {
                it.remove();
                continue;
            }

            // ActiveWorldEmitter 的每 tick 平移量是 velocity * dt，这里固定为 0，坐标只由我们写
            emitter.worldX = muzzle.x;
            emitter.worldY = muzzle.y;
            emitter.worldZ = muzzle.z;
            emitter.velocityX = 0.0D;
            emitter.velocityY = 0.0D;
            emitter.velocityZ = 0.0D;
        }
    }

    @Nullable
    private static WorldEmitterManager.ActiveWorldEmitter findEmitter(
            List<WorldEmitterManager.ActiveWorldEmitter> active, ParticleEmitterInstance target) {
        for (WorldEmitterManager.ActiveWorldEmitter candidate : active) {
            if (candidate.emitter == target) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * 炮口世界坐标：SBW 那套 {@code getShootPos}（模型骨骼变换 + {@code GunProp.SHOOT_POS}）。
     *
     * <p>优先按武器名取；没名字时按射手实体的座位取；再兜底按序号取。
     */
    @Nullable
    public static Vec3 shotPos(VehicleEntity vehicle, @Nullable String weaponName,
                               @Nullable Entity shooter, int muzzleIndex, float partialTicks) {
        if (weaponName != null && !weaponName.isEmpty()) {
            Vec3 byName = vehicle.getShootPos(weaponName, partialTicks);
            if (byName != null) {
                return byName;
            }
        }

        if (shooter != null) {
            Vec3 byEntity = vehicle.getShootPos(shooter, partialTicks);
            if (byEntity != null) {
                return byEntity;
            }
        }

        return vehicle.getShootPos(muzzleIndex, partialTicks);
    }

    /**
     * 炮管指向（世界空间单位向量），用于让粒子按炮管朝向喷。
     *
     * <p>优先按武器名取；其次按序号取；都拿不到就退回载具自身朝向。
     */
    @Nullable
    public static Vec3 shotVec(VehicleEntity vehicle, @Nullable String weaponName,
                               int muzzleIndex, float partialTicks) {
        if (weaponName != null && !weaponName.isEmpty()) {
            Vec3 byName = vehicle.getShootVec(weaponName, partialTicks);
            if (byName != null && byName.lengthSqr() > 1.0E-6D) {
                return byName;
            }
        }

        Vec3 byIndex = vehicle.getShootVec(muzzleIndex, partialTicks);
        if (byIndex != null && byIndex.lengthSqr() > 1.0E-6D) {
            return byIndex;
        }

        return vehicle.getViewVector(partialTicks);
    }

    private static final class Follower {
        private final ParticleEmitterInstance emitter;
        private final int vehicleId;
        private final String weaponName;
        private final int muzzleIndex;
        private final long expireAt;

        private Follower(ParticleEmitterInstance emitter, int vehicleId, @Nullable String weaponName,
                         int muzzleIndex, long expireAt) {
            this.emitter = emitter;
            this.vehicleId = vehicleId;
            this.weaponName = weaponName;
            this.muzzleIndex = muzzleIndex;
            this.expireAt = expireAt;
        }
    }
}
