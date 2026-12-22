package com.redabysslucia.drcity;

import com.redabysslucia.dragonrise_reforge.worldgen.city.CityLocator;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.*;

// This fixture runs in either the Dragon Rise mod or the standalone city mod.
@Mod.EventBusSubscriber
@GameTestHolder("drcity")
@PrefixGameTestTemplate(false)
public class WorldCheck {
    @SubscribeEvent public static void useRealTerrain(ServerAboutToStartEvent event) throws Exception {
        var server=event.getServer();
        if (!(server instanceof GameTestServer)) return;
        var f=PrimaryLevelData.class.getDeclaredField("worldOptions");
        f.setAccessible(true);
        f.set(server.getWorldData(),new WorldOptions(0L,true,false));
        var access=server.registryAccess();
        access.registryOrThrow(Registries.LEVEL_STEM).getHolderOrThrow(LevelStem.OVERWORLD)
              .bindValue(WorldPresets.getNormalOverworld(access));
        System.out.println("CITY_NORMAL_TERRAIN");
    }
    @GameTest(template="probe",timeoutTicks=20000)
    public static void abandonedBases(GameTestHelper h) {
        var level = h.getLevel();
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var generator = level.getChunkSource().getGenerator();
        var context = net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext.fromLevel(level);
        for (var style : new String[]{"plains","desert"}) {
            var key = net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE,
                    new ResourceLocation("drcity","base_"+style));
            var holder = registry.getHolderOrThrow(key);
            BlockPos from = style.equals("plains") ? new BlockPos(36096,80,7744) : new BlockPos(10480,80,-44448);
            var planned = CityLocator.search(level,from,java.util.List.of("base_"+style));
            System.out.println("BASE_PLAN "+style+" "+planned);
            h.assertTrue(planned.isPresent(),"No natural base in "+style);
            var hit = generator.findNearestMapStructure(level,HolderSet.direct(holder),planned.get().position(),1,false);
            h.assertTrue(hit!=null && hit.getFirst().equals(planned.get().position()),"Base locator mismatch "+style);
            var start = level.getChunkAt(hit.getFirst()).getStartForStructure(holder.value());
            h.assertTrue(start!=null && start.getPieces().size()==8,"Missing base modules "+style);
            var box = start.getBoundingBox();
            h.assertTrue(box.getXSpan()==216 && box.getZSpan()==216,"Wrong base bounds");
            int ground = start.getPieces().get(0).createTag(context).getInt("Ground");
            var center = new BlockPos(box.minX()+108,ground+1,box.minZ()+108);
            var commands = level.getServer().getCommands();
            var source = level.getServer().createCommandSourceStack().withPosition(net.minecraft.world.phys.Vec3.atCenterOf(center));
            h.assertTrue(commands.performPrefixedCommand(source,"drcity base "+style)>0,"Missing base command");
            h.assertTrue(holder.value().biomes().contains(level.getBiome(center)),"Wrong base biome");
            System.out.println("BASE_FOUND "+style+" "+center+" "+level.getBiome(center).unwrapKey().orElseThrow().location());
            var roles = new java.util.HashSet<String>();
            for (var piece : start.getPieces()) {
                var tag = piece.createTag(context);
                String module = tag.getString("Module");
                h.assertTrue(module.startsWith(style+"/") && roles.add(module),"Wrong or duplicate module "+module);
                var restored = piece.getType().load(context,tag);
                h.assertTrue(restored.createTag(context).equals(tag),"Piece round trip failed "+module);
                System.out.println("BASE_MODULE "+module+" "+tag.getString("Turn")+" "+piece.getBoundingBox());
            }
            var records = new java.util.HashSet<String>();
            int count = 0;
            for (int x=box.minX()>>4; x<=box.maxX()>>4; x++) for (int z=box.minZ()>>4; z<=box.maxZ()>>4; z++) {
                for (var e : level.getChunk(x,z).getBlockEntities().values()) {
                    if (!(e instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity barrel)
                            || !box.isInside(e.getBlockPos())) continue;
                    var loot = barrel.saveWithoutMetadata().getString("LootTable");
                    if (!loot.startsWith("drcity:chests/base/")) continue;
                    count++;
                    barrel.unpackLootTable(null);
                    h.assertTrue(!barrel.isEmpty(),"Empty base cache "+loot);
                    for (int i=0; i<barrel.getContainerSize(); i++) {
                        var stack = barrel.getItem(i);
                        if (stack.hasTag() && stack.getTag().contains("DrcityRecord")) {
                            String id = stack.getTag().getString("DrcityRecord");
                            records.add(id);
                            if (Boolean.getBoolean("drcity.checkIntegrated")) {
                                var progress = level.getServer().getAdvancements();
                                var task = progress.getAdvancement(new ResourceLocation("dragonrise_reforge","evacuation_records"));
                                var trigger = task.getCriteria().get(id).getTrigger();
                                var inventory = h.makeMockPlayer().getInventory();
                                h.assertTrue(trigger instanceof net.minecraft.advancements.critereon.InventoryChangeTrigger.TriggerInstance test
                                        && test.matches(inventory,stack,0,0,1),"Wrong task item "+id);
                            }
                            System.out.println("BASE_RECORD "+style+" "+loot+" "+barrel.getBlockPos());
                        }
                    }
                }
            }
            h.assertTrue(count==8 && records.equals(java.util.Set.of("roster","signal","manifest")),
                    "Missing caches or records "+style+" "+count+" "+records);
            System.out.println("BASE_VERIFIED "+style+" "+count+" "+records);
        }
        h.succeed();
    }

    @GameTest(template="probe",timeoutTicks=20000)
    public static void cities(GameTestHelper h){
        ServerLevel level=h.getLevel();
        if (Boolean.getBoolean("drcity.checkIntegrated")) {
            var mods=net.minecraftforge.fml.ModList.get();
            h.assertTrue(mods.isLoaded("dragonrise_reforge") && !mods.isLoaded("drcity"),
                    "Expected Dragon Rise without the standalone city mod");
            h.assertTrue(level.getSeed()==0L, "Expected seed 0");
            System.out.println("CITY_DRAGON_RISE_ONLY");
        }
        var server=level.getServer();
        var reg=server.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var gen=level.getChunkSource().getGenerator();
        System.out.println("CITY_TEST_SOURCE "+gen+" "+level.getSeed()+" "+server.getWorldData().worldGenOptions());
        for (String name:new String[]{"elms","oasis","market"}) {
            var holder=reg.getHolderOrThrow(net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE,new ResourceLocation("drcity",name)));
            System.out.println("CITY_PROBE "+name+" "+holder.value().biomes()+" "+level.getChunkSource().getGeneratorState().getPlacementsForStructure(holder));
            String fixture=Boolean.getBoolean("drcity.checkCamps") ? switch(name) {
                case "elms" -> "36096,7744";
                case "oasis" -> "10480,-44448";
                default -> "-20320,31024";
            } : "0,0";
            String[] origin=System.getProperty("drcity.start."+name,fixture).split(",");
            var originPos=new BlockPos(Integer.parseInt(origin[0]),0,Integer.parseInt(origin[1]));
            if (Boolean.getBoolean("drcity.checkCamps")) {
                com.redabysslucia.dragonrise_reforge.worldgen.city.CampCheck.verify(h,name,originPos);
                continue;
            }
            long begin=System.nanoTime();
            var hit=CityLocator.search(level,originPos,java.util.List.of(name));
            System.out.println("CITY_QUERY "+name+" "+hit+" "+(System.nanoTime()-begin)/1000000+"ms");
            h.assertTrue(hit.isPresent(),"No dry site: "+name);
            var found=gen.findNearestMapStructure(level,HolderSet.direct(holder),hit.get().position(),1,false);
            h.assertTrue(found!=null,"No valid site: "+name);
            var pos=found.getFirst();
            h.assertTrue(pos.equals(hit.get().position()),"Locator disagrees with vanilla: "+name);
            System.out.println("CITY_FOUND "+name+" "+pos);
            var start=level.getChunkAt(pos).getStartForStructure(holder.value());
            h.assertTrue(start!=null && start.isValid(),"Missing start "+name);
            var region=start.getPieces().get(0).getBoundingBox();
            int x=region.minX(), z=region.minZ();
            System.out.println("CITY_BOUNDS "+name+" "+x+" "+z+" "+region.getXSpan()+" "+region.getZSpan());
            h.assertTrue(region.getXSpan()==300 && region.getZSpan()==256,"Wrong area");
            for (int dx:new int[]{15,63,111,159,207,255,284}) for (int dz:new int[]{1,49,97,145,193,241,254}) {
                level.getChunk((x+dx)>>4,(z+dz)>>4);
            }
            int good=0;
            for (int dx:new int[]{69,122,175,228}) for (int dz:new int[]{72,127,182}){
                boolean street=false;
                for(int y=region.minY();y<=region.maxY();y++){
                    if(level.getBlockState(new BlockPos(x+dx,y,z+dz)).is(net.minecraft.world.level.block.Blocks.GRAY_CONCRETE)) street=true;
                }
                if (street)good++;
            }
            System.out.println("CITY_INTERSECTIONS "+name+" "+good+"/12");
            h.assertTrue(good==12,"Missing roads "+name);
        }
        if (Boolean.getBoolean("drcity.checkCamps")) {
            System.out.println("CAMP_CHECK_DONE");
            h.succeed();
            return;
        }
        int success=server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"function drcity:find");
        h.assertTrue(success>0,"Missing locator");
        System.out.println("CITY_CHECK_DONE");
        h.succeed();
    }
}
