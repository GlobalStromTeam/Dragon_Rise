package com.redabysslucia.dragonrise_reforge.spawner;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.AmmoSupplyStationEntity;
import com.redabysslucia.dragonrise_reforge.entities.BattleOrders;
import com.redabysslucia.dragonrise_reforge.init.ModBlocks;
import net.minecraft.commands.CommandFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraftforge.common.MinecraftForge;

public final class ScriptSpawnerBlockEntity extends BlockEntity {
    private CompoundTag config = SpawnerConfig.defaults();
    private long nextTick;
    private int lastCount;
    private String status = "idle";
    private boolean active;
    private boolean running;
    private static int depth;

    public ScriptSpawnerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.SCRIPT_SPAWNER.get(), pos, state);
    }

    @Override public boolean onlyOpCanSetNbt() { return true; }

    public boolean vehicle() { return ((ScriptSpawnerBlock)getBlockState().getBlock()).vehicle; }
    public CompoundTag config() { return config.copy(); }
    public ResourceLocation event() { return SpawnerConfig.id(config, "Event"); }
    public String status() { return status; }
    public int lastCount() { return lastCount; }

    private void index(boolean add) {
        if (active && level instanceof ServerLevel server) ScriptSpawners.listen(server, worldPosition, event(), add);
    }

    @Override public void onLoad() {
        super.onLoad();
        active = true;
        index(true);
    }

    private void detach() {
        index(false);
        active = false;
    }

    @Override public void setRemoved() {
        detach();
        super.setRemoved();
    }

    @Override public void onChunkUnloaded() {
        detach();
        super.onChunkUnloaded();
    }

    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Config", config.copy());
        tag.putLong("NextTick", nextTick);
        tag.putInt("LastCount", lastCount);
        tag.putString("Status", status);
    }

    @Override public void load(CompoundTag tag) {
        super.load(tag);
        index(false);
        nextTick = tag.getLong("NextTick");
        lastCount = tag.getInt("LastCount");
        status = tag.getString("Status");
        try {
            config = SpawnerConfig.parse(tag.getCompound("Config"), vehicle());
        } catch (IllegalArgumentException invalid) {
            config = SpawnerConfig.defaults();
            status = "invalid";
        }
        index(true);
    }

    /** Validate a replacement before detaching the previous binding. Editing does not reset cooldown. */
    void configure(ServerLevel server, CompoundTag input) {
        var parsed = SpawnerConfig.parse(input, vehicle());
        Entity sample = SpawnerConfig.type(parsed).create(server);
        if (sample == null || (sample instanceof VehicleEntity) != vehicle()) throw new IllegalArgumentException("Type");
        String crew = parsed.getString("Crew");
        if (sample instanceof VehicleEntity car && !crew.isEmpty()
                && !BattleOrders.supportsCrew(car, crew.equals("peacekeeper"))) throw new IllegalArgumentException("Crew");
        index(false);
        config = parsed;
        status = "ready";
        lastCount = 0;
        active = true;
        index(true);
        setChanged();
    }

    private int finish(String result, int count) {
        status = result;
        lastCount = count;
        setChanged();
        return count;
    }

    int fire(ServerLevel server, ScriptSpawnerEvent.Cause cause) {
        if (isRemoved() || running || depth >= 16 || level != server) return 0;
        var cfg = config;
        if (!cfg.getBoolean("Enabled") || cause == ScriptSpawnerEvent.Cause.REDSTONE && !cfg.getBoolean("Redstone"))
            return finish("disabled", 0);
        if (cfg.getString("Type").isEmpty()) return finish("invalid", 0);
        if (server.getGameTime() < nextTick) return finish("cooldown", 0);
        running = true;
        depth++;
        int count = 0;
        try {
            if (MinecraftForge.EVENT_BUS.post(new ScriptSpawnerEvent.Before(server, this, cause)) || isRemoved())
                return finish("cancelled", 0);
            var team = server.getScoreboard().getPlayerTeam(cfg.getString("Team"));
            if (team == null && !cfg.getString("Team").isEmpty()) return finish("team", 0);
            var callback = SpawnerConfig.id(cfg, "OnSpawn");
            var functions = server.getServer().getFunctions();
            var function = callback == null ? null : functions.get(callback).orElse(null);
            if (callback != null && function == null) return finish("function", 0);
            EntityType<?> type = SpawnerConfig.type(cfg);
            var base = worldPosition.offset(cfg.getInt("X"), cfg.getInt("Y"), cfg.getInt("Z"));
            int total = cfg.getInt("Count");
            int width = (int)Math.ceil(Math.sqrt(total));
            for (int i = 0; i < total && !isRemoved(); i++) {
                BlockPos pos = base.offset(2 * (i % width), 0, 2 * (i / width));
                Entity entity = spawn(server, type, cfg, pos, team);
                if (entity == null) continue;
                count++;
                nextTick = server.getGameTime() + cfg.getInt("Cooldown");
                MinecraftForge.EVENT_BUS.post(new ScriptSpawnerEvent.Spawned(server, this, cause, entity));
                if (function != null) runFunction(server, function, entity);
            }
            return finish(count == 0 ? "blocked" : count == total ? "ok" : "partial", count);
        } catch (RuntimeException error) {
            Dragonrise_reforge.LOGGER.warn("Script spawner at {} failed for {}", worldPosition, cfg.getString("Type"), error);
            return finish("invalid", count);
        } finally {
            depth--;
            running = false;
        }
    }

    private static void runFunction(ServerLevel server, CommandFunction function, Entity entity) {
        var source = server.getServer().createCommandSourceStack().withLevel(server).withEntity(entity)
                .withPosition(entity.position()).withRotation(entity.getRotationVector())
                .withMaximumPermission(2).withSuppressedOutput();
        server.getServer().getFunctions().execute(function, source);
    }

    private Entity spawn(ServerLevel server, EntityType<?> type, CompoundTag cfg, BlockPos pos, PlayerTeam team) {
        if (!server.isInWorldBounds(pos) || !server.hasChunkAt(pos) || !server.getWorldBorder().isWithinBounds(pos))
            return null;
        Entity entity = type.create(server);
        if (entity == null || (entity instanceof VehicleEntity) != vehicle()) return null;
        var data = cfg.getCompound("Data");
        if (!data.isEmpty()) entity.load(data.copy());
        entity.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, cfg.getInt("Yaw"), 0);
        if (entity instanceof Mob mob) {
            if (data.isEmpty()) mob.finalizeSpawn(server, server.getCurrentDifficultyAt(pos), MobSpawnType.COMMAND, null, null);
            mob.setPersistenceRequired();
        }
        if (entity instanceof VehicleEntity car && !data.contains("Energy")) car.setEnergy(car.getMaxEnergy());
        var box = entity.getBoundingBox().deflate(1e-5);
        var low = BlockPos.containing(box.minX, box.minY, box.minZ);
        var high = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        if (!server.isInWorldBounds(low) || !server.isInWorldBounds(high) || !server.hasChunksAt(low, high)
                || !server.getWorldBorder().isWithinBounds(low) || !server.getWorldBorder().isWithinBounds(high)
                || !server.noCollision(entity, box)) return null;
        var tag = cfg.getString("Tag");
        if (!tag.isEmpty()) entity.addTag(tag);
        var death = SpawnerConfig.id(cfg, "OnDeath");
        if (death != null) entity.addTag(ScriptSpawners.EMIT + death);
        if (!server.addFreshEntity(entity)) return null;
        String crew = cfg.getString("Crew");
        if (entity instanceof VehicleEntity car && !crew.isEmpty()) {
            if (!BattleOrders.crew(car, crew.equals("peacekeeper"))) {
                car.discard();
                return null;
            }
            AmmoSupplyStationEntity.resupply(car);
        }
        if (team != null) server.getScoreboard().addPlayerToTeam(entity.getScoreboardName(), team);
        return entity;
    }
}
