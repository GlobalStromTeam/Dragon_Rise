package com.redabysslucia.dragonrise_reforge.worldgen.city;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import java.util.Arrays;
import java.util.Optional;

public final class CityStructure extends Structure {
    static final Codec<CityStructure> CODEC = RecordCodecBuilder.create(i -> i.group(
            settingsCodec(i), Codec.STRING.fieldOf("layout").forGetter(s -> s.name)
    ).apply(i, CityStructure::new));
    final String name;

    CityStructure(StructureSettings settings, String name) {
        super(settings);
        this.name = name;
    }

    static int sample(GenerationContext c, int x, int z) {
        return c.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG,
                c.heightAccessor(), c.randomState()) - 1;
    }

    private static boolean wet(GenerationContext c, int x, int z, int surface) {
        return wet(c,x,z,surface,false);
    }

    static boolean wet(GenerationContext c, int x, int z, int surface, boolean core) {
        var biome = c.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(surface+1),
                QuartPos.fromBlock(z), c.randomState().sampler());
        if (biome.is(BiomeTags.IS_OCEAN) || (core && biome.is(BiomeTags.IS_RIVER))) return true;
        if (!core && surface>=c.chunkGenerator().getSeaLevel() && !biome.is(BiomeTags.IS_RIVER)) return false;
        // Sea-level land can be dry. Compare the surface to the solid floor to
        // distinguish a flat beach from actual water, including inland lakes.
        return c.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                c.heightAccessor(), c.randomState()) - 1 < surface;
    }

    static boolean matchesCenter(GenerationContext c) {
        return c.validBiome().test(c.biomeSource().getNoiseBiome(QuartPos.fromBlock(c.chunkPos().getMiddleBlockX()),
                QuartPos.fromBlock(c.chunkGenerator().getSeaLevel()+8),QuartPos.fromBlock(c.chunkPos().getMinBlockZ()),
                c.randomState().sampler()));
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        int cx = c.chunkPos().getMiddleBlockX();
        int cz = c.chunkPos().getMinBlockZ();
        if (!matchesCenter(c)) return Optional.empty();
        int middle = sample(c, cx, cz);
        int low = c.chunkGenerator().getSeaLevel() - 1;
        if (middle < low || !c.validBiome().test(c.biomeSource().getNoiseBiome(
                QuartPos.fromBlock(cx), QuartPos.fromBlock(middle + 1), QuartPos.fromBlock(cz),
                c.randomState().sampler())) || wet(c,cx,cz,middle,true)) return Optional.empty();
        int x0 = cx - 150, z0 = cz - 128;
        int[] raw = new int[20];
        int submerged = 0;
        for (int j = 0; j < 4; j++) {
            for (int i = 0; i < 5; i++) {
                int x=x0+43+i*53, z=z0+45+j*55;
                int y = sample(c,x,z);
                if (wet(c,x,z,y,true)) return Optional.empty();
                raw[j*5+i] = y;
            }
        }
        int[] ordered = raw.clone();
        Arrays.sort(ordered);
        int median = (ordered[9] + ordered[10]) / 2;
        if (ordered[18] - ordered[1] > 24 || median + 44 >= c.heightAccessor().getMaxBuildHeight()) return Optional.empty();
        // Check junctions and intermediate streets as well as district centres.
        // A narrow river could otherwise pass between two rows of samples.
        for (int j=0;j<7;j++) for (int i=0;i<9;i++) {
            if (i%2==0 && j%2==0) continue;
            int x=x0+43+i*53/2, z=z0+45+j*55/2;
            if (wet(c,x,z,sample(c,x,z))) return Optional.empty();
        }
        // A channel may run parallel to a street, between the last houses
        // and the outside of the bounding box. Probe that inner belt too.
        for (int side=0;side<4;side++) {
            int steps=side<2?17:21;
            for (int i=0;i<=steps;i++) {
                int x=x0+(side<2 ? 21+side*256 : 21+256*i/steps);
                int z=z0+(side<2 ? 23+209*i/steps : 23+(side-2)*209);
                if (wet(c,x,z,sample(c,x,z)) && ++submerged>2) return Optional.empty();
            }
        }
        // Reject cliffs and water along the transition, allowing a small inlet
        // at the outermost verge where unbuilt land stays untouched.
        int rough = 0;
        for (int i = 0; i <= 12; i++) {
            for (int side = 0; side < 4; side++) {
                int x = x0 + (side < 2 ? 299 * side : i * 299 / 12);
                int z = z0 + (side < 2 ? i * 255 / 12 : (side-2) * 255);
                int h = sample(c, x, z);
                if (wet(c,x,z,h) && ++submerged>5) return Optional.empty();
                if (Math.abs(h - median) > 28) return Optional.empty();
                if (Math.abs(h - median) > 16 && ++rough > 4) return Optional.empty();
            }
        }
        int[] heights = new int[20];
        // Upper and lower Lipschitz envelopes bound every neighboring street to three steps.
        for (int a = 0; a < 20; a++) {
            int lower = Integer.MIN_VALUE, upper = Integer.MAX_VALUE;
            for (int b = 0; b < 20; b++) {
                int delta = 3 * (Math.abs(a%5 - b%5) + Math.abs(a/5 - b/5));
                upper = Math.min(upper, raw[b] + delta);
                lower = Math.max(lower, raw[b] - delta);
            }
            heights[a] = Math.max(low + 1, (upper + lower + 1) / 2);
        }
        int variant = new java.util.Random(c.seed() ^ (cx*341873128712L) ^ (cz*132897987541L)).nextInt(4);
        String layout = variant==0 ? name : name+"_"+variant;
        // The approach lengths affect the built piece, never its eligibility.
        // Avoid generating hundreds of road samples when only checking a site.
        return Optional.of(new GenerationStub(new BlockPos(cx, middle + 1, cz), builder -> {
            int[] ends=CityPiece.dryApproaches(layout,(x,z) -> {
                int wx=x0+x, wz=z0+z;
                return wet(c,wx,wz,sample(c,wx,wz));
            });
            builder.addPiece(new CityPiece(layout,x0,z0,heights,ends));
        }));
    }

    @Override public StructureType<?> type() { return CityModule.CITY.get(); }
}
