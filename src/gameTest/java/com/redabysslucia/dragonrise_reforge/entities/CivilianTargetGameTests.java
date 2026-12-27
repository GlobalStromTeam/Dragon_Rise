package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.AirRaidGameTests.TestField;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.function.Function;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class CivilianTargetGameTests {
    private static final BlockPos START = new BlockPos(11, 25, 11);

    private static void arena(GameTestHelper test, Function<TestField, Runnable> trial) {
        var field = new TestField(test, START);
        field.fill(-3, -1, -3, 19, -1, 8, Blocks.STONE);
        field.player.setPos(Vec3.atBottomCenterOf(field.origin.east(16)));
        AirRaidGameTests.onLoadedRange(test, field.origin.offset(-4, 0, -4), field.origin.offset(20, 0, 9),
                field::close, () -> trial.apply(field));
    }

    private static TerroristEntity observer(GameTestHelper test, EntityType<TerroristEntity> type) {
        var npc = test.spawn(type, START);
        // Keep the real target selector running. Suppress fire and locomotion only.
        npc.goalSelector.removeAllGoals(goal -> true);
        npc.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        npc.setPersistenceRequired();
        return npc;
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_priority", timeoutTicks = 410)
    public static void civilianPlayerFirst(GameTestHelper test) {
        arena(test, field -> {
            var woman = test.spawn(ModEntities.CIVILIAN_FEMALE.get(), START.south(3));
            woman.setNoAi(true);
            var npc = observer(test, ModEntities.TERRORIST.get());
            // Holding disables RaidPursuit. This exercises contact ranking and retention directly.
            npc.addTag("dr_hold");
            return new Runnable() {
                int tick;
                boolean first, creative, spectator, switched;
                @Override public void run() {
                    switch (++tick) {
                        case 20 -> {
                            first = npc.getTarget() == field.player && npc.distanceTo(woman) < npc.distanceTo(field.player);
                            field.player.setGameMode(GameType.CREATIVE);
                        }
                        case 40 -> {
                            creative = npc.getTarget() == woman;
                            field.player.setGameMode(GameType.SPECTATOR);
                        }
                        case 60 -> {
                            spectator = npc.getTarget() == woman;
                            field.player.setGameMode(GameType.SURVIVAL);
                        }
                        case 80 -> switched = npc.getTarget() == field.player;
                        case 105 -> {
                            boolean retained = npc.getTarget() == field.player;
                            String result = "CIVILIAN PRIORITY first=" + first + " creative=" + creative
                                    + " spectator=" + spectator + " switched=" + switched + " retained=" + retained;
                            System.out.println(result);
                            npc.discard();
                            woman.discard();
                            field.close();
                            test.assertTrue(first && creative && spectator && switched && retained, result);
                            test.succeed();
                        }
                    }
                }
            };
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_retarget", timeoutTicks = 470)
    public static void civilianReacquire(GameTestHelper test) {
        arena(test, field -> {
            var player = field.player;
            var near = player.position();
            // Keep the same loaded chunk and change only the distance, not the player's game mode.
            var far = field.origin.east(16).above(CombatSenses.SIGHT + 8);
            field.set(far.below(), Blocks.STONE.defaultBlockState());
            player.setPos(Vec3.atBottomCenterOf(far));
            var man = test.spawn(ModEntities.CIVILIAN_MALE.get(), START.south(4));
            man.setNoAi(true);
            var sniper = observer(test, ModEntities.TERRORIST_SNIPER.get());
            return new Runnable() {
                int tick;
                boolean alone, switched, left, returned;
                @Override public void run() {
                    switch (++tick) {
                        case 25 -> {
                            alone = sniper.getTarget() == man;
                            player.setPos(near);
                        }
                        case 60 -> {
                            switched = sniper.getTarget() == player;
                            player.setPos(Vec3.atBottomCenterOf(far));
                        }
                        case 85 -> {
                            left = sniper.getTarget() == man;
                            player.setPos(near);
                        }
                        case 120 -> {
                            returned = sniper.getTarget() == player;
                            player.setHealth(0);
                        }
                        case 135 -> {
                            boolean dead = !player.isAlive() && sniper.getTarget() == man;
                            String result = "CIVILIAN REACQUIRE alone=" + alone + " switched=" + switched
                                    + " left=" + left + " returned=" + returned + " afterDeath=" + dead;
                            System.out.println(result);
                            sniper.discard();
                            man.discard();
                            field.close();
                            test.assertTrue(alone && switched && left && returned && dead, result);
                            test.succeed();
                        }
                    }
                }
            };
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_factions", timeoutTicks = 370)
    public static void civilianFactionRules(GameTestHelper test) {
        arena(test, field -> {
            var ally = test.spawn(ModEntities.CIVILIAN_MALE.get(), START.south(2));
            var other = test.spawn(ModEntities.CIVILIAN_FEMALE.get(), START.south(6));
            var resident = test.spawn(EntityType.VILLAGER, START.east(3));
            ally.setNoAi(true);
            other.setNoAi(true);
            resident.setNoAi(true);
            var npc = observer(test, ModEntities.TERRORIST.get());
            var board = test.getLevel().getScoreboard();
            var team = board.addPlayerTeam("civ_faction");
            board.addPlayerToTeam(npc.getScoreboardName(), team);
            board.addPlayerToTeam(ally.getScoreboardName(), team);
            board.addPlayerToTeam(field.player.getScoreboardName(), team);
            return new Runnable() {
                int tick;
                boolean opposing;
                @Override public void run() {
                    if (++tick == 20) {
                        opposing = npc.getTarget() == other;
                        board.addPlayerToTeam(other.getScoreboardName(), team);
                    }
                    if (tick < 40) return;
                    boolean neutral = npc.getTarget() == null;
                    // Exercise the existing raid predicate in one scan without registering a live raid.
                    npc.getPersistentData().putUUID("DragonRiseAssault", UUID.randomUUID());
                    npc.getPersistentData().putLong("DragonRiseAssaultCenter", field.origin.asLong());
                    npc.combat().senses.resetOrder();
                    npc.combat().senses.tick();
                    boolean raid = npc.getTarget() == resident;
                    String result = "CIVILIAN FACTIONS opposing=" + opposing + " neutral=" + neutral + " raid=" + raid;
                    System.out.println(result);
                    board.removePlayerTeam(team);
                    npc.discard();
                    ally.discard();
                    other.discard();
                    resident.discard();
                    field.close();
                    test.assertTrue(opposing && neutral && raid, result);
                    test.succeed();
                }
            };
        });
    }
}
