package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class CivilianFollowGameTests {
    @GameTest(template = "dr_sbw_floor", batch = "civilian_follow_interact")
    public static void civilianOwnership(GameTestHelper test) {
        var first = AirRaidGameTests.player(test);
        var second = AirRaidGameTests.player(test);
        first.setGameMode(GameType.SURVIVAL);
        second.setGameMode(GameType.SURVIVAL);
        var one = test.spawn(ModEntities.CIVILIAN_MALE.get(), 10, 2, 11);
        var two = test.spawn(ModEntities.CIVILIAN_FEMALE.get(), 12, 2, 11);
        one.setNoAi(true);
        one.addTag("dr_rescue_civilian");
        var name = new ItemStack(Items.NAME_TAG).setHoverName(Component.literal("Test"));
        first.setItemInHand(InteractionHand.MAIN_HAND, name);
        first.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.LEAD));
        second.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
        test.assertTrue(first.interactOn(one, InteractionHand.OFF_HAND).consumesAction()
                && one.getFollowingPlayerId().isEmpty(), "Offhand started following");
        first.interactOn(one, InteractionHand.MAIN_HAND);
        first.interactOn(one, InteractionHand.OFF_HAND);
        first.interactOn(one, InteractionHand.MAIN_HAND);
        second.interactOn(one, InteractionHand.MAIN_HAND);
        second.interactOn(two, InteractionHand.MAIN_HAND);
        test.assertTrue(one.getFollowingPlayerId().equals(first.getStringUUID())
                && two.getFollowingPlayerId().equals(second.getStringUUID()) && !one.isNoAi(),
                "Wrong binding after competing players or duplicate input");
        test.assertTrue(!one.hasCustomName() && name.getCount() == 1 && !one.isLeashed() && !two.isLeashed()
                && first.getOffhandItem().getCount() == 1 && second.getMainHandItem().getCount() == 1,
                "Right-click used an item");
        test.runAfterDelay(4, () -> first.interactOn(one, InteractionHand.MAIN_HAND));
        test.runAfterDelay(8, () -> first.interactOn(one, InteractionHand.MAIN_HAND));
        test.runAfterDelay(15, () -> {
            test.assertTrue(one.getFollowingPlayerId().equals(first.getStringUUID()), "Held click released NPC");
            first.interactOn(one, InteractionHand.MAIN_HAND);
            first.interactOn(one, InteractionHand.OFF_HAND);
            test.assertTrue(one.getFollowingPlayerId().isEmpty() && one.isNoAi()
                    && one.getTags().contains("dr_rescue_civilian") && two.getFollowingPlayerId().equals(second.getStringUUID()),
                    "Release did not restore waiting state or changed another NPC");
            second.interactOn(one, InteractionHand.MAIN_HAND);
            test.assertTrue(one.getFollowingPlayerId().equals(second.getStringUUID()), "New escort could not claim released NPC");
            second.setGameMode(GameType.SPECTATOR);
        });
        test.runAfterDelay(18, () -> {
            test.assertTrue(one.getFollowingPlayerId().isEmpty() && two.getFollowingPlayerId().isEmpty()
                    && one.isNoAi() && !two.isNoAi(), "Spectator held escort");
            second.interactOn(two, InteractionHand.MAIN_HAND);
            test.assertTrue(two.getFollowingPlayerId().isEmpty(), "Spectator acquired NPC");
            one.discard();
            two.discard();
            AirRaidGameTests.remove(first);
            AirRaidGameTests.remove(second);
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "civilian_follow_leave")
    public static void civilianLeave(GameTestHelper test) {
        var player = AirRaidGameTests.player(test);
        var other = AirRaidGameTests.player(test);
        var mob = test.spawn(ModEntities.CIVILIAN_FEMALE.get(), 11, 2, 12);
        player.interactOn(mob, InteractionHand.MAIN_HAND);
        var saved = mob.saveWithoutId(new CompoundTag());
        mob.discard();
        var restored = ModEntities.CIVILIAN_FEMALE.get().create(test.getLevel());
        restored.load(saved);
        test.assertTrue(test.getLevel().addFreshEntity(restored)
                && player.getStringUUID().equals(restored.getFollowingPlayerId()), "Lost binding across chunk reload");
        AirRaidGameTests.remove(player);
        test.assertTrue(restored.getFollowingPlayerId().isEmpty(), "Removed player remained an escort");
        other.interactOn(restored, InteractionHand.MAIN_HAND);
        test.assertTrue(restored.getFollowingPlayerId().equals(other.getStringUUID()), "Could not replace offline escort");
        other.setHealth(0);
        test.assertTrue(restored.getFollowingPlayerId().isEmpty(), "Dead player remained an escort");
        restored.discard();
        AirRaidGameTests.remove(other);
        test.succeed();
    }
}
