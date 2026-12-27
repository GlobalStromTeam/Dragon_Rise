package com.redabysslucia.dragonrise_reforge.item;

import net.minecraft.world.item.Item;

/* 旧频道功能的依赖，保留供迁移。
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
*/

/** 普通手持道具。旧物品的 Channel 标签原样保留，不参与交互。 */
public class RadioItem extends Item {
    public RadioItem(Properties properties) {
        super(properties);
    }

    /* 旧版 1～8 频道切换、提示和音效，保留供其他设备复用。
    public static final String TAG_CHANNEL = "Channel";
    public static final int CHANNEL_MIN = 1;
    public static final int CHANNEL_MAX = 8;
    // 切频冷却（tick），避免按住右键把频道刷成噪音
    private static final int SWITCH_COOLDOWN = 5;

    // 读取当前频道，越界/无 NBT 时回落到 1。
    public static int getChannel(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG_CHANNEL)) {
            return CHANNEL_MIN;
        }
        return clamp(tag.getInt(TAG_CHANNEL));
    }

    // 写入频道，自动夹在合法区间内。
    public static void setChannel(ItemStack stack, int channel) {
        stack.getOrCreateTag().putInt(TAG_CHANNEL, clamp(channel));
    }

    private static int clamp(int channel) {
        return Math.max(CHANNEL_MIN, Math.min(CHANNEL_MAX, channel));
    }

    // 下一个频道（8 之后回到 1）。
    public static int nextChannel(int channel) {
        return channel >= CHANNEL_MAX ? CHANNEL_MIN : channel + 1;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        int next = nextChannel(getChannel(stack));

        if (level.isClientSide()) {
            // 频道越高按键音调越高，纯原版音效，不引入新音频资源
            level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                    SoundEvents.UI_BUTTON_CLICK.get(), SoundSource.PLAYERS,
                    0.6f, 0.9f + next * 0.05f, false);
        } else {
            setChannel(stack, next);
            player.displayClientMessage(
                    Component.translatable("message.dragonrise_reforge.radio.channel", next), true);
        }

        player.getCooldowns().addCooldown(this, SWITCH_COOLDOWN);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltipComponents, TooltipFlag isAdvanced) {
        tooltipComponents.add(Component.translatable("des.dragonrise_reforge.radio").withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.translatable("des.dragonrise_reforge.radio.channel",
                getChannel(stack)).withStyle(ChatFormatting.DARK_GRAY));
    }
    */
}
