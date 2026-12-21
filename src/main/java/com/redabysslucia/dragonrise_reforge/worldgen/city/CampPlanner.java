package com.redabysslucia.dragonrise_reforge.worldgen.city;

import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure.GenerationContext;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Replays the town placement and terrain checks without loading any chunks.
 * A camp must have the same owner and the same site regardless of exploration order. */
final class CampPlanner {
    private static final ResourceLocation TOWNS = ResourceLocation.fromNamespaceAndPath("drcity", "towns");
    private static final ResourceLocation CAMPS = ResourceLocation.fromNamespaceAndPath("drcity", "camps");
    private static final ResourceKey<StructureSet> VILLAGES = ResourceKey.create(Registries.STRUCTURE_SET,
            ResourceLocation.fromNamespaceAndPath("minecraft","villages"));
    private static final int RANGE = 62; // 992 blocks, plus the 8-block offset between anchors
    private static final int[] CAMP_X = {0,-81,81,-54,54,-27,27}, CAMP_Z = {0,-66,66,-33,33};
    private static final Map<RandomState, Map<Long,Optional<Plan>>> WORLDS = new WeakHashMap<>();

    record Plan(String layout, ChunkPos town, ChunkPos site, int ground) {}
    private CampPlanner() {}

    // The town grid is wider than the search radius. Only the current and
    // eight neighboring cells can contain a competing town. Keep a neutral
    // strip between owners so even opposing camps cannot overlap.
    private static ChunkPos owner(RandomSpreadStructurePlacement towns, long seed, ChunkPos site) {
        ChunkPos best = null;
        int first = Integer.MAX_VALUE, second = Integer.MAX_VALUE;
        int step = towns.spacing();
        for (int i=-1;i<=1;i++) for (int j=-1;j<=1;j++) {
            ChunkPos p = towns.getPotentialStructureChunk(seed,site.x+i*step,site.z+j*step);
            int dx = site.x-p.x, dz = site.z-p.z;
            int d = dx*dx + dz*dz;
            if (d<first) {
                second=first;
                first=d;
                best=p;
            } else if (d<second) second=d;
        }
        if (first>RANGE*RANGE || Math.sqrt(second)-Math.sqrt(first)<17) return null;
        // City footprint 300x256, camp including grading 200x168, plus a gap.
        if (Math.abs(site.x-best.x)<17 && Math.abs(site.z-best.z)<15) return null;
        return best;
    }

    static Optional<Plan> atSite(GenerationContext c) {
        var sets = c.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        StructureSet towns = sets.get(TOWNS);
        if (towns==null || !(towns.placement() instanceof RandomSpreadStructurePlacement grid))
            return Optional.empty();
        ChunkPos town = owner(grid,c.seed(),c.chunkPos());
        return town==null ? Optional.empty() : forTown(c,town).filter(p -> p.site.equals(c.chunkPos()));
    }

    static Optional<Plan> forTown(GenerationContext c, ChunkPos town) {
        Map<Long,Optional<Plan>> cache;
        synchronized (WORLDS) {
            cache = WORLDS.computeIfAbsent(c.randomState(), k -> new ConcurrentHashMap<>());
            if (cache.size()>2048) cache.clear();
        }
        return cache.computeIfAbsent(town.toLong(), key -> choose(c,town));
    }

    private static Optional<Plan> choose(GenerationContext c, ChunkPos town) {
        var sets = c.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        StructureSet towns = sets.get(TOWNS), camps = sets.get(CAMPS);
        if (towns==null || camps==null || !(towns.placement() instanceof RandomSpreadStructurePlacement grid)
                || !(camps.placement() instanceof RandomSpreadStructurePlacement candidates)) return Optional.empty();
        // Use exactly the same frequency, exclusions and biome filters as the
        // actual city. The generator state contains no loaded chunk data.
        var state = c.chunkGenerator().createState(sets.asLookup(),c.randomState(),c.seed());
        if (!grid.isStructureChunk(state,town.x,town.z)) return Optional.empty();
        for (var entry : towns.structures()) {
            if (!(entry.structure().value() instanceof CityStructure city)) continue;
            var context = new GenerationContext(c.registryAccess(),c.chunkGenerator(),c.biomeSource(),
                    c.randomState(),c.structureTemplateManager(),c.seed(),town,c.heightAccessor(),city.biomes()::contains);
            if (city.findValidGenerationPoint(context).isEmpty()) continue;
            List<ChunkPos> choices = new ArrayList<>();
            int step = candidates.spacing();
            int cells = (RANGE+step-1)/step;
            for (int dx=-cells;dx<=cells;dx++) for (int dz=-cells;dz<=cells;dz++) {
                ChunkPos p = candidates.getPotentialStructureChunk(c.seed(),town.x+dx*step,town.z+dz*step);
                if (town.equals(owner(grid,c.seed(),p))) choices.add(p);
            }
            // Seeded tie breaking, then nearest first. A town has at most one camp.
            Collections.shuffle(choices,new Random(c.seed() ^ town.toLong()));
            choices.sort(Comparator.comparingInt(p -> {
                int dx=p.x-town.x, dz=p.z-town.z;
                return dx*dx+dz*dz;
            }));
            var villages=sets.getHolder(VILLAGES);
            for (ChunkPos p : choices) {
                if (!candidates.isStructureChunk(state,p.x,p.z)) continue;
                // Keep village starts outside the full graded footprint. A
                // wider square also rejects safe sites diagonally across hills.
                if (villages.isPresent() && state.hasStructureChunkInRange(villages.get(),p.x,p.z,6)) continue;
                int ground = survey(context,p,CAMP_X,CAMP_Z,26,16,11);
                if (ground!=Integer.MIN_VALUE) return Optional.of(new Plan(city.name,town,p,ground));
            }
            break;
        }
        return Optional.empty();
    }

    private static boolean matches(GenerationContext c,int x,int y,int z) {
        return c.validBiome().test(c.biomeSource().getNoiseBiome(QuartPos.fromBlock(x),
                QuartPos.fromBlock(y),QuartPos.fromBlock(z),c.randomState().sampler()));
    }

    // A base can be explored before either the neighbouring town or its camp.
    // Replay placement without loading chunks, using the same cached camp plan.
    static boolean conflictsWithSettlement(GenerationContext c) {
        var sets = c.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        var towns = sets.get(TOWNS);
        if (towns == null || !(towns.placement() instanceof RandomSpreadStructurePlacement grid)) return false;
        ChunkPos site = c.chunkPos();
        int cells = (RANGE + 14 + grid.spacing() - 1) / grid.spacing();
        for (int i=-cells; i<=cells; i++) for (int j=-cells; j<=cells; j++) {
            ChunkPos town = grid.getPotentialStructureChunk(c.seed(), site.x+i*grid.spacing(), site.z+j*grid.spacing());
            int dx = Math.abs(site.x-town.x), dz = Math.abs(site.z-town.z);
            if (dx <= 16 && dz <= 15) return true;
            if (dx > RANGE+13 || dz > RANGE+13) continue;
            if (forTown(c,town).filter(p -> Math.abs(p.site.x-site.x) <= 13
                    && Math.abs(p.site.z-site.z) <= 12).isPresent()) return true;
        }
        return false;
    }

    static int survey(GenerationContext c,ChunkPos site,int[] xs,int[] zs,int clearance,int relief,int cut) {
        int x=site.getMiddleBlockX(),z=site.getMiddleBlockZ(), sea=c.chunkGenerator().getSeaLevel();
        if (!matches(c,x,sea+8,z)) return Integer.MIN_VALUE;
        int[] heights=new int[xs.length*zs.length];
        int lo=Integer.MAX_VALUE,hi=Integer.MIN_VALUE,n=0,matching=0;
        // Probe the centre first, then the two gate approaches, walls and yards.
        for (int dz : zs) for (int dx : xs) {
            int y=CityStructure.sample(c,x+dx,z+dz);
            lo=Math.min(lo,y);
            hi=Math.max(hi,y);
            if (lo<sea-1 || hi-lo>relief || CityStructure.wet(c,x+dx,z+dz,y,true)) return Integer.MIN_VALUE;
            if (matches(c,x+dx,y+1,z+dz)) matching++;
            if (n==0 && matching==0) return Integer.MIN_VALUE;
            heights[n++]=y;
        }
        Arrays.sort(heights);
        int grade=heights[n/2];
        if (matching<=n/2 || !matches(c,x,grade+1,z) || grade+clearance>=c.heightAccessor().getMaxBuildHeight()
                || hi-grade>cut || grade-lo>cut) return Integer.MIN_VALUE;
        return grade;
    }
}
