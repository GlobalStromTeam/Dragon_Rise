package com.redabysslucia.dragonrise_reforge.utils;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.entity.vehicle.VehicleModelEntry;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.entity.vehicle.utils.VehicleVecUtils;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BoneState;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4d;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 载具引擎烟雾骨骼（{@code EngineSmoke_*}）系统。
 *
 * <h2>约定（模型作者侧）</h2>
 * 任何载具的 bedrock 模型（{@code assets/<ns>/models/bedrock/vehicle/*.geo.json}）里，只要存在名字以
 * {@code EngineSmoke_} 开头的骨骼，这台载具就具备「引擎排气」效果：车上坐着玩家时，每 tick 在该骨骼
 * 当前姿态（含动画、含炮塔/车体旋转）的位置生成 m10booker 同款烟雾粒子。
 * <ul>
 *   <li>骨骼可以完全空着（不带 cube）——它只是一个发射点，不会在模型上留下任何东西。</li>
 *   <li><b>pivot 就是发射点</b>（Blockbench 单位：1 格 = 16）。</li>
 *   <li>父级决定跟随对象：挂 {@code body}/{@code base} 跟车体，挂 {@code turret} 跟炮塔转。</li>
 *   <li>名字后缀随意：{@code EngineSmoke_1}、{@code EngineSmoke_L}、{@code EngineSmoke_ExhaustR}
 *       都认；一根骨骼 = 一个排气口，多根 = 多个排气口。</li>
 *   <li>大小写不敏感（{@code enginesmoke_1} 一样生效）。</li>
 * </ul>
 *
 * <h2>实现链路（4 段，每段都有坑，都核对过）</h2>
 * <ol>
 *   <li><b>骨骼要留在运行时</b>：superb 的 v2 烘焙（{@code BedrockModelReloadListener.apply} 里
 *       {@code withPreservedBoneRegexes(PATTERNS)}）会把「既没动画、也不在白名单」的骨骼<i>折叠</i>掉，
 *       折叠后拿不到 {@code BoneDefinition}（也就没有 pivot）。所以
 *       {@code VehicleModelBonePatternMixin} 往 {@code PATTERNS} 里补一条 {@code ^EngineSmoke_.*}，
 *       让它们保持为运行时骨骼。这一步是「识别 geo.json 里的 EngineSmoke_*」的落地点。</li>
 *   <li><b>骨骼名表</b>：资源重载时由 {@link #rebuild(Collection)} 汇总所有载具 geo 里的
 *       {@code EngineSmoke_*} 名字（数据源是 v1 模型，v1 不折叠骨骼，名字是全的）。运行时按名字
 *       逐台探测，不需要知道「这台车用的是哪个 geo 文件」。</li>
 *   <li><b>骨骼位置</b>：{@code getGlobalTransform(index)} 得到的是「绕着 pivot 转」的矩阵，
 *       骨骼位置 = 矩阵作用于自己的 pivot，即 {@code M · pivot}（superb 自己的 dogTag / dummy_ 渲染
 *       也是这么用的：{@code mulPoseMatrix(M)} 之后再 {@code translate(pivot)}）。
 *       注意不能取矩阵的平移列——bone 的局部变换是 {@code T(T(pivot)·R·T(-pivot))}，
 *       静止时平移列恒为 0。</li>
 *   <li><b>坐标换算</b>：
 *       <pre>
 *       geo 像素 --(superb 烘焙)--> 渲染空间(格) = (-x/16, +y/16, +z/16)
 *       渲染空间 --(渲染器里的 Axis.YP 180°)--> 载具 JSON 空间 = (-X, +Y, -Z)
 *       载具 JSON 空间 --(getVehicleTransform)--> 世界坐标
 *       </pre>
 *       载具 JSON 空间就是 vehicle json 里 {@code TurretPos}/{@code Seat.Position} 那套坐标；
 *       superb 自己的炮塔起火粒子（{@code VehicleEffectUtils#turretBurnEffectPos}）用的正是
 *       {@code transformPosition(getVehicleTransform(1f), pos)}，所以和车体/炮塔姿态永远同步。
 *       已用 120 台载具的 {@code TurretPos} 与 geo {@code turret} 骨骼 pivot 逐个核对过
 *       （x 反号、y 同号、z 反号）。</li>
 * </ol>
 *
 * <p>本类只在客户端产生粒子；服务端调用直接返回。
 */
public final class EngineSmokeBones {

    /** 骨骼名前缀 */
    public static final String BONE_PREFIX = "EngineSmoke_";

    private static final String PREFIX_LOWER = BONE_PREFIX.toLowerCase(Locale.ROOT);

    /** 由 mixin 注入 superb 烘焙白名单的正则（和 {@link #BONE_PREFIX} 保持同步） */
    public static final String BONE_PATTERN_REGEX = "(?i)^" + BONE_PREFIX + ".*";

    /** 每个发射点每 tick 的粒子数 */
    private static final int PARTICLES_PER_BONE = 2;
    /** 水平抖动半径（格） */
    private static final double JITTER_XZ = 0.06;
    /** 竖直抖动半径（格） */
    private static final double JITTER_Y = 0.03;
    /** 继承载具速度的比例：跑起来时尾烟拖在车后 */
    private static final double VELOCITY_INHERIT = 0.35;

    private static final RandomSource RANDOM = RandomSource.create();

    /** 所有已加载载具模型里出现过的 EngineSmoke_* 骨骼名（资源重载时重建） */
    private static volatile List<String> knownNames = List.of();

    /** 烘焙模型（身份比较）→ 该模型实际拥有的排气骨骼名 */
    private static final Map<BakedBedrockModel, String[]> RESOLVED_CACHE = new WeakHashMap<>();

    /** 防刷屏：白名单 mixin 失效时只警告一次 */
    private static boolean warnedFolded;

    private EngineSmokeBones() {
    }

    // ==================================================================================
    // 名字表（资源重载时重建）
    // ==================================================================================

    /**
     * 由 {@code VehicleModelReloadListener#apply} 在每次资源重载后调用：汇总所有载具 geo 里的
     * {@code EngineSmoke_*} 骨骼名。
     *
     * @param models 本次重载出来的全部 v1 载具模型（骨骼未折叠，名字齐全）
     */
    public static void rebuild(Collection<? extends BedrockModel> models) {
        Set<String> names = new LinkedHashSet<>();
        if (models != null) {
            for (BedrockModel model : models) {
                if (model == null) {
                    continue;
                }
                for (String boneName : model.getBoneMap().keySet()) {
                    if (boneName != null && boneName.toLowerCase(Locale.ROOT).startsWith(PREFIX_LOWER)) {
                        names.add(boneName);
                    }
                }
            }
        }
        knownNames = List.copyOf(names);
        synchronized (RESOLVED_CACHE) {
            RESOLVED_CACHE.clear();
        }
        if (names.isEmpty()) {
            Dragonrise_reforge.LOGGER.info(
                    "[EngineSmoke] 本次资源重载没有发现 {}* 骨骼：在 geo 模型里加一根同名骨骼即可启用引擎排气粒子",
                    BONE_PREFIX);
        } else {
            Dragonrise_reforge.LOGGER.info("[EngineSmoke] 已登记 {} 个引擎排气骨骼：{}", names.size(), names);
        }
    }

    /** 当前登记到的排气骨骼名（只读，调试用） */
    public static List<String> knownNames() {
        return knownNames;
    }

    // ==================================================================================
    // 每 tick
    // ==================================================================================

    /**
     * 对一台载具跑一次排气粒子。玩家不在车上、或非客户端调用时直接返回。
     *
     * @param vehicle 载具
     */
    public static void tick(VehicleEntity vehicle) {
        Level level = vehicle.level();
        if (level == null || !level.isClientSide()) {
            return;
        }
        if (knownNames.isEmpty() || !hasPlayerRider(vehicle)) {
            return;
        }
        List<VehicleModelEntry> entries = vehicle.getModelEntries();
        if (entries.isEmpty()) {
            return;
        }
        VehicleModelInstance instance = entries.get(0).getInstance();
        String[] bones = resolveBones(instance.baseModel());
        if (bones.length == 0) {
            return;
        }

        // 载具空间 → 世界：整帧只算一次矩阵，所有排气口共用
        Matrix4d vehicleTransform = null;

        for (String name : bones) {
            BoneState bone = instance.getBone(name);
            if (bone == null) {
                continue;
            }
            Matrix4f global = instance.getGlobalTransform(bone.index());
            // 骨骼位置 = 变换矩阵作用于自己的 pivot（不能取平移列：静止时平移列恒为 0，
            // superb 自己的 dogTag / dummy_ 骨骼渲染也是「矩阵 × 再 translate(pivot)」这一套）
            Vector3f pos = global.transformPosition(
                    bone.definition().pivotX(), bone.definition().pivotY(), bone.definition().pivotZ(),
                    new Vector3f());

            if (vehicleTransform == null) {
                vehicleTransform = vehicle.getVehicleTransform(1.0f);
            }

            // 渲染空间 → 载具 JSON 空间：绕 Y 转 180°（x、z 反号）
            Vector4d world = VehicleVecUtils.transformPosition(vehicleTransform, -pos.x, pos.y, -pos.z);

            spawn(level, vehicle, world.x, world.y, world.z);
        }
    }

    /** 车上是否有玩家（驾驶位或任意乘员位都算「玩家进入载具」） */
    private static boolean hasPlayerRider(VehicleEntity vehicle) {
        if (vehicle.getPassengers().isEmpty()) {
            return false;
        }
        for (Entity passenger : vehicle.getPassengers()) {
            if (passenger instanceof Player) {
                return true;
            }
        }
        return false;
    }

    /** 该烘焙模型实际拥有的排气骨骼（名字表 ∩ 模型骨骼） */
    private static String[] resolveBones(BakedBedrockModel baseModel) {
        if (baseModel == null) {
            return new String[0];
        }
        String[] cached;
        synchronized (RESOLVED_CACHE) {
            cached = RESOLVED_CACHE.get(baseModel);
        }
        if (cached != null) {
            return cached;
        }

        List<String> resolved = new ArrayList<>();
        for (String name : knownNames) {
            if (baseModel.getIndex(name) >= 0) {
                resolved.add(name);
            } else if (!warnedFolded && baseModel.queryTransform(name) != null) {
                // 骨骼还在，但被 v2 烘焙折叠了 —— 说明白名单 mixin 没生效
                warnedFolded = true;
                Dragonrise_reforge.LOGGER.warn(
                        "[EngineSmoke] 骨骼 {} 被烘焙折叠（VehicleModelBonePatternMixin 未生效？）："
                                + "该载具不会产生排气粒子", name);
            }
        }
        String[] result = resolved.toArray(new String[0]);
        synchronized (RESOLVED_CACHE) {
            RESOLVED_CACHE.put(baseModel, result);
        }
        return result;
    }

    private static void spawn(Level level, VehicleEntity vehicle, double x, double y, double z) {
        Vec3 drift = vehicle.getDeltaMovement().scale(VELOCITY_INHERIT);

        for (int i = 0; i < PARTICLES_PER_BONE; i++) {
            double ox = (RANDOM.nextDouble() - 0.5) * 2.0 * JITTER_XZ;
            double oy = (RANDOM.nextDouble() - 0.5) * 2.0 * JITTER_Y;
            double oz = (RANDOM.nextDouble() - 0.5) * 2.0 * JITTER_XZ;

            double vx = drift.x + (RANDOM.nextDouble() - 0.5) * 0.02;
            double vy = 0.018 + RANDOM.nextDouble() * 0.014;
            double vz = drift.z + (RANDOM.nextDouble() - 0.5) * 0.02;

            level.addParticle(ParticleTypes.SMOKE, x + ox, y + oy, z + oz, vx, vy, vz);
        }
    }

    // ==================================================================================
    // 调试
    // ==================================================================================

    /** 调试开关：`-Ddragonrise.enginesmoke.debug=true` 或环境变量 `DR_ENGINESMOKE_DEBUG=1` */
    public static boolean debugEnabled() {
        return Boolean.getBoolean("dragonrise.enginesmoke.debug")
                || System.getenv("DR_ENGINESMOKE_DEBUG") != null;
    }

    /**
     * 自检：把 superb 已烘焙的所有载具模型扫一遍，报告
     * <ul>
     *   <li>哪些模型里有 {@code EngineSmoke_*} 骨骼；</li>
     *   <li>这些骨骼是「运行时骨骼」（{@code getIndex >= 0}，拿得到 pivot，功能可用）
     *       还是被折叠了（只有 {@code queryTransform}，功能失效）；</li>
     *   <li>骨骼在绑定姿态下的位置：渲染空间 → 载具 JSON 空间（拿来和 vehicle json 里的
     *       {@code OBB.MainEngine} / {@code TurretPos} 对照）。</li>
     * </ul>
     * 由 {@code VehicleEngineSmokeEvents} 在开启调试后跑一次。
     *
     * @return true = 已经跑过（模型已烘焙）；false = superb 那边还没烘焙好，下个 tick 再试
     */
    public static boolean debugSelfCheck() {
        Map<ResourceLocation, BakedBedrockModel> baked =
                com.atsuishio.superbwarfare.resource.model.VehicleModelReloadListener.INSTANCE.getModels();
        if (baked.isEmpty()) {
            return false;
        }
        Dragonrise_reforge.LOGGER.info(
                "[EngineSmoke][self-check] 已烘焙载具模型 {} 个，登记的排气骨骼名 {}",
                baked.size(), knownNames);

        int modelsWithBones = 0;
        int runtimeBones = 0;
        int foldedBones = 0;
        for (Map.Entry<ResourceLocation, BakedBedrockModel> entry : baked.entrySet()) {
            BakedBedrockModel model = entry.getValue();
            BakedModelInstance instance = null;
            boolean reported = false;
            for (String name : knownNames) {
                int index = model.getIndex(name);
                if (index >= 0) {
                    runtimeBones++;
                    if (instance == null) {
                        instance = model.createInstance();
                    }
                    BoneState bone = instance.getBone(name);
                    if (bone == null) {
                        continue;
                    }
                    Matrix4f global = instance.getGlobalTransform(bone.index());
                    Vector3f pos = global.transformPosition(
                            bone.definition().pivotX(), bone.definition().pivotY(), bone.definition().pivotZ(),
                            new Vector3f());
                    reported = true;
                    Dragonrise_reforge.LOGGER.info(
                            "[EngineSmoke][self-check] {} / {} : 运行时骨骼 idx={} "
                                    + "渲染空间=({}, {}, {}) 载具空间=({}, {}, {})",
                            entry.getKey(), name, index,
                            fmt(pos.x), fmt(pos.y), fmt(pos.z),
                            fmt(-pos.x), fmt(pos.y), fmt(-pos.z));
                } else if (model.queryTransform(name) != null) {
                    foldedBones++;
                    reported = true;
                    Dragonrise_reforge.LOGGER.warn(
                            "[EngineSmoke][self-check] {} / {} : 骨骼被烘焙折叠（只剩 queryTransform）"
                                    + "—— 白名单 mixin 没生效，该载具不会有排气粒子",
                            entry.getKey(), name);
                }
            }
            if (reported) {
                modelsWithBones++;
            }
        }
        Dragonrise_reforge.LOGGER.info(
                "[EngineSmoke][self-check] 完成：命中模型 {} 个，运行时骨骼 {} 个，折叠骨骼 {} 个",
                modelsWithBones, runtimeBones, foldedBones);
        return true;
    }

    private static String fmt(float value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }

    /**
     * 把 geo 里的一个静态点换算到世界坐标（和 {@link #tick} 同一条换算链），
     * 用来核对「新加的排气骨骼到底落在车上哪个位置」。
     *
     * @param geoX/geoY/geoZ Blockbench 里的 pivot 原值（像素）
     */
    public static Vec3 geoPointToWorld(VehicleEntity vehicle, double geoX, double geoY, double geoZ) {
        // geo(px) → JSON 空间(格)：x/16, y/16, -z/16
        Vector4d world = VehicleVecUtils.transformPosition(
                vehicle.getVehicleTransform(1f), geoX / 16.0, geoY / 16.0, -geoZ / 16.0);
        return new Vec3(world.x, world.y, world.z);
    }
}
