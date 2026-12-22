package com.redabysslucia.dragonrise_reforge.worldgen.city;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class BasePiece extends StructurePiece {
    private static final Map<String, CityPiece.Layout[]> CACHE = new ConcurrentHashMap<>();
    private final String module;
    private final Rotation turn;
    private final int ground;

    private static int size(String module) {
        return module.endsWith("/roads") ? 216 : 48;
    }

    private static BoundingBox bounds(String module, int x, int y, int z) {
        int half = size(module)/2;
        return new BoundingBox(x-half, y-24, z-half, x+half-1, y+35, z+half-1);
    }

    BasePiece(String module, int x, int y, int z, Rotation turn) {
        super(CityModule.BASE_SECTION.get(), 0, bounds(module, x, y, z));
        this.module = module;
        this.turn = turn;
        this.ground = y;
    }

    BasePiece(CompoundTag tag) {
        super(CityModule.BASE_SECTION.get(), tag);
        module = tag.getString("Module");
        turn = Rotation.valueOf(tag.getString("Turn"));
        ground = tag.getInt("Ground");
    }

    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("Module", module);
        tag.putString("Turn", turn.name());
        tag.putInt("Ground", ground);
    }

    // Rotate the small palette once. The four views share the same column data.
    private static CityPiece.Layout[] load(String module) {
        if (!module.matches("(plains|desert|hideouts)/[a-z_]+")) throw new IllegalArgumentException("Unknown base module "+module);
        int side = size(module);
        String root = module.startsWith("hideouts/") ? "/data/drcity/" : "/data/drcity/bases/";
        var raw = CityPiece.Layout.load(root+module+".nbt", side, side);
        return Arrays.stream(Rotation.values()).map(turn -> {
            BlockState[] states = Arrays.stream(raw.states()).map(state -> state.rotate(turn)).toArray(BlockState[]::new);
            return new CityPiece.Layout(states, raw.columns(), raw.fade(), raw.height());
        }).toArray(CityPiece.Layout[]::new);
    }

    private int sourceIndex(int x, int z, int side) {
        return switch (turn) {
            case NONE -> z*side+x;
            case CLOCKWISE_90 -> (side-1-x)*side+z;
            case CLOCKWISE_180 -> (side-1-z)*side+side-1-x;
            case COUNTERCLOCKWISE_90 -> x*side+side-1-z;
        };
    }

    @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
            RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos origin) {
        var layout = CACHE.computeIfAbsent(module, BasePiece::load)[turn.ordinal()];
        boolean desert = module.startsWith("desert/") || module.equals("hideouts/desert");
        var sub = (desert ? Blocks.SANDSTONE : Blocks.DIRT).defaultBlockState();
        var natural = (desert ? Blocks.SAND : Blocks.GRASS_BLOCK).defaultBlockState();
        String role = module.substring(module.indexOf('/')+1);
        String table = switch (role) {
            case "barracks", "signals", "depot" -> role;
            case "roads" -> "gate";
            case "clinic" -> "aid";
            case "desert", "plains", "savanna" -> "hideout";
            default -> "salvage";
        };
        var loot = ResourceLocation.fromNamespaceAndPath("drcity", "chests/base/"+table);
        var pos = new BlockPos.MutableBlockPos();
        int x0 = boundingBox.minX(), z0 = boundingBox.minZ();
        for (int x=Math.max(x0,clip.minX()); x<=Math.min(boundingBox.maxX(),clip.maxX()); x++) {
            for (int z=Math.max(z0,clip.minZ()); z<=Math.min(boundingBox.maxZ(),clip.maxZ()); z++) {
                int index = sourceIndex(x-x0, z-z0, size(module));
                int fade = layout.fade()[index];
                if (fade >= 16) continue; // the seven lots are holes in the road template
                int old = level.getHeight(Heightmap.Types.WORLD_SURFACE,x,z)-1;
                int terrain = CityPiece.terrain(level,pos,x,z,old);
                int y = ground;
                if (fade > 0) {
                    double t = fade/16.0;
                    y += (int)Math.round((terrain-ground)*t*t*(3-2*t));
                    if (y == terrain || (y < terrain && !level.getFluidState(pos.set(x,terrain,z)).isEmpty())) continue;
                }
                int base = index*layout.height();
                int top = Byte.toUnsignedInt(layout.columns()[base]);
                CityPiece.writeColumn(level,pos,x,z,terrain,old,y,layout,base,top,fade,sub,natural);
                for (int h=1; h<layout.height(); h++) {
                    var block = layout.states()[Byte.toUnsignedInt(layout.columns()[base+h])];
                    if (block.is(Blocks.BARREL))
                        RandomizableContainerBlockEntity.setLootTable(level, random, pos.set(x,y+h,z), loot);
                    else if (block.is(Blocks.STRUCTURE_VOID))
                        HideoutStructure.guard(level, new BlockPos(x,y+h,z), h > 1, random);
                }
            }
        }
    }
}
