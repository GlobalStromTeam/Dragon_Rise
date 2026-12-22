package com.redabysslucia.dragonrise_reforge.worldgen.city;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

public final class HideoutStructure extends Structure {
    enum Style implements net.minecraft.util.StringRepresentable {
        PLAINS, DESERT, SAVANNA;
        public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    static final Codec<HideoutStructure> CODEC = RecordCodecBuilder.create(i -> i.group(
            settingsCodec(i), net.minecraft.util.StringRepresentable.fromEnum(Style::values)
                    .fieldOf("layout").forGetter(s -> s.style)
    ).apply(i, HideoutStructure::new));
    private static final int[] PROBES = {0, -16, 16, -8, 8};
    private final Style style;

    private HideoutStructure(StructureSettings settings, Style style) {
        super(settings);
        this.style = style;
    }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        int y = CampPlanner.survey(c, c.chunkPos(), PROBES, PROBES, 17, 8, 6);
        if (y == Integer.MIN_VALUE) return Optional.empty();
        // The structure set excludes large bases. Also avoid village starts and
        // paired peacekeeper camps without generating any neighbouring terrain.
        var sets = c.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        var villages = sets.getHolder(ResourceKey.create(Registries.STRUCTURE_SET,
                ResourceLocation.fromNamespaceAndPath("minecraft", "villages")));
        if (villages.isPresent() && c.chunkGenerator().createState(sets.asLookup(), c.randomState(), c.seed())
                .hasStructureChunkInRange(villages.get(), c.chunkPos().x, c.chunkPos().z, 6)) return Optional.empty();
        if (CampPlanner.conflictsWithSettlement(c)) return Optional.empty();
        int x = c.chunkPos().getMiddleBlockX(), z = c.chunkPos().getMiddleBlockZ();
        return Optional.of(new GenerationStub(new BlockPos(x, y+1, z), builder -> builder.addPiece(
                new BasePiece("hideouts/"+style.getSerializedName(), x, y, z, Rotation.getRandom(c.random())))));
    }

    // Each marker belongs to exactly one chunk, including after rotation. Resolve
    // the optional mob here so the standalone city generator still works on its own.
    static void guard(WorldGenLevel level, BlockPos pos, boolean lookout, RandomSource random) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        if (level.getDifficulty() == Difficulty.PEACEFUL
                || !level.getLevel().getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        var id = ResourceLocation.fromNamespaceAndPath("dragonrise_reforge", lookout ? "terrorist_sniper" : "terrorist");
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(id);
        if (type.isEmpty() || !(type.get().create(level.getLevel()) instanceof Mob guard)) return;
        guard.moveTo(pos.getX()+0.5, pos.getY(), pos.getZ()+0.5, random.nextFloat()*360, 0);
        guard.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
        guard.setPersistenceRequired();
        level.addFreshEntity(guard);
    }

    @Override public StructureType<?> type() { return CityModule.HIDEOUT.get(); }
}
