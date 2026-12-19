package com.redabysslucia.dragonrise_reforge;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsModel;
import com.atsuishio.superbwarfare.data.DataLoader;
import com.atsuishio.superbwarfare.data.vehicle.DefaultVehicleData;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.model.VehicleSkeleton;
import com.atsuishio.superbwarfare.resource.vehicle.DefaultVehicleResource;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import kotlinx.serialization.json.JsonKt;
import kotlin.Unit;
import com.atsuishio.superbwarfare.physics.GroundVehicleLayouts;
import com.atsuishio.superbwarfare.physics.VehicleMassPlan;
import com.atsuishio.superbwarfare.physics.air.AirVehicleSpecResolver;
import com.atsuishio.superbwarfare.physics.tracked.TrackedVehicleCompiler;
import com.atsuishio.superbwarfare.physics.tracked.TrackedVehicleDefinitions;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

/**
 * Run with gradlew vehicleDataTest. Uses SBW's production serializers with the
 * vanilla registries initialized. No game world or client is launched.
 */
public final class VehicleDataTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    public static void main(String[] args) throws Exception {
        Path dir = args.length > 0 ? Path.of(args[0]) : RESOURCES.resolve("data/dragonrise_reforge/sbw/vehicles");
        var out = System.out;
        var err = System.err;
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError e) {
            // ForgeGradle's standalone JVM has no ModLauncher event transformer.
            // Registries are ready when Forge attempts its final network hook.
            Throwable cause = e;
            while (cause.getCause() != null) cause = cause.getCause();
            if (!(cause instanceof NoSuchMethodException)
                    || !"net.minecraftforge.network.NetworkEvent.<init>()".equals(cause.getMessage())) throw e;
        }
        // Vanilla redirects stdout to the game logger. Keep Gradle test diagnostics on the console.
        System.setOut(out);
        System.setErr(err);

        var json = JsonKt.Json(DataLoader.INSTANCE.getJSON(), builder -> {
            builder.setIgnoreUnknownKeys(false);
            return Unit.INSTANCE;
        });
        var codec = DefaultVehicleData.Companion.serializer();
        int vehicles = 0, weapons = 0, ground = 0, tracked = 0, air = 0, failed = 0;
        try (var files = Files.list(dir)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
                String id = "dragonrise_reforge:" + file.getFileName().toString().replaceFirst("\\.json$", "");
                String phase = "vehicle";
                try {
                    var source = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                    source.remove("ID"); // The only top-level exception in SBW DataValidator.
                    var data = json.decodeFromString(codec, source.toString());
                    data.setId(id);
                    data.limit();
                    phase = "weapons";
                    // DefaultVehicleData keeps raw weapon JSON (including templates) until first use.
                    var decoded = data.weapons();
                    if (!decoded.keySet().equals(data.weaponKeys())) {
                        throw new IllegalStateException("Missing weapon after template expansion");
                    }
                    weapons += decoded.size();
                    phase = "model and control bindings";
                    var path = RESOURCES.resolve("assets/dragonrise_reforge/sbw/vehicles").resolve(file.getFileName());
                    var manifest = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                    manifest.remove("ID");
                    json.decodeFromString(DefaultVehicleResource.Companion.serializer(), manifest.toString());
                    checkBindings(data, source, manifest);
                    phase = "physics";
                    switch (data.getEngineType()) {
                        case TRACK, WHEEL, WHEELCHAIR -> {
                            if (checkGround(data)) tracked++;
                            ground++;
                        }
                        case AIRCRAFT, HELICOPTER, AIRSHIP -> {
                            checkAir(data);
                            air++;
                        }
                        default -> { }
                    }
                    vehicles++;
                } catch (Exception e) {
                    err.println(file.getFileName() + " [" + phase + "] " + e.getMessage());
                    if (failed++ == 0) e.printStackTrace(err);
                }
            }
        }
        out.printf("Vehicles: %d passed, %d failed. Weapons: %d, ground: %d, tracked: %d, air: %d%n",
                vehicles, failed, weapons, ground, tracked, air);
        if (vehicles == 0 || failed != 0) throw new AssertionError("Vehicle data regression");
    }

    private static JsonObject asset(JsonElement path) throws Exception {
        var location = path.getAsString().split(":", 2);
        var file = RESOURCES.resolve("assets").resolve(location[0]).resolve(location[1]);
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static void checkBindings(DefaultVehicleData data, JsonObject source, JsonObject manifest) throws Exception {
        var model = manifest.getAsJsonArray("Models").get(0).getAsJsonObject();
        var skeleton = new VehicleSkeleton(asset(model.get("Model")),
                manifest.has("Animation") ? asset(manifest.get("Animation")) : null);
        Set<String> ids = new HashSet<>();
        for (var turret : data.getTurrets()) {
            if (!ids.add(turret.getId()) || (!turret.getParent().isBlank() && !ids.contains(turret.getParent())))
                throw new IllegalStateException("Invalid turret tree for " + turret.getId());
            if (skeleton.bindPivot(turret.getYawBone()) == null
                    || !skeleton.isDescendantOf(turret.getPitchBone(), List.of(turret.getYawBone())))
                throw new IllegalStateException("Invalid turret bones for " + turret.getId());
            if (turret.getBarrelPitchRange().x > turret.getBarrelPitchRange().y
                    || turret.getTurretYawRange().x > turret.getTurretYawRange().y)
                throw new IllegalStateException("Reversed turret limits for " + turret.getId());
        }
        for (var seat : data.seats()) {
            if (!ids.containsAll(seat.turrets()) || !data.weaponKeys().containsAll(seat.weapons()))
                throw new IllegalStateException("Invalid seat: " + seat.turrets() + " / " + seat.weapons());
        }
        if (data.getAutomation() != null && data.getAutomation().getEnabled()
                && data.automationBindings().size() != data.getAutomation().getControllers().size())
            throw new IllegalStateException("Unresolved automation controller");
        checkReferences(source, skeleton, ids);
    }

    // Include nested ammo overrides, which SBW may only evaluate when the player switches ammunition.
    private static void checkReferences(JsonElement value, VehicleSkeleton skeleton, Set<String> ids) {
        if (value.isJsonArray()) {
            value.getAsJsonArray().forEach(element -> checkReferences(element, skeleton, ids));
        } else if (value.isJsonObject()) {
            value.getAsJsonObject().entrySet().forEach(entry -> checkReferences(entry.getValue(), skeleton, ids));
        } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            var name = value.getAsString();
            if (name.startsWith("dummy_dr_") && skeleton.bindPivot(name) == null)
                throw new IllegalStateException("Missing locator " + name);
            if ((name.startsWith("Turret:") || name.startsWith("Barrel:")) && !ids.contains(name.substring(7)))
                throw new IllegalStateException("Unknown turret " + name);
        }
    }

    private static boolean checkGround(DefaultVehicleData data) throws Exception {
        var physics = data.getPhysics();
        var track = physics.getTracked();
        if (data.getEngineType() == EngineType.TRACK && track == null
                && physics.getModel() != VehiclePhysicsModel.WHEEL_JOINT) {
            throw new IllegalStateException("Missing track definition or suspension override");
        }
        Vec3 reference = track == null ? Vec3.ZERO : track.getChassisOrigin();
        var layout = GroundVehicleLayouts.INSTANCE.resolve(data, reference);
        if (!layout.getValid()) throw new IllegalStateException(layout.getReason());
        if (track == null) return false;

        Path model = RESOURCES.resolve(TrackedVehicleDefinitions.INSTANCE.modelPath(track));
        var result = TrackedVehicleCompiler.INSTANCE.compile(data.getId(), track, Files.readString(model));
        if (result.getSpec() == null) throw new IllegalStateException(result.getFindings().toString());
        // Check chassis mass closure without entity-specific turret articulation.
        var plan = VehicleMassPlan.Companion.tracked(data.getMass() * 1000f, result.getSpec(), physics,
                false, null, null);
        if (!plan.getValid()) throw new IllegalStateException(plan.getProblems().toString());
        return true;
    }

    private static void checkAir(DefaultVehicleData data) {
        var model = switch (data.getEngineType()) {
            case AIRCRAFT -> VehiclePhysicsModel.FIXED_WING_MULTIBODY;
            case HELICOPTER -> VehiclePhysicsModel.HELICOPTER_MULTIBODY;
            case AIRSHIP -> VehiclePhysicsModel.AIRSHIP_MULTIBODY;
            default -> throw new IllegalArgumentException("Unexpected airborne engine");
        };
        float mass = data.getMass() * 1000f;
        // The landing gear resolver accepts a fallback hull in the absence of a live entity.
        var spec = AirVehicleSpecResolver.INSTANCE.resolve(data.getId(), data, data.getPhysics(),
                mass, List.of(), 1, model);
        if (spec == null || (data.getEngineType() != EngineType.AIRSHIP && spec.getSkidFeet().isEmpty()
                && (spec.getGearStations().isEmpty() || spec.getGearStations().size() != data.getWheels().size()))) {
            throw new IllegalStateException("Unresolved landing gear");
        }
        var plan = VehicleMassPlan.Companion.air(mass, false, spec.getGearStations().size(),
                spec.getGearMassFraction(), null, null, false, 0f);
        if (!plan.getValid()) throw new IllegalStateException(plan.getProblems().toString());
    }
}
