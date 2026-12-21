package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class TerroristSpawns {
    private static final TagKey<Structure> STRUCTURES = TagKey.create(Registries.STRUCTURE,
            new ResourceLocation(Dragonrise_reforge.MODID, "terrorist_spawns"));

    // NaturalSpawner checks the selected entry against the list again by identity.
    // Delay registry lookups until the first spawn attempt.
    private static class Entries {
        static final List<SpawnerData> MIXED = List.of(
                new SpawnerData(ModEntities.TERRORIST.get(), 29, 1, 2),
                new SpawnerData(ModEntities.TERRORIST_SNIPER.get(), 8, 1, 1),
                new SpawnerData(ModEntities.TERRORIST_ANTI_TANK.get(), 5, 1, 1),
                new SpawnerData(ModEntities.TERRORIST_ANTI_AIR.get(), 3, 1, 1));
        static final List<SpawnerData> OUTPOST = MIXED.stream()
                .map(entry -> new SpawnerData(entry.type, 1, 1, 1)).toList();
    }

    @SubscribeEvent
    public static void addStructureSpawns(LevelEvent.PotentialSpawns event) {
        if (event.getMobCategory() != MobCategory.MONSTER || !(event.getLevel() instanceof ServerLevel level)
                || level.dimension() != Level.OVERWORLD) return;
        if (!level.structureManager().getStructureWithPieceAt(event.getPos(), STRUCTURES).isValid()) return;

        // Outposts normally have one weight-1 pillager. Keep small pools usable for other mods too.
        int weight = 0;
        for (var entry : event.getSpawnerDataList()) {
            if (Entries.MIXED.stream().anyMatch(role -> role.type == entry.type)) return;
            weight += entry.getWeight().asInt();
        }
        if (weight >= 100) {
            Entries.MIXED.forEach(event::addSpawnerData);
        } else {
            // Keep the single weight-1 slot. Deterministic per position for vanilla's second lookup.
            int roll = Math.floorMod(Mth.getSeed(event.getPos()), 45);
            for (int i = 0; i < Entries.MIXED.size(); i++) {
                roll -= Entries.MIXED.get(i).getWeight().asInt();
                if (roll < 0) {
                    event.addSpawnerData(Entries.OUTPOST.get(i));
                    break;
                }
            }
        }
    }
}
