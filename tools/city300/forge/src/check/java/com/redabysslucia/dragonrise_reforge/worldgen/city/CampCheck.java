package com.redabysslucia.dragonrise_reforge.worldgen.city;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;
import java.util.List;

public final class CampCheck {
    public static void verify(GameTestHelper h,String name,BlockPos town) {
        var level=h.getLevel();
        var reg=level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var source=level.getChunkSource();
        var gen=source.getGenerator();
        var city=reg.getHolderOrThrow(ResourceKey.create(Registries.STRUCTURE,new ResourceLocation("drcity",name)));
        var camp=reg.getHolderOrThrow(ResourceKey.create(Registries.STRUCTURE,new ResourceLocation("drcity","camp_"+name)));
        var townChunk=new ChunkPos(town);
        // Enter a candidate chunk first, cold, so worldgen must do the planning.
        source.getChunk(Math.floorDiv(townChunk.x,4)*4,Math.floorDiv(townChunk.z,4)*4+24,
                net.minecraft.world.level.chunk.ChunkStatus.STRUCTURE_STARTS,true);
        var context=new Structure.GenerationContext(level.registryAccess(),gen,gen.getBiomeSource(),
                source.randomState(),level.getStructureManager(),level.getSeed(),townChunk,level,city.value().biomes()::contains);
        long begin=System.nanoTime();
        var planned=CampPlanner.forTown(context,townChunk);
        System.out.println("CAMP_PLAN "+name+" "+planned+" "+(System.nanoTime()-begin)/1000000+"ms");
        h.assertTrue(planned.isPresent() && planned.get().layout().equals(name),"No paired camp "+name);
        var p=planned.orElseThrow();
        var site=p.site();
        var villages=level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).getHolderOrThrow(
                ResourceKey.create(Registries.STRUCTURE_SET,new ResourceLocation("minecraft","villages")));
        h.assertTrue(!source.getGeneratorState().hasStructureChunkInRange(villages,site.x,site.z,6),"Village too close");
        int ground=p.ground();
        var center=new BlockPos(site.getMiddleBlockX(),ground+1,site.getMiddleBlockZ());
        double distance=Math.hypot(center.getX()-town.getX()-8,center.getZ()-town.getZ());
        h.assertTrue(distance<=1000,"Camp too far");
        // Visit the camp before generating its parent city. No /place, structure
        // injection or forced start is used anywhere in this test.
        var start=level.getChunkAt(center).getStartForStructure(camp.value());
        h.assertTrue(start!=null && start.isValid(),"Missing natural camp "+name);
        var box=start.getPieces().get(0).getBoundingBox();
        h.assertTrue(box.getXSpan()==200 && box.getZSpan()==168,"Wrong camp size");
        h.assertTrue(camp.value().biomes().contains(level.getBiome(center)),"Invalid biome "+level.getBiome(center));
        int x=box.minX()+16,z=box.minZ()+16;
        System.out.println("CAMP_BOUNDS "+name+" "+x+" "+z+" "+ground+" "+town.getX()+" "+town.getZ()+" "+distance+" "+level.getBiome(center).unwrapKey().orElseThrow().location());
        var parent=source.getChunk(townChunk.x,townChunk.z,net.minecraft.world.level.chunk.ChunkStatus.STRUCTURE_STARTS,true)
                .getStartForStructure(city.value());
        h.assertTrue(parent!=null && parent.isValid(),"Missing town "+name);
        h.assertTrue(!parent.getBoundingBox().intersects(box),"Camp intersects city");
        for (int i=-16;i<184;i+=32) for (int j=-16;j<152;j+=32)
            level.getChunk((x+i)>>4,(z+j)>>4);
        var hit=CityLocator.searchCamp(level,town,List.of(name));
        h.assertTrue(hit.isPresent() && hit.get().position().equals(center),"City command disagrees "+hit);
        var vanilla=gen.findNearestMapStructure(level,HolderSet.direct(camp),center,1,false);
        h.assertTrue(vanilla!=null && new ChunkPos(vanilla.getFirst()).equals(site),"Vanilla locate failed");
        var server=level.getServer();
        var stack=server.createCommandSourceStack().withPosition(Vec3.atCenterOf(town));
        h.assertTrue(server.getCommands().performPrefixedCommand(stack,"drcity find "+name)>0,"Missing city command");
        int ok=server.getCommands().performPrefixedCommand(stack,"drcity camp "+name);
        h.assertTrue(ok>0,"Missing camp command");
        h.assertTrue(server.getCommands().performPrefixedCommand(stack,"function drcity:camp")>0,"Missing alias");
        System.out.println("CAMP_VERIFIED "+name+" "+center+" "+(System.nanoTime()-begin)/1000000+"ms");
    }
}
