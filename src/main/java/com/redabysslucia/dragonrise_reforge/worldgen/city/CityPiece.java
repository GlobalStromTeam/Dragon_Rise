package com.redabysslucia.dragonrise_reforge.worldgen.city;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class CityPiece extends StructurePiece {
    private static final int WIDTH = 300, LENGTH = 256, FLAGS = 2 | 16 | 32;
    private static final Map<String, Layout> CACHE = new ConcurrentHashMap<>();
    private final String name;
    private final int[] levels;
    private final int[] approaches;

    CityPiece(String name, int x, int z, int[] levels, int[] approaches) {
        super(CityModule.DISTRICTS.get(), 0,
                new BoundingBox(x, Arrays.stream(levels).min().orElseThrow()-24, z,
                        x+WIDTH-1, Arrays.stream(levels).max().orElseThrow()+43, z+LENGTH-1));
        this.name = name;
        this.levels = levels;
        this.approaches = approaches;
    }

    CityPiece(CompoundTag tag) {
        super(CityModule.DISTRICTS.get(), tag);
        name = tag.getString("City");
        levels = tag.getIntArray("Streets");
        int[] saved = tag.getIntArray("Approaches");
        approaches = saved.length==4 ? saved : new int[]{20,20,20,20};
        if (levels.length != 20) throw new IllegalArgumentException("Invalid district elevations");
    }

    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("City", name);
        tag.putIntArray("Streets", levels);
        tag.putIntArray("Approaches", approaches);
    }

    // The only occupied columns beyond the lots are the four rural roads.
    // Shorten the whole road before its first wet cross-section, including
    // the shoulders, so a gravel stub cannot reappear across the inlet.
    static int[] dryApproaches(String name, java.util.function.BiPredicate<Integer,Integer> wet) {
        Layout city=CACHE.computeIfAbsent(name,Layout::read);
        int[] end={20,20,20,20};
        for (int side=0;side<4;side++) {
            scan: for (int d=1;d<=18;d++) {
                for (int k=0;k<(side<2?LENGTH:WIDTH);k++) {
                    int x=side==0?21-d:side==1?277+d:k;
                    int z=side==2?23-d:side==3?232+d:k;
                    if (city.fade[z*WIDTH+x]>(d==1?0:1)) continue;
                    if (wet.test(x,z)) {
                        end[side]=Math.max(0,d-4);
                        break scan;
                    }
                }
            }
        }
        return end;
    }

    record Layout(BlockState[] states, byte[] columns, byte[] fade, int height) {
        static Layout read(String name) {
            if (!name.matches("(oasis|elms|market)(_[123])?")) throw new IllegalArgumentException("Unknown city " + name);
            return load("/data/drcity/layouts/" + name + ".nbt", WIDTH, LENGTH);
        }
        static Layout load(String path, int width, int length) {
            try (InputStream in = CityPiece.class.getResourceAsStream(path)) {
                if (in == null) throw new IOException("Missing layout " + path);
                CompoundTag root = NbtIo.readCompressed(in);
                ListTag entries = root.getList("Palette", Tag.TAG_COMPOUND);
                BlockState[] states = new BlockState[entries.size()];
                for (int i=0;i<states.length;i++)
                    states[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), entries.getCompound(i));
                int height = root.getInt("Height");
                byte[] columns = root.getByteArray("Columns");
                byte[] fade = root.getByteArray("Fade");
                if (height < 1 || height > 44 || states.length == 0 || states.length > 256
                        || !states[0].isAir() || columns.length != width*length*height
                        || fade.length != width*length)
                    throw new IOException("Invalid layout " + path);
                return new Layout(states, columns, fade, height);
            } catch (IOException e) {throw new IllegalStateException(e);}
        }
    }

    private static double district(int pos, int offset, int stride, int last) {
        if (pos <= offset) return 0;
        int local = pos-offset, i = local/stride;
        if (i >= last) return last;
        return i + Math.max(0, local%stride-44)/(double)(stride-44);
    }

    private int street(int x, int z) {
        double dx = district(x,21,53,4), dz = district(z,23,55,3);
        int col = Math.min(3,(int)dx), row = Math.min(2,(int)dz), i=row*5+col;
        double u = dx-col, v = dz-row;
        return (int)Math.round((1-v)*((1-u)*levels[i]+u*levels[i+1])
                + v*((1-u)*levels[i+5]+u*levels[i+6]));
    }

    private static int groundAt(WorldGenLevel world, Heightmap.Types surface, int x, int z) {
        int y = world.getHeight(surface, x, z) - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        while (y > world.getMinBuildHeight() + 1) {
            BlockState b = world.getBlockState(p.set(x, y, z));
            if (!b.getFluidState().isEmpty() || (b.blocksMotion() &&
                    !b.is(net.minecraft.tags.BlockTags.LOGS) && !b.is(net.minecraft.tags.BlockTags.LEAVES))) break;
            y--;
        }
        return y;
    }

    private int grade(WorldGenLevel world, Heightmap.Types map, int x, int z, int yard) {
        int dx=Math.max(21-x, x-277), dz=Math.max(23-z,z-232);
        int outX=boundingBox.minX()+(x<21?1:297), outZ=boundingBox.minZ()+(z<23?3:252);
        int distance=Math.max(dx,dz);
        if (distance<=4) return yard;
        // Sample the untouched perimeter rather than the current column, which might be
        // a cave, an embankment or already modified by an adjoining chunk.
        int sx=dx==distance?outX:boundingBox.minX()+x;
        int sz=dz==distance?outZ:boundingBox.minZ()+z;
        int edge=groundAt(world,map,sx,sz);
        if (distance==19) return edge;
        // Keep narrow gullies from running all the way up the slope. At the outer
        // row the slope meets the actual bank, including banks higher than 15 blocks.
        double t=(distance-4)/15.0;
        int stepX=dx>=dz?0:1, stepZ=dx>=dz?1:0;
        int a=groundAt(world,map,sx-stepX,sz-stepZ);
        int b=groundAt(world,map,sx+stepX,sz+stepZ);
        int median=Math.max(Math.min(a,b),Math.min(Math.max(a,b),edge));
        double target=median+(edge-median)*t*t;
        if (dx>4 && dz>4 && Math.abs(dx-dz)<4) {
            double f=(4-Math.abs(dx-dz))*.125;
            target+=(groundAt(world,map,outX,outZ)-target)*f*(1-t);
        }
        return (int)Math.round(yard+(target-yard)*t);
    }

    @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
            RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos origin) {
        int x0=boundingBox.minX(), z0=boundingBox.minZ();
        int firstX=Math.max(x0,clip.minX()), lastX=Math.min(x0+WIDTH-1,clip.maxX());
        int firstZ=Math.max(z0,clip.minZ()), lastZ=Math.min(z0+LENGTH-1,clip.maxZ());
        // Vanilla tracks starts up to eight chunks away. Only the two narrow verge strips
        // extend past that range. They are assigned to the immediately adjacent writable chunk.
        if (clip.maxX()<x0+14 || clip.minX()>x0+WIDTH-15) return;
        if (firstX==x0+14) firstX=x0;
        if (lastX==x0+WIDTH-15) lastX=x0+WIDTH-1;
        Layout city=CACHE.computeIfAbsent(name, Layout::read);
        BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();
        boolean desert=name.startsWith("oasis");
        BlockState sub=desert?Blocks.SANDSTONE.defaultBlockState():Blocks.DIRT.defaultBlockState();
        BlockState natural=desert?Blocks.SAND.defaultBlockState():Blocks.GRASS_BLOCK.defaultBlockState();
        // Trees and other features update the live surface, not the earlier noise map.
        Heightmap.Types surface=Heightmap.Types.WORLD_SURFACE;
        for (int wx=firstX;wx<=lastX;wx++) for (int wz=firstZ;wz<=lastZ;wz++) {
            int x=wx-x0, z=wz-z0;
            int distance=Math.max(Math.max(21-x,x-277),Math.max(23-z,z-232));
            int fade=city.fade[z*WIDTH+x];
            if (distance>=20 || fade>=16) continue;
            int side=distance==21-x?0:distance==x-277?1:distance==23-z?2:3;
            int limit=approaches[side];
            boolean cut=distance>limit && fade==0;
            if (cut) fade=Math.min(16,distance-limit);
            double blend=0;
            if (fade>0) {
                double width=13.5+1.5*Math.sin(wx*.127+wz*.057)+Math.cos(wz*.163-wx*.041);
                if (fade>=width) continue;
                blend=fade/width;
                blend*=blend*(3-2*blend);
            }
            int old=level.getHeight(surface,wx,wz)-1;
            int terrain=terrain(level,pos,wx,wz,old);
            int yard=street(x,z);
            int y=grade(level,surface,x,z,yard);
            if (blend>0) y=(int)Math.round(y+(terrain-y)*blend);
            // Grade down to a pond rather than leaving a vertical drop at the
            // first wet column. Never dig into the bank below the waterline.
            if ((fade>0 || distance>0) && y<=terrain && !level.getFluidState(pos.set(wx,terrain,wz)).isEmpty()) continue;
            int base=(z*WIDTH+x)*city.height;
            int surfaceId=cut?0:Byte.toUnsignedInt(city.columns[base]);
            if (fade>0 && y==terrain) continue;
            writeColumn(level,pos,wx,wz,terrain,old,y,city,base,surfaceId,fade,sub,natural);
        }
    }

    static int terrain(WorldGenLevel level, BlockPos.MutableBlockPos pos, int wx, int wz, int old) {
        int terrain=old;
        while (terrain>level.getMinBuildHeight()+1) {
            BlockState b=level.getBlockState(pos.set(wx,terrain,wz));
            if (!b.isAir() && (!b.getFluidState().isEmpty() || (b.blocksMotion()
                    && !b.is(net.minecraft.tags.BlockTags.LOGS) && !b.is(net.minecraft.tags.BlockTags.LEAVES)))) break;
            terrain--;
        }
        return terrain;
    }

    static void writeColumn(WorldGenLevel level, BlockPos.MutableBlockPos pos, int wx, int wz, int terrain,
            int old, int y, Layout city, int base, int surfaceId, int fade, BlockState sub, BlockState natural) {
        if (terrain<=level.getMinBuildHeight()+1 || y<level.getMinBuildHeight()+3 || y>=level.getMaxBuildHeight()-city.height) return;
        // Anchor raised streets into the actual ground. Do not carve a blanket air box around town.
        int floor=Math.min(y-3,terrain);
        while (floor>level.getMinBuildHeight()+1 && !level.getBlockState(pos.set(wx,floor,wz)).isSolid()
                && floor>terrain-32) floor--;
        for (int h=floor;h<y;h++) {
            level.setBlock(pos.set(wx,h,wz),h<y-2?Blocks.STONE.defaultBlockState():sub,FLAGS);
        }
        level.setBlock(pos.set(wx,y,wz),surfaceId==0?natural:city.states[surfaceId],FLAGS);
        for (int h=1;h<city.height || y+h<=old;h++) {
            int index=h<city.height?Byte.toUnsignedInt(city.columns[base+h]):0;
            if (index!=0 || y+h<=old || (fade==0 && !level.isEmptyBlock(pos.set(wx,y+h,wz))))
                level.setBlock(pos.set(wx,y+h,wz),city.states[index],FLAGS);
        }
    }
}
