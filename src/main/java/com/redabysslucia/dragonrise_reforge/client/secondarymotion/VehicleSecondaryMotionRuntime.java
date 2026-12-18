package com.redabysslucia.dragonrise_reforge.client.secondarymotion;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.ArticulationRenderState;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BoneState;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 载具客户端二级骨骼物理求解器（挂件摆动、箱体微振、多节鞭状天线、多节柔性伪装网波浪飘动）。
 *
 * 坐标系约定（与 SimpleBedrockModel v2 / VehicleSkeleton 模型空间一致）：
 * +X = 车体右，+Y = 车体上，+Z = 车体后（-Z = 车体前）。
 * 二级旋转通过左乘应用到骨骼绑定旋转（qFinal = qDelta * qBind），
 * 因此无论骨骼自身带何种 bindRotation（如 bag1/bag2 的 [0, 180, 0]），
 * pitch/roll 方向均统一在父骨骼空间内直观一致。
 */
public final class VehicleSecondaryMotionRuntime {

    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);
    private static final float MAX_STEP_DT = 0.05f;
    private static final float SUBSTEP_DT = 1.0f / 120.0f;
    private static final long STALE_NANOS = 10_000_000_000L; // 10s 未渲染自动清理

    private static final Map<Integer, VehicleMotionState> STATES = new ConcurrentHashMap<>();
    private static long lastPruneNanos = 0L;

    private VehicleSecondaryMotionRuntime() {
    }

    public static void clearAll() {
        STATES.clear();
    }

    public static void apply(
            VehicleEntity entity,
            VehicleModelInstance instance,
            float partialTicks,
            boolean isLOD,
            boolean tickAnimation
    ) {
        if (isLOD || entity == null || instance == null || entity.isRemoved()) return;

        ResourceLocation entityId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (entityId == null) return;
        VehicleSecondaryMotionConfig config = VehicleSecondaryMotionLoader.get(entityId);
        if (config == null || config.bones == null || config.bones.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.cameraEntity != null && config.maxDistance > 0f) {
            double maxDistSq = (double) config.maxDistance * (double) config.maxDistance;
            if (entity.distanceToSqr(mc.cameraEntity) > maxDistSq) return;
        }

        long nowNanos = System.nanoTime();
        pruneStaleStates(nowNanos);

        VehicleMotionState state = STATES.computeIfAbsent(
                entity.getId(),
                id -> new VehicleMotionState(config)
        );
        if (state.config != config) {
            state = new VehicleMotionState(config);
            STATES.put(entity.getId(), state);
        }

        // 同一渲染帧 poseModel 可能先被相机调用（tickAnimation=false），再被主渲染调用（tickAnimation=true）。
        // 仅在主渲染或时间明显推进时步进一次，确保多遍渲染完全一致且不双倍积分。
        boolean paused = mc.isPaused();
        float dt = state.initialized ? (float) ((nowNanos - state.lastStepNanos) * 1.0e-9) : 0.0f;
        if (!paused && (tickAnimation || !state.initialized || dt >= 0.004f)) {
            stepVehicle(entity, instance, partialTicks, state, nowNanos);
        }

        state.lastSeenNanos = nowNanos;
        applyToModel(instance, state);
    }

    private static void pruneStaleStates(long nowNanos) {
        if (nowNanos - lastPruneNanos < 3_000_000_000L) return;
        lastPruneNanos = nowNanos;
        Iterator<Map.Entry<Integer, VehicleMotionState>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            if (nowNanos - it.next().getValue().lastSeenNanos > STALE_NANOS) {
                it.remove();
            }
        }
    }

    private static void stepVehicle(
            VehicleEntity entity,
            VehicleModelInstance instance,
            float partialTicks,
            VehicleMotionState state,
            long nowNanos
    ) {
        Vec3 worldPos = VehiclePhysics.INSTANCE.interpolatedWorldPosition(entity, partialTicks);
        Quaternionf physQ = entity.getPhysicsQuaternion(partialTicks);

        // 构造与 GeoVehicleRenderer.rotateVehicleAxis 完全一致的「模型空间 → 世界空间」旋转四元数
        Quaternionf modelToWorld = new Quaternionf();
        if (physQ != null) {
            modelToWorld.set(physQ).rotateY((float) Math.PI);
        } else if (entity.usesQuaternionBody()) {
            modelToWorld.set(entity.getBodyRotation(partialTicks)).rotateY((float) Math.PI);
        } else {
            float yaw = Mth.lerp(partialTicks, entity.yRotO, entity.getYRot());
            float pitch = Mth.lerp(partialTicks, entity.xRotO, entity.getXRot());
            float roll = entity.getRoll(partialTicks);
            modelToWorld.rotationY((180.0f - yaw) * DEG_TO_RAD)
                    .rotateX(pitch * DEG_TO_RAD)
                    .rotateZ(roll * DEG_TO_RAD);
        }
        Quaternionf worldToModel = new Quaternionf(modelToWorld).conjugate();

        ArticulationRenderState art = VehiclePhysics.INSTANCE.articulationState(entity, partialTicks);
        float turretYawRad = art != null
                ? art.getTurretYawRad()
                : entity.getTurretYaw(partialTicks) * DEG_TO_RAD;
        float recoilVelMps = art != null ? art.getBarrelRecoilVelMps() : 0.0f;

        if (!state.initialized) {
            state.initialized = true;
            state.lastStepNanos = nowNanos;
            state.prevWorldPos = worldPos;
            state.prevTurretYawRad = turretYawRad;
            state.prevRecoilVelMps = recoilVelMps;
            state.resolveMountTargets(instance);
            int total = 0;
            int found = 0;
            for (BoneMotionState bm : state.boneStates) {
                for (String bn : bm.boneNames) {
                    total++;
                    if (instance.getBone(bn) != null) found++;
                }
            }
            Dragonrise_reforge.LOGGER.info(
                    "[SecondaryMotion] Bound entity {} ({}): {}/{} bones live in baked model",
                    entity.getId(), ForgeRegistries.ENTITY_TYPES.getKey(entity.getType()), found, total
            );
            return;
        }

        float rawDt = (float) ((nowNanos - state.lastStepNanos) * 1.0e-9);
        if (rawDt < 1.0e-4f) return;
        state.lastStepNanos = nowNanos;
        float dt = Math.min(rawDt, MAX_STEP_DT);
        state.simTime += dt;

        // 1) 车体世界速度 & 加速度（带一阶低通平滑，滤除 20Hz 同步毛刺）
        Vector3f instVel = new Vector3f(
                (float) ((worldPos.x - state.prevWorldPos.x) / dt),
                (float) ((worldPos.y - state.prevWorldPos.y) / dt),
                (float) ((worldPos.z - state.prevWorldPos.z) / dt)
        );
        // 传送保护：单帧瞬移超过 4 m 时重置速度避免炸飞
        if (instVel.lengthSquared() > 4000.0f) {
            instVel.zero();
            state.smoothVelWorld.zero();
            state.smoothAccWorld.zero();
        }
        state.prevWorldPos = worldPos;

        float velAlpha = 1.0f - (float) Math.exp(-dt / 0.045f);
        Vector3f prevSmoothVel = new Vector3f(state.smoothVelWorld);
        state.smoothVelWorld.lerp(instVel, velAlpha);

        Vector3f instAcc = new Vector3f(state.smoothVelWorld).sub(prevSmoothVel).div(dt);
        float accLen = instAcc.length();
        if (accLen > 35.0f) {
            instAcc.mul(35.0f / accLen);
        }
        float accAlpha = 1.0f - (float) Math.exp(-dt / 0.06f);
        state.smoothAccWorld.lerp(instAcc, accAlpha);

        // 2) 炮塔角速度与角加速度
        float dYaw = Mth.wrapDegrees((turretYawRad - state.prevTurretYawRad) / DEG_TO_RAD) * DEG_TO_RAD;
        float instTurretRate = Mth.clamp(dYaw / dt, -4.0f, 4.0f);
        float prevTurretRate = state.smoothTurretYawRate;
        state.smoothTurretYawRate = Mth.lerp(velAlpha, state.smoothTurretYawRate, instTurretRate);
        float turretYawAcc = Mth.clamp((state.smoothTurretYawRate - prevTurretRate) / dt, -25.0f, 25.0f);
        state.prevTurretYawRad = turretYawRad;

        // 3) 主炮开火冲击检测（物理后坐滑轨速度上升沿）
        boolean firedJustNow = recoilVelMps > 0.75f && state.prevRecoilVelMps <= 0.75f;
        state.prevRecoilVelMps = recoilVelMps;
        if (firedJustNow) {
            state.recoilBlastEnv = 1.0f;
            for (BoneMotionState bm : state.boneStates) {
                bm.injectRecoil(state.simTime);
            }
        }
        state.recoilBlastEnv *= (float) Math.exp(-dt / 0.28f);

        // 4) 将速度、加速度、重力变换到车体模型空间 (+X=右, +Y=上, +Z=后)
        Vector3f hullVelLocal = new Vector3f(state.smoothVelWorld).rotate(worldToModel);
        Vector3f hullAccLocal = new Vector3f(state.smoothAccWorld).rotate(worldToModel);
        Vector3f hullGravityLocal = new Vector3f(0.0f, -9.81f, 0.0f).rotate(worldToModel);

        // 5) 炮塔局部空间（再逆旋转 turretYawRad，并叠加炮塔转动切向惯性）
        Quaternionf hullToTurret = new Quaternionf().rotationY(-turretYawRad);
        Vector3f turretVelLocal = new Vector3f(hullVelLocal).rotate(hullToTurret);
        Vector3f turretAccLocal = new Vector3f(hullAccLocal).rotate(hullToTurret);
        Vector3f turretGravityLocal = new Vector3f(hullGravityLocal).rotate(hullToTurret);
        // 炮塔快速启停时外挂件（距中心约 2m）承受切向加速度 + 离心加速度
        turretAccLocal.x += turretYawAcc * 1.4f;
        turretAccLocal.z -= state.smoothTurretYawRate * state.smoothTurretYawRate * 1.1f;

        boolean engineRunning = Math.abs(entity.getPower()) > 0.005f || entity.getFirstPassenger() != null;

        // 固定子步长积分，保证高/低帧率下弹簧刚度与阻尼绝对稳定不发散
        int steps = Math.max(1, (int) Math.ceil(dt / SUBSTEP_DT));
        float subDt = dt / steps;
        for (int s = 0; s < steps; s++) {
            float tNow = state.simTime - dt + subDt * (s + 1);
            for (BoneMotionState bm : state.boneStates) {
                Vector3f vel = bm.mountedOnTurret ? turretVelLocal : hullVelLocal;
                Vector3f acc = bm.mountedOnTurret ? turretAccLocal : hullAccLocal;
                Vector3f grav = bm.mountedOnTurret ? turretGravityLocal : hullGravityLocal;
                bm.step(subDt, tNow, vel, acc, grav, state.recoilBlastEnv, engineRunning);
            }
        }
    }

    private static void applyToModel(VehicleModelInstance instance, VehicleMotionState state) {
        Quaternionf qDelta = new Quaternionf();
        for (BoneMotionState bm : state.boneStates) {
            int n = bm.boneNames.size();
            for (int k = 0; k < n; k++) {
                BoneState bone = instance.getBone(bm.boneNames.get(k));
                if (bone == null) continue;
                float rxRad = bm.segPitchDeg[k] * DEG_TO_RAD;
                float rzRad = bm.segRollDeg[k] * DEG_TO_RAD;
                qDelta.identity().rotateZ(rzRad).rotateX(rxRad);
                // 左乘：在父骨骼坐标系内施加二级摆动，完全兼容带 bindRotation 的骨骼（如 bag1/bag2 的 [0,180,0]）
                bone.rotation.set(qDelta).mul(bone.definition().bindRotation());
                if (k == 0 && bm.bounceY != 0.0f) {
                    bone.y = bone.definition().bindY() + bm.bounceY;
                }
            }
        }
    }

    private static final class VehicleMotionState {
        final VehicleSecondaryMotionConfig config;
        final BoneMotionState[] boneStates;
        boolean initialized = false;
        long lastStepNanos = 0L;
        long lastSeenNanos = 0L;
        float simTime = 0.0f;

        Vec3 prevWorldPos = Vec3.ZERO;
        final Vector3f smoothVelWorld = new Vector3f();
        final Vector3f smoothAccWorld = new Vector3f();
        float prevTurretYawRad = 0.0f;
        float smoothTurretYawRate = 0.0f;
        float prevRecoilVelMps = 0.0f;
        float recoilBlastEnv = 0.0f;

        VehicleMotionState(VehicleSecondaryMotionConfig config) {
            this.config = config;
            int count = config.bones.size();
            this.boneStates = new BoneMotionState[count];
            for (int i = 0; i < count; i++) {
                this.boneStates[i] = new BoneMotionState(config.bones.get(i), i);
            }
        }

        void resolveMountTargets(VehicleModelInstance instance) {
            for (BoneMotionState bm : boneStates) {
                if (bm.entry.mountedOnTurret != null) {
                    bm.mountedOnTurret = bm.entry.mountedOnTurret;
                } else if (!bm.boneNames.isEmpty()) {
                    bm.mountedOnTurret = isDescendantOfTurret(instance, bm.boneNames.get(0));
                }
            }
        }

        private static boolean isDescendantOfTurret(VehicleModelInstance instance, String boneName) {
            BoneState cur = instance.getBone(boneName);
            int guard = 0;
            while (cur != null && guard++ < 32) {
                String name = cur.name();
                if ("turret".equals(name) || "batter".equals(name) || "barrel".equals(name)) {
                    return true;
                }
                int parentIdx = cur.parentIndex();
                if (parentIdx < 0) break;
                cur = instance.getBone(parentIdx);
            }
            return false;
        }
    }

    private static final class BoneMotionState {
        final VehicleSecondaryMotionConfig.MotionEntry entry;
        final List<String> boneNames;
        final String mode;
        final float omega;
        final float zeta;
        final float gravityFactor;
        final float minPitch, maxPitch;
        final float minRoll, maxRoll;
        final float seedPhase;

        boolean mountedOnTurret = false;

        // 2-DOF 主振子状态（度 & 度/秒）
        float pitchDeg = 0.0f;
        float pitchVel = 0.0f;
        float rollDeg = 0.0f;
        float rollVel = 0.0f;

        // rattle 竖直微跳状态（像素 & 像素/秒）
        float bounceY = 0.0f;
        float bounceVelY = 0.0f;

        // cloth 专属：平滑后的风压外掀角与开火气浪包络
        float windLiftDeg = 0.0f;
        float windLiftVel = 0.0f;

        // 多节骨链每节的输出角（度）
        final float[] segPitchDeg;
        final float[] segRollDeg;

        // 历史环形缓冲（供 whip/cloth 骨链做真实的物理时间相位延迟传递）
        private static final int HIST_LEN = 32;
        final float[] histPitch = new float[HIST_LEN];
        final float[] histRoll = new float[HIST_LEN];
        int histHead = 0;
        float histAccum = 0.0f;

        BoneMotionState(VehicleSecondaryMotionConfig.MotionEntry entry, int index) {
            this.entry = entry;
            this.boneNames = entry.resolvedBones();
            this.mode = entry.type == null ? "pendulum" : entry.type.toLowerCase();
            float k = Math.max(4.0f, entry.resolvedStiffness());
            this.omega = (float) Math.sqrt(k);
            this.zeta = Mth.clamp(entry.resolvedDamping(), 0.05f, 1.5f);
            this.gravityFactor = entry.resolvedGravity();
            this.minPitch = (entry.pitchLimit != null && entry.pitchLimit.length >= 2) ? entry.pitchLimit[0] : -35.0f;
            this.maxPitch = (entry.pitchLimit != null && entry.pitchLimit.length >= 2) ? entry.pitchLimit[1] : 35.0f;
            this.minRoll = (entry.rollLimit != null && entry.rollLimit.length >= 2) ? entry.rollLimit[0] : -35.0f;
            this.maxRoll = (entry.rollLimit != null && entry.rollLimit.length >= 2) ? entry.rollLimit[1] : 35.0f;
            this.seedPhase = entry.phaseOffset + index * 0.6180339f;

            int segCount = Math.max(1, boneNames.size());
            this.segPitchDeg = new float[segCount];
            this.segRollDeg = new float[segCount];
        }

        void injectRecoil(float simTime) {
            float kick = entry.recoilKick;
            switch (mode) {
                case "whip" -> {
                    // 炮口后坐冲击让天线猛烈前后甩动 + 轻微左右抖动
                    pitchVel += kick * 95.0f;
                    rollVel += kick * 28.0f * (float) Math.sin(seedPhase * 3.1f + simTime * 7.0f);
                }
                case "rattle" -> {
                    pitchVel -= kick * 32.0f;
                    rollVel += kick * 18.0f * (float) Math.cos(seedPhase * 2.3f);
                    bounceVelY += entry.bouncePixels * 18.0f;
                }
                case "cloth" -> {
                    windLiftVel += entry.recoilBlast * 12.0f;
                }
                default -> {
                    // pendulum（后挂背包向后猛甩一下）
                    pitchVel -= kick * 55.0f;
                    rollVel += kick * 18.0f * (float) Math.sin(seedPhase * 2.7f);
                }
            }
        }

        void step(
                float dt,
                float t,
                Vector3f velLocal,
                Vector3f accLocal,
                Vector3f gravLocal,
                float recoilBlastEnv,
                boolean engineRunning
        ) {
            switch (mode) {
                case "rattle" -> stepRattle(dt, t, velLocal, accLocal, engineRunning);
                case "whip" -> stepWhip(dt, t, velLocal, accLocal, engineRunning);
                case "cloth" -> stepCloth(dt, t, velLocal, accLocal, gravLocal, recoilBlastEnv, engineRunning);
                default -> stepPendulum(dt, t, velLocal, accLocal, gravLocal, engineRunning);
            }
        }

        private void stepPendulum(
                float dt,
                float t,
                Vector3f velLocal,
                Vector3f accLocal,
                Vector3f gravLocal,
                boolean engineRunning
        ) {
            // 下挂摆件（挂在枢轴下方 -Y）：
            // 前向加速 accLocal.z < 0 -> 惯性将下端向后(+Z)甩 -> 需要负 pitch (-rx)
            // 右向加速 accLocal.x > 0 -> 惯性将下端向左(-X)甩 -> 需要负 roll (-rz)
            float inertia = entry.inertia;
            float targetPitch = (accLocal.z * 2.4f * inertia)
                    - (gravLocal.z * 3.2f * gravityFactor)
                    - (velLocal.z * Math.abs(velLocal.z) * 0.035f * entry.windSensitivity);
            float targetRoll = (-accLocal.x * 2.2f * inertia)
                    + (gravLocal.x * 3.2f * gravityFactor);

            // 垂直颠簸激励：颠簸瞬间激发出微幅摇晃
            float bump = Math.max(0.0f, Math.abs(accLocal.y) - 1.2f);
            targetPitch += bump * 0.8f * (float) Math.sin(t * 14.0f + seedPhase);
            targetRoll += bump * 0.6f * (float) Math.cos(t * 11.5f + seedPhase);

            // 怠速微振 + 环境微风
            float idle = engineRunning ? 0.65f : 0.25f;
            targetPitch += idle * (float) Math.sin(t * 3.2f + seedPhase);
            targetRoll += idle * 0.7f * (float) Math.sin(t * 2.3f + seedPhase * 1.7f);

            integrateSpring2D(dt, targetPitch, targetRoll, 0.15f);
            distributeSingleOrChain();
        }

        private void stepRattle(
                float dt,
                float t,
                Vector3f velLocal,
                Vector3f accLocal,
                boolean engineRunning
        ) {
            float inertia = entry.inertia;
            float speed = velLocal.length();
            float bump = Math.max(0.0f, Math.abs(accLocal.y) - 0.8f);
            float roadNoise = Math.min(1.0f, speed / 10.0f);

            float targetPitch = accLocal.z * 0.45f * inertia
                    + (bump * 0.6f + roadNoise * 0.55f) * (float) Math.sin(t * 22.0f + seedPhase);
            float targetRoll = -accLocal.x * 0.45f * inertia
                    + (bump * 0.5f + roadNoise * 0.45f) * (float) Math.cos(t * 19.0f + seedPhase * 1.3f);

            if (engineRunning) {
                targetPitch += 0.22f * (float) Math.sin(t * 34.0f + seedPhase);
                targetRoll += 0.16f * (float) Math.cos(t * 29.0f + seedPhase);
            }

            integrateSpring2D(dt, targetPitch, targetRoll, 0.08f);

            // 竖直微跳（只允许 >= 0 向上跳，绝不向下穿模进炮塔架）
            if (entry.bouncePixels > 0.0f) {
                float bounceTarget = (bump * 0.08f + roadNoise * 0.06f)
                        * Math.max(0.0f, (float) Math.sin(t * 24.0f + seedPhase));
                float aY = omega * omega * (bounceTarget - bounceY) - 2.0f * zeta * omega * bounceVelY;
                bounceVelY += aY * dt;
                bounceY += bounceVelY * dt;
                if (bounceY < 0.0f) {
                    bounceY = 0.0f;
                    if (bounceVelY < 0.0f) bounceVelY = -bounceVelY * 0.25f;
                } else if (bounceY > entry.bouncePixels) {
                    bounceY = entry.bouncePixels;
                    if (bounceVelY > 0.0f) bounceVelY = 0.0f;
                }
            }
            distributeSingleOrChain();
        }

        private void stepWhip(
                float dt,
                float t,
                Vector3f velLocal,
                Vector3f accLocal,
                boolean engineRunning
        ) {
            // 向上伸出的鞭状天线 (+Y)：
            // 前向加速 accLocal.z < 0 -> 惯性将天线梢向后(+Z)弯 -> 需要正 pitch (+rx)
            // 前向行驶 velLocal.z < 0 -> 迎风阻力将天线梢向后(+Z)弯 -> 需要正 pitch (+rx)
            // 右向加速 accLocal.x > 0 -> 惯性将天线梢向左(-X)弯 -> 需要正 roll (+rz)
            float inertia = entry.inertia;
            float fwdSpeed = -velLocal.z; // >0 前进
            float latSpeed = velLocal.x;  // >0 向右
            float windPitch = fwdSpeed * Math.abs(fwdSpeed) * 0.075f * entry.windSensitivity;
            float windRoll = latSpeed * Math.abs(latSpeed) * 0.06f * entry.windSensitivity;

            float targetPitch = (-accLocal.z * 2.1f * inertia) + windPitch;
            float targetRoll = (accLocal.x * 2.0f * inertia) + windRoll;

            float speedMag = velLocal.length();
            float gust = (entry.idleWindAmp + Math.min(1.0f, speedMag / 14.0f) * entry.flutterAmp * 0.45f);
            targetPitch += gust * (float) Math.sin(t * 2.9f + seedPhase);
            targetRoll += gust * 0.85f * (float) Math.cos(t * 2.4f + seedPhase * 1.4f);

            if (engineRunning) {
                targetPitch += 0.35f * (float) Math.sin(t * 17.0f + seedPhase);
            }

            integrateSpring2D(dt, targetPitch, targetRoll, 0.0f);
            pushHistory(dt, pitchDeg, rollDeg);

            // 沿 4 节骨链分配：每节按二次弯曲分布（根部刚、梢部柔）+ 时间滞后形成真实的鞭打回弹波
            int n = boneNames.size();
            if (n == 1) {
                segPitchDeg[0] = pitchDeg;
                segRollDeg[0] = rollDeg;
                return;
            }
            float totalWeight = 0.0f;
            for (int k = 0; k < n; k++) {
                totalWeight += (float) Math.pow(entry.chainAmpScale, k);
            }
            for (int k = 0; k < n; k++) {
                float share = (float) Math.pow(entry.chainAmpScale, k) / totalWeight;
                int lagIdx = Math.min(HIST_LEN - 1, k * 2);
                float hPitch = sampleHistory(histPitch, lagIdx);
                float hRoll = sampleHistory(histRoll, lagIdx);
                // 叠加轻柔的二阶高次鞭梢谐振
                float tipWhip = (k / (float) Math.max(1, n - 1));
                float overtone = 0.12f * tipWhip * (float) Math.sin(t * omega * 1.35f - k * entry.chainPhaseLag + seedPhase);
                segPitchDeg[k] = Mth.clamp(hPitch * share * 1.35f + pitchVel * 0.012f * overtone, minPitch, maxPitch);
                segRollDeg[k] = Mth.clamp(hRoll * share * 1.35f + rollVel * 0.012f * overtone, minRoll, maxRoll);
            }
        }

        private void stepCloth(
                float dt,
                float t,
                Vector3f velLocal,
                Vector3f accLocal,
                Vector3f gravLocal,
                float recoilBlastEnv,
                boolean engineRunning
        ) {
            // 1) 计算相对风速标量（车速 + 极轻微环境风）
            float speed = velLocal.length();
            float speedNorm = Mth.clamp(speed / 15.0f, 0.0f, 1.4f);

            // 2) 稳态外掀基线：车速越快迎风侧流越强，垂帘整体向外飘起；开火时气浪猛掀
            float steadyLift = entry.windSensitivity * (speed * speed * 0.075f)
                    + recoilBlastEnv * entry.recoilBlast;
            float aLift = omega * omega * (steadyLift - windLiftDeg) - 2.0f * zeta * omega * windLiftVel;
            windLiftVel += aLift * dt;
            windLiftDeg += windLiftVel * dt;
            if (windLiftDeg < 0.0f) {
                windLiftDeg = 0.0f;
                if (windLiftVel < 0.0f) windLiftVel = 0.0f;
            }

            // 3) 惯性微摆（急加速/过弯/重力）
            float inertia = entry.inertia;
            float targetPitch = (accLocal.z * 1.1f * inertia) - (gravLocal.z * 1.6f * gravityFactor);
            float targetRoll = (-accLocal.x * 1.1f * inertia) + (gravLocal.x * 1.6f * gravityFactor);
            integrateSpring2D(dt, targetPitch, targetRoll, 0.05f);

            // 4) 多频行波 flutter：频率随车速从 1.8 Hz 升到 flutterFreq + 高速拍打感
            float dynFreq = 1.6f + speedNorm * entry.flutterFreq + recoilBlastEnv * 5.0f;
            float dynAmp = entry.idleWindAmp + speedNorm * entry.flutterAmp + recoilBlastEnv * entry.recoilBlast * 0.45f;
            if (engineRunning) {
                dynAmp += 0.35f;
            }

            String axis = entry.outwardAxis == null ? "none" : entry.outwardAxis.toLowerCase();
            int n = boneNames.size();
            // 累计外掀角防穿模保护：保证每节布料相对初始贴甲平面的累计角度绝不向装甲内侧回扣，
            // 静止/慢速时绝不穿入裙甲，高速外掀后中/下节仍可围绕外掀姿态自由起伏形成 S 形波浪。
            float cumOutward = 0.0f;
            for (int k = 0; k < n; k++) {
                // 逐节相位延迟 + 末端振幅放大（根节紧贴固定边，中节/下摆自由起波浪）
                float segGain = (float) Math.pow(entry.chainAmpScale, k);
                float phase = t * dynFreq * 6.2831853f - seedPhase - k * entry.chainPhaseLag;
                float wave = 0.65f * (float) Math.sin(phase)
                        + 0.35f * (float) Math.sin(phase * 1.73f + 1.1f + k * 0.4f);

                // 根节承担更多外掀基角（确保整张垂帘远离装甲不穿模），下摆叠加大幅正负波浪起伏
                float rootWeight = (k == 0) ? 0.62f : (0.38f / Math.max(1, n - 1));
                float liftShare = windLiftDeg * rootWeight + dynAmp * (k == 0 ? 0.42f : 0.72f * segGain) * wave;
                // 根节绝不允许负值向装甲内扣，中/尾节允许围绕外掀姿态小幅回摆形成 S 形波浪
                if (k == 0 && liftShare < 0.0f) {
                    liftShare = 0.0f;
                }

                float dragSway = (velLocal.z * 0.25f * entry.windSensitivity)
                        + 0.35f * dynAmp * (float) Math.cos(phase * 0.78f + 0.5f);

                float pOut = pitchDeg * (0.45f / n);
                float rOut = rollDeg * (0.45f / n);

                switch (axis) {
                    case "roll-" -> {
                        // 左侧垂帘：-Z 为向外掀，+X 为前后顺风微摆
                        rOut -= liftShare;
                        pOut += dragSway * (k == 0 ? 0.3f : 0.5f);
                    }
                    case "roll+" -> {
                        // 右侧垂帘：+Z 为向外掀，+X 为前后顺风微摆
                        rOut += liftShare;
                        pOut += dragSway * (k == 0 ? 0.3f : 0.5f);
                    }
                    case "pitch+" -> {
                        // 前侧垂帘：+X 为向外/向前掀
                        pOut += liftShare;
                        rOut += dragSway * 0.35f;
                    }
                    case "pitch-" -> {
                        // 后侧垂帘：-X 为向后掀
                        pOut -= liftShare;
                        rOut += dragSway * 0.35f;
                    }
                    default -> {
                        pOut += liftShare * 0.5f;
                        rOut += dragSway * 0.5f;
                    }
                }

                // 根节使用严格防穿模限位；中/尾节适当放宽以自然舒展 S 形波浪，同时叠加累计外掀下界杜绝穿甲
                if (k == 0) {
                    pOut = Mth.clamp(pOut, minPitch, maxPitch);
                    rOut = Mth.clamp(rOut, minRoll, maxRoll);
                } else {
                    float padP = Math.max(8.0f, (maxPitch - minPitch) * 0.45f);
                    float padR = Math.max(8.0f, (maxRoll - minRoll) * 0.45f);
                    pOut = Mth.clamp(pOut, -padP, padP);
                    rOut = Mth.clamp(rOut, -padR, padR);
                }

                switch (axis) {
                    case "roll-" -> {
                        if (cumOutward + rOut > 0.0f) rOut = -cumOutward;
                        cumOutward += rOut;
                    }
                    case "roll+" -> {
                        if (cumOutward + rOut < 0.0f) rOut = -cumOutward;
                        cumOutward += rOut;
                    }
                    case "pitch+" -> {
                        if (cumOutward + pOut < 0.0f) pOut = -cumOutward;
                        cumOutward += pOut;
                    }
                    case "pitch-" -> {
                        if (cumOutward + pOut > 0.0f) pOut = -cumOutward;
                        cumOutward += pOut;
                    }
                    default -> { }
                }

                segPitchDeg[k] = pOut;
                segRollDeg[k] = rOut;
            }
        }

        private void integrateSpring2D(float dt, float targetPitch, float targetRoll, float wallBounce) {
            float k = omega * omega;
            float c = 2.0f * zeta * omega;

            float aPitch = k * (targetPitch - pitchDeg) - c * pitchVel;
            pitchVel += aPitch * dt;
            pitchDeg += pitchVel * dt;
            if (pitchDeg < minPitch) {
                pitchDeg = minPitch;
                if (pitchVel < 0.0f) pitchVel = -pitchVel * wallBounce;
            } else if (pitchDeg > maxPitch) {
                pitchDeg = maxPitch;
                if (pitchVel > 0.0f) pitchVel = -pitchVel * wallBounce;
            }

            float aRoll = k * (targetRoll - rollDeg) - c * rollVel;
            rollVel += aRoll * dt;
            rollDeg += rollVel * dt;
            if (rollDeg < minRoll) {
                rollDeg = minRoll;
                if (rollVel < 0.0f) rollVel = -rollVel * wallBounce;
            } else if (rollDeg > maxRoll) {
                rollDeg = maxRoll;
                if (rollVel > 0.0f) rollVel = -rollVel * wallBounce;
            }
        }

        private void distributeSingleOrChain() {
            int n = boneNames.size();
            for (int k = 0; k < n; k++) {
                float w = (n == 1) ? 1.0f : (1.0f / n);
                segPitchDeg[k] = pitchDeg * w;
                segRollDeg[k] = rollDeg * w;
            }
        }

        private void pushHistory(float dt, float p, float r) {
            histAccum += dt;
            if (histAccum >= 0.012f) {
                histAccum = 0.0f;
                histHead = (histHead + 1) % HIST_LEN;
            }
            histPitch[histHead] = p;
            histRoll[histHead] = r;
        }

        private float sampleHistory(float[] buf, int stepsBack) {
            int idx = (histHead - stepsBack) % HIST_LEN;
            if (idx < 0) idx += HIST_LEN;
            return buf[idx];
        }
    }
}
