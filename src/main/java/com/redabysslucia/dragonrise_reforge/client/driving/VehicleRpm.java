package com.redabysslucia.dragonrise_reforge.client.driving;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsApi;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState;
import com.redabysslucia.dragonrise_reforge.powertrain.PowertrainSpec;
import com.redabysslucia.dragonrise_reforge.powertrain.GroundDrive;
import com.redabysslucia.dragonrise_reforge.powertrain.Transmission;
import com.redabysslucia.dragonrise_reforge.powertrain.VehicleGearTable;
import com.redabysslucia.dragonrise_reforge.powertrain.VehiclePowertrain;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** 供 HUD 和音效共用的客户端读数。每个逻辑 tick 采样一次，渲染和播放只读。 */
public final class VehicleRpm {
    /** 参与推进的最大距离（格），更远听不到也就不必算 */
    private static final double MAX_TRACK_DISTANCE_SQR = 96.0 * 96.0;
    private static final float STEER_FULL_DEG_PER_TICK = 1.2f;
    private static final Map<VehicleEntity, VehicleRpm> LIVE = new IdentityHashMap<>();

    private final EngineFeedback feedback = new EngineFeedback();
    private PowertrainSpec spec;
    private double topKmh;
    private float shiftRpm;
    private float rpm;
    private float power;
    private final PivotRpm pivot = new PivotRpm();
    private float lastYaw = Float.NaN;
    private float steer;
    private int gearKey = Transmission.NEUTRAL;
    private boolean stalled;

    private float speedNorm;

    private VehicleRpm(VehicleEntity vehicle) {
        this.spec = VehiclePowertrain.specFor(vehicle);
        this.topKmh = VehiclePowertrain.topKmh(vehicle);
        this.rpm = this.spec.idleRpm();
    }

    public static VehicleRpm of(VehicleEntity vehicle) {
        return LIVE.computeIfAbsent(vehicle, VehicleRpm::new);
    }

    public static void tickAll(Minecraft mc) {
        if (mc.level == null) {
            clear();
            return;
        }
        Set<VehicleEntity> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof VehicleEntity vehicle) || !AdvancedDriving.ground(vehicle)) continue;
            if (mc.player != null && vehicle.distanceToSqr(mc.player) > MAX_TRACK_DISTANCE_SQR) continue;
            seen.add(vehicle);
            var sample = of(vehicle);
            sample.update(vehicle);
            if (AdvancedDriving.isDriver(vehicle, mc.player)
                    && vehicle.computed().getEngineType() == com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType.TRACK) {
                // 只看有效转向输入。坡面履带受阻时偏航很小，发动机仍在承担负载。
                boolean pivot = vehicle.leftInputDown() != vehicle.rightInputDown()
                        && !vehicle.forwardInputDown() && !vehicle.backInputDown() && !VehiclePowertrain.braking(vehicle)
                        && DrivingState.manualSlot(vehicle) != Transmission.NEUTRAL;
                sample.rpm = sample.pivot.tick(sample.rpm, sample.spec.idleRpm(),
                        Math.min(sample.shiftRpm, sample.spec.maxRpm()), pivot,
                        VehiclePowertrain.signedMps(vehicle) * 3.6, AdvancedDriving.isActive());
            } else {
                sample.pivot.reset();
            }
        }
        LIVE.keySet().retainAll(seen);
    }

    public static void clear() {
        LIVE.clear();
    }

    private void update(VehicleEntity vehicle) {
        this.spec = VehiclePowertrain.specFor(vehicle);
        this.topKmh = VehiclePowertrain.topKmh(vehicle);
        this.power = VehiclePowertrain.throttle(vehicle);
        double kmh = VehiclePowertrain.signedMps(vehicle) * 3.6;
        speedNorm = Mth.clamp((float) (Math.abs(kmh) / Math.max(1.0, topKmh)), 0f, 1f);
        stalled = VehiclePowertrain.isStalled(vehicle);
        var state = DrivingState.get(vehicle);
        boolean running = !stalled && VehiclePowertrain.engineRunning(vehicle);
        var tx = GroundDrive.runningOutput(vehicle);
        var render = VehiclePhysicsApi.hasBody(vehicle) ? VehiclePhysicsApi.getRenderState(vehicle) : null;
        // SBW 已对渲染快照作了插值。转速和接合挡必须成对读取，不能再按 HUD 换挡计时捏造掉转。
        if (running && render != null && render.getEngineRpm() > 0f) {
            rpm = render.getEngineRpm();
            gearKey = Transmission.fromSbw(render.getGear());
        } else if (running && tx != null && tx.getEngineRpm() > 0) {
            rpm = (float) tx.getEngineRpm();
            gearKey = Transmission.fromSbw(tx.getGear());
        } else {
            gearKey = VehiclePowertrain.gearKey(vehicle);
            rpm = running ? VehiclePowertrain.instantRpm(vehicle) : 0f;
        }
        var table = VehicleGearTable.of(vehicle, Transmission.reverse(gearKey));
        shiftRpm = VehicleGearTable.at(table, Transmission.index(gearKey)).shiftRpm();

        float yaw = vehicle.getYRot();
        float delta = Float.isNaN(lastYaw) ? 0f : Math.abs(Mth.wrapDegrees(yaw - lastYaw));
        lastYaw = yaw;
        steer = Mth.lerp(0.18f, steer, Math.min(1f, delta / STEER_FULL_DEG_PER_TICK));
        // 独服和内置服务器都从变速箱同步扭矩需求。旧服务端、无驾驶快照时才需估计。
        float demand;
        boolean shifting;
        if (tx != null) {
            demand = (float) tx.getEngineLoad();
            shifting = tx.getShifting();
        } else if (state != null && state.loadStep() >= 0) {
            demand = state.engineLoad();
            shifting = state.shifting();
        } else {
            demand = Math.abs(power) * (0.74f + 0.26f * Mth.clamp((float) VehiclePowertrain.slope(vehicle) * 3f, -1f, 1f));
            shifting = false;
        }
        boolean pulling = running && power > 0 && kmh > 1.5 && (render == null || render.getGrounded());
        feedback.tick(spec, gearKey, rpm, running ? demand : 0f, pulling, shifting);
    }

    public float rpm() { return rpm; }
    public float load() { return feedback.load(); }
    public float lug() { return feedback.lug(); }
    public boolean isStalled() { return stalled; }
    public float steer() { return steer; }

    public int slot() { return gearKey; }
    public float shiftRpm() { return shiftRpm; }
    public float power() { return power; }
    public String gearName() { return VehicleGearDisplay.label(gearKey); }
    public float speedNorm() { return speedNorm; }
    public double topKmh() { return topKmh; }
    public PowertrainSpec spec() { return spec; }
}
