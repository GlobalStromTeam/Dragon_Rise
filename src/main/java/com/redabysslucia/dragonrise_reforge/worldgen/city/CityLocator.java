package com.redabysslucia.dragonrise_reforge.worldgen.city;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraftforge.event.RegisterCommandsEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Check inexpensive structure candidates before asking the server for any chunks. */
public final class CityLocator {
    private static final List<String> IDS=List.of("oasis","elms","market");
    private static final List<String> BASES=List.of("base_plains","base_desert");
    private static final List<String> HIDEOUTS=List.of("hideout_plains","hideout_desert","hideout_savanna");
    private CityLocator() {}

    static void register(RegisterCommandsEvent event) {
        var find=Commands.literal("find").executes(c -> locate(c.getSource(),IDS));
        var camp=Commands.literal("camp").executes(c -> locateCamp(c.getSource(),IDS));
        var base=Commands.literal("base").executes(c -> locateBase(c.getSource(),BASES));
        var hideout=Commands.literal("hideout").executes(c -> locateHideout(c.getSource(),HIDEOUTS));
        for (String id:HIDEOUTS) {
            hideout.then(Commands.literal(id.substring("hideout_".length())).executes(c -> locateHideout(c.getSource(),List.of(id))));
        }
        for (String id:BASES) {
            base.then(Commands.literal(id.substring("base_".length())).executes(c -> locateBase(c.getSource(),List.of(id))));
        }
        for (String id:IDS) {
            find.then(Commands.literal(id).executes(c -> locate(c.getSource(),List.of(id))));
            camp.then(Commands.literal(id).executes(c -> locateCamp(c.getSource(),List.of(id))));
        }
        event.getDispatcher().register(Commands.literal("drcity").requires(s -> s.hasPermission(2)).then(find).then(camp).then(base).then(hideout));
    }

    public record Hit(String city,BlockPos position) {}

    public static Optional<Hit> search(ServerLevel level, BlockPos from, List<String> ids) {
        return search(level,from,ids,false);
    }

    public static Optional<Hit> searchCamp(ServerLevel level, BlockPos from, List<String> ids) {
        return search(level,from,ids,true);
    }

    private static Optional<Hit> search(ServerLevel level, BlockPos from, List<String> ids, boolean camp) {
        var registry=level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var source=level.getChunkSource();
        var state=source.getGeneratorState();
        var generator=source.getGenerator();
        var choices=new ArrayList<Holder<Structure>>();
        for (String id:ids) {
            var key=ResourceKey.create(Registries.STRUCTURE,ResourceLocation.fromNamespaceAndPath("drcity",id));
            registry.getHolder(key).filter(h -> h.value() instanceof CityStructure ||
                    (!camp && (h.value() instanceof BaseStructure || h.value() instanceof HideoutStructure))).ifPresent(choices::add);
        }
        if (choices.isEmpty()) return Optional.empty();
        // Each query uses one random-spread set. Respect frequency and the
        // village exclusion zone before sampling a single terrain height.
        var placements=state.getPlacementsForStructure(choices.get(0));
        ChunkPos center=new ChunkPos(from);
        Hit best=null;
        double distance=Double.MAX_VALUE;
        int reach=camp?1000:0;
        for (int ring=0;ring<=100;ring++) {
            for (var placement:placements) {
                if (!(placement instanceof RandomSpreadStructurePlacement grid)) continue;
                int spacing=grid.spacing();
                if (best!=null && (long)(ring-1)*spacing*16>Math.sqrt(distance)+reach) continue;
                for (int i=-ring;i<=ring;i++) for (int j=-ring;j<=ring;j++) {
                    if (Math.abs(i)!=ring && Math.abs(j)!=ring) continue;
                    ChunkPos p=grid.getPotentialStructureChunk(level.getSeed(),center.x+i*spacing,center.z+j*spacing);
                    BlockPos pos=p.getWorldPosition();
                    double dx=(double)pos.getX()-from.getX(), dz=(double)pos.getZ()-from.getZ();
                    double d=dx*dx+dz*dz;
                    if (Math.sqrt(d)>=Math.sqrt(distance)+reach || !level.getWorldBorder().isWithinBounds(pos)
                            || !grid.isStructureChunk(state,p.x,p.z)) continue;
                    for (var holder:choices) {
                        Structure city=holder.value();
                        var context=new Structure.GenerationContext(level.registryAccess(),generator,
                                generator.getBiomeSource(),source.randomState(),level.getStructureManager(),
                                level.getSeed(),p,level,city.biomes()::contains);
                        String id=holder.unwrapKey().orElseThrow().location().getPath();
                        BlockPos target=pos;
                        if (camp) {
                            if (!CityStructure.matchesCenter(context)) continue;
                            var plan=CampPlanner.forTown(context,p);
                            if (plan.isEmpty() || !id.equals(plan.get().layout())) continue;
                            var site=plan.get().site();
                            target=new BlockPos(site.getMiddleBlockX(),plan.get().ground()+1,site.getMiddleBlockZ());
                            if (!level.getWorldBorder().isWithinBounds(target)) continue;
                            double sx=(double)target.getX()-from.getX(), sz=(double)target.getZ()-from.getZ();
                            d=sx*sx+sz*sz;
                            if (d>=distance) break;
                        } else if (city.findValidGenerationPoint(context).isEmpty()) continue;
                        var chunk=source.getChunk(p.x,p.z,ChunkStatus.STRUCTURE_STARTS,true);
                        var start=chunk==null?null:chunk.getStartForStructure(city);
                        if (start==null || !start.isValid()) continue;
                        if (camp) {
                            var type=registry.get(ResourceLocation.fromNamespaceAndPath("drcity","camp_"+id));
                            var site=new ChunkPos(target);
                            var piece=source.getChunk(site.x,site.z,ChunkStatus.STRUCTURE_STARTS,true);
                            var placed=piece==null || type==null?null:piece.getStartForStructure(type);
                            if (placed==null || !placed.isValid()) continue;
                        }
                        best=new Hit(id,target);
                        distance=d;
                        break;
                    }
                }
            }
            if (best!=null && ring*16.0*placements.stream()
                    .filter(RandomSpreadStructurePlacement.class::isInstance)
                    .mapToInt(p -> ((RandomSpreadStructurePlacement)p).spacing()).min().orElse(0)>Math.sqrt(distance)+reach) break;
        }
        return Optional.ofNullable(best);
    }

    private static int locateHideout(CommandSourceStack source,List<String> ids) {
        var origin=BlockPos.containing(source.getPosition());
        var result=search(source.getServer().overworld(),origin,ids);
        if (result.isEmpty()) {
            source.sendFailure(Component.literal("搜索范围内未找到恐怖分子据点。请在主世界的新区块中查找。"));
            return 0;
        }
        var hit=result.get();
        String name=switch (hit.city()) {
            case "hideout_desert" -> "沙漠土堡";
            case "hideout_plains" -> "平原帐篷营地";
            default -> "草原哨站";
        };
        int x=hit.position().getX()+8, z=hit.position().getZ()+8;
        int distance=(int)Math.hypot(x-origin.getX(),z-origin.getZ());
        source.sendSuccess(() -> Component.literal(name+" · 主世界  [ "+x+" , ~ , "+z+" ]   距离 "+distance+" 格"),false);
        return 1;
    }

    private static int locateBase(CommandSourceStack source,List<String> ids) {
        var origin=BlockPos.containing(source.getPosition());
        var result=search(source.getServer().overworld(),origin,ids);
        if (result.isEmpty()) {
            source.sendFailure(Component.literal("搜索范围内未找到废弃军事基地。请在主世界的新区块中查找。"));
            return 0;
        }
        var hit=result.get();
        String title=hit.city().equals("base_desert") ? "沙漠" : "平原";
        int x=hit.position().getX()+8, z=hit.position().getZ()+8;
        int distance=(int)Math.hypot(x-origin.getX(),z-origin.getZ());
        source.sendSuccess(() -> Component.literal(title+"废弃军事基地 · 主世界  [ "+x+" , ~ , "+z+" ]   距离 "+distance+" 格"),false);
        return 1;
    }

    private static int locateCamp(CommandSourceStack source,List<String> ids) {
        var origin=BlockPos.containing(source.getPosition());
        var result=searchCamp(source.getServer().overworld(),origin,ids);
        if (result.isEmpty()) {
            source.sendFailure(Component.literal("搜索范围内未找到维和营地。请在主世界的新区块中查找。"));
            return 0;
        }
        var hit=result.get();
        String title=switch (hit.city()) {case "oasis" -> "中东沙漠"; case "elms" -> "欧洲平原"; default -> "非洲草原";};
        int x=hit.position().getX(), z=hit.position().getZ();
        int distance=(int)Math.hypot(x-origin.getX(),z-origin.getZ());
        source.sendSuccess(() -> Component.literal(title+"维和营地 · 主世界  [ "+x+" , ~ , "+z+" ]   距离 "+distance+" 格"),false);
        return 1;
    }

    private static int locate(CommandSourceStack source,List<String> ids) {
        ServerLevel level=source.getServer().overworld();
        var origin=BlockPos.containing(source.getPosition());
        var result=search(level,origin,ids);
        if (result.isEmpty()) {
            source.sendFailure(Component.literal("搜索范围内没有找到适合生成的新城。可用 /locate structure #drcity:towns 查找已有城镇。"));
            return 0;
        }
        Hit hit=result.get();
        String title=switch (hit.city()) {case "oasis" -> "枣井城"; case "elms" -> "榆钟城"; default -> "红土城";};
        int x=hit.position().getX(),z=hit.position().getZ();
        int blocks=(int)Math.hypot(x-origin.getX(),z-origin.getZ());
        source.sendSuccess(() -> Component.literal(title+" · 主世界  [ "+x+" , ~ , "+z+" ]   距离 "+blocks+" 格"),false);
        return 1;
    }
}
