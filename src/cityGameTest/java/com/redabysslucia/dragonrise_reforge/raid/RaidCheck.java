package com.redabysslucia.dragonrise_reforge.raid;

import com.atsuishio.superbwarfare.init.ModDamageTypes;
import com.mojang.authlib.GameProfile;
import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import com.redabysslucia.dragonrise_reforge.worldgen.city.CityLocator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@GameTestHolder("drcity")
@PrefixGameTestTemplate(false)
public class RaidCheck {
    private record Site(String style, BoundingBox box, int guards) {}

    @GameTest(template="probe",timeoutTicks=20000)
    public static void hideoutsAndVillageRaids(GameTestHelper h) {
        var level = h.getLevel();
        var rules = level.getGameRules();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(true,level.getServer());
        rules.getRule(GameRules.RULE_DISABLE_RAIDS).set(false,level.getServer());
        System.out.println("RAID_TEST_BEGIN");
        checkRaids(h);
        var sites = new ArrayList<Site>();
        for (var style : List.of("plains", "desert", "savanna")) {
            var from = switch (style) {
                case "plains" -> new BlockPos(36096,80,7744);
                case "desert" -> new BlockPos(10480,80,-44448);
                default -> new BlockPos(-20320,80,31024);
            };
            String id = "hideout_"+style;
            var hit = CityLocator.search(level, from, List.of(id)).orElseThrow();
            var type = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(new ResourceLocation("drcity",id));
            var start = level.getChunkAt(hit.position()).getStartForStructure(type);
            h.assertTrue(start != null && start.isValid() && start.getPieces().size()==1, "missing "+style);
            var box = start.getBoundingBox();
            h.assertTrue(box.getXSpan()==48 && box.getZSpan()==48, "wrong layout size");
            for (int x=box.minX()>>4; x<=box.maxX()>>4; x++) {
                for (int z=box.minZ()>>4; z<=box.maxZ()>>4; z++) {
                    level.setChunkForced(x,z,true);
                    level.getChunk(x,z);
                }
            }
            int barrels=0;
            for (var p : BlockPos.betweenClosed(box.minX(),box.minY()+24,box.minZ(),box.maxX(),box.minY()+42,box.maxZ())) {
                var state=level.getBlockState(p);
                h.assertFalse(state.is(Blocks.STRUCTURE_VOID), "unconsumed guard marker");
                if (state.is(Blocks.BARREL)) {
                    barrels++;
                    var chest=(BarrelBlockEntity)level.getBlockEntity(p);
                    h.assertTrue("drcity:chests/base/hideout".equals(chest.saveWithoutMetadata().getString("LootTable")),"loot table");
                    chest.unpackLootTable(null);
                    h.assertFalse(chest.isEmpty(),"empty supplies");
                }
            }
            h.assertTrue(barrels==(style.equals("plains")?3:2),"missing barrels "+style);
            var commands = level.getServer().getCommands();
            var source = level.getServer().createCommandSourceStack().withPosition(hit.position().getCenter());
            h.assertTrue(commands.performPrefixedCommand(source,"drcity hideout "+style)>0,"missing locator");
            sites.add(new Site(style, box, style.equals("plains") ? 3 : style.equals("desert") ? 5 : 4));
            System.out.println("HIDEOUT_FOUND "+style+" "+box.getCenter()+" barrels="+barrels);
        }
        // Structure blocks can be ready before the entity sections of the forced chunks.
        h.succeedWhen(() -> {
            for (var site:sites) {
                for (int x=site.box.minX()>>4; x<=site.box.maxX()>>4; x++) {
                    for (int z=site.box.minZ()>>4; z<=site.box.maxZ()>>4; z++) {
                        h.assertTrue(level.areEntitiesLoaded(ChunkPos.asLong(x,z)),"loading guards "+site.style);
                    }
                }
            }
            for (var site:sites) {
                var guards = level.getEntitiesOfClass(TerroristEntity.class,AABB.of(site.box).inflate(6),
                        TerroristEntity::isPersistenceRequired);
                h.assertTrue(guards.size()==site.guards,"garrison "+site.style+" "+guards.size());
                h.assertTrue(guards.stream().filter(g -> g.role==TerroristEntity.Role.SNIPER).count()==1,"lookout");
            }
            for (var site:sites) System.out.println("HIDEOUT_GUARDS "+site.style+" "+site.guards);
        });
    }

    private static void load(ServerLevel level, BlockPos center) {
        int x=center.getX()>>4,z=center.getZ()>>4;
        for (int i=-3;i<=3;i++) for(int j=-3;j<=3;j++) level.getChunk(x+i,z+j);
    }

    private static void checkRaids(GameTestHelper h) {
        var level=h.getLevel();
        var data=VillageRaids.get(level);
        var player=new ServerPlayer(level.getServer(),level,new GameProfile(UUID.randomUUID(),"RaidTest"));
        new ServerGamePacketListenerImpl(level.getServer(),new Connection(PacketFlow.SERVERBOUND),player);
        var origin=h.absolutePos(new BlockPos(2,3,2));
        player.setPos(origin.getCenter());
        level.addNewPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        var omen=VillageRaids.OMEN.get();
        long time=level.getGameTime();
        try {
            var hostile = ModEntities.TERRORIST.get().create(level);
            hostile.setPos(origin.getCenter());
            level.addFreshEntity(hostile);
            hostile.hurt(level.damageSources().generic(),1000);
            h.assertFalse(player.hasEffect(omen),"uncredited death");
            int tier=0;
            for (var role:ModEntities.TERRORISTS) {
                var target=role.get().create(level);
                target.setPos(origin.getCenter());
                level.addFreshEntity(target);
                target.hurt(level.damageSources().playerAttack(player),1000);
                h.assertTrue(player.hasEffect(omen) && player.getEffect(omen).getAmplifier()==Math.min(tier++,2),
                        "missing omen "+role.getId());
            }
            h.assertFalse(player.hasEffect(MobEffects.BAD_OMEN),"vanilla omen");
            player.curePotionEffects(net.minecraft.world.item.Items.MILK_BUCKET.getDefaultInstance());
            h.assertFalse(player.hasEffect(omen),"milk");
            System.out.println("RAID_OMEN_VERIFIED");
            player.setGameMode(GameType.CREATIVE);
            var guard=ModEntities.TERRORIST_SNIPER.get().create(level);
            guard.setPos(origin.getCenter());
            level.addFreshEntity(guard);
            guard.hurt(ModDamageTypes.causeGunFireHeadshotAbsoluteDamage(
                    level.registryAccess(),new Arrow(level,player),player),1000);
            h.assertTrue(player.isCreative() && !guard.isAlive(),"creative shot did not kill guard");
            h.assertTrue(player.hasEffect(omen) && player.getEffect(omen).getAmplifier()==0
                    && player.getEffect(omen).getDuration()==24000,"creative gun kill missing terror omen");
            System.out.println("RAID_CREATIVE_OMEN_VERIFIED");
            var village=level.findNearestMapStructure(StructureTags.VILLAGE,BlockPos.ZERO,80,false);
            h.assertTrue(village!=null,"village");
            load(level,village);
            var start=level.getChunkAt(village).getAllStarts().values().stream()
                    .filter(s -> s.isValid() && level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                            .wrapAsHolder(s.getStructure()).is(StructureTags.VILLAGE)).findFirst().orElseThrow();
            var pos=start.getPieces().get(0).getBoundingBox().getCenter();
            load(level,pos);
            var civilian=EntityType.VILLAGER.create(level);
            civilian.setPos(pos.getCenter());
            level.addFreshEntity(civilian);
            player.setPos(pos.getCenter());
            player.setGameMode(GameType.SPECTATOR);
            data.tick(level,time);
            h.assertTrue(data.active.isEmpty() && player.hasEffect(omen),"spectator started raid");
            player.setGameMode(GameType.CREATIVE);
            level.getGameRules().getRule(GameRules.RULE_DISABLE_RAIDS).set(true,level.getServer());
            data.tick(level,time);
            h.assertTrue(data.active.isEmpty() && player.hasEffect(omen),"disabled raid");
            level.getGameRules().getRule(GameRules.RULE_DISABLE_RAIDS).set(false,level.getServer());
            data.tick(level,time);
            h.assertTrue(data.active.size()==1 && !player.hasEffect(omen),"creative village trigger at "+pos);
            System.out.println("RAID_CREATIVE_TRIGGER_VERIFIED");
            player.setGameMode(GameType.SURVIVAL);
            var raid=data.active.values().iterator().next();
            h.assertTrue(raid.attackers.isEmpty() && raid.residents.contains(civilian.getUUID()),"warning and targets");
            data.tick(level,time+=300);
            h.assertTrue(raid.wave==1 && raid.attackers.size()==3,"first wave "+raid.attackers.size());
            var restored=VillageRaids.load(data.save(new CompoundTag())).active.get(raid.id);
            h.assertTrue(restored.attackers.equals(raid.attackers) && restored.residents.equals(raid.residents)
                    && restored.wave==raid.wave,"raid persistence");
            // Isolate the line of sight above the roofs. Leave the player on the street
            // so we exercise target acquisition, without assigning a target by hand.
            var scout=(TerroristEntity)level.getEntity(raid.attackers.iterator().next());
            var sight=pos.above(20).getCenter();
            civilian.setPos(sight);
            scout.setPos(sight.add(4,0,0));
            for (int i=1;i<=4 && scout.getTarget()==null;i++) {
                scout.tickCount=i;
                scout.tick();
            }
            h.assertTrue(scout.getTarget()==civilian,"raider did not acquire a visible civilian");
            System.out.println("RAID_TARGET_VERIFIED");
            civilian.setPos(pos.getCenter());
            for (int wave=1;wave<=2;wave++) {
                h.assertTrue(raid.wave==wave && raid.attackers.size()==wave+2,"wave "+wave);
                for (var id:List.copyOf(raid.attackers)) {
                    var attacker=(TerroristEntity)level.getEntity(id);
                    h.assertTrue(VillageRaids.attacksResident(attacker,civilian)
                            && !VillageRaids.attacksResident(hostile,civilian),"villager targeting");
                    attacker.hurt(level.damageSources().playerAttack(player),1000);
                }
                h.assertTrue(raid.attackers.isEmpty() && !player.hasEffect(omen),"recursive omen");
                data.tick(level,time+=20);
                if (wave==1) data.tick(level,time+=200);
            }
            h.assertTrue(data.active.isEmpty() && player.hasEffect(MobEffects.HERO_OF_THE_VILLAGE)
                    && civilian.isAlive(),"victory");
            var patrol=ModEntities.TERRORIST.get().create(level);
            patrol.setPos(pos.getCenter());
            level.addFreshEntity(patrol);
            patrol.hurt(level.damageSources().arrow(new Arrow(level,player),player),1000);
            h.assertTrue(player.hasEffect(omen),"survival projectile kill missing terror omen");
            data.tick(level,time+=20);
            h.assertTrue(data.active.isEmpty() && player.hasEffect(omen),"cooldown");
            System.out.println("RAID_VILLAGE_VERIFIED "+pos);
            var town=new BlockPos(36096,80,7744);
            load(level,town);
            var road=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,town);
            player.setPos(road.getCenter());
            data.tick(level,time+=20);
            h.assertTrue(data.active.size()==1 && !player.hasEffect(omen),"town trigger "+road);
            var townRaid=data.active.values().iterator().next();
            h.assertTrue(!townRaid.residents.isEmpty(),"uninhabited town");
            data.tick(level,time+=300);
            var ids=List.copyOf(townRaid.attackers);
            h.assertFalse(ids.isEmpty(),"town wave");
            for (var uuid:List.copyOf(townRaid.residents)) {
                var resident=(Villager)level.getEntity(uuid);
                resident.hurt(level.damageSources().generic(),1000);
            }
            data.tick(level,time+20);
            h.assertTrue(data.active.isEmpty() && ids.stream().noneMatch(id -> level.getEntity(id)!=null),
                    "defeat cleanup");
            System.out.println("RAID_TOWN_VERIFIED "+road);
        } finally {
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
    }
}
