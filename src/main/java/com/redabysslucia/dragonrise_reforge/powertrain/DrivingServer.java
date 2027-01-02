package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.google.common.collect.MapMaker;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.network.DrivingNetwork;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState.Mode;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/** 服务端主线程管理驾驶会话。换驾驶员时一并更换变速箱、熄火与损伤计时。 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class DrivingServer {
    private static final Map<VehicleEntity, Session> SESSIONS = new MapMaker().weakKeys().makeMap();

    private DrivingServer() {}

    private static final class Session {
        final int driver;
        final Transmission transmission = new Transmission();
        final Engine engine = new Engine();
        final DriverMileage mileage = new DriverMileage();
        Mode preference = Mode.AUTO;
        long nextLoadSync;

        Session(int driver) {
            this.driver = driver;
        }

        Mode select(VehicleEntity vehicle, int step) {
            Mode driving = AdvancedDriving.effective(preference);
            transmission.select(vehicle, Transmission.typeOf(vehicle).shiftMode(driving), step);
            return driving;
        }
    }

    private static Session session(VehicleEntity vehicle, ServerPlayer player) {
        Session s = SESSIONS.get(vehicle);
        if (s == null || s.driver != player.getId()) {
            s = new Session(player.getId());
            SESSIONS.put(vehicle, s);
        }
        return s;
    }

    public static void request(ServerPlayer player, int entityId, Mode preference, int step) {
        if (!(player.getVehicle() instanceof VehicleEntity vehicle) || vehicle.getId() != entityId
                || !AdvancedDriving.isDriver(vehicle, player) || step < -1 || step > 1) return;
        Session s = session(vehicle, player);
        s.preference = preference;
        s.select(vehicle, step);
        // 首包可能早于实体生成。客户端重试初始化时，即使状态没变也要回执。
        if (!publish(vehicle, s) && step == 0) DrivingNetwork.sendCurrent(player, vehicle);
    }

    /** 服务端每个世界 tick 扫一遍已加载的载具。 */
    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.level instanceof ServerLevel level)) {
            return;
        }
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof VehicleEntity vehicle && !vehicle.isRemoved()) {
                tick(vehicle);
            }
        }
    }

    /** 只有世界 tick 推进发动机和磨损，额外收包不能缩短计时。 */
    static void tick(VehicleEntity vehicle) {
        AutoRighting.tick(vehicle);
        GroundDrive.sampleMotion(vehicle);
        if (!(vehicle.getActiveDriver() instanceof ServerPlayer player) || !AdvancedDriving.isDriver(vehicle, player)) {
            release(vehicle);
            return;
        }
        Session s = session(vehicle, player);
        Mode driving = s.select(vehicle, 0);
        s.engine.tickVehicle(vehicle, s.transmission.mode(), s.transmission.slot());
        // AT 只改变换挡方式，驾驶成就仍按服务端认可的驾驶模式累计。
        s.mileage.tick(player, driving, vehicle.position(), vehicle.level().getGameTime());
        publish(vehicle, s);
    }

    private static boolean publish(VehicleEntity vehicle, Session s) {
        DrivingState old = DrivingState.get(vehicle);
        int slot = s.transmission.slot();
        Mode mode = s.transmission.mode();
        boolean stalled = s.engine.stalled();
        var tx = GroundDrive.runningOutput(vehicle);
        int load = stalled ? 0 : tx == null ? -1
                : (int) Math.round(Math.max(0, Math.min(1, tx.getEngineLoad())) * DrivingState.MAX_LOAD);
        long now = vehicle.level().getGameTime();
        boolean shifting = !stalled && s.transmission.shifting(now);
        // 状态边沿立即同步。仅负载变化时至多每 4 tick 发一次，忽略相邻量化级的抖动。
        if (old != null && old.driverId() == s.driver && old.mode() == mode && old.slot() == slot
                && old.stalled() == stalled && old.shifting() == shifting) {
            if (old.loadStep() == load) return false;
            if (old.loadStep() >= 0 && load >= 0) {
                if (now < s.nextLoadSync) return false;
                if (load > 0 && Math.abs(old.loadStep() - load) < 2) return false;
            }
        }
        s.nextLoadSync = now + 4;
        setState(vehicle, new DrivingState(s.driver, mode, slot, stalled, load, shifting));
        return true;
    }

    private static void release(VehicleEntity vehicle) {
        if (SESSIONS.remove(vehicle) == null) return;
        setState(vehicle, DrivingState.RELEASED);
    }

    private static void setState(VehicleEntity vehicle, DrivingState state) {
        DrivingState.accept(vehicle, state);
        DrivingNetwork.broadcast(vehicle, state);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void dismount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityMounting() instanceof ServerPlayer player
                && event.getEntityBeingMounted() instanceof VehicleEntity vehicle) {
            Session s = SESSIONS.get(vehicle);
            if (s != null && s.driver == player.getId()) release(vehicle);
        }
    }
}
