package com.redabysslucia.dragonrise_reforge.client.audio;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.driving.VehicleRpm;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
import com.redabysslucia.dragonrise_reforge.powertrain.PowertrainSpecLoader;
import com.redabysslucia.dragonrise_reforge.powertrain.VehiclePowertrain;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;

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
 * <p>引擎层每辆车一个 {@link EngineLoopSound}，换挡音由 {@link ShiftSound} 负责；
 * 行走层（履带/轮滚）由 {@link MovementLoopSound} 负责，默认只启用履带。
 *
 * <p>服务端仅抑制与这两个图层重复的地面循环音。调度由客户端 DrivingClientTicker 驱动。
 */
public final class VehicleAudioManager {

    private static final String LOG_TAG = "[DR-AUDIO]";

    /** 同时发声的载具上限（按与玩家的距离择优） */
    private static final int MAX_SOUND_VEHICLES = 8;
    private static final int BUDGET_REFRESH_TICKS = 10;
    /** 周期诊断开关（定位问题时才开） */
    private static final boolean DIAG_ENABLED = false;
    private static final int DIAG_INTERVAL_TICKS = 200;
    private static final double MOVING_EPSILON_MPS = 0.4;

    /**
     * 行走层开关：履带开启（用自备素材 track_roll），轮式仍然关闭（轮胎压地声按要求去掉）。
     */
    private static final boolean TRACK_MOVEMENT_LAYER_ENABLED = true;
    private static final boolean WHEEL_MOVEMENT_LAYER_ENABLED = false;

    private static final Map<Integer, EngineLoopSound> ENGINES = new HashMap<>();
    private static final Map<Integer,EngineLoopSound> HIGH=new HashMap<>();
    private static final Map<Integer, MovementLoopSound> MOVEMENT = new HashMap<>();

    private static final Set<Integer> BUDGET = new HashSet<>();
    private static int budgetCooldown;
    private static int diagCooldown = DIAG_INTERVAL_TICKS;

    private VehicleAudioManager() {
    }

    public static boolean shouldBeHeard(VehicleEntity vehicle) {
        return VehiclePowertrain.engineRunning(vehicle) && !VehiclePowertrain.isStalled(vehicle);
    }

    public static boolean isInBudget(int entityId) {
        return BUDGET.contains(entityId);
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            clear();
            return;
        }

        ENGINES.entrySet().removeIf(entry -> entry.getValue().isStopped());
        MOVEMENT.entrySet().removeIf(entry -> entry.getValue().isStopped());

        if (--budgetCooldown <= 0) {
            budgetCooldown = BUDGET_REFRESH_TICKS;
            refreshBudget(mc);
        }

        for (Integer id : BUDGET) {
            if (mc.level.getEntity(id) instanceof VehicleEntity vehicle) {
                ensure(vehicle);
                ShiftSound.tick(vehicle);
            }
        }

        if(mc.player!=null) ToolAudio.tick(mc,BUDGET);
        pruneOutOfBudget();

        // 周期诊断默认关闭（每 200 tick 一次字符串拼接 + IO，跑久了会拖帧）
        if (DIAG_ENABLED && --diagCooldown <= 0) {
            diagCooldown = DIAG_INTERVAL_TICKS;
            logDiagnostics(mc);
        }
    }

    public static void clear() {
        ENGINES.values().forEach(EngineLoopSound::stopNow);
        MOVEMENT.values().forEach(MovementLoopSound::stopNow);
        HIGH.values().forEach(EngineLoopSound::stopNow);
        HIGH.clear();ToolAudio.clear();
        ENGINES.clear();
        MOVEMENT.clear();
        ShiftSound.clear();
        budgetCooldown = 0;
        BUDGET.clear();
    }

    private static void pruneOutOfBudget() {
        HIGH.entrySet().removeIf(entry->release(entry.getKey(),entry.getValue()::stopNow));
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
            if (mc.player.getVehicle() instanceof VehicleEntity driven && AdvancedDriving.ground(driven)) {
                next.add(driven.getId());
            }

            List<VehicleEntity> candidates = new ArrayList<>();
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (!(entity instanceof VehicleEntity vehicle)) continue;
                if (!AdvancedDriving.ground(vehicle)) continue;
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
        ShiftSound.retain(BUDGET);
    }

    private static void ensure(VehicleEntity vehicle) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || vehicle.level() == null) return;
        if (!BUDGET.contains(vehicle.getId())) return;
        if (!AdvancedDriving.ground(vehicle)) return;

        ensureEngineLayer(mc, vehicle);
        ensureMovementLayer(mc, vehicle);
    }

    private static void ensureEngineLayer(Minecraft mc, VehicleEntity vehicle) {
        int id = vehicle.getId();
        var upper=ToolAudio.event(com.redabysslucia.dragonrise_reforge.toolgun.Tuning.values(vehicle),"high",null);
        var layer=HIGH.get(id);
        if(layer!=null && (upper==null || !layer.getLocation().equals(upper.getLocation()) || layer.isStopped())){
            HIGH.remove(id).stopNow(); layer=null;
        }
        if(upper!=null && layer==null && shouldBeHeard(vehicle)){
            var next=new EngineLoopSound(vehicle,upper,true);
            HIGH.put(id,next);mc.getSoundManager().play(next);
        }
        EngineLoopSound engine = ENGINES.get(id);
        var resolved=EngineLoopSound.resolveSound(vehicle);
        if(engine!=null && (resolved==null || !engine.getLocation().equals(resolved.getLocation()))){
            ENGINES.remove(id).stopNow();engine=null;
        }
        if (engine != null && !engine.isStopped()) return;

        if (!shouldBeHeard(vehicle)) return;

        SoundEvent event = resolved;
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
        var moveSound=MovementLoopSound.resolveSound(vehicle);
        if(movement!=null && (moveSound==null || !movement.getLocation().equals(moveSound.getLocation()))){
            MOVEMENT.remove(id).stopNow();movement=null;
        }
        if (movement != null && !movement.isStopped()) return;

        boolean relevant = VehiclePowertrain.velocityMps(vehicle).horizontalDistance() > MOVING_EPSILON_MPS
                || !vehicle.getPassengers().isEmpty()
                || Math.abs(VehiclePowertrain.throttle(vehicle)) > 0.01f;
        if (!relevant) return;

        movement = new MovementLoopSound(vehicle);
        MOVEMENT.put(id, movement);
        mc.getSoundManager().play(movement);
    }

    private static void logDiagnostics(Minecraft mc) {
        if (BUDGET.isEmpty()) {
            Dragonrise_reforge.LOGGER.info("{} budget=0 engines={} movement={} spec={}revision",
                    LOG_TAG, ENGINES.size(), MOVEMENT.size(), PowertrainSpecLoader.revision());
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
                    .append(" gear=").append(rpm.gearName()).append('/').append(rpm.spec().forwardGears())
                    .append(" rpm=").append(String.format("%.0f", rpm.rpm()))
                    .append(" pitch=").append(String.format("%.2f", EngineLoopSound.pitch(rpm, 0f)))
                    .append(" load=").append(String.format("%.2f", rpm.load()))
                    .append(" lug=").append(String.format("%.2f", rpm.lug()))
                    .append(" steer=").append(String.format("%.2f", rpm.steer()))
                    .append(" power=").append(String.format("%.2f", VehiclePowertrain.throttle(vehicle)))
                    .append(" vol=").append(String.format("%.2f", EngineLoopSound.volume(vehicle, rpm)))
                    .append("(base ").append(String.format("%.2f", EngineLoopSound.staticVolume(vehicle))).append(")")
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
