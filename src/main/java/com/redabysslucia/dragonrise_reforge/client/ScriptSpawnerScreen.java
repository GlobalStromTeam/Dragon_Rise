package com.redabysslucia.dragonrise_reforge.client;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
import com.redabysslucia.dragonrise_reforge.spawner.SpawnerPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.redabysslucia.dragonrise_reforge.spawner.SpawnerCommands.text;

/** Private editor opened only by the server. Keep drafts across page and GUI scale changes. */
public final class ScriptSpawnerScreen extends Screen {
    private final SpawnerPackets.Open source;
    private final Map<String, String> values = new LinkedHashMap<>();
    private final Map<String, EditBox> fields = new LinkedHashMap<>();
    private boolean scripts, redstone, enabled;
    private int left, top;
    private Component error;

    public static void open(SpawnerPackets.Open msg) {
        var mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.dimension().location().equals(msg.dimension()))
            mc.setScreen(new ScriptSpawnerScreen(msg));
    }

    private ScriptSpawnerScreen(SpawnerPackets.Open msg) {
        super(Component.translatable(msg.vehicle() ? "block.dragonrise_reforge.script_vehicle_spawner"
                : "block.dragonrise_reforge.script_entity_spawner"));
        source = msg;
        var cfg = msg.config();
        for (var key : List.of("Type", "Event", "OnSpawn", "OnDeath", "Tag", "Team", "Crew"))
            values.put(key, cfg.getString(key));
        if (values.get("Type").isEmpty()) values.put("Type", msg.vehicle() ? "dragonrise_reforge:t55a" : "minecraft:zombie");
        for (var key : List.of("Count", "Cooldown", "X", "Y", "Z", "Yaw"))
            values.put(key, Integer.toString(cfg.getInt(key)));
        values.put("Data", cfg.getCompound("Data").toString());
        redstone = cfg.getBoolean("Redstone");
        enabled = cfg.getBoolean("Enabled");
        if (msg.rejected()) error = text("edit.rejected");
    }

    @Override protected void init() {
        left = (width - 300) / 2;
        top = (height - 228) / 2;
        fields.clear();
        button(0, 19, 148, text("edit.basic"), b -> page(false)).active = scripts;
        button(152, 19, 148, text("edit.scripts"), b -> page(true)).active = !scripts;
        if (scripts) {
            field("Event", 0, 0, 300, "demo:wave_1");
            field("OnDeath", 0, 1, 300, "demo:wave_2");
            field("OnSpawn", 0, 2, 300, "demo:equip");
            field("Data", 0, 3, 300, "{}");
        } else {
            field("Type", 0, 0, 300, "");
            field("Tag", 0, 1, 148, "squad_1");
            field("Team", 152, 1, 148, "red");
            field("X", 0, 2, 71, "");
            field("Y", 76, 2, 71, "");
            field("Z", 152, 2, 71, "");
            field("Yaw", 228, 2, 72, "");
            field("Cooldown", 0, 3, 148, "");
            if (source.vehicle()) {
                button(152, 150, 148, crewLabel(), b -> {
                    String next = switch (values.get("Crew")) {
                        case "terrorist" -> "peacekeeper";
                        case "peacekeeper" -> "";
                        default -> "terrorist";
                    };
                    values.put("Crew", next);
                    b.setMessage(crewLabel());
                });
            } else field("Count", 152, 3, 148, "");
        }
        button(0, 173, 148, toggle("Enabled", enabled), b -> {
            enabled = !enabled;
            b.setMessage(toggle("Enabled", enabled));
        });
        button(152, 173, 148, toggle("Redstone", redstone), b -> {
            redstone = !redstone;
            b.setMessage(toggle("Redstone", redstone));
        });
        button(0, 207, 148, CommonComponents.GUI_DONE, b -> save());
        button(152, 207, 148, CommonComponents.GUI_CANCEL, b -> onClose());
    }

    private Component crewLabel() {
        String id = values.get("Crew");
        return text("crew." + (id.isEmpty() ? "none" : id));
    }

    private Component toggle(String key, boolean value) {
        return text("edit." + key, value ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    private void page(boolean scripts) {
        this.scripts = scripts;
        rebuildWidgets();
    }

    private Button button(int x, int y, int w, Component title, Button.OnPress action) {
        return addRenderableWidget(Button.builder(title, action).bounds(left + x, top + y, w, 18).build());
    }

    private void field(String key, int x, int row, int w, String hint) {
        EditBox box = new EditBox(font, left + x, top + 54 + row * 32, w, 17, text("edit." + key));
        box.setMaxLength(key.equals("Data") ? 4096 : 128);
        box.setValue(values.get(key));
        box.moveCursorToStart();
        box.setResponder(s -> values.put(key, s));
        if (!hint.isEmpty()) box.setHint(Component.literal(hint));
        fields.put(key, addRenderableWidget(box));
    }

    private void save() {
        var config = new CompoundTag();
        for (var e : values.entrySet()) {
            String key = e.getKey(), value = e.getValue().trim();
            try {
                switch (key) {
                    case "Count", "Cooldown", "X", "Y", "Z", "Yaw" -> config.putInt(key, Integer.parseInt(value));
                    case "Data" -> config.put(key, TagParser.parseTag(value.isEmpty() ? "{}" : value));
                    default -> config.putString(key, value);
                }
            } catch (NumberFormatException | CommandSyntaxException invalid) {
                error = text("invalid", key);
                page(key.equals("Data"));
                return;
            }
        }
        config.putBoolean("Enabled", enabled);
        config.putBoolean("Redstone", redstone);
        ModNetwork.PACKET_HANDLER.sendToServer(new SpawnerPackets.Save(source.dimension(), source.pos(), source.vehicle(), config));
        onClose();
    }

    @Override public void tick() { fields.values().forEach(EditBox::tick); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void render(GuiGraphics gui, int x, int y, float tick) {
        renderBackground(gui);
        gui.fill(left - 6, top - 4, left + 306, top + 232, 0xff172028);
        gui.fill(left - 6, top - 4, left + 306, top - 2, source.vehicle() ? 0xffefb55a : 0xff6bdace);
        gui.drawString(font, title, left, top + 5, 0xfff2f5f5);
        String pos = source.pos().toShortString();
        gui.drawString(font, pos, left + 300 - font.width(pos), top + 5, 0xff9db1bc);
        fields.forEach((key, box) -> gui.drawString(font, text("edit." + key), box.getX(), box.getY() - 11, 0xffc4d6dd));
        Component line = error != null ? error : text("result", source.count(), text("status." + source.status()));
        gui.drawString(font, font.plainSubstrByWidth(line.getString(), 300), left, top + 195, error == null ? 0xff9bdfbe : 0xffffa58f);
        super.render(gui, x, y, tick);
    }
}
