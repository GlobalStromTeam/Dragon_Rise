package com.redabysslucia.dragonrise_reforge.sensor;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.entities.ArmedNpc;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** Inclusive block corners relative to the sensor. Filters and event IDs are parsed once per edit. */
public record SensorConfig(BlockPos first, BlockPos second, String filter, EntityType<?> type, String tag, String team,
                           String mode, String output, int interval, int pulse, boolean enabled,
                           ResourceLocation onEnter, ResourceLocation onLeave,
                           ResourceLocation enterFunction, ResourceLocation leaveFunction) {
    public static final List<String> FILTERS = List.of("player", "survival", "living", "npc", "vehicle", "any");
    public static final List<String> MODES = List.of("group", "each", "once");
    public static final List<String> OUTPUTS = List.of("presence", "enter", "leave", "both", "off");
    private static final SensorConfig DEFAULT = new SensorConfig(new BlockPos(-4, -1, -4), new BlockPos(4, 3, 4),
            "player", null, "", "", "group", "presence", 2, 4, true, null, null, null, null);

    static SensorConfig defaults() { return DEFAULT; }

    private static int number(CompoundTag data, String field, int min, int max) {
        if (!(data.get(field) instanceof NumericTag n) || n.getAsDouble() != n.getAsInt()
                || n.getAsInt() < min || n.getAsInt() > max) throw new IllegalArgumentException(field);
        return n.getAsInt();
    }

    private static String string(CompoundTag data, String field, int max) {
        if (!data.contains(field, Tag.TAG_STRING) || data.getString(field).length() > max)
            throw new IllegalArgumentException(field);
        return data.getString(field);
    }

    private static ResourceLocation id(CompoundTag data, String field) {
        String value = string(data, field, 128);
        if (value.isEmpty()) return null;
        var id = ResourceLocation.tryParse(value);
        if (id == null || id.getPath().isEmpty()) throw new IllegalArgumentException(field);
        return id;
    }

    private static BlockPos corner(CompoundTag data, int index) {
        return new BlockPos(number(data, "X" + index, -256, 256), number(data, "Y" + index, -256, 256),
                number(data, "Z" + index, -256, 256));
    }

    public static SensorConfig parse(CompoundTag options) {
        var data = DEFAULT.save();
        for (String key : options.getAllKeys()) {
            if (!data.contains(key)) throw new IllegalArgumentException(key);
            data.put(key, options.get(key));
        }
        var a = corner(data, 1);
        var b = corner(data, 2);
        var box = box(a, b);
        if (box.getXsize() * box.getYsize() * box.getZsize() > 2097152) throw new IllegalArgumentException("Volume");
        String filter = string(data, "Filter", 128);
        EntityType<?> type = null;
        if (!FILTERS.contains(filter)) {
            if (id(data, "Filter") == null) throw new IllegalArgumentException("Filter");
            type = EntityType.byString(filter).orElseThrow(() -> new IllegalArgumentException("Filter"));
        }
        String mode = string(data, "Mode", 16);
        String output = string(data, "Output", 16);
        if (!MODES.contains(mode)) throw new IllegalArgumentException("Mode");
        if (!OUTPUTS.contains(output)) throw new IllegalArgumentException("Output");
        return new SensorConfig(a, b, filter, type, string(data, "Tag", 64), string(data, "Team", 16),
                mode, output, number(data, "Interval", 1, 200), number(data, "Pulse", 1, 200),
                number(data, "Enabled", 0, 1) != 0, id(data, "OnEnter"), id(data, "OnLeave"),
                id(data, "EnterFunction"), id(data, "LeaveFunction"));
    }

    public CompoundTag save() {
        var data = new CompoundTag();
        putCorner(data, 1, first);
        putCorner(data, 2, second);
        data.putString("Filter", filter);
        data.putString("Tag", tag);
        data.putString("Team", team);
        data.putString("Mode", mode);
        data.putString("Output", output);
        data.putInt("Interval", interval);
        data.putInt("Pulse", pulse);
        data.putBoolean("Enabled", enabled);
        data.putString("OnEnter", onEnter == null ? "" : onEnter.toString());
        data.putString("OnLeave", onLeave == null ? "" : onLeave.toString());
        data.putString("EnterFunction", enterFunction == null ? "" : enterFunction.toString());
        data.putString("LeaveFunction", leaveFunction == null ? "" : leaveFunction.toString());
        return data;
    }

    static void putCorner(CompoundTag data, int index, BlockPos offset) {
        data.putInt("X" + index, offset.getX());
        data.putInt("Y" + index, offset.getY());
        data.putInt("Z" + index, offset.getZ());
    }

    private static AABB box(BlockPos a, BlockPos b) {
        return new AABB(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()) + 1, Math.max(a.getY(), b.getY()) + 1, Math.max(a.getZ(), b.getZ()) + 1);
    }

    public AABB area(BlockPos origin) { return box(first, second).move(origin); }

    boolean playersOnly() { return filter.equals("player") || filter.equals("survival") || type == EntityType.PLAYER; }

    boolean matches(Entity entity) {
        if (!entity.isAlive() || entity.isSpectator() || entity instanceof VehicleEntity v && v.isWreck()) return false;
        if (!tag.isEmpty() && !entity.getTags().contains(tag)) return false;
        if (!team.isEmpty() && (entity.getTeam() == null || !team.equals(entity.getTeam().getName()))) return false;
        return switch (filter) {
            case "player" -> entity instanceof Player;
            case "survival" -> entity instanceof Player player && !player.isCreative();
            case "living" -> entity instanceof LivingEntity;
            case "npc" -> entity instanceof ArmedNpc;
            case "vehicle" -> entity instanceof VehicleEntity;
            case "any" -> true;
            default -> entity.getType() == type;
        };
    }
}
