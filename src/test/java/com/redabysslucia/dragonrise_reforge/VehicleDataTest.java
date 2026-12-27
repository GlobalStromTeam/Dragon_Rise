package com.redabysslucia.dragonrise_reforge;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsModel;
import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.resource.model.VehicleModelReloadListener;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.GsonUtil;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.BedrockModelPOJO;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakerOptions;
import com.redabysslucia.dragonrise_reforge.client.animation.VehicleTrackAnimation;
import com.redabysslucia.dragonrise_reforge.client.model.entity.VehicleSurfaceSeparationTest;
import com.atsuishio.superbwarfare.data.DataLoader;
import com.atsuishio.superbwarfare.data.vehicle.DefaultVehicleData;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.model.VehicleSkeleton;
import com.atsuishio.superbwarfare.resource.vehicle.DefaultVehicleResource;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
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
import java.util.Arrays;
import java.util.List;
import java.util.HashSet;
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
                    checkBindings(data, source, manifest);
                    phase = "physics";
                    switch (data.getEngineType()) {
                        case FIXED -> {
                            if (!decoded.isEmpty() && !Double.valueOf(0).equals(data.getPhysics().getRecoilFactor()))
                                throw new IllegalStateException("A fixed weapon can impart recoil to its base");
                        }
                        case TRACK, WHEEL, WHEELCHAIR -> {
                            if (checkGround(data, source)) tracked++;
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
        if (Set.of("", "none", "off", "false", "null", "-").contains(raw.toLowerCase(java.util.Locale.ROOT))) return;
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

    private static void checkBindings(DefaultVehicleData data, JsonObject source, JsonObject manifest) throws Exception {
        var model = manifest.getAsJsonArray("Models").get(0).getAsJsonObject();
        var geometry = asset(model.get("Model"));
        var skeleton = new VehicleSkeleton(geometry,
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
        checkRoofGunners(data, skeleton);
        String name = data.getId().substring(data.getId().indexOf(':') + 1);
        if (OBSERVERS.contains(name) || ARMED_COMMANDERS.contains(name))
            checkCommander(data, geometry, skeleton, name);
        if (Set.of("dragonrise_reforge:mi4", "dragonrise_reforge:mi8").contains(data.getId()))
            checkMilRig(data, geometry, skeleton);
        if (source.has("OBB") && source.getAsJsonArray("OBB").asList().stream()
                .anyMatch(entry -> entry.getAsJsonObject().has("Bone"))) {
            checkArmorModel(data, source, geometry, skeleton);
            if (data.getId().equals("dragonrise_reforge:challenger_1_mk3")) {
                var skin = asset(new JsonPrimitive(model.get("Model").getAsString()
                        .replace(".geo.json", "_granby.geo.json")));
                var skinSkeleton = new VehicleSkeleton(skin, null);
                checkReferences(source, skinSkeleton, ids);
                checkRoofGunners(data, skinSkeleton);
                checkArmorModel(data, source, skin, skinSkeleton);
            }
        }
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
        // Standalone tests do not apply VehicleModelBonePatternMixin.
        patterns.add(VehicleTrackAnimation.GUIDE_BONE_PATTERN);
        var baked = BakedBedrockModel.bake(GsonUtil.CLIENT_GSON.fromJson(geometry, BedrockModelPOJO.class),
                BakerOptions.defaults().withPreservedBoneRegexes(patterns));
        var model = new VehicleModelInstance(baked);
        model.resetPose();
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

    private static boolean checkGround(DefaultVehicleData data, JsonObject source) throws Exception {
        var transmission = data.getEngineInfo().get("TransmissionType");
        if (!(transmission instanceof kotlinx.serialization.json.JsonPrimitive value)
                || !Set.of("MT", "AT").contains(value.getContent())) {
            throw new IllegalStateException("EngineInfo.TransmissionType must be MT or AT");
        }
        for (var entry : source.getAsJsonArray("OBB")) {
            var box = entry.getAsJsonObject();
            if (box.has("Part") && "Turret".equals(box.get("Part").getAsString())
                    && box.has("Rotation") && "Turret:main".equals(box.get("Rotation").getAsString())
                    && !box.get("Rotation").equals(box.get("Transform")))
                throw new IllegalStateException("Main turret armor must rotate about its yaw pivot");
        }
        // Spark rejects zero travel when binding the ground vehicle's main turret joint.
        // A fixed mount (Strv 103) still needs distinct stops, even at zero yaw speed.
        for (var turret : data.getTurrets()) {
            if (!"main".equalsIgnoreCase(turret.getId())) continue;
            var yaw = turret.getTurretYawRange();
            var pitch = turret.getBarrelPitchRange();
            if (yaw.x == yaw.y || pitch.x == pitch.y)
                throw new IllegalStateException("Zero travel in main turret " +
                        (yaw.x == yaw.y ? "TurretYawRange" : "BarrelPitchRange"));
        }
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

        var terrain = source.getAsJsonObject("Physics").getAsJsonObject("Tracked").getAsJsonObject("Terrain");
        if (terrain == null || !terrain.has("BulletRamps") || !terrain.has("WindowRadius")
                || !terrain.has("VerticalAbove") || !terrain.has("VerticalBelow"))
            throw new IllegalStateException("Missing tracked terrain settings");
        // SBW uses the top-level stations for suspension and the track stations for belt rendering.
        var stations = new java.util.HashMap<String, Double>();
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

        Path model = RESOURCES.resolve(TrackedVehicleDefinitions.INSTANCE.modelPath(track));
        var result = TrackedVehicleCompiler.INSTANCE.compile(data.getId(), track, Files.readString(model));
        if (result.getSpec() == null) throw new IllegalStateException(result.getFindings().toString());
        var compiled = result.getSpec().getTerrain();
        if (!compiled.getRampsEnabled() || !compiled.getSpeedGraded()
                || compiled.getMaxClimbM() != 2.0 || compiled.getStepM() != 3.0
                || compiled.getWindowRadiusBlocks() != 14 || compiled.getVerticalAboveBlocks() != 8
                || compiled.getVerticalBelowBlocks() != 10)
            throw new IllegalStateException("Unexpected tracked terrain policy " + compiled);
        var renders = result.getSpec().getRenders();
        if (renders.size() != 2 || renders.values().stream().anyMatch(r ->
                r.getVisibleCount() <= 0 || !(r.getRestPitchM() > 0)))
            throw new IllegalStateException("Unresolved left or right belt");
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
