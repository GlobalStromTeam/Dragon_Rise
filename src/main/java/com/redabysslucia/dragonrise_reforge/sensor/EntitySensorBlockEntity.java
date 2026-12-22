package com.redabysslucia.dragonrise_reforge.sensor;

import com.redabysslucia.dragonrise_reforge.init.ModBlocks;
import com.redabysslucia.dragonrise_reforge.spawner.ScriptSpawners;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;

public final class EntitySensorBlockEntity extends BlockEntity {
    private static final long PLAYER = Long.MIN_VALUE;
    private SensorConfig config = SensorConfig.defaults();
    private AABB area;
    private Map<UUID, Long> inside = new LinkedHashMap<>(), scratch = new LinkedHashMap<>();
    private long nextScan, pulseUntil;
    private boolean spent;
    private int revision;

    public EntitySensorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.ENTITY_SENSOR_TYPE.get(), pos, state);
        area = config.area(pos);
    }

    public SensorConfig config() { return config; }
    public int count() { return inside.size(); }
    public boolean spent() { return spent; }
    @Override public boolean onlyOpCanSetNbt() { return true; }

    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Config", config.save());
        tag.putBoolean("Spent", spent);
        tag.putLong("PulseUntil", pulseUntil);
        var members = new ListTag();
        inside.forEach((uuid, chunk) -> {
            var entry = new CompoundTag();
            entry.putUUID("Id", uuid);
            entry.putLong("Chunk", chunk);
            members.add(entry);
        });
        tag.put("Inside", members);
    }

    @Override public void load(CompoundTag tag) {
        super.load(tag);
        revision++;
        inside.clear();
        try {
            config = SensorConfig.parse(tag.getCompound("Config"));
        } catch (IllegalArgumentException invalid) {
            var disabled = SensorConfig.defaults().save();
            disabled.putBoolean("Enabled", false);
            config = SensorConfig.parse(disabled);
        }
        area = config.area(worldPosition);
        spent = config.mode().equals("once") && tag.getBoolean("Spent");
        pulseUntil = config.enabled() ? tag.getLong("PulseUntil") : 0;
        if (config.enabled() && !spent) {
            for (Tag value : tag.getList("Inside", Tag.TAG_COMPOUND)) {
                var entry = (CompoundTag)value;
                if (entry.hasUUID("Id")) inside.put(entry.getUUID("Id"), entry.getLong("Chunk"));
            }
        }
        nextScan = 0;
    }

    @Override public void onLoad() {
        super.onLoad();
        // Give the other block entities in the chunk time to register their event listeners.
        if (level != null) nextScan = level.getGameTime() + 2;
    }

    void configure(SensorConfig updated) {
        var previous = config;
        config = updated;
        area = config.area(worldPosition);
        if (!updated.enabled() || !previous.enabled() || !previous.mode().equals(updated.mode())
                || !previous.first().equals(updated.first()) || !previous.second().equals(updated.second())
                || !previous.filter().equals(updated.filter()) || !previous.tag().equals(updated.tag())
                || !previous.team().equals(updated.team())) {
            reset();
            return;
        }
        revision++;
        if (!previous.output().equals(updated.output())) pulseUntil = 0;
        nextScan = 0;
        setChanged();
        updatePower();
    }

    void reset() {
        revision++;
        spent = false;
        inside.clear();
        pulseUntil = nextScan = 0;
        setChanged();
        updatePower();
    }

    private void updatePower() {
        if (!(level instanceof ServerLevel server) || isRemoved()) return;
        boolean powered = config.enabled() && switch (config.output()) {
            case "presence" -> !inside.isEmpty();
            case "off" -> false;
            default -> server.getGameTime() < pulseUntil;
        };
        if (getBlockState().getValue(POWERED) != powered)
            server.setBlock(worldPosition, getBlockState().setValue(POWERED, powered), Block.UPDATE_ALL);
    }

    static void tick(Level level, BlockPos pos, BlockState state, EntitySensorBlockEntity sensor) {
        if (!(level instanceof ServerLevel server)) return;
        long now = server.getGameTime();
        if (sensor.config.enabled() && !sensor.spent && now >= sensor.nextScan) {
            sensor.nextScan = now + sensor.config.interval();
            sensor.scan(server);
        }
        // Pulse duration is independent of the sampling interval.
        sensor.updatePower();
    }

    private void collect(ServerLevel server) {
        scratch.clear();
        if (config.playersOnly()) {
            for (var player : server.players()) {
                if (area.intersects(player.getBoundingBox()) && config.matches(player))
                    scratch.put(player.getUUID(), PLAYER);
            }
            return;
        }
        for (Entity entity : server.getEntities((Entity)null, area, config::matches))
            scratch.put(entity.getUUID(), entity instanceof Player ? PLAYER : entity.chunkPosition().toLong());

        // An unloaded chunk isn't evidence of a departure. Resolve missing nonplayers once
        // their last known chunk is queryable, or once the same UUID appears elsewhere.
        inside.forEach((id, chunk) -> {
            if (chunk != PLAYER && !scratch.containsKey(id) && server.getEntity(id) == null
                    && (!server.hasChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)) || !server.areEntitiesLoaded(chunk)))
                scratch.put(id, chunk);
        });
    }

    private record Crossing(boolean entering, UUID id) {}

    private void scan(ServerLevel server) {
        collect(server);
        if (inside.equals(scratch)) return;
        var crossings = new ArrayList<Crossing>();
        if (config.mode().equals("each")) {
            for (var id : inside.keySet()) if (!scratch.containsKey(id)) crossings.add(new Crossing(false, id));
            for (var id : scratch.keySet()) if (!inside.containsKey(id)) crossings.add(new Crossing(true, id));
        } else if (inside.isEmpty() != scratch.isEmpty()) {
            boolean entering = inside.isEmpty();
            crossings.add(new Crossing(entering, (entering ? scratch : inside).keySet().iterator().next()));
            if (!entering && config.mode().equals("once")) spent = true;
        }

        var old = inside;
        inside = scratch;
        scratch = old;
        scratch.clear();
        for (var edge : crossings) {
            if (config.output().equals("both") || config.output().equals(edge.entering ? "enter" : "leave"))
                pulseUntil = server.getGameTime() + config.pulse();
        }
        setChanged();
        int before = revision;
        updatePower();
        // Neighbor updates, Forge listeners and functions can remove or reconfigure this block.
        for (var edge : crossings) {
            if (isRemoved() || revision != before) break;
            var name = edge.entering ? config.onEnter() : config.onLeave();
            var function = edge.entering ? config.enterFunction() : config.leaveFunction();
            var event = new EntitySensorEvent(server, this, edge.entering, edge.id, name);
            MinecraftForge.EVENT_BUS.post(event);
            if (isRemoved() || revision != before) break;
            if (name != null) ScriptSpawners.emit(server, name);
            if (function == null || isRemoved() || revision != before) continue;
            var functions = server.getServer().getFunctions();
            var callback = functions.get(function).orElse(null);
            if (callback == null) continue;
            var source = server.getServer().createCommandSourceStack().withLevel(server)
                    .withPosition(worldPosition.getCenter()).withMaximumPermission(2).withSuppressedOutput();
            if (event.entity != null && !event.entity.isRemoved() && event.entity.level() == server)
                source = source.withEntity(event.entity);
            functions.execute(callback, source);
        }
    }
}
