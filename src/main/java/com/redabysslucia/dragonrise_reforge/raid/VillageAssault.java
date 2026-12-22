package com.redabysslucia.dragonrise_reforge.raid;

import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.redabysslucia.dragonrise_reforge.raid.VillageRaids.*;

final class VillageAssault {
    final UUID id;
    final BlockPos site, center;
    final Set<UUID> residents = new HashSet<>(), attackers = new HashSet<>();
    final int tier;
    private final long deadline;
    private long lastPresent, nextWave;
    boolean commanded;
    int wave;
    private int waveSize, retries;
    private final ServerBossEvent bar = new ServerBossEvent(message("warning", 15),
            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);

    VillageAssault(BlockPos site, BlockPos center, int tier, long now) {
        this.id = UUID.randomUUID();
        this.site = site;
        this.center = center;
        this.tier = tier;
        deadline = now + 18000;
        lastPresent = now;
        nextWave = now + 300;
    }

    private List<ServerPlayer> nearby(ServerLevel level) {
        return level.players().stream().filter(p -> defender(p) && p.blockPosition().closerThan(center, 112)).toList();
    }

    private void updateBar(List<ServerPlayer> players) {
        for (var p : List.copyOf(bar.getPlayers())) if (!players.contains(p)) bar.removePlayer(p);
        for (var p : players) if (!bar.getPlayers().contains(p)) bar.addPlayer(p);
    }

    void warn(ServerLevel level) {
        var players = nearby(level);
        updateBar(players);
        for (var player : players) player.sendSystemMessage(message("alert", center.getX(), center.getZ()));
        level.playSound(null, center, SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 5, 0.75f);
    }

    boolean tick(ServerLevel level, boolean enabled, long now) {
        var players = nearby(level);
        updateBar(players);
        if (!enabled || now >= deadline || now-lastPresent >= 1200) return finish(level, players, "ended");
        if (residents.isEmpty()) return finish(level, players, "lost");
        if (players.isEmpty()) return false;
        lastPresent = now;
        if (attackers.isEmpty()) {
            if (wave >= 1+tier) return finish(level, players, "won");
            if (nextWave == 0) nextWave = now + 200;
            if (now < nextWave) {
                bar.setName(message("warning", (nextWave-now+19)/20));
                bar.setProgress(Math.max(0, 1f-(nextWave-now)/(wave == 0 ? 300f : 200f)));
                return false;
            }
            if (!spawnWave(level)) {
                if (++retries >= 10) return finish(level, players, "ended");
                nextWave = now + 60;
                return false;
            }
            wave++;
            nextWave = 0;
            retries = 0;
            waveSize = attackers.size();
            level.playSound(null, center, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 5, 0.85f);
        }
        bar.setName(message("wave", wave, 1+tier, attackers.size(), residents.size()));
        bar.setProgress(attackers.size() / (float) waveSize);
        return false;
    }

    // Town maps may have no permanent inhabitants. Only these temporary evacuees
    // carry our event tag; existing villagers are never removed or rewritten.
    boolean addEvacuees(ServerLevel level) {
        for (int i=0; i<3; i++) {
            var villager = EntityType.VILLAGER.create(level);
            if (villager != null && place(level, villager, 4, 14)) residents.add(villager.getUUID());
        }
        return !residents.isEmpty();
    }

    private boolean spawnWave(ServerLevel level) {
        for (int i=0; i<3+wave; i++) {
            var type = wave > 0 && i == 0 ? ModEntities.TERRORIST_SNIPER : ModEntities.TERRORIST;
            var mob = type.get().create(level);
            if (mob != null && place(level, mob, 32, 48)) attackers.add(mob.getUUID());
        }
        return !attackers.isEmpty();
    }

    private boolean place(ServerLevel level, Mob mob, int min, int max) {
        for (int i=0; i<36; i++) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            int radius = min + level.random.nextInt(max-min+1);
            int x = center.getX() + (int)Math.round(radius*Math.cos(angle));
            int z = center.getZ() + (int)Math.round(radius*Math.sin(angle));
            var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) continue;
            int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15)+1;
            var feet = new BlockPos(x, y, z);
            if (Math.abs(y-center.getY()) > 6 || !level.getWorldBorder().isWithinBounds(feet)
                    || !chunk.getFluidState(feet).isEmpty() || !chunk.getFluidState(feet.below()).isEmpty()) continue;
            var ground = chunk.getBlockState(feet.below());
            if (!ground.isFaceSturdy(level, feet.below(), Direction.UP)
                    || ground.is(BlockTags.LOGS) || ground.is(BlockTags.LEAVES)) continue;
            mob.moveTo(x+0.5, y, z+0.5, level.random.nextFloat()*360, 0);
            if (!level.noCollision(mob) || !level.isUnobstructed(mob)
                    || (min >= 32 && level.hasNearbyAlivePlayer(x, y, z, 12))) continue;
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(feet), MobSpawnType.EVENT, null, null);
            mob.setPersistenceRequired();
            mob.getPersistentData().putUUID(EVENT, id);
            mob.getPersistentData().putLong(CENTER, center.asLong());
            return level.addFreshEntity(mob);
        }
        return false;
    }

    void stop(ServerLevel level) {
        finish(level, nearby(level), "ended");
    }

    private boolean finish(ServerLevel level, List<ServerPlayer> players, String result) {
        bar.removeAllPlayers();
        for (var group : List.of(attackers, residents)) for (var uuid : group) {
            var entity = level.getEntity(uuid);
            if (entity != null && entity.getPersistentData().hasUUID(EVENT)
                    && id.equals(entity.getPersistentData().getUUID(EVENT))) entity.discard();
        }
        for (var player : players) {
            player.sendSystemMessage(message(result));
            if ("won".equals(result)) {
                player.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 12000, tier-1));
                player.giveExperiencePoints(50*tier);
            }
        }
        return true;
    }

    private static ListTag ids(Set<UUID> ids) {
        var list = new ListTag();
        ids.forEach(id -> list.add(NbtUtils.createUUID(id)));
        return list;
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putLong("Site", site.asLong());
        tag.putLong("Center", center.asLong());
        tag.putLong("Deadline", deadline);
        tag.putLong("LastPresent", lastPresent);
        tag.putLong("NextWave", nextWave);
        tag.putBoolean("Commanded", commanded);
        tag.putInt("Tier", tier);
        tag.putInt("Wave", wave);
        tag.putInt("WaveSize", waveSize);
        tag.putInt("Retries", retries);
        tag.put("Attackers", ids(attackers));
        tag.put("Residents", ids(residents));
        return tag;
    }

    VillageAssault(CompoundTag tag) {
        id = tag.getUUID("Id");
        site = BlockPos.of(tag.getLong("Site"));
        center = BlockPos.of(tag.getLong("Center"));
        deadline = tag.getLong("Deadline");
        lastPresent = tag.getLong("LastPresent");
        nextWave = tag.getLong("NextWave");
        commanded = tag.getBoolean("Commanded");
        tier = tag.getInt("Tier");
        wave = tag.getInt("Wave");
        waveSize = tag.getInt("WaveSize");
        retries = tag.getInt("Retries");
        for (var entry : tag.getList("Attackers", Tag.TAG_INT_ARRAY)) attackers.add(NbtUtils.loadUUID(entry));
        for (var entry : tag.getList("Residents", Tag.TAG_INT_ARRAY)) residents.add(NbtUtils.loadUUID(entry));
    }
}
