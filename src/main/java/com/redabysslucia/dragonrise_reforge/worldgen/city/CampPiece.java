package com.redabysslucia.dragonrise_reforge.worldgen.city;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class CampPiece extends StructurePiece {
    private static final int WIDTH=200, LENGTH=168;
    private static final Map<String,CityPiece.Layout> CACHE=new ConcurrentHashMap<>();
    private final String name;
    private final int ground;
    private final long town;

    CampPiece(CampPlanner.Plan plan, int x, int z) {
        super(CityModule.COMPOUND.get(),0,new BoundingBox(x-WIDTH/2,plan.ground()-24,z-LENGTH/2,
                x+WIDTH/2-1,plan.ground()+25,z+LENGTH/2-1));
        name=plan.layout();
        ground=plan.ground();
        town=plan.town().toLong();
    }

    CampPiece(CompoundTag tag) {
        super(CityModule.COMPOUND.get(),tag);
        name=tag.getString("Camp");
        ground=tag.getInt("Ground");
        town=tag.getLong("Town");
    }

    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("Camp",name);
        tag.putInt("Ground",ground);
        tag.putLong("Town",town);
    }

    private static CityPiece.Layout read(String name) {
        if (!name.matches("oasis|market|elms")) throw new IllegalArgumentException("Unknown camp "+name);
        return CityPiece.Layout.load("/data/drcity/camps/"+name+".nbt",WIDTH,LENGTH);
    }

    @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
            RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos origin) {
        var layout=CACHE.computeIfAbsent(name,CampPiece::read);
        boolean desert="oasis".equals(name);
        var sub=(desert?Blocks.SANDSTONE:Blocks.DIRT).defaultBlockState();
        var natural=(desert?Blocks.SAND:Blocks.GRASS_BLOCK).defaultBlockState();
        var pos=new BlockPos.MutableBlockPos();
        int x0=boundingBox.minX(),z0=boundingBox.minZ();
        for (int wx=Math.max(x0,clip.minX());wx<=Math.min(boundingBox.maxX(),clip.maxX());wx++)
            for (int wz=Math.max(z0,clip.minZ());wz<=Math.min(boundingBox.maxZ(),clip.maxZ());wz++) {
                int index=(wz-z0)*WIDTH+wx-x0;
                int fade=layout.fade()[index];
                if (fade>=16) continue;
                int old=level.getHeight(Heightmap.Types.WORLD_SURFACE,wx,wz)-1;
                int terrain=CityPiece.terrain(level,pos,wx,wz,old);
                int y=ground;
                if (fade>0) {
                    double t=fade/16.0;
                    y=(int)Math.round(ground+(terrain-ground)*t*t*(3-2*t));
                    if (y==terrain || (y<terrain && !level.getFluidState(pos.set(wx,terrain,wz)).isEmpty())) continue;
                }
                int base=index*layout.height();
                int top=Byte.toUnsignedInt(layout.columns()[base]);
                CityPiece.writeColumn(level,pos,wx,wz,terrain,old,y,layout,base,top,fade,sub,natural);
            }
    }
}
