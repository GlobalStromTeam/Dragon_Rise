package com.redabysslucia.dragonrise_reforge.util;

import com.redabysslucia.dragonrise_reforge.entities.AbstractRemotePilotDrone;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** 上游在进入遥控时将玩家挂载到 RCEntity，离开时由会话恢复原位置。 */
public final class RemotePilotHelper {
    private RemotePilotHelper() {}

    public static AbstractRemotePilotDrone remoteAircraft(Player player) {
        return player != null && player.getVehicle() instanceof AbstractRemotePilotDrone aircraft
                && aircraft.getFirstPassenger() == player && !aircraft.isRemoved() ? aircraft : null;
    }

    public static int remoteSeat(Player player) {
        var aircraft = remoteAircraft(player);
        return aircraft == null ? -1 : aircraft.dr$remoteSeat(player);
    }

    public static boolean isRemoteControlledVehicle(Entity entity, Entity shooter) {
        return entity != null && shooter instanceof Player player && remoteAircraft(player) == entity;
    }
}
