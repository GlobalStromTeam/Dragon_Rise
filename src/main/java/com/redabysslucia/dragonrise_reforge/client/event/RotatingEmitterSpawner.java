package com.redabysslucia.dragonrise_reforge.client.event;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.github.mcmodderanchor.simplebedrockmodel.v1.particle.data.ParticleEffectDefinition;
import com.github.mcmodderanchor.simplebedrockmodel.v1.particle.runtime.EventExecutor;
import com.github.mcmodderanchor.simplebedrockmodel.v1.particle.runtime.ParticleEmitterInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v1.particle.runtime.ParticleInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v1.particle.runtime.ParticleMolangEnvironment;
import com.github.mcmodderanchor.simplebedrockmodel.v1.particle.world.SnowStormParticle;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 带<b>朝向</b>的雪暴发射器（SBM 的 {@link com.github.mcmodderanchor.simplebedrockmodel.v1.particle.world.WorldEmitterManager}
 * 只给平移，给不了旋转）。
 *
 * <p>为什么需要它：基岩粒子 JSON 里的 {@code direction} 是<b>发射器局部空间</b>的向量
 * （比如 {@code [0, 0, 4]}），而 SBM 的 world emitter 每 tick 只做
 * {@code setEmitterTransform(identity, translation)}，局部 +Z 永远等于世界 +Z ——
 * 坦克朝哪边打，土都往同一个方向飞。
 *
 * <p>这里自己 new {@link ParticleEmitterInstance}，每 tick 用
 * {@code translation(位置) * rotateY(炮管偏航)} 当 worldTransform：
 * {@code ParticleEmitterInstance#applyLocalSpaceOnSpawn} 会用它同时变换<b>出生点</b>和<b>初速</b>
 * （{@code transformVelocityByMatrix}），于是整团粒子按炮管朝向喷出去。
 *
 * <p>位置是固定的（"不跟随坐标"），只有偏航角每 tick 跟着炮管刷新，所以开火后炮塔继续转，
 * 这一团的喷出方向也会跟着扫过去。
 *
 * <p>粒子投递复刻 {@code WorldEmitterManager#deliverParticle}：外部接管 → {@link SnowStormParticle}
 * → {@code Minecraft.particleEngine.add}，之后由原版粒子引擎自己 tick。
 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class RotatingEmitterSpawner {

    private static final float DT = 1f / 20f;
    private static final Matrix4f IDENTITY = new Matrix4f();
    /** 保险丝：正常 1 秒就结束，这里只防发射器状态异常时泄漏 */
    private static final int MAX_TICKS = 200;

    private static final List<Tracked> ACTIVE = new ArrayList<>();

    private RotatingEmitterSpawner() {
    }

    /**
     * 在固定位置生成一团按炮管朝向喷射的粒子。
     *
     * @param level      客户端世界
     * @param pos        固定的发射位置（世界坐标）
     * @param definition 粒子定义
     * @param vehicleId  用来每 tick 读炮管朝向的载具
     * @param weaponName 武器名（决定用哪个 {@code GunProp.SHOOT_POS / SHOOT_VEC}）
     * @param muzzleIndex 武器名缺失时的兜底序号
     */
    public static void spawn(ClientLevel level, Vec3 pos, ParticleEffectDefinition definition,
                             int vehicleId, @Nullable String weaponName, int muzzleIndex) {
        ParticleMolangEnvironment molang = new ParticleMolangEnvironment();
        ParticleEmitterInstance emitter = new ParticleEmitterInstance(definition, molang);
        emitter.setEventContext(new EventExecutor.EventContext(emitter, molang, level, pos));
        emitter.fireCreationEvents();
        emitter.setExternalParticleManagement(particle -> deliver(level, definition, emitter, particle));

        Tracked tracked = new Tracked(emitter, level, pos, vehicleId, weaponName, muzzleIndex);
        tracked.applyTransform(level);   // 先摆好位置/朝向，第一个 tick 就按正确方向喷
        ACTIVE.add(tracked);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START || ACTIVE.isEmpty()) {
            return;
        }

        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            ACTIVE.clear();
            return;
        }

        for (Iterator<Tracked> iterator = ACTIVE.iterator(); iterator.hasNext(); ) {
            Tracked tracked = iterator.next();
            if (tracked.level != level || tracked.emitter.isFinished() || tracked.ticks++ > MAX_TICKS) {
                iterator.remove();
                continue;
            }
            tracked.applyTransform(level);
            tracked.emitter.setEventContext(new EventExecutor.EventContext(
                    tracked.emitter, tracked.emitter.getMolang(), level, tracked.pos));
            tracked.emitter.tick(DT);
        }
    }

    /** 与 {@code WorldEmitterManager#deliverParticle} 同构：把粒子交给原版粒子引擎。 */
    private static void deliver(ClientLevel level, ParticleEffectDefinition definition,
                                ParticleEmitterInstance emitter, ParticleInstance particle) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.particleEngine == null) {
            return;
        }
        mc.particleEngine.add(new SnowStormParticle(level, particle, definition, emitter));
    }

    private static final class Tracked {
        private final ParticleEmitterInstance emitter;
        private final ClientLevel level;
        private final Vec3 pos;
        private final int vehicleId;
        private final String weaponName;
        private final int muzzleIndex;
        /** 炮管偏航（弧度），每 tick 从载具刷新；拿不到就沿用上一帧 */
        private float yaw;
        private int ticks;

        private Tracked(ParticleEmitterInstance emitter, ClientLevel level, Vec3 pos,
                        int vehicleId, @Nullable String weaponName, int muzzleIndex) {
            this.emitter = emitter;
            this.level = level;
            this.pos = pos;
            this.vehicleId = vehicleId;
            this.weaponName = weaponName;
            this.muzzleIndex = muzzleIndex;
        }

        private void applyTransform(ClientLevel level) {
            if (level.getEntity(vehicleId) instanceof VehicleEntity vehicle && !vehicle.isRemoved()) {
                Vec3 direction = MuzzleSmokeFollower.shotVec(vehicle, weaponName, muzzleIndex, 1.0F);
                if (direction != null && direction.lengthSqr() > 1.0E-6D) {
                    // JOML rotateY(θ) 把局部 +Z 映射到 (sinθ, 0, cosθ)，所以 θ = atan2(dx, dz)
                    this.yaw = (float) Mth.atan2(direction.x, direction.z);
                }
            }
            Matrix4f world = new Matrix4f()
                    .translation((float) pos.x, (float) pos.y, (float) pos.z)
                    .rotateY(yaw);
            emitter.setEmitterTransform(IDENTITY, world);
        }
    }
}
