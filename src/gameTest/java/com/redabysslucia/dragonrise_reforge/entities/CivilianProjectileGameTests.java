package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.projectile.ProjectileEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class CivilianProjectileGameTests {
    private static final BlockPos CENTER = new BlockPos(11, 7, 11);

    private static CivilianEntity observer(GameTestHelper test) {
        var mob = test.spawn(ModEntities.CIVILIAN_MALE.get(), CENTER);
        mob.setPos(Vec3.atBottomCenterOf(test.absolutePos(CENTER)).add(0, 0, 0.15));
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setOldPosAndRot();
        return mob;
    }

    private static ProjectileEntity bullet(GameTestHelper test) {
        var shot = com.atsuishio.superbwarfare.init.ModEntities.PROJECTILE.get().create(test.getLevel());
        shot.setNoHitTicks(0);
        shot.setCustomGravity(0);
        return shot;
    }

    private static void cross(GameTestHelper test, CivilianEntity mob, Projectile shot, double offset) {
        shot.setPos(mob.getBoundingBox().getCenter().add(-8, 0, offset));
        shot.setDeltaMovement(16, 0, 0);
        test.assertTrue(test.getLevel().addFreshEntity(shot), "Could not spawn test projectile");
        // Exercise the real server mixin, including the frame in which the shot is discarded.
        test.getLevel().tickNonPassenger(shot);
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_flyby_sbw")
    public static void civilianSbwFlyby(GameTestHelper test) {
        var mob = observer(test);
        var heard = CivilianVoiceGameTests.listen(mob, "startle");
        try {
            var wall = CENTER.offset(-3, 0, 1);
            test.setBlock(wall, Blocks.STONE);
            var blocked = bullet(test);
            cross(test, mob, blocked, 1.2);
            test.assertTrue(blocked.isRemoved() && mob.lastVoiceTime() == Long.MIN_VALUE,
                    "SBW shot stopped short but triggered a flyby beyond impact");
            test.setBlock(wall, Blocks.AIR);

            var flank = CENTER.south();
            test.setBlock(flank, Blocks.STONE);
            var hidden = bullet(test);
            cross(test, mob, hidden, 1.4);
            test.assertTrue(!hidden.isRemoved() && mob.lastVoiceTime() == Long.MIN_VALUE,
                    "A wall between the bullet and observer did not screen the flyby");
            hidden.discard();
            test.setBlock(flank, Blocks.AIR);

            var shot = bullet(test);
            cross(test, mob, shot, 1.2);
            test.assertTrue(heard.get() == 1 && mob.lastVoiceTime() == test.getLevel().getGameTime()
                    && mob.getHealth() == mob.getMaxHealth(), "Missing isolated SBW near miss");
            // Repeat the entire pass in reverse, independently of sound cooldown.
            shot.setOldPosAndRot();
            shot.tickCount++;
            shot.setPos(shot.position().add(-16, 0, 0));
            test.assertTrue(CivilianNearMiss.sweep(shot) == 0, "One bullet notified the same observer twice");
            shot.discard();
        } finally {
            CivilianVoiceGameTests.stopListening(mob);
            mob.discard();
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_flyby_arrow")
    public static void civilianArrowFlyby(GameTestHelper test) {
        var mob = observer(test);
        var heard = CivilianVoiceGameTests.listen(mob, "startle");
        var level = test.getLevel();
        try {
            var own = new Arrow(level, mob);
            cross(test, mob, own, 1.2);
            own.discard();
            var distant = new Arrow(level, 0, 0, 0);
            cross(test, mob, distant, 3);
            distant.discard();
            test.assertTrue(mob.lastVoiceTime() == Long.MIN_VALUE, "Shooter or distant arrow caused a reaction");
            var nearby = new Arrow(level, 0, 0, 0);
            cross(test, mob, nearby, 1.2);
            nearby.discard();
            test.assertTrue(heard.get() == 1 && mob.lastVoiceTime() == level.getGameTime()
                    && mob.getHealth() == mob.getMaxHealth(), "Missing isolated vanilla arrow near miss");
        } finally {
            CivilianVoiceGameTests.stopListening(mob);
            mob.discard();
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_flyby_hit")
    public static void civilianApproachingArrow(GameTestHelper test) {
        var mob = observer(test);
        var heard = CivilianVoiceGameTests.listen(mob, "hurt");
        var level = test.getLevel();
        var shot = new Arrow(level, 0, 0, 0);
        try {
            shot.setNoGravity(true);
            shot.setPos(mob.getBoundingBox().getCenter().add(-2, 0, 0));
            shot.setDeltaMovement(1, 0, 0);
            test.assertTrue(level.addFreshEntity(shot), "Could not spawn arrow");
            level.tickNonPassenger(shot);
            test.assertTrue(mob.lastVoiceTime() == Long.MIN_VALUE, "Premature startle on approach");
            level.tickNonPassenger(shot);
            test.assertTrue(heard.get() == 1 && mob.getHealth() < mob.getMaxHealth(),
                    "Direct hit should play hurt without a flyby");
        } finally {
            shot.discard();
            CivilianVoiceGameTests.stopListening(mob);
            mob.discard();
        }
        test.succeed();
    }
}
