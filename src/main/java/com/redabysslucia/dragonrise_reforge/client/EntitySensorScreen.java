package com.redabysslucia.dragonrise_reforge.client;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
import com.redabysslucia.dragonrise_reforge.sensor.SensorCommands;
import com.redabysslucia.dragonrise_reforge.sensor.SensorConfig;
import com.redabysslucia.dragonrise_reforge.sensor.SensorPackets;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.redabysslucia.dragonrise_reforge.sensor.SensorCommands.text;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class EntitySensorScreen extends Screen {
    private record Preview(ResourceLocation dimension, AABB bounds, long expires) {}
    private static Preview preview;

    @SubscribeEvent public static void renderBounds(RenderLevelStageEvent event) {
        if (preview == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().equals(preview.dimension) || Util.getMillis() >= preview.expires) {
            preview = null;
            return;
        }
        var eye = event.getCamera().getPosition();
        var lines = RenderType.lines();
        var buffer = mc.renderBuffers().bufferSource();
        LevelRenderer.renderLineBox(event.getPoseStack(), buffer.getBuffer(lines),
                preview.bounds.move(-eye.x, -eye.y, -eye.z), 0.82f, 0.55f, 1f, 1f);
        buffer.endBatch(lines);
    }

    private static final List<String> NUMBERS = List.of("X1", "Y1", "Z1", "X2", "Y2", "Z2", "Interval", "Pulse");
    private static final List<String> SCRIPTS = List.of("OnEnter", "OnLeave", "EnterFunction", "LeaveFunction");
    private final SensorPackets.Open source;
    private final Map<String, String> values = new LinkedHashMap<>();
    private final Map<String, EditBox> fields = new LinkedHashMap<>();
    private boolean events, enabled, reset;
    private int left, top;
    private String error;

    public static void open(SensorPackets.Open msg) {
        var mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.dimension().location().equals(msg.dimension()))
            mc.setScreen(new EntitySensorScreen(msg));
    }

    private EntitySensorScreen(SensorPackets.Open msg) {
        super(Component.translatable("block.dragonrise_reforge.entity_sensor"));
        source = msg;
        var data = msg.config();
        for (String key : NUMBERS) values.put(key, Integer.toString(data.getInt(key)));
        for (String key : SCRIPTS) values.put(key, data.getString(key));
        for (String key : List.of("Tag", "Team", "Filter", "Mode", "Output")) values.put(key, data.getString(key));
        enabled = data.getBoolean("Enabled");
        error = msg.error();
        events = onEventsPage(error);
    }

    private static boolean onEventsPage(String key) {
        return SCRIPTS.contains(key) || List.of("Pulse", "Interval", "Output").contains(key);
    }

    private void page(boolean next) {
        events = next;
        rebuildWidgets();
    }

    @Override protected void init() {
        left = (width - 300) / 2;
        top = (height - 228) / 2;
        fields.clear();
        button(0, 18, 148, text("area"), b -> page(false)).active = events;
        button(152, 18, 148, text("events"), b -> page(true)).active = !events;
        if (events) {
            for (int i = 0; i < SCRIPTS.size(); i++)
                field(SCRIPTS.get(i), 0, 50 + 30 * i, 300, List.of("bridge:ambush", "bridge:clear", "demo:enter", "demo:leave").get(i));
            cycle("Output", 0, 172, 144, SensorConfig.OUTPUTS);
            field("Interval", 148, 172, 74, "");
            field("Pulse", 226, 172, 74, "");
        } else {
            for (int i = 0; i < 6; i++) field(NUMBERS.get(i), 102 * (i % 3), 50 + 30 * (i / 3), 96, "");
            var filters = new java.util.ArrayList<>(SensorConfig.FILTERS);
            filters.add("custom");
            boolean custom = !SensorConfig.FILTERS.contains(values.get("Filter"));
            String selected = custom ? "custom" : values.get("Filter");
            button(0, 110, custom ? 111 : 300, text("Filter." + selected), b -> {
                String next = filters.get((filters.indexOf(selected) + 1) % filters.size());
                values.put("Filter", next.equals("custom") ? "minecraft:zombie" : next);
                page(false);
            });
            if (custom) field("Filter", 115, 110, 185, "minecraft:zombie");
            field("Tag", 0, 140, 148, "squad_1");
            field("Team", 152, 140, 148, "red");
            cycle("Mode", 0, 172, 148, SensorConfig.MODES);
            button(152, 172, 148, enabledText(), b -> {
                enabled = !enabled;
                b.setMessage(enabledText());
            });
        }
        button(0, 207, 97, CommonComponents.GUI_DONE, b -> save());
        button(101, 207, 98, text(reset ? "rearming" : "rearm"), b -> {
            reset = !reset;
            b.setMessage(text(reset ? "rearming" : "rearm"));
        });
        button(203, 207, 97, CommonComponents.GUI_CANCEL, b -> onClose());
    }

    private Component enabledText() {
        return text("enabled", enabled ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    private Button button(int x, int y, int w, Component name, Button.OnPress action) {
        return addRenderableWidget(Button.builder(name, action).bounds(left + x, top + y, w, 18).build());
    }

    private void cycle(String key, int x, int y, int w, List<String> choices) {
        button(x, y, w, text(key + "." + values.get(key)), b -> {
            String next = choices.get((choices.indexOf(values.get(key)) + 1) % choices.size());
            values.put(key, next);
            b.setMessage(text(key + "." + next));
        });
    }

    private void field(String key, int x, int y, int w, String hint) {
        EditBox box = new EditBox(font, left + x, top + y, w, 17, text(key));
        box.setMaxLength(128);
        box.setValue(values.get(key));
        box.moveCursorToStart();
        box.setResponder(s -> values.put(key, s));
        if (!hint.isEmpty()) box.setHint(Component.literal(hint));
        fields.put(key, addRenderableWidget(box));
    }

    private void save() {
        CompoundTag data = new CompoundTag();
        for (var entry : values.entrySet()) {
            String key = entry.getKey(), value = entry.getValue().trim();
            try {
                if (NUMBERS.contains(key)) data.putInt(key, Integer.parseInt(value));
                else data.putString(key, value);
            } catch (NumberFormatException invalid) {
                error = key;
                page(onEventsPage(key));
                return;
            }
        }
        data.putBoolean("Enabled", enabled);
        try {
            var updated = SensorConfig.parse(data);
            preview = new Preview(source.dimension(), updated.area(source.pos()).inflate(0.002), Util.getMillis() + 12000);
        } catch (IllegalArgumentException invalid) {
            error = invalid.getMessage();
            page(onEventsPage(error));
            return;
        }
        ModNetwork.PACKET_HANDLER.sendToServer(new SensorPackets.Save(source.dimension(), source.pos(), data, reset));
        onClose();
    }

    @Override public void tick() { fields.values().forEach(EditBox::tick); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void render(GuiGraphics gui, int x, int y, float tick) {
        renderBackground(gui);
        gui.fill(left - 6, top - 4, left + 306, top + 232, 0xff172028);
        gui.fill(left - 6, top - 4, left + 306, top - 2, 0xffc798ff);
        gui.drawString(font, title, left, top + 5, 0xfff2f5f5);
        String pos = source.pos().toShortString();
        gui.drawString(font, pos, left + 300 - font.width(pos), top + 5, 0xffbdd0dc);
        fields.forEach((key, box) -> gui.drawString(font, text(key), box.getX(), box.getY() - 11, 0xffc4d6dd));
        if (!events) gui.drawString(font, text("category"), left, top + 99, 0xffc4d6dd);
        Component status = error.isEmpty() ? SensorCommands.status(source.count(), source.spent(), source.config().getBoolean("Enabled"))
                : text("invalid", error);
        gui.drawString(font, font.plainSubstrByWidth(status.getString(), 300), left, top + 194,
                error.isEmpty() ? 0xff9bdfbe : 0xffffa58f);
        super.render(gui, x, y, tick);
    }
}
