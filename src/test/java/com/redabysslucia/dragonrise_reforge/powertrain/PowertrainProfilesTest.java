package com.redabysslucia.dragonrise_reforge.powertrain;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.redabysslucia.dragonrise_reforge.network.message.PowertrainSyncMessage;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** 直接加载项目中的车辆数据，覆盖客户端收包、热重载删除以及挡数归一化。 */
public final class PowertrainProfilesTest {
    public static void run() throws IOException {
        var loader = new PowertrainSpecLoader();
        var data = new HashMap<ResourceLocation, JsonElement>();
        var ground = new HashMap<ResourceLocation, JsonObject>();
        var dir = Path.of("src/main/resources/data/dragonrise_reforge/sbw/vehicles");
        try (var files = Files.list(dir)) {
            for (var file : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                var json = JsonParser.parseString(Files.readString(file));
                var key = id(file.getFileName().toString().replace(".json", ""));
                var vehicle = json.getAsJsonObject();
                // 仓库中的车辆必须可通过 0.8.10 根字段校验。兼容旧包由下方独立样例覆盖。
                assert !vehicle.has("EngineAudio") && !vehicle.has("engine_audio") : file;
                var info = vehicle.get("EngineInfo");
                if (info != null && info.isJsonObject() && info.getAsJsonObject().has("EngineAudio")) data.put(key, json);
                if (vehicle.has("EngineType") && java.util.Set.of("Wheel", "Track").contains(vehicle.get("EngineType").getAsString())) {
                    ground.put(key, vehicle);
                }
            }
        }
        assert !data.isEmpty();
        data.put(id("nested_priority"), JsonParser.parseString("""
                {"EngineType":"Wheel","EngineAudio":{"forward_gears":8,"reverse_gears":3,"sound":"test:old"},
                 "EngineInfo":{"EngineAudio":{"forward_gears":4,"sound":"test:new"}}}
                """));
        data.put(id("nested_alias"), JsonParser.parseString("""
                {"engine_type":"Wheel","engine_info":{"engine_audio":{"forward_gears":3}}}
                """));
        data.put(id("reverse_test"), JsonParser.parseString("""
                {"EngineType":"Wheel","EngineAudio":{"reverse_gears":1,"reverse_gear_table":[
                    {"top_speed":5,"shift_rpm":2200},{"top_speed":12,"shift_rpm":2300}]}}
                """));
        data.put(id("aliases"), JsonParser.parseString("""
                {"engine_type":"Wheel","engine_audio":{"ForwardGears":8,"GearTable":[
                    {"TopSpeed":18,"max_rpm":5000}],"reverse_gears":0,"sound":"test:engine"}}
                """));
        loader.apply(data, null, null);
        var profiles = PowertrainSpecLoader.snapshot();
        assert profiles.size() == data.size();
        assert !ground.isEmpty();
        ground.forEach((key, vehicle) -> {
            var defaults = vehicle.get("EngineType").getAsString().equals("Track") ? PowertrainSpec.TRACK : PowertrainSpec.WHEEL;
            var spec = profiles.containsKey(key) ? profiles.get(key).spec() : defaults;
            var physical = vehicle.getAsJsonObject("Physics").getAsJsonObject("Transmission");
            assert physical.getAsJsonArray("ForwardGears").size() == spec.forwardGears() : key;
            assert physical.getAsJsonArray("ReverseGears").size() == spec.reverseGears() : key;
            assert physical.get("IdleRpm").getAsFloat() == spec.idleRpm() : key;
            assert physical.get("RedlineRpm").getAsFloat() == spec.maxRpm() : key;
            double forward = physical.get("MaxForwardSpeedMps").getAsDouble();
            double reverse = physical.get("MaxReverseSpeedMps").getAsDouble();
            assert Double.isFinite(forward) && forward > 0 && reverse > 0 && reverse <= forward : key;
        });
        assert profiles.get(id("ztz99a")).spec().forwardGears() == 7;
        assert profiles.get(id("santana")).forward()[0].topSpeed() == 8f;
        assert profiles.get(id("vab")).spec().reverseGears() == 3;
        assert profiles.get(id("reverse_test")).spec().reverseGears() == 2;
        var preferred = profiles.get(id("nested_priority")).spec();
        assert preferred.forwardGears() == 4 && preferred.sound().equals("test:new");
        assert preferred.reverseGears() == PowertrainSpec.WHEEL.reverseGears();
        assert profiles.get(id("nested_alias")).spec().forwardGears() == 3;

        var aliases = profiles.get(id("aliases"));
        assert aliases.spec().forwardGears() == 1 && aliases.spec().reverseGears() == 0;
        assert aliases.spec().idleRpm() == PowertrainSpec.WHEEL.idleRpm();
        assert aliases.forward()[0].shiftRpm() == 5000f;
        assert aliases.spec().sound().equals("test:engine");

        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            PowertrainSyncMessage.encode(new PowertrainSyncMessage(profiles), buf);
            buf.markReaderIndex();
            assert buf.readVarInt() == profiles.size();
            while (buf.isReadable()) {
                var key = buf.readResourceLocation();
                var json = JsonParser.parseString(buf.readUtf()).getAsJsonObject();
                assert json.getAsJsonObject("spec").keySet().equals(java.util.Set.of(
                        "idleRpm", "maxRpm", "forwardGears", "reverseGears", "pitchIdle", "pitchMax",
                        "throttleRpmBoost", "shiftDownRpm", "shiftDownRpmStep", "steerDroop", "steerSpeedFloor", "sound"));
                if (profiles.get(key).forward() != null) {
                    assert json.getAsJsonArray("forward").get(0).getAsJsonObject().keySet()
                            .equals(java.util.Set.of("topSpeed", "shiftRpm", "torque", "rpmRate"));
                }
            }
            buf.resetReaderIndex();
            loader.apply(Map.of(), null, null);
            assert PowertrainSpecLoader.customCount() == 0;
            var received = PowertrainSyncMessage.decode(buf).profiles();
            PowertrainSpecLoader.replaceAll(received);
            assert profiles.keySet().equals(received.keySet());
            profiles.forEach((id, profile) -> {
                assert profile.spec().equals(PowertrainSpecLoader.find(id));
                assert Arrays.equals(profile.forward(), PowertrainSpecLoader.gearTable(id, false));
                assert Arrays.equals(profile.reverse(), PowertrainSpecLoader.gearTable(id, true));
            });
            assert !buf.isReadable();
        } finally {
            buf.release();
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.tryParse("dragonrise_reforge:" + path);
    }
}
