package com.redabysslucia.dragonrise_reforge.api.marker;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class ScopeClient {
    private static final Map<String, MarkerPacket> points = new LinkedHashMap<>();
    private static MarkerPacket target;
    private static int best;
    private static boolean attacking, using;

    static void apply(MarkerPacket packet) {
        if (packet.point() == null) points.remove(packet.id());
        else points.put(packet.id(), packet);
        if (target != null && target.id().equals(packet.id())) target = points.get(packet.id());
    }

    static void reset() {
        points.clear();
        target = null;
        using = attacking = false;
    }

    static boolean empty() {
        return points.isEmpty();
    }

    static void project(Consumer<MarkerPacket> project) {
        target = null;
        best = Integer.MAX_VALUE;
        if (TaskScope.held(Minecraft.getInstance().player)) points.values().forEach(project);
    }

    static void consider(MarkerPacket packet, int x, int y) {
        var mc = Minecraft.getInstance();
        int dx = x - mc.getWindow().getGuiScaledWidth() / 2;
        int dy = y - mc.getWindow().getGuiScaledHeight() / 2;
        if (Math.abs(dx) > 8 || Math.abs(dy) > 8) return;
        int score = 2 * (dx * dx + dy * dy) + (packet.scopeOwner().equals(mc.player.getUUID()) ? 0 : 1);
        if (score < best) {
            target = packet;
            best = score;
        }
    }

    static boolean selected(MarkerPacket.Point p) {
        return target != null && target.point() == p;
    }

    static int highlight(int rgb) {
        return switch (rgb) {
            case 0x24DEFF -> 0x96F5FF;
            case 0xFFFFFF -> 0xD2E9FF;
            default -> 0xFF9284;
        };
    }

    @SubscribeEvent
    public static void release(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (!mc.options.keyAttack.isDown()) attacking = false;
        if (!mc.options.keyUse.isDown()) using = false;
        if (!TaskScope.held(mc.player)) target = null;
    }

    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered event) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (!TaskScope.held(player) || (!event.isAttack() && !event.isUseItem())) return;
        event.setCanceled(true);
        event.setSwingHand(false);
        if (player.isSpectator() || mc.screen != null) return;
        if (event.isAttack()) {
            if (attacking) return;
            attacking = true;
        } else {
            if (using) return;
            using = true;
        }
        if (target == null) {
            if (event.isUseItem()) MarkerPacket.CHANNEL.sendToServer(new ScopeAction(
                    ScopeAction.Kind.PLACE, player.level().dimension().location(), null, 0, ""));
        } else if (!target.scopeOwner().equals(player.getUUID())) {
            player.displayClientMessage(Component.literal("仅标记者可以编辑或删除"), true);
        } else if (event.isAttack()) {
            MarkerPacket.CHANNEL.sendToServer(new ScopeAction(ScopeAction.Kind.DELETE, target.dimension(),
                    UUID.fromString(target.id()), 0, ""));
        } else {
            mc.setScreen(new Editor(target));
        }
    }

    private static final class Editor extends Screen {
        private final MarkerPacket pin;
        private int color;
        private EditBox name;

        Editor(MarkerPacket pin) {
            super(Component.literal("编辑任务标记"));
            this.pin = pin;
            for (int i = 0; i < TaskScope.COLORS.length; i++) {
                if (TaskScope.COLORS[i] == pin.point().rgb()) color = i;
            }
        }

        @Override
        protected void init() {
            int x = width / 2 - 100, y = height / 2 - 30;
            String previous = name == null ? pin.point().label() : name.getValue();
            name = addRenderableWidget(new EditBox(font, x, y, 200, 20, Component.literal("昵称")));
            name.setMaxLength(TaskScope.NAME_LENGTH);
            name.setValue(previous);
            setInitialFocus(name);
            addRenderableWidget(Button.builder(colorLabel(), button -> {
                color = (color + 1) % TaskScope.COLORS.length;
                button.setMessage(colorLabel());
            }).bounds(x, y + 26, 200, 20).build());
            addRenderableWidget(Button.builder(Component.literal("保存"), button -> {
                MarkerPacket.CHANNEL.sendToServer(new ScopeAction(ScopeAction.Kind.EDIT, pin.dimension(),
                        UUID.fromString(pin.id()), color, name.getValue()));
                onClose();
            }).bounds(x, y + 52, 98, 20).build());
            addRenderableWidget(Button.builder(Component.literal("取消"), button -> onClose())
                    .bounds(x + 102, y + 52, 98, 20).build());
        }

        private Component colorLabel() {
            return Component.literal("颜色 · " + TaskScope.NAMES[color]).withStyle(s -> s.withColor(TaskScope.COLORS[color]));
        }

        @Override
        public void render(GuiGraphics gui, int mx, int my, float partial) {
            renderBackground(gui);
            gui.drawCenteredString(font, title, width / 2, height / 2 - 50, 0xFFFFFF);
            super.render(gui, mx, my, partial);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
