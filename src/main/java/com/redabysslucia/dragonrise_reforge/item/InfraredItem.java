package com.redabysslucia.dragonrise_reforge.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 近处使用装备同步，远处使用服务端光束快照，两者沿用同一手部偏移。 */
public final class InfraredItem extends Item {
    private static final String ENABLED = "InfraredOn";
    public enum Mode { POINTER, ILLUMINATOR }

    public double range() {
        return mode == Mode.ILLUMINATOR ? 64 : 256;
    }

    public static Vec3 emitter(Player player, InteractionHand hand, float partial) {
        Vec3 look = player.getViewVector(partial);
        Vec3 right = Vec3.directionFromRotation(0, player.getViewYRot(partial) + 90);
        boolean rightHand = (player.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
        return player.getEyePosition(partial).add(look.scale(0.45)).add(right.scale(rightHand ? 0.26 : -0.26))
                .add(look.cross(right).scale(0.23));
    }

    private final Mode mode;

    public InfraredItem(Mode mode) {
        super(new Properties().stacksTo(1));
        this.mode = mode;
    }

    public Mode mode() {
        return mode;
    }

    public static boolean enabled(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(ENABLED);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            if (enabled(stack)) stack.removeTagKey(ENABLED);
            else stack.getOrCreateTag().putBoolean(ENABLED, true);
            player.displayClientMessage(status(stack), true);
        }
        // 按住不重复切换，松开后才能再次触发。
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    private Component status(ItemStack stack) {
        return Component.translatable(enabled(stack) ? "dragonrise_reforge.ir.on" : "dragonrise_reforge.ir.off",
                stack.getHoverName());
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(status(stack).copy().withStyle(enabled(stack) ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        lines.add(Component.translatable(getDescriptionId() + ".use").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("dragonrise_reforge.ir.visibility").withStyle(ChatFormatting.DARK_GREEN));
    }
}
