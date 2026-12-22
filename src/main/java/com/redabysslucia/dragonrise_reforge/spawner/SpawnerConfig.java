package com.redabysslucia.dragonrise_reforge.spawner;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import java.util.List;
import java.util.Set;

/** One schema for the editor, command, /data and world saves. No arbitrary command strings. */
final class SpawnerConfig {
    static final int MAX_DATA = 4096;
    static final List<String> TEXT = List.of("Type", "Event", "OnSpawn", "OnDeath", "Tag", "Team", "Crew");
    private static final Set<String> RESERVED = Set.of("id", "UUID", "UUIDMost", "UUIDLeast", "Pos", "Motion",
            "Rotation", "Passengers", "Dimension", "Team", "PortalCooldown");
    private SpawnerConfig() {}

    static CompoundTag defaults() {
        var tag = new CompoundTag();
        for (String field : TEXT) tag.putString(field, "");
        tag.putInt("Count", 1);
        tag.putInt("Cooldown", 20);
        tag.putInt("X", 0);
        tag.putInt("Y", 1);
        tag.putInt("Z", 0);
        tag.putInt("Yaw", 0);
        tag.putBoolean("Redstone", true);
        tag.putBoolean("Enabled", true);
        tag.put("Data", new CompoundTag());
        return tag;
    }

    static ResourceLocation id(CompoundTag config, String field) {
        String value = config.getString(field);
        if (value.isEmpty()) return null;
        var id = ResourceLocation.tryParse(value);
        if (id == null || id.getPath().isEmpty()) throw new IllegalArgumentException(field);
        return id;
    }

    static EntityType<?> type(CompoundTag tag) {
        var id = id(tag, "Type");
        if (id == null) throw new IllegalArgumentException("Type");
        return EntityType.byString(id.toString()).filter(EntityType::canSummon)
                .orElseThrow(() -> new IllegalArgumentException("Type"));
    }

    private static void range(CompoundTag tag, String key, int min, int max) {
        if (!(tag.get(key) instanceof NumericTag n) || n.getAsDouble() != n.getAsInt()
                || n.getAsInt() < min || n.getAsInt() > max) throw new IllegalArgumentException(key);
        tag.putInt(key, n.getAsInt());
    }

    static CompoundTag parse(CompoundTag options, boolean vehicle) {
        var result = defaults();
        for (String field : options.getAllKeys()) {
            if (!result.contains(field)) throw new IllegalArgumentException(field);
            result.put(field, options.get(field).copy());
        }
        for (String field : TEXT) {
            if (!result.contains(field, Tag.TAG_STRING) || result.getString(field).length() > 128)
                throw new IllegalArgumentException(field);
        }
        for (String field : List.of("Event", "OnSpawn", "OnDeath")) id(result, field);
        if (!result.getString("Type").isEmpty()) type(result);
        if (!result.getString("Team").matches("[A-Za-z0-9_.+-]{0,16}")) throw new IllegalArgumentException("Team");
        if (!result.getString("Tag").matches("[A-Za-z0-9_.:/+-]{0,64}")) throw new IllegalArgumentException("Tag");
        String crew = result.getString("Crew");
        if (!crew.isEmpty() && (!vehicle || !Set.of("terrorist", "peacekeeper").contains(crew)))
            throw new IllegalArgumentException("Crew");
        range(result, "Count", 1, vehicle ? 1 : 16);
        range(result, "Cooldown", 1, 72000);
        range(result, "Yaw", -360, 360);
        for (String axis : List.of("X", "Y", "Z")) range(result, axis, -64, 64);
        for (String flag : List.of("Enabled", "Redstone")) {
            range(result, flag, 0, 1);
            result.putBoolean(flag, result.getBoolean(flag));
        }
        if (!result.contains("Data", Tag.TAG_COMPOUND)) throw new IllegalArgumentException("Data");
        var data = result.getCompound("Data");
        if (data.toString().length() > MAX_DATA) throw new IllegalArgumentException("Data");
        for (var key : RESERVED) if (data.contains(key)) throw new IllegalArgumentException("Data." + key);
        return result;
    }
}
