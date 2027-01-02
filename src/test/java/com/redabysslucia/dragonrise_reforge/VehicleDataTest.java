package com.redabysslucia.dragonrise_reforge;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsModel;
import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsRegistry;
import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.data.DataLoader;
import com.atsuishio.superbwarfare.data.vehicle.DefaultVehicleData;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.data.vehicle.subdata.OBBInfo;
import com.atsuishio.superbwarfare.data.vehicle.subdata.WheelSide;
import com.atsuishio.superbwarfare.entity.vehicle.model.VehicleSkeleton;
import com.atsuishio.superbwarfare.entity.vehicle.utils.VehicleObbSpace;
import com.atsuishio.superbwarfare.physics.AirPhysicsPolicy;
import com.atsuishio.superbwarfare.physics.ChassisBody;
import com.atsuishio.superbwarfare.physics.ChassisJointModuleKt;
import com.atsuishio.superbwarfare.physics.ChassisSection;
import com.atsuishio.superbwarfare.physics.GroundVehicleLayouts;
import com.atsuishio.superbwarfare.physics.NativeAirPlan;
import com.atsuishio.superbwarfare.physics.NativeHullBox;
import com.atsuishio.superbwarfare.physics.NativeHullPlan;
import com.atsuishio.superbwarfare.physics.NativeTrackedBeltVisualPlan;
import com.atsuishio.superbwarfare.physics.NativeTrackedPlan;
import com.atsuishio.superbwarfare.physics.NativeTrackedWheelPlan;
import com.atsuishio.superbwarfare.physics.NativeWheeledPlan;
import com.atsuishio.superbwarfare.physics.TrackedPhysicsPolicy;
import com.atsuishio.superbwarfare.physics.TrackedSideBoneInputs;
import com.atsuishio.superbwarfare.physics.VehicleMassKt;
import com.atsuishio.superbwarfare.physics.WheelStationSpec;
import com.atsuishio.superbwarfare.physics.WheeledPhysicsPolicy;
import com.atsuishio.superbwarfare.physics.tracked.TrackSideDefinition;
import com.atsuishio.superbwarfare.physics.tracked.TrackedDefinitionValidator;
import com.atsuishio.superbwarfare.physics.tracked.render.TrackedBeltPath;
import com.atsuishio.superbwarfare.resource.model.VehicleModelReloadListener;
import com.atsuishio.superbwarfare.resource.vehicle.DefaultVehicleResource;
import com.atsuishio.superbwarfare.tools.OBB;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.GsonUtil;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.BedrockModelPOJO;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakerOptions;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.redabysslucia.dragonrise_reforge.client.animation.VehicleTrackAnimation;
import com.redabysslucia.dragonrise_reforge.client.model.entity.VehicleSurfaceSeparationTest;
import com.redabysslucia.dragonrise_reforge.powertrain.TrackGrounding;
import kotlin.Pair;
import kotlin.Unit;
import kotlinx.serialization.json.JsonKt;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Run with gradlew vehicleDataTest. Uses SBW's production serializers with the
 * vanilla registries initialized. No game world or client is launched.
 */
public final class VehicleDataTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Set<String> OBSERVERS = Set.of("2s38", "bmd4m", "bmpt72", "btr90", "cv90",
            "k1a1", "l1a2", "leopard2a4", "leopard2a7", "m3a3", "merkava_mk4", "puma", "strv103",
            "vn20", "zbd04a", "zbd05", "zbl08", "zsu234");
    private static final Set<String> ARMED_COMMANDERS = Set.of("2s25m", "amx56", "cm34", "m1128",
            "m1a2sepv1", "project640", "vt4a1", "vt4b", "ztq15", "ztz99a", "ztz99ah", "ztz99bh");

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
        VehicleSurfaceSeparationTest.check();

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
                    // The DR data pack listener consumes these seat extensions separately.
                    // Keep SBW's strict decoder for every other field.
                    var seats = source.get("Seats");
                    if (seats != null && seats.isJsonArray()) {
                        for (var seat : seats.getAsJsonArray()) checkSeatExtensions(seat);
                    } else {
                        checkSeatExtensions(seats);
                    }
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
                    var skeleton = checkBindings(data, source, manifest);
                    phase = "physics";
                    var model = VehiclePhysicsRegistry.resolveModel(id, data);
                    var masses = checkMass(data, skeleton, model);
                    switch (data.getEngineType()) {
                        case FIXED -> {
                            if (!decoded.isEmpty() && !Double.valueOf(0).equals(data.getPhysics().getRecoilFactor()))
                                throw new IllegalStateException("A fixed weapon can impart recoil to its base");
                        }
                        case TRACK, WHEEL, WHEELCHAIR -> {
                            GroundVehiclePartsTest.check(data, source);
                            if (checkGround(data, source, skeleton, model, masses)) tracked++;
                            ground++;
                        }
                        case SHIP -> checkDriveSpeeds(source);
                        case AIRCRAFT, HELICOPTER, AIRSHIP, DRONE, FPV_DRONE, TOM6 -> {
                            checkAir(data, skeleton, model, masses);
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

    private static void checkSeatExtensions(JsonElement seat) {
        if (seat == null || !seat.isJsonObject()) return;
        var vision = seat.getAsJsonObject().remove("HasNightVision");
        if (vision == null || !vision.isJsonPrimitive() || !vision.getAsJsonPrimitive().isBoolean())
            throw new IllegalStateException("Expected an explicit boolean HasNightVision on " + seat.getAsJsonObject().get("Position"));
        var texture = seat.getAsJsonObject().remove("OverlayTexture");
        if (texture == null) return;
        if (!texture.isJsonPrimitive() || !texture.getAsJsonPrimitive().isString())
            throw new IllegalStateException("Invalid seat overlay " + texture);
        String raw = texture.getAsString().trim();
        // An empty string explicitly disables the overlay (for example, the FAV).
        if (Set.of("", "none", "off", "false", "null", "-").contains(raw.toLowerCase(Locale.ROOT))) return;
        var id = net.minecraft.resources.ResourceLocation.tryParse(raw);
        if (id == null || !Files.isRegularFile(RESOURCES.resolve("assets")
                .resolve(id.getNamespace()).resolve(id.getPath())))
            throw new IllegalStateException("Missing seat overlay " + texture);
    }

    private static JsonObject asset(JsonElement path) throws Exception {
        var location = path.getAsString().split(":", 2);
        var file = RESOURCES.resolve("assets").resolve(location[0]).resolve(location[1]);
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static VehicleSkeleton checkBindings(DefaultVehicleData data, JsonObject source, JsonObject manifest) throws Exception {
        var model = manifest.getAsJsonArray("Models").get(0).getAsJsonObject();
        var track = data.getPhysics().getTracked();
        if (track != null && !track.getModel().equals(model.get("Model").getAsString()))
            throw new IllegalStateException("Tracked physics references a different model");
        var geometry = asset(model.get("Model"));
        var animation = manifest.has("Animation") ? asset(manifest.get("Animation")) : null;
        var skeleton = new VehicleSkeleton(geometry, animation);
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
        if (data.getEngineType().getUsesGroundMotor()) checkDismounts(data, skeleton);
        checkRoofGunners(data, skeleton);
        String name = data.getId().substring(data.getId().indexOf(':') + 1);
        checkTransportSeats(name, data, skeleton);
        int combinedSeats = switch (name) {
            case "bmd_1", "bmd_2", "bmd_3" -> 6;
            case "btr_d" -> 12;
            case "btr_60" -> 10;
            case "btr_80" -> 9;
            case "mtlb_strela10" -> 2;
            case "t10m" -> 3;
            default -> 0;
        };
        if (combinedSeats != 0) {
            var gunner = data.seats().get(0);
            if (data.seats().size() != combinedSeats || !gunner.turrets().contains("main")
                    || !new HashSet<>(gunner.weapons()).equals(data.weaponKeys())
                    || !skeleton.isDescendantOf(gunner.getPosition(), List.of("turret"))
                    || !skeleton.isDescendantOf(gunner.getCameraPos().getPosition(), List.of("barrel"))
                    || data.seats().stream().skip(1).anyMatch(seat -> !seat.weapons().isEmpty()
                            || !seat.turrets().isEmpty()))
                throw new IllegalStateException("Seat 1 must combine driver and gunner controls on " + name);
        }
        if (name.equals("mtlb")) {
            var driver = data.seats().get(0);
            var gunner = data.seats().get(1);
            if (!driver.weapons().isEmpty() || !driver.turrets().isEmpty() || !driver.getCanRotateHead()
                    || !gunner.weapons().equals(List.of("MachineGun")) || !gunner.turrets().equals(List.of("main"))
                    || !skeleton.isDescendantOf("dummy_dr_MachineGun_muzzle0", List.of("barrel"))
                    || !skeleton.isDescendantOf(gunner.getCameraPos().getPosition(), List.of("barrel")))
                throw new IllegalStateException("MT-LB requires a separate driver and a second-seat PKT gunner");
        }
        if (OBSERVERS.contains(name) || ARMED_COMMANDERS.contains(name))
            checkCommander(data, geometry, skeleton, name);
        if (Set.of("dragonrise_reforge:mi4", "dragonrise_reforge:mi8").contains(data.getId()))
            checkMilRig(data, geometry, skeleton);
        if (source.has("OBB") && source.getAsJsonArray("OBB").asList().stream()
                .anyMatch(entry -> entry.getAsJsonObject().has("Bone"))) {
            checkArmorModel(data, source, geometry, skeleton);
            checkLandingGear(data, skeleton, animation);
            if (data.getId().equals("dragonrise_reforge:challenger_1_mk3")) {
                var skin = asset(new JsonPrimitive(model.get("Model").getAsString()
                        .replace(".geo.json", "_granby.geo.json")));
                var skinSkeleton = new VehicleSkeleton(skin, null);
                checkReferences(source, skinSkeleton, ids);
                checkDismounts(data, skinSkeleton);
                checkRoofGunners(data, skinSkeleton);
                checkArmorModel(data, source, skin, skinSkeleton);
            }
        }
        return skeleton;
    }

    private static void checkCommander(DefaultVehicleData data, JsonObject geometry, VehicleSkeleton skeleton, String name) {
        boolean armed = ARMED_COMMANDERS.contains(name);
        var seat = data.seats().get(1);
        var camera = seat.getCameraPos();
        var mounts = seat.turrets();
        if (!seat.getBanHand() || !seat.getHidePassenger() || seat.weapons().isEmpty() == armed
                || mounts.contains("main") || camera == null || skeleton.bindPivot(seat.getPosition()) == null
                || skeleton.bindPivot(seat.getDismountInfo().getPosition()) == null)
            throw new IllegalStateException("Invalid commander seat");
        boolean front = Set.of("ztz99a", "ztz99ah", "ztz99bh").contains(name);
        String sight = Set.of("puma", "merkava_mk4", "strv103").contains(name) ? "passenger" : "commander";
        var expected = !armed ? List.of(sight) : front ? List.of("station", sight, "commander_front")
                : List.of("station", sight);
        if (!mounts.equals(expected)) throw new IllegalStateException("Wrong observation mounts " + mounts);
        var primary = data.getTurrets().stream().filter(t -> t.getId().equals(mounts.get(0))).findFirst().orElseThrow();
        String direction = armed ? primary.getPitchBone() : "Barrel:" + sight;
        if (!direction.equals(camera.getDirection()) || !direction.equals(camera.getZoomDirection()))
            throw new IllegalStateException("Sight is detached from the aiming direction");
        var baked = BakedBedrockModel.bake(GsonUtil.CLIENT_GSON.fromJson(geometry, BedrockModelPOJO.class),
                BakerOptions.defaults().withPreservedBoneRegexes(VehicleModelReloadListener.INSTANCE
                        .preservedBones(data.getPhysics().getTracked())));
        var model = new VehicleModelInstance(baked);
        model.resetPose();
        var main = data.getTurrets().get(0);
        var barrel = skeleton.anchor(main.getPitchBone());
        String eye = camera.getPosition(), zoom = camera.getZoomPosition();
        var start = skeleton.anchor(eye);
        if (start == null || !start.equals(skeleton.anchor(zoom), 1e-6))
            throw new IllegalStateException("Zoom moves the commander eye");
        if ("puma".equals(name)) {
            for (String bone : List.of("move_gunner_sight", "move_missile_rack", "move_spike_0", "move_spike_1"))
                if (model.getBone(bone) == null) throw new IllegalStateException("Merged Puma bone " + bone);
            var first = skeleton.anchor("muzzle_2_0_0");
            var second = skeleton.anchor("muzzle_2_0_1");
            skeleton.rotatePitch("move_missile_rack", .4f);
            if (first == null || second == null || first.equals(second, 1e-6)
                    || first.equals(skeleton.anchor("muzzle_2_0_0"), 1e-6)
                    || second.equals(skeleton.anchor("muzzle_2_0_1"), 1e-6)
                    || !start.equals(skeleton.anchor(eye), 1e-6))
                throw new IllegalStateException("Puma missile rack and observer must move independently");
            skeleton.pose(0f, java.util.Map.of());
        }
        for (var t : data.getTurrets()) {
            if (!mounts.contains(t.getId())) continue;
            if (model.getBone(t.getYawBone()) == null || model.getBone(t.getPitchBone()) == null)
                throw new IllegalStateException("Baking merged a commander axis " + t.getId());
            if (t.getId().equals(front ? "commander_front" : sight)
                    && !skeleton.isDescendantOf(eye, List.of(t.getYawBone())))
                throw new IllegalStateException("Eye on wrong sight " + eye);
            if (armed && (!t.getTurnSpeed().equals(primary.getTurnSpeed())
                    || !t.getBarrelPitchRange().equals(primary.getBarrelPitchRange())
                    || !t.getTurretYawRange().equals(primary.getTurretYawRange())))
                throw new IllegalStateException("Sight limits differ from weapon limits");
            skeleton.rotateYaw(t.getYawBone(), 1.2f);
            skeleton.rotatePitch(t.getPitchBone(), .2f);
        }
        if (start.equals(skeleton.anchor(eye), 1e-6) || !skeleton.anchor(eye).equals(skeleton.anchor(zoom), 1e-6)
                || !barrel.equals(skeleton.anchor(main.getPitchBone()), 1e-6))
            throw new IllegalStateException("Sight rotation or main barrel isolation failed");
        skeleton.pose(0f, java.util.Map.of());
    }

    private static void checkMilRig(DefaultVehicleData data, JsonObject geometry, VehicleSkeleton skeleton) {
        var patterns = VehicleModelReloadListener.INSTANCE.preservedBones(data.getPhysics().getTracked());
        var baked = BakedBedrockModel.bake(GsonUtil.CLIENT_GSON.fromJson(geometry, BedrockModelPOJO.class),
                BakerOptions.defaults().withPreservedBoneRegexes(patterns));
        var model = new VehicleModelInstance(baked);
        model.resetPose();
        for (String rotor : List.of("move_propeller", "move_tailPropeller"))
            if (model.getBone(rotor) == null) throw new IllegalStateException("Merged rotor " + rotor);
        if (model.getBone("move_windscreen") == null)
            throw new IllegalStateException(data.getId() + " glazing merged into the opaque fuselage");
        for (var turret : data.getTurrets()) {
            String side = turret.getId(), pitch = turret.getPitchBone(), yaw = turret.getYawBone();
            String muzzle = "dummy_dr_" + side + "_muzzle";
            for (String bone : List.of(yaw, pitch, muzzle, "dummy_dr_" + side + "_eye", "dummy_dr_" + side + "_sight")) {
                if (model.getBone(bone) == null) throw new IllegalStateException("Merged PKM bone " + bone);
                if (bone.startsWith("dummy_") && !skeleton.isDescendantOf(bone, List.of(pitch)))
                    throw new IllegalStateException("Detached PKM anchor " + bone);
            }
            String other = "dummy_dr_" + (side.equals("left") ? "right" : "left") + "_muzzle";
            var fixed = skeleton.anchor(other);
            for (int offset = -56; offset <= 56; offset += 4) {
                skeleton.rotateYaw(yaw, (float) Math.toRadians(turret.getDefaultBarrelDirection().y + offset));
                for (int elevation = -42; elevation <= 23; elevation += 5) {
                    skeleton.rotatePitch(pitch, (float) Math.toRadians(elevation));
                    var bore = skeleton.anchor(pitch).transformPosition(new org.joml.Vector3d(0, 0, -.805));
                    var tip = skeleton.anchor(muzzle).getTranslation(new org.joml.Vector3d());
                    if (bore.distance(tip) > 1e-5 || !fixed.equals(skeleton.anchor(other), 1e-8))
                        throw new IllegalStateException("Misaligned or coupled PKM " + side);
                }
            }
            skeleton.pose(0f, java.util.Map.of());
        }
    }

    // Check the actual standing volume. SBW can otherwise accept a crouching or swimming pose
    // at a blocked exit even when the anchor itself lies just outside the vehicle.
    private static void checkDismounts(DefaultVehicleData data, VehicleSkeleton skeleton) {
        var origins = new HashMap<String, Vector3d>();
        for (var turret : data.getTurrets()) {
            origins.put("Turret:" + turret.getId(), pivot(skeleton, turret.getYawBone()));
            origins.put("Barrel:" + turret.getId(), pivot(skeleton, turret.getPitchBone()));
        }
        var blockers = new ArrayList<OBB>();
        var zero = new Vector3d();
        for (var entry : data.getObb()) {
            if (entry.isBodyReference()) continue;
            var origin = origins.getOrDefault(entry.getTransform(), zero);
            for (var box : bindBoxes(entry, skeleton, origin)) {
                blockers.add(new OBB(box.getCenter(), box.getHalfExtents(), box.getRotation(),
                        entry.getPart(), entry.getTurretId()));
            }
        }
        for (var seat : data.seats()) {
            var exit = seat.getDismountInfo();
            var anchor = exit == null ? null : skeleton.anchor(exit.getPosition());
            if (anchor == null)
                throw new IllegalStateException("Missing dismount anchor for " + seat.getPosition());
            var feet = anchor.getTranslation(new Vector3d()).mul(-1, 1, -1);
            var standing = EntityType.PLAYER.getDimensions().makeBoundingBox(feet.x, feet.y, feet.z);
            if (!feet.isFinite() || VehicleObbSpace.intersectsPoseBlocker(blockers, standing))
                throw new IllegalStateException("Blocked dismount " + seat.getPosition() + " -> " + exit.getPosition());
        }
    }

    private static void checkTransportSeats(String name, DefaultVehicleData data, VehicleSkeleton skeleton) {
        // Lowest inside roof over the seated head, in model pixels. The open Iltis has no roof.
        double ceiling = switch (name) {
            case "man_kat_6x6", "man_kat_8x8_supply" -> 56;
            case "man_630_l2ae_supply" -> 52.8;
            case "daimlerbenz_typ1017" -> 55.4;
            case "unimog_s_404" -> 43.5;
            case "iltis" -> 35.7;
            case "iltis_trans" -> Double.POSITIVE_INFINITY;
            case "bv206" -> 40.8;
            default -> 0;
        };
        if (ceiling == 0) return;
        for (var seat : data.seats()) {
            if (seat.getCameraPos() != null || seat.getHidePassenger() || !seat.getCanRotateHead()
                    || seat.getMinYaw() >= 0 || seat.getMaxYaw() <= 0 || seat.getSensitivity().y <= 0)
                throw new IllegalStateException("Transport seat needs a visible rider and free look: " + seat.getPosition());
            var feet = skeleton.bindPivot(seat.getPosition());
            // Allow 32 model pixels for a rider including the tilted head and outer layer.
            if (feet == null || feet.y * 16 + 32 * data.getPassengerRenderScale() >= ceiling)
                throw new IllegalStateException("Insufficient headroom at " + seat.getPosition());
        }
    }

    private static void checkRoofGunners(DefaultVehicleData data, VehicleSkeleton skeleton) {
        for (var seat : data.seats()) {
            boolean standing = "MachineGunStand".equals(seat.pose);
            if (!standing && !(seat.getCanRotateBody() && !seat.turrets().isEmpty() && !seat.getHidePassenger()))
                continue;
            if (!seat.getCanRotateHead() || !seat.getCanRotateBody())
                throw new IllegalStateException("Locked gunner orientation " + seat.getPosition());
            var mount = data.getTurrets().stream().filter(t -> seat.turrets().contains(t.getId()))
                    .findFirst().orElseThrow();
            // A roof hatch moves with the supporting turret, independently of the weapon on top.
            if (!mount.getParent().isBlank()) {
                var support = data.getTurrets().stream().filter(t -> t.getId().equals(mount.getParent()))
                        .findFirst().orElseThrow();
                if (!skeleton.isDescendantOf(seat.getPosition(), List.of(support.getYawBone())))
                    throw new IllegalStateException("Gunner detached from main turret " + seat.getPosition());
                skeleton.rotateYaw(support.getYawBone(), 0.6f);
            }
            var hatch = skeleton.anchor(seat.getPosition());
            for (int degrees : new int[]{90, -90, 180}) {
                skeleton.rotateYaw(mount.getYawBone(), (float) Math.toRadians(degrees));
                skeleton.rotatePitch(mount.getPitchBone(), 0.4f);
                if (!hatch.equals(skeleton.anchor(seat.getPosition()), 1e-8))
                    throw new IllegalStateException("Gunner moved with weapon " + seat.getPosition());
            }
            skeleton.pose(0f, java.util.Map.of());
            if (!standing) continue;
            if (seat.getHidePassenger() || Boolean.TRUE.equals(seat.isEnclosed()) || seat.getDamageAbsorbRate() >= 1)
                throw new IllegalStateException("Protected roof gunner " + seat.getPosition());
            var feet = skeleton.bindPivot(seat.getPosition());
            if (data.getId().equals("dragonrise_reforge:challenger_1_mk3")) {
                // Both finishes share the same hatch rim. The hatch pivot is its hinge, not its centre.
                if (!skeleton.isDescendantOf(seat.getPosition(), List.of("cupola"))
                        || skeleton.isDescendantOf(seat.getPosition(), List.of("commanderHatch", "passengerWeaponStation"))
                        || feet.distance(10.13 / 16, 32.6 / 16, 4.62 / 16) > 1e-6)
                    throw new IllegalStateException("Challenger roof gunner off the hatch centre: " + feet);
            }
            // In Bedrock coordinates +Z is behind the breech. Check the player's normal eye level.
            var eye = feet.add(0, 1.62, 0);
            var joint = skeleton.bindPivot(mount.getPitchBone());
            if (eye.z <= joint.z || eye.y <= joint.y || eye.distance(joint) > 1.4)
                throw new IllegalStateException("Gunner misplaced relative to " + mount.getPitchBone());
        }
    }

    private static void checkArmorModel(DefaultVehicleData data, JsonObject source, JsonObject geometry,
                                        VehicleSkeleton skeleton) {
        var track = data.getPhysics().getTracked();
        var patterns = new HashSet<>(VehicleModelReloadListener.INSTANCE.preservedBones(track));
        // During a cold client load the model may bake before physics data is registered.
        // Do not force preservation of the joint bones here; they must survive that bake.
        // Standalone tests do not apply VehicleModelBonePatternMixin.
        patterns.add(VehicleTrackAnimation.GUIDE_BONE_PATTERN);
        var baked = BakedBedrockModel.bake(GsonUtil.CLIENT_GSON.fromJson(geometry, BedrockModelPOJO.class),
                BakerOptions.defaults().withPreservedBoneRegexes(patterns));
        var model = new VehicleModelInstance(baked);
        model.resetPose();
        for (var body : data.getPhysics().getBodies()) {
            if (model.getBone(body.getBone()) == null)
                throw new IllegalStateException("Chassis pivot merged during baking: " + body.getBone());
        }
        List<String> vanes = switch (data.getId()) {
            case "dragonrise_reforge:bmd_1", "dragonrise_reforge:bmd_2" -> List.of("move_vane_L", "move_vane_R");
            case "dragonrise_reforge:bmd_3" -> List.of("move_vane_full");
            default -> List.of();
        };
        for (String vane : vanes) {
            if (model.getBone(vane) == null || !skeleton.isDescendantOf(vane, List.of("base"))
                    || skeleton.isDescendantOf(vane, List.of("turret")))
                throw new IllegalStateException("Missing or detached bow vane: " + vane);
        }
        if (data.getId().equals("dragonrise_reforge:bv206")) {
            for (String suffix : List.of("LF", "RF", "LR", "RR")) {
                String prefix = "move_belt" + suffix + "_";
                String parent = suffix.endsWith("F") ? "move_cab" : "move_rear";
                for (int i = 0; i < 93; ++i) {
                    if (model.getBone(prefix + i) == null || !skeleton.isDescendantOf(prefix + i, List.of(parent)))
                        throw new IllegalStateException("Detached belt link: " + prefix + i);
                }
            }
        }
        for (var entry : source.getAsJsonArray("OBB")) {
            var box = entry.getAsJsonObject();
            if (!box.has("Bone")) continue;
            String bone = box.get("Bone").getAsString();
            var cubes = skeleton.bindCubes(bone);
            if (cubes == null || cubes.isEmpty() || model.getBone(bone) == null || model.getBone(bone).visible)
                throw new IllegalStateException("Missing or visible OBB bone " + bone);
            var position = box.getAsJsonArray("Position");
            var size = box.getAsJsonArray("Size");
            var center = new org.joml.Vector3d(position.get(0).getAsDouble(),
                    position.get(1).getAsDouble(), position.get(2).getAsDouble());
            if (box.has("Turret")) {
                var turret = data.getTurrets().stream()
                        .filter(t -> t.getId().equals(box.get("Turret").getAsString())).findFirst().orElseThrow();
                String parent = box.get("Transform").getAsString().startsWith("Barrel:")
                        ? turret.getPitchBone() : turret.getYawBone();
                if (!skeleton.isDescendantOf(bone, List.of(parent)))
                    throw new IllegalStateException(bone + " must follow " + parent);
                var pivot = skeleton.bindPivot(parent);
                center.add(-pivot.x, pivot.y, -pivot.z);
                skeleton.rotateYaw(turret.getYawBone(), 1.0f);
                skeleton.rotatePitch(turret.getPitchBone(), 0.2f);
                var posed = skeleton.posedCubes(bone).get(0);
                if (Math.abs(posed.getRotation().dot(cubes.get(0).getRotation())) > .9999)
                    throw new IllegalStateException("Stationary turret OBB " + bone);
                if (parent.equals(turret.getYawBone())) {
                    // The shell follows the yaw pivot even when the barrel pitches independently.
                    var yaw = new org.joml.Quaterniond().rotationY(1.0);
                    var local = new org.joml.Vector3d(center).sub(-pivot.x, pivot.y, -pivot.z);
                    var expected = yaw.transform(local).add(-pivot.x, pivot.y, -pivot.z);
                    if (posed.getCenter().distance(expected) > 1e-5
                            || Math.abs(yaw.mul(cubes.get(0).getRotation()).dot(posed.getRotation())) < 1.0 - 1e-9)
                        throw new IllegalStateException("Incorrect yaw pivot or tilt for " + bone);
                }
            }
            // Numeric fallback uses the turret/barrel pivot as origin. Bind cubes are vehicle-local.
            var cube = cubes.get(0);
            if (cube.getCenter().distance(center) > 1e-5 || cube.getHalfExtents().distance(
                    size.get(0).getAsDouble(), size.get(1).getAsDouble(), size.get(2).getAsDouble()) > 1e-5)
                throw new IllegalStateException("OBB fallback disagrees with bind pose for " + bone);
            if (box.has("CustomRotate")) {
                var angles = box.getAsJsonArray("CustomRotate");
                var rotation = new org.joml.Quaterniond()
                        .rotateY(Math.toRadians(angles.get(1).getAsDouble()))
                        .rotateX(Math.toRadians(angles.get(0).getAsDouble()))
                        .rotateZ(Math.toRadians(angles.get(2).getAsDouble()));
                if (Math.abs(rotation.dot(cube.getRotation())) < 1.0 - 1e-9)
                    throw new IllegalStateException("OBB rotation disagrees with bind pose for " + bone);
            }
        }
        // Aircraft use support stations, including numeric positions without render bones.
        // checkAir resolves them against the production landing gear plan.
        switch (data.getEngineType()) {
            case AIRCRAFT, HELICOPTER, AIRSHIP, DRONE, FPV_DRONE, TOM6 -> { return; }
            default -> { }
        }
        for (var wheel : data.getWheels()) {
            if (model.getBone(wheel.getName()) == null)
                throw new IllegalStateException("Wheel merged during baking: " + wheel.getName());
        }
        if (data.getEngineType() != EngineType.TRACK) return;
        if (track == null || track.getTrack().getAnimatedBelt() == null)
            throw new IllegalStateException("Missing dynamic belt");
        for (var side : List.of(track.getLeft(), track.getRight())) {
            var name = side.getLinkTemplateBone();
            int index = baked.getIndex(name);
            if (index < 0 || Arrays.stream(baked.cubeChunks()).noneMatch(c -> c.attachBoneIndex() == index))
                throw new IllegalStateException("No baked quads on " + name);
        }
    }

    private static void checkLandingGear(DefaultVehicleData data, VehicleSkeleton skeleton, JsonObject animation) {
        var boxes = new HashSet<String>();
        for (var entry : data.getObb()) {
            String bone = entry.getBone();
            if (bone == null || !bone.startsWith("obb_gear_")) continue;
            if (!boxes.add(bone) || entry.getMass() != 0 || entry.getMassBody() != null)
                throw new IllegalStateException("Duplicate or mass-bearing landing gear hitbox " + bone);
        }
        if (boxes.isEmpty()) return;
        var gear = data.getGearAnimations();
        var synced = data.getSyncedBones();
        // LandingGearModule already supplies the rolling colliders. SyncedBones keeps
        // hit-only children (including fixed tailwheels) out of the rigid airframe.
        boolean wheelBodies = data.getObb().stream().anyMatch(entry ->
                entry.getMassBody() != null && entry.getMassBody().startsWith("Wheel:"));
        if (wheelBodies && boxes.stream().anyMatch(box -> !skeleton.isDescendantOf(box, synced)))
            throw new IllegalStateException("Landing gear hitbox also contributes to the rigid airframe");
        if (gear.getUp() == null && gear.getDown() == null && boxes.containsAll(synced)) return;
        var clips = animation == null ? null : animation.getAsJsonObject("animations");
        if (synced.isEmpty() || clips == null || gear.getUp() == null || gear.getDown() == null
                || !clips.has(gear.getUp()) || !clips.has(gear.getDown()))
            throw new IllegalStateException("Incomplete landing gear animation bindings");
        var up = clips.getAsJsonObject(gear.getUp()).getAsJsonObject("bones");
        var down = clips.getAsJsonObject(gear.getDown()).getAsJsonObject("bones");
        // Fixed tailwheels may sit outside the two animated main legs.
        for (String bone : synced) {
            if (boxes.contains(bone)) continue;
            if (skeleton.bindPivot(bone) == null || !up.has(bone) || !down.has(bone)
                    || boxes.stream().noneMatch(box -> skeleton.isDescendantOf(box, List.of(bone))))
                throw new IllegalStateException("Missing landing gear channel or detached hitbox for " + bone);
        }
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

    private record MassInputs(List<NativeHullBox> hull, List<Pair<Vector3d, Float>> mounts,
                              List<Float> wheels, List<ChassisSection> sections) {}

    // ChassisJointModule resolves the nearest physical ancestor, including the bone itself.
    private static String chassisOwner(DefaultVehicleData data, VehicleSkeleton skeleton, String bone) {
        var bodies = data.getPhysics().getBodies();
        if (bone == null || bodies.isEmpty()) return "Hull";
        var nearest = skeleton.closestAncestor(bone, bodies.stream().map(ChassisBody::getBone).toList());
        return bodies.stream().filter(b -> b.getBone().equals(nearest))
                .map(ChassisBody::getId).findFirst().orElse("Hull");
    }

    private static String wheelOwner(DefaultVehicleData data, VehicleSkeleton skeleton, int sourceIndex) {
        // GroundVehicleLayouts reorders stations. SBW uses the original Position reference, not Name.
        var bone = data.getWheels().isEmpty() ? data.getObb().get(sourceIndex).getBone()
                : data.getWheels().get(sourceIndex).getPosition().getString();
        return chassisOwner(data, skeleton, bone);
    }

    // SBW's bind cubes already use vehicle axes, but skeleton pivots use Bedrock axes.
    private static Vector3d pivot(VehicleSkeleton skeleton, String name) {
        var p = skeleton.bindPivot(name);
        if (p == null || !p.isFinite()) throw new IllegalStateException("Missing pivot " + name);
        return p.mul(-1, 1, -1);
    }

    private static Vec3 wheelPosition(VehicleSkeleton skeleton, String name) {
        var p = pivot(skeleton, name);
        return new Vec3(p.x, p.y, p.z);
    }

    private static List<NativeHullBox> bindBoxes(OBBInfo entry, VehicleSkeleton skeleton, Vector3d origin) {
        var boxes = new ArrayList<NativeHullBox>();
        if (entry.getBone() != null) {
            var cubes = skeleton.bindCubes(entry.getBone());
            if (cubes != null) for (var cube : cubes) {
                var h = cube.getHalfExtents();
                if (Math.min(h.x, Math.min(h.y, h.z)) > 1e-3)
                    boxes.add(new NativeHullBox(cube.getCenter(), h, cube.getRotation(), 0, false));
            }
        } else {
            var h = entry.getSize();
            var p = entry.getPosition();
            var r = entry.getCustomRotate();
            if (Math.min(h.x, Math.min(h.y, h.z)) > 1e-3)
                boxes.add(new NativeHullBox(new Vector3d(p.x, p.y, p.z).add(origin), new Vector3d(h.x, h.y, h.z),
                        new Quaterniond().rotateYXZ(Math.toRadians(r.y), Math.toRadians(r.x), Math.toRadians(r.z)), 0, false));
        }
        if (boxes.isEmpty() && entry.getMass() > 0)
            throw new IllegalStateException("Positive mass without usable OBB geometry " + entry.getBone());
        return VehicleMassKt.withMassKg(boxes, entry.getMass() * 1000, false);
    }

    // Check the individual rigid bodies before asking SBW to assemble the chassis or airframe.
    // A geometry-free MassBody assigns mass to a joint's existing collider exactly once.
    private static MassInputs checkMass(DefaultVehicleData data, VehicleSkeleton skeleton, VehiclePhysicsModel model) {
        var pivots = new HashMap<String, Vector3d>();
        pivots.put("Hull", new Vector3d());
        var physics = data.getPhysics();
        var links = ChassisJointModuleKt.orderedJoints(physics);
        if (data.getId().equals("dragonrise_reforge:bv206")
                && (data.getEngineType() != EngineType.WHEEL || links.size() != 1))
            throw new IllegalStateException("Bv206 needs two articulated sections and wheel-joint suspension");
        if (!links.isEmpty() && (model != VehiclePhysicsModel.WHEEL_JOINT || physics.getTracked() != null))
            throw new IllegalStateException("Articulated chassis requires the native wheel-joint assembly");
        var bodyBones = new HashMap<String, String>();
        for (var body : physics.getBodies()) {
            bodyBones.put(body.getId(), body.getBone());
            // Numeric Body:* boxes are in the same root space as Hull, independent of the hinge pivot.
            if (!body.getId().equals("Hull")) pivots.put("Body:" + body.getId(), new Vector3d());
        }
        if (model != null && model.isEnabled() && !model.isAir()) {
            var turrets = data.getTurrets();
            if (model.isStaticTurret()) {
                if (turrets.isEmpty()) throw new IllegalStateException("Static mount has no main turret");
                turrets = List.of(turrets.stream().filter(t -> "main".equals(t.getId())).findFirst().orElse(turrets.get(0)));
            }
            for (var turret : turrets) {
                var id = turret.getId();
                if (model == VehiclePhysicsModel.TRACK_RUN && id.toLowerCase(Locale.ROOT).startsWith("move_port")) continue;
                // Even a nearly fixed mount such as the Strv 103 needs positive servo speeds and distinct stops.
                var speed = turret.getTurnSpeed();
                if (!Float.isFinite(speed.x) || !Float.isFinite(speed.y) || speed.x <= 0 || speed.y <= 0)
                    throw new IllegalStateException("Invalid TurnSpeed for " + id);
                var yaw = turret.getTurretYawRange();
                var pitch = turret.getBarrelPitchRange();
                if (yaw.x == yaw.y || pitch.x == pitch.y)
                    throw new IllegalStateException("Zero travel in physical turret " + id);
                pivots.put("Turret:" + id, pivot(skeleton, turret.getYawBone()));
                pivots.put("Barrel:" + id, pivot(skeleton, turret.getPitchBone()));
            }
        }
        var groups = new HashMap<String, List<NativeHullBox>>();
        var references = new HashMap<String, Float>();
        int indexedWheels = 0;
        for (int i = 0; i < data.getObb().size(); i++) {
            var entry = data.getObb().get(i);
            if (!Double.isFinite(entry.getMass()) || entry.getMass() < 0)
                throw new IllegalStateException("OBB[" + i + "] needs a finite non-negative Mass in tonnes");
            var key = entry.getMassBody();
            if (key != null && key.startsWith("Wheel:")) {
                indexedWheels++;
                continue;
            }
            if (model != null && model.isGround() &&
                    (entry.getPart() == OBB.Part.WHEEL_LEFT || entry.getPart() == OBB.Part.WHEEL_RIGHT)) continue;
            // VehiclePhysics.collectBoxes excludes animated hitboxes from the rigid airframe.
            if (model != null && model.isAir() && entry.getBone() != null
                    && skeleton.isDescendantOf(entry.getBone(), data.getSyncedBones())) {
                if (entry.getMass() != 0)
                    throw new IllegalStateException("Animated airframe OBB has mass: " + entry.getBone());
                continue;
            }
            if (key == null) key = "Hull";
            if (!pivots.containsKey(key)) throw new IllegalStateException("Unknown MassBody " + key);
            if (!links.isEmpty() && entry.getBone() != null && (key.equals("Hull") || key.startsWith("Body:"))) {
                var owner = chassisOwner(data, skeleton, entry.getBone());
                if (!key.equals(owner.equals("Hull") ? owner : "Body:" + owner))
                    throw new IllegalStateException("OBB " + entry.getBone() + " belongs to " + owner + ", not " + key);
            }
            if (entry.isBodyReference()) {
                if (references.put(key, (float) (entry.getMass() * 1000)) != null)
                    throw new IllegalStateException("Duplicate mass reference " + key);
            } else {
                groups.computeIfAbsent(key, ignored -> new ArrayList<>()).addAll(bindBoxes(entry, skeleton, pivots.get(key)));
            }
        }
        var mounts = new ArrayList<Pair<Vector3d, Float>>();
        float totalKg = 0;
        for (var body : pivots.entrySet()) {
            String key = body.getKey();
            var boxes = groups.getOrDefault(key, List.of());
            var reference = references.get(key);
            if (key.startsWith("Body:") || (!links.isEmpty() && key.equals("Hull"))) {
                var part = VehicleMassKt.jointPlan(boxes, data.getObb(), key);
                if (part == null) throw new IllegalStateException("Invalid articulated mass or geometry for " + key);
                groups.put(key, part.getBoxes());
                totalKg += part.getMassKg();
                // NativeWheeledPlan includes every section in sprung mass. Never also pass it as a mount.
                continue;
            }
            Vector3d center;
            float kg;
            if (reference != null) {
                if (!(reference > 0) || boxes.stream().anyMatch(box -> box.getMassKg() > 0))
                    throw new IllegalStateException("Invalid or double-counted mass reference " + key);
                kg = reference;
                center = body.getValue();
            } else {
                var plan = NativeHullPlan.Companion.fromBindBoxes(boxes, new Vector3d());
                if (plan == null) throw new IllegalStateException("No valid positive mass for " + key);
                kg = plan.getMassKg();
                center = plan.getMassCenter();
            }
            totalKg += kg;
            if (!key.equals("Hull")) mounts.add(new Pair<>(center, kg));
        }
        var track = data.getPhysics().getTracked();
        var wheels = track == null ? VehicleMassKt.wheelMassesKg(data.getObb())
                : VehicleMassKt.trackMassesKg(data.getObb(), track);
        if (indexedWheels != 0 && indexedWheels != wheels.size())
            throw new IllegalStateException("Wheel mass references must be unique and start at Wheel:0");
        for (float kg : wheels) {
            if (!Float.isFinite(kg) || kg <= 0) throw new IllegalStateException("Invalid wheel mass " + kg);
            totalKg += kg;
        }
        if (!VehicleMassKt.massMatches(data.getMass() * 1000, totalKg))
            throw new IllegalStateException("OBB total differs from assembled mass " + totalKg + " kg");
        var sections = new ArrayList<ChassisSection>();
        for (var joint : links) {
            var bone = bodyBones.get(joint.getChild());
            var candidates = bodyBones.values().stream().filter(b -> !b.equals(bone)).toList();
            var rotation = skeleton.bindRotation(bone);
            if (!bodyBones.get(joint.getParent()).equals(skeleton.closestAncestor(bone, candidates))
                    || rotation == null || rotation.lengthSquared() != 0)
                throw new IllegalStateException("Invalid parent or rotated pivot for joint " + joint.getId());
            var section = NativeHullPlan.Companion.fromBindBoxes(groups.get("Body:" + joint.getChild()),
                    VehicleMassKt.hullOffset(physics));
            if (section == null) throw new IllegalStateException("Invalid chassis section " + joint.getChild());
            sections.add(new ChassisSection(joint, pivot(skeleton, bone), section));
        }
        return new MassInputs(groups.getOrDefault("Hull", List.of()), mounts, wheels, sections);
    }

    // Both ground and ship drives silently fall back to default speeds for legacy rate fields.
    private static void checkDriveSpeeds(JsonObject source) {
        for (String key : List.of("MaxForwardSpeed", "MaxReverseSpeed")) {
            var speed = source.getAsJsonObject("EngineInfo").get(key);
            if (speed == null || !speed.isJsonPrimitive() || !speed.getAsJsonPrimitive().isNumber()
                    || !Double.isFinite(speed.getAsDouble()) || speed.getAsDouble() <= 0)
                throw new IllegalStateException("Expected positive EngineInfo." + key + " in m/s");
        }
    }

    private static boolean checkGround(DefaultVehicleData data, JsonObject source, VehicleSkeleton skeleton,
                                       VehiclePhysicsModel model, MassInputs masses) throws Exception {
        var transmission = data.getEngineInfo().get("TransmissionType");
        if (!(transmission instanceof kotlinx.serialization.json.JsonPrimitive value)
                || !Set.of("MT", "AT").contains(value.getContent())) {
            throw new IllegalStateException("EngineInfo.TransmissionType must be MT or AT");
        }
        checkDriveSpeeds(source);
        for (var entry : source.getAsJsonArray("OBB")) {
            var box = entry.getAsJsonObject();
            if (box.has("Part") && "Turret".equals(box.get("Part").getAsString())
                    && box.has("Rotation") && "Turret:main".equals(box.get("Rotation").getAsString())
                    && !box.get("Rotation").equals(box.get("Transform")))
                throw new IllegalStateException("Main turret armor must rotate about its yaw pivot");
        }
        var physics = data.getPhysics();
        var track = physics.getTracked();
        if (data.getEngineType() == EngineType.TRACK && track == null
                && physics.getModel() != VehiclePhysicsModel.WHEEL_JOINT) {
            throw new IllegalStateException("Missing track definition or suspension override");
        }
        var layout = GroundVehicleLayouts.INSTANCE.resolve(data, Vec3.ZERO, null, model, skeleton::bindCubes,
                name -> wheelPosition(skeleton, name));
        if (!layout.getValid()) throw new IllegalStateException(layout.getReason());
        if (track == null) {
            var profile = WheeledPhysicsPolicy.INSTANCE.profileFor(data.getId(), data.getMass(), model, physics);
            var stations = layout.getLayout().getStations();
            if (profile == null || masses.wheels().size() != stations.size())
                throw new IllegalStateException("Unresolved wheel profile or missing wheel masses");
            var wheels = stations.stream().map(w -> masses.wheels().get(w.getSourceIndex())).toList();
            var plan = NativeWheeledPlan.Companion.build(profile, masses.hull(), stations,
                    VehicleMassKt.hullOffset(physics), wheels, physics, data.getEngineInfo(), null, null, masses.mounts(),
                    masses.sections(), index -> wheelOwner(data, skeleton, index));
            if (plan == null) throw new IllegalStateException("Wheeled assembly failed");
            if (data.getId().equals("dragonrise_reforge:bv206")) checkBv206(data, skeleton, stations, plan);
            // Fixed track path, in model pixels: the lower run is at 0.37106 with a 2 px shoe.
            if (data.getId().equals("dragonrise_reforge:cyborg_tank")) {
                for (var wheel : plan.getWheels()) {
                    if (Math.abs(wheel.getHubLocal().y - wheel.getRadiusM() - (0.37106 - 1) / 16) > 0.001)
                        throw new IllegalStateException("Contact radius misses fixed track on " + wheel.getName());
                }
            }
            return false;
        }

        TrackedDefinitionValidator.INSTANCE.validate(track);
        // The top-level layout and native track assemblies must agree on each wheel.
        var stations = new HashMap<String, Double>();
        for (var wheel : data.getWheels()) {
            if (stations.put(wheel.getName(), wheel.getRadius()) != null)
                throw new IllegalStateException("Duplicate wheel " + wheel.getName());
        }
        for (var side : List.of(track.getLeft(), track.getRight())) {
            for (var wheel : side.getWheels()) {
                Double radius = stations.remove(wheel.getBone());
                if (radius == null || !(radius > 0) || Math.abs(radius - wheel.getRadius()) > 1e-6)
                    throw new IllegalStateException("Inconsistent wheel radius for " + wheel.getBone());
            }
        }
        if (!stations.isEmpty()) throw new IllegalStateException("Unbound wheels " + stations.keySet());

        var profile = TrackedPhysicsPolicy.INSTANCE.profileFor(data.getId(), data.getMass(), model, physics);
        if (profile == null || profile.getStepHeightM() != 2.0f)
            throw new IllegalStateException("Expected 2 m tracked obstacle clearance");
        var plan = NativeTrackedPlan.Companion.build(profile, track, masses.hull(),
                sideInputs(track.getLeft(), skeleton), sideInputs(track.getRight(), skeleton),
                masses.wheels(), physics, data.getEngineInfo(), masses.mounts());
        if (plan == null) throw new IllegalStateException("Tracked assembly failed");
        var aligned = TrackGrounding.align(plan, name -> wheelPosition(skeleton, name),
                skeleton::bindRotation, skeleton::bindCubes);
        var geometry = asset(new JsonPrimitive(track.getModel()));
        var baked = BakedBedrockModel.bake(GsonUtil.CLIENT_GSON.fromJson(geometry, BedrockModelPOJO.class),
                BakerOptions.defaults().withPreservedBoneRegexes(VehicleModelReloadListener.INSTANCE.preservedBones(track)));
        checkBelt(baked, aligned.getLeftWheels(), aligned.getLeftVisual());
        checkBelt(baked, aligned.getRightWheels(), aligned.getRightVisual());
        return true;
    }

    // Bv206 steers at the centre hinge. Its front six stations per side follow the cab,
    // while the rear six remain on the root hull. Wheels are indexed front to rear by SBW.
    private static void checkBv206(DefaultVehicleData data, VehicleSkeleton skeleton,
                                   List<WheelStationSpec> stations, NativeWheeledPlan plan) {
        if (plan.getSections().size() != 1 || plan.getWheels().size() != 24
                || !VehicleMassKt.massMatches(data.getMass() * 1000, plan.getTotalMassKg()))
            throw new IllegalStateException("Bv206 assembly must contain both hulls and all 24 wheel bodies");
        var joint = plan.getSections().get(0).getJoint();
        if (!joint.getParent().equals("Hull") || !joint.getChild().equals("cab")
                || !joint.getYaw().getMode().equals("Steering") || joint.getWheelSteeringRatio() != 0)
            throw new IllegalStateException("Bv206 requires cab steering without individual wheel steering");
        for (int i = 0; i < stations.size(); i++) {
            var station = stations.get(i);
            var wheel = plan.getWheels().get(i);
            var name = (wheel.getSide() == WheelSide.LEFT ? "wheelL" : "wheelR") + wheel.getIndex();
            var position = data.getWheels().get(station.getSourceIndex()).getPosition().getString();
            var owner = wheel.getIndex() < 6 ? "cab" : "Hull";
            if (wheel.getIndex() >= 12 || !name.equals(station.getName()) || !name.equals(position)
                    || !owner.equals(wheel.getChassisId()) || wheel.getSteerable()
                    || wheel.getHubLocal().distance(pivot(skeleton, name)) > 1e-5)
                throw new IllegalStateException("Bv206 " + name + " must follow " + owner + " at its bind pivot");
        }
    }

    // Check the actual baked vertices with SBW's flat lower-run pose, independently of the server's bind cubes.
    private static void checkBelt(BakedBedrockModel baked, List<NativeTrackedWheelPlan> wheels,
                                  NativeTrackedBeltVisualPlan belt) {
        String name = belt.getTemplateBone();
        int index = baked.getIndex(name);
        if (index < 0 || belt.getVisibleCount() <= 0 || !(belt.getRestPitchM() > 0) || !(belt.getBeltLengthM() > 0))
            throw new IllegalStateException("Unresolved belt " + name);
        var pivot = baked.bones()[index];
        var pose = TrackedBeltPath.INSTANCE.linkPose(new TrackedBeltPath.Sample(0, 0, 0, -1),
                belt.getSeatAlong(), belt.getSeatNormal(), belt.getSeatAngle());
        double bottom = Double.POSITIVE_INFINITY;
        for (var chunk : baked.cubeChunks()) {
            if (chunk.attachBoneIndex() != index) continue;
            var vertices = chunk.quads().positions();
            for (int i = 0; i < vertices.length; i += 3) {
                double y = (vertices[i + 1] - pivot.pivotY()) * Math.cos(pose.getRotationX())
                         - (vertices[i + 2] - pivot.pivotZ()) * Math.sin(pose.getRotationX());
                bottom = Math.min(bottom, pose.getY() + y);
            }
        }
        var roads = wheels.stream().filter(NativeTrackedWheelPlan::isSprung)
                .sorted(java.util.Comparator.comparingDouble(w -> -w.getHubLocal().z)).toList();
        if (roads.isEmpty() || roads.size() != belt.getAnchorOffsetY().size())
            throw new IllegalStateException("Missing track support on " + name);
        for (int i = 0; i < roads.size(); i++) {
            var wheel = roads.get(i);
            double gap = wheel.getContactRadiusM() + belt.getAnchorOffsetY().get(i) + bottom;
            if (!Double.isFinite(gap) || Math.abs(gap) > 0.001)
                throw new IllegalStateException("Track ground clearance " + name + " at " + wheel.getBone() + ": " + gap);
        }
    }

    private static TrackedSideBoneInputs sideInputs(TrackSideDefinition side, VehicleSkeleton skeleton) {
        var wheels = side.getWheels().stream().map(w -> pivot(skeleton, w.getBone())).toList();
        String name = side.getLinkTemplateBone();
        var cubes = skeleton.bindCubes(name);
        if (cubes == null || cubes.isEmpty()) throw new IllegalStateException("No track template " + name);
        var cube = cubes.get(0);
        return new TrackedSideBoneInputs(wheels, pivot(skeleton, name), new Vector3d(cube.getHalfExtents()).mul(2),
                cube.getCenter().y, List.of(), List.of());
    }

    private static void checkAir(DefaultVehicleData data, VehicleSkeleton skeleton,
                                 VehiclePhysicsModel model, MassInputs masses) {
        var profile = AirPhysicsPolicy.INSTANCE.profileFor(data.getId(), data.getMass(), model, data.getPhysics());
        if (profile == null) throw new IllegalStateException("Missing airborne profile");
        var plan = NativeAirPlan.Companion.build(profile, data, masses.hull(), 0.5, 0.8,
                name -> wheelPosition(skeleton, name));
        if (plan == null) throw new IllegalStateException("Airframe or gear mass assembly failed");
        var spec = plan.getAirSpec();
        if (data.getEngineType() != EngineType.AIRSHIP && spec.getSkidFeet().isEmpty()
                && (spec.getGearStations().isEmpty() || spec.getGearStations().size() != data.getWheels().size())) {
            throw new IllegalStateException("Unresolved landing gear");
        }
    }
}
