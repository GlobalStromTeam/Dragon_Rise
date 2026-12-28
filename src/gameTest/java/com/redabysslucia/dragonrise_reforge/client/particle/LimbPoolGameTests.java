package com.redabysslucia.dragonrise_reforge.client.particle;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Injury;
import com.redabysslucia.dragonrise_reforge.client.particle.FragmentMotion.Part;
import com.redabysslucia.dragonrise_reforge.entities.PeacekeeperEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3f;

import java.util.HashSet;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class LimbPoolGameTests {
    private static final BlockPos START = new BlockPos(11,2,11);

    private static int area(BloodStains marks) {
        return marks.patches().stream().mapToInt(p -> p.pixels.size()).sum();
    }

    private static void unique(GameTestHelper test, BloodStains marks, double y) {
        var seen = new HashSet<Vec3>();
        for (var patch : marks.patches()) for (var p : patch.pixels) {
            test.assertTrue(Math.abs(p.y()-y-.002)<.00001, "Wrong support height");
            test.assertTrue(seen.add(new Vec3(p.x0(),p.y(),p.z0())), "Duplicate surface quad");
        }
    }

    @GameTest(template = "dr_sbw_floor", batch = "limb_contact")
    public static void landOnce(GameTestHelper test) {
        var mob = test.spawn(ModEntities.TERRORIST.get(),START);
        var level = test.getLevel();
        var origin = Vec3.atBottomCenterOf(test.absolutePos(START));
        for (int i=0;i<8;i++) {
            var injury = Injury.single(i,false);
            var pieces = FragmentMotion.burst(origin,25,new Vector3f(.04f,.25f,-.11f),i,0,0,injury);
            var stains = BloodStains.forDeath(mob,injury);
            var body = pieces.get(0);
            var limb = pieces.get(1);
            for (int tick=1;tick<=25;tick++) {
                body.step(level);
                body.leaveStain(level,stains,tick);
            }
            int torso = area(stains);
            test.assertTrue(torso>140, "Missing pool at body joint " + injury);
            var separate = BloodStains.forDeath(mob,injury);
            var twin = FragmentMotion.burst(origin,25,new Vector3f(.04f,.25f,-.11f),i,0,0,injury).get(1);
            int landed = 0;
            for (int tick=1;tick<limb.lifetime;tick++) {
                limb.step(level);
                limb.leaveStain(level,stains,tick);
                twin.step(level);
                twin.leaveStain(level,separate,tick);
                if (area(separate)>0 && landed==0) {
                    landed=area(stains);
                    test.assertTrue(tick>11 && limb.position.distanceToSqr(limb.previous)<.0001, "Marked while bouncing");
                }
                if (landed!=0) test.assertTrue(landed==area(stains),"Repeated landing " + injury);
            }
            test.assertTrue(area(separate)>45 && landed>=torso && limb.lifetime==400,
                    "No independent limb pool "+injury+" area="+area(separate)+" position="+limb.position);
            var union = new HashSet<Vec3>();
            for (var patch:stains.patches()) for (var pixel:patch.pixels)
                union.add(new Vec3(pixel.x0(),pixel.y(),pixel.z0()));
            for (var patch:separate.patches()) for (var pixel:patch.pixels)
                test.assertTrue(union.contains(new Vec3(pixel.x0(),pixel.y(),pixel.z0())), "Lost pixel on overlap");
            var point = limb.position;
            test.assertTrue(separate.patches().stream().flatMap(p->p.pixels.stream())
                    .anyMatch(p->Math.hypot(p.x0()-point.x,p.z0()-point.z)<.21), "Detached pool missed limb");
            unique(test,stains,origin.y);
            System.out.println("[DR limb] "+injury+" joint="+torso+" detached="+area(separate)+" union="+landed);
        }
        mob.discard();
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "limb_merge")
    public static void overlapAndEdges(GameTestHelper test) {
        var mob = test.spawn(ModEntities.TERRORIST.get(),START);
        var level = test.getLevel();
        var floor = Vec3.atBottomCenterOf(test.absolutePos(START));
        var marks = BloodStains.forDeath(mob,Injury.SHATTER);
        marks.splash(level,floor,Part.BLOOD,1);
        marks.limbPool(level,floor,floor,10,Part.BODY,6);
        int first=area(marks);
        test.assertTrue(first>100,"Earlier droplet blocked the pool");
        marks.limbPool(level,floor,floor,20,Part.BODY,6);
        test.assertTrue(area(marks)==first,"Identical impact repainted pixels");
        var near=floor.add(.25,0,0);
        marks.limbPool(level,near,near,30,Part.BODY,6);
        test.assertTrue(area(marks)>first && area(marks)<first*2,"Overlapping pools did not merge");
        unique(test,marks,floor.y);
        var slab=START.above(2);
        test.setBlock(slab, Blocks.STONE_SLAB);
        var pos=test.absolutePos(slab);
        var center=Vec3.atCenterOf(pos);
        var edge=BloodStains.forDeath(mob,Injury.SHATTER);
        edge.limbPool(level,center.add(.6,0,0),center,20,Part.LEFT_ARM,6);
        test.assertTrue(area(edge)>10 && edge.patches().size()==1,"Overhang did not clip to slab");
        unique(test,edge,center.y);
        test.setBlock(slab,Blocks.AIR);
        test.assertTrue(!edge.patches().iterator().next().visible(level),"Decal floated after block removal");
        test.setBlock(slab,Blocks.STONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.NORTH));
        var step=BloodStains.forDeath(mob,Injury.SHATTER);
        var foot=center.add(0,0,.16);
        step.limbPool(level,foot,foot,20,Part.LEFT_LEG,6);
        unique(test,step,center.y);
        test.assertTrue(area(step)>5 && step.patches().stream().flatMap(p->p.pixels.stream())
                .allMatch(p->p.z0()>=center.z),"Stain crossed higher tread");
        test.setBlock(slab,Blocks.WATER);
        var water=BloodStains.forDeath(mob,Injury.SHATTER);
        water.limbPool(level,center,center,1,Part.BODY,12);
        test.assertTrue(area(water)==0,"Pool on water");
        mob.discard();
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "limb_scope")
    public static void scopeAndFragments(GameTestHelper test) {
        var mob=test.spawn(ModEntities.TERRORIST.get(),START);
        var guard=test.spawn(ModEntities.PEACEKEEPERS.get(PeacekeeperEntity.Uniform.CHINA).get(),START.east());
        var civilian=test.spawn(ModEntities.CIVILIAN_MALE.get(),START.west());
        for (var mode:Injury.values()) {
            test.assertTrue(!BloodStains.forDeath(guard,mode).limbPools && !BloodStains.forDeath(civilian,mode).limbPools,
                    "Changed another faction");
            test.assertTrue(BloodStains.forDeath(mob,mode).limbPools==(mode.isolated() || mode==Injury.SHATTER),
                    "Wrong pool mode " + mode);
        }
        var origin=Vec3.atBottomCenterOf(test.absolutePos(START));
        int peak=0;
        for(int seed=0;seed<16;seed++){
            var pieces=FragmentMotion.burst(origin,35,new Vector3f(0,.25f,0),seed,30,12,Injury.SHATTER);
            var marks=BloodStains.forDeath(mob,Injury.SHATTER);
            for(int t=1;t<85;t++) for(var p:pieces) if(t<p.lifetime){
                p.step(test.getLevel());
                p.leaveStain(test.getLevel(),marks,t);
            }
            unique(test,marks,origin.y);
            int size=area(marks);
            test.assertTrue(size>300 && size<=1520, "Unexpected multi-piece area " + size);
            peak=Math.max(peak,size);
        }
        System.out.println("[DR limb] 16 shatters, peak pixels="+peak);
        guard.discard();
        civilian.discard();
        mob.discard();
        test.succeed();
    }
}
