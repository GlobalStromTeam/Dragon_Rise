package com.redabysslucia.dragonrise_reforge.client.audio;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.util.VehiclePowertrain;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 客户端载具音效实例管理器：负责「谁该响、用哪条素材、什么时候回收」。
 *
 * <p>引擎层每辆车一个 {@link EngineLoopSound}，素材与音高全部由 {@link VehicleRpm} 决定；
 * 行走层（履带/轮滚）由 {@link MovementLoopSound} 负责，履带默认关闭。
 *
 * <p>SBW 自己的三条循环音（engine / track / swim）已被
 * {@code SoundInstancesTakeoverMixin} 接管到这里。
 */
public final class VehicleAudioManager {

    private static final String LOG_TAG = "[DR-AUDIO]";

    /** 同时发声的载具上限（按与玩家的距离择优） */
    private static final int MAX_SOUND_VEHICLES = 8;
    private static final int BUDGET_REFRESH_TICKS = 10;
    private static final int DIAG_INTERVAL_TICKS = 200;
    private static final double MOVING_EPSILON = 0.02;

    /**
     * 行走层开关：履带开启（用自备素材 track_roll），轮式仍然关闭（轮胎压地声按要求去掉）。
     */
    private static final boolean TRACK_MOVEMENT_LAYER_ENABLED = true;
    private static final boolean WHEEL_MOVEMENT_LAYER_ENABLED = false;

    private static final Map<Integer, EngineLoopSound> ENGINES = new HashMap<>();
    private static final Map<Integer, MovementLoopSound> MOVEMENT = new HashMap<>();
    /** 每辆车上一个 tick 的物理挡位 key，用来触发换挡咔哒 */
    private static final Map<Integer, Integer> LAST_GEAR_KEY = new HashMap<>();
    /** 本地玩家上一 tick 坐的载具 id，用来触发上车启动音 */
    private static int lastRiddenVehicleId = Integer.MIN_VALUE;
    private static final Set<Integer> BUDGET = new HashSet<>();
    private static int budgetCooldown;
    private static int diagCooldown = DIAG_INTERVAL_TICKS;
    private static boolean takeoverLogged;

    private VehicleAudioManager() {
    }

    public static void playEngine(VehicleEntity vehicle) {
        if (!takeoverLogged) {
            takeoverLogged = true;
            Dragonrise_reforge.LOGGER.info("{} 已接管 SBW 引擎循环音", LOG_TAG);
        }
        ensure(vehicle);
    }

    public static void playTrack(VehicleEntity vehicle) {
        ensure(vehicle);
    }

    /** 无状态发声判定：玩家在车内 / 有乘客 / 给油 / 还在滑行，任一成立即响。 */
    public static boolean shouldBeHeard(VehicleEntity vehicle) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getVehicle() == vehicle) {
            return true;
        }
        if (!vehicle.getPassengers().isEmpty()) {
            return true;
        }
        if (Math.abs(vehicle.getPower()) > 0.01f) {
            return true;
        }
        return vehicle.getDeltaMovement().horizontalDistance() > MOVING_EPSILON;
    }

    public static boolean isInBudget(int entityId) {
        return BUDGET.contains(entityId);
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            clear();
            return;
        }

        tickMountEdge(mc);

        ENGINES.entrySet().removeIf(entry -> entry.getValue().isStopped());
        MOVEMENT.entrySet().removeIf(entry -> entry.getValue().isStopped());

        if (--budgetCooldown <= 0) {
            budgetCooldown = BUDGET_REFRESH_TICKS;
            refreshBudget(mc);
        }

        for (Integer id : BUDGET) {
            if (mc.level.getEntity(id) instanceof VehicleEntity vehicle) {
                ensure(vehicle);
                tickShiftSound(vehicle);
            }
        }

        pruneOutOfBudget();

        if (--diagCooldown <= 0) {
            diagCooldown = DIAG_INTERVAL_TICKS;
            logDiagnostics(mc);
        }
    }

    public static void clear() {
        ENGINES.values().forEach(EngineLoopSound::stopNow);
        MOVEMENT.values().forEach(MovementLoopSound::stopNow);
        ENGINES.clear();
        MOVEMENT.clear();
        LAST_GEAR_KEY.clear();
        BUDGET.clear();
        lastRiddenVehicleId = Integer.MIN_VALUE;
    }

    /**
     * 本地玩家坐上一辆地面载具的那一 tick，播一次引擎启动音。
     * 用「坐骑 id 变化」判定，比 SBW 的引擎启动边沿更贴近"上车"这个动作。
     */
    private static void tickMountEdge(Minecraft mc) {
        int riddenId = Integer.MIN_VALUE;
        if (mc.player != null && mc.player.getVehicle() instanceof VehicleEntity vehicle
                && isGroundVehicle(vehicle)) {
            riddenId = vehicle.getId();
        }
        if (riddenId == lastRiddenVehicleId) {
            return;
        }
        lastRiddenVehicleId = riddenId;
        if (riddenId == Integer.MIN_VALUE) {
            return;
        }
        if (mc.level.getEntity(riddenId) instanceof VehicleEntity vehicle) {
            playOneShot(vehicle, "vehicle_engine_start", 0.9f, 1.0f);
        }
    }

    /** 换挡咔哒：物理挡位一变就播一次，事件里配了 3 个 sample，游戏自己随机挑一个。 */
    private static void tickShiftSound(VehicleEntity vehicle) {
        int id = vehicle.getId();
        int gearKey = VehiclePowertrain.gearKey(vehicle);
        Integer previous = LAST_GEAR_KEY.put(id, gearKey);
        if (previous == null || previous == gearKey) {
            return;
        }
        playOneShot(vehicle, "gearbox_shift", 0.55f, 0.92f + vehicle.level().getRandom().nextFloat() * 0.16f);
    }

    private static void playOneShot(VehicleEntity vehicle, String eventPath, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        var event = ForgeRegistries.SOUND_EVENTS.getValue(
                new ResourceLocation("dragonrise_reforge", eventPath));
        if (event == null) {
            return;
        }
        mc.getSoundManager().play(new VehicleOneShotSound(vehicle, event, volume, pitch));
    }

    private static void pruneOutOfBudget() {
        ENGINES.entrySet().removeIf(entry -> release(entry.getKey(), entry.getValue()::stopNow));
        MOVEMENT.entrySet().removeIf(entry -> release(entry.getKey(), entry.getValue()::stopNow));
    }

    private static boolean release(int id, Runnable stop) {
        if (BUDGET.contains(id)) return false;
        stop.run();
        return true;
    }

    private static void refreshBudget(Minecraft mc) {
        Set<Integer> next = new HashSet<>();

        if (mc.player != null) {
            if (mc.player.getVehicle() instanceof VehicleEntity driven && isGroundVehicle(driven)) {
                next.add(driven.getId());
            }

            List<VehicleEntity> candidates = new ArrayList<>();
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (!(entity instanceof VehicleEntity vehicle)) continue;
                if (!isGroundVehicle(vehicle)) continue;
                if (next.contains(vehicle.getId())) continue;
                candidates.add(vehicle);
            }
            candidates.sort(Comparator.comparingDouble(v -> v.distanceToSqr(mc.player)));

            for (VehicleEntity vehicle : candidates) {
                if (next.size() >= MAX_SOUND_VEHICLES) break;
                next.add(vehicle.getId());
            }
        }

        BUDGET.clear();
        BUDGET.addAll(next);
    }

    private static void ensure(VehicleEntity vehicle) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || vehicle.level() == null) return;
        if (!BUDGET.contains(vehicle.getId())) return;
        if (!isGroundVehicle(vehicle)) return;

        ensureEngineLayer(mc, vehicle);
        ensureMovementLayer(mc, vehicle);
    }

    private static void ensureEngineLayer(Minecraft mc, VehicleEntity vehicle) {
        int id = vehicle.getId();
        EngineLoopSound engine = ENGINES.get(id);
        if (engine != null && !engine.isStopped()) return;
        if (!shouldBeHeard(vehicle)) return;

        SoundEvent event = VehicleRpm.of(vehicle).sound();
        if (event == null) {
            Dragonrise_reforge.LOGGER.warn("{} id={} 解析不到引擎音效事件", LOG_TAG, id);
            return;
        }

        engine = new EngineLoopSound(vehicle, event);
        ENGINES.put(id, engine);
        mc.getSoundManager().play(engine);
        Dragonrise_reforge.LOGGER.info("{} 引擎层 id={} type={} event={} top={}km/h",
                LOG_TAG, id, vehicle.getType().toShortString(), event.getLocation(),
                String.format("%.0f", VehicleRpm.of(vehicle).topKmh()));
    }

    private static void ensureMovementLayer(Minecraft mc, VehicleEntity vehicle) {
        int id = vehicle.getId();

        boolean enabled = vehicle.computed().getEngineType() == EngineType.TRACK
                ? TRACK_MOVEMENT_LAYER_ENABLED
                : WHEEL_MOVEMENT_LAYER_ENABLED;
        if (!enabled) {
            MovementLoopSound disabled = MOVEMENT.remove(id);
            if (disabled != null) {
                disabled.stopNow();
            }
            return;
        }

        MovementLoopSound movement = MOVEMENT.get(id);
        if (movement != null && !movement.isStopped()) return;

        boolean relevant = vehicle.getDeltaMovement().horizontalDistance() > MOVING_EPSILON
                || !vehicle.getPassengers().isEmpty()
                || Math.abs(vehicle.getPower()) > 0.01f;
        if (!relevant) return;

        movement = new MovementLoopSound(vehicle);
        MOVEMENT.put(id, movement);
        mc.getSoundManager().play(movement);
    }

    private static boolean isGroundVehicle(VehicleEntity vehicle) {
        EngineType type = vehicle.computed().getEngineType();
        return type == EngineType.TRACK || type == EngineType.WHEEL;
    }

    private static void logDiagnostics(Minecraft mc) {
        if (BUDGET.isEmpty()) {
            Dragonrise_reforge.LOGGER.info("{} budget=0 engines={} movement={} spec={}revision",
                    LOG_TAG, ENGINES.size(), MOVEMENT.size(), VehicleAudioSpecLoader.revision());
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("budget=").append(BUDGET.size())
                .append(" engines=").append(ENGINES.size())
                .append(" movement=").append(MOVEMENT.size())
                .append(" | ");
        for (Integer id : BUDGET) {
            if (!(mc.level.getEntity(id) instanceof VehicleEntity vehicle)) continue;
            VehicleRpm rpm = VehicleRpm.of(vehicle);
            sb.append("id=").append(id)
                    .append(':').append(vehicle.getType().toShortString())
                    .append(" type=").append(vehicle.computed().getEngineType())
                    .append(" top=").append(String.format("%.0f", rpm.topKmh()))
                    .append(" gear=").append(rpm.gearName()).append('/').append(rpm.forwardGearCount())
                    .append(" rpm=").append(String.format("%.0f", rpm.rpm()))
                    .append(" pitch=").append(String.format("%.2f", rpm.pitch()))
                    .append(" steer=").append(String.format("%.2f", rpm.steer()))
                    .append(" power=").append(String.format("%.2f", vehicle.getPower()))
                    .append(" vol=").append(String.format("%.2f", rpm.volume()))
                    .append("(base ").append(String.format("%.2f", rpm.volumeBase())).append(")")
                    .append(" | snd=").append(describe(ENGINES.get(id)))
                    .append("; ");
        }
        Dragonrise_reforge.LOGGER.info("{}{}", LOG_TAG, sb);
    }

    private static String describe(EngineLoopSound sound) {
        if (sound == null) return "null";
        if (sound.isStopped()) return "stopped";
        return String.format("vol=%.3f tgt=%.3f pitch=%.3f",
                sound.volumeNow(), sound.targetVolume(), sound.pitchNow());
    }
}
