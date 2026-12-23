package com.redabysslucia.dragonrise_reforge.api.marker;

import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;

/** Per-connection markers in the player's current dimension. Call on the server thread. */
public final class WorldMarkers {
    private WorldMarkers() {}

    /** Creates or replaces a marker, removing any previous label. */
    public static void set(ServerPlayer player, String id, double x, double y, double z, String color) {
        set(player, id, x, y, z, color, "");
    }

    /** Colors: cyan, white, red. The label is plain text. */
    public static void set(ServerPlayer player, String id, double x, double y, double z, String color, String label) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || label == null || label.length() > 128) {
            throw new IllegalArgumentException("Expected finite coordinates and a label of at most 128 characters");
        }
        int rgb = switch (color.toLowerCase(Locale.ROOT)) {
            case "cyan" -> 0x24DEFF;
            case "white" -> 0xFFFFFF;
            case "red" -> 0xFF4141;
            default -> throw new IllegalArgumentException("Expected cyan, white or red");
        };
        new MarkerPacket(player.level().dimension().location(), checkedId(id),
                new MarkerPacket.Point(x, y, z, rgb, label)).send(player);
    }

    public static void remove(ServerPlayer player, String id) {
        new MarkerPacket(player.level().dimension().location(), checkedId(id), null).send(player);
    }

    /** Removes markers from all providers for this player. Prefer remove for shared servers. */
    public static void clear(ServerPlayer player) {
        new MarkerPacket(player.level().dimension().location(), "", null).send(player);
    }

    private static String checkedId(String id) {
        if (id == null || id.isBlank() || id.length() > 128) {
            throw new IllegalArgumentException("Expected a nonblank marker id of at most 128 characters");
        }
        return id;
    }
}
