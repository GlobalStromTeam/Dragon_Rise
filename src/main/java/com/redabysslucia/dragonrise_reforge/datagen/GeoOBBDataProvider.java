package com.redabysslucia.dragonrise_reforge.datagen;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraftforge.common.data.ExistingFileHelper;

import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GeoOBBDataProvider implements DataProvider {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    /** 纯涂装模型：由 DragonriseVehicleRenderer 按皮肤加载，不当作独立载具生成数据。 */
    private static final Set<String> SKIN_VARIANT_MODELS = Set.of("challenger_1_mk3_granby");
    private final PackOutput output;
    private final ExistingFileHelper existingFileHelper;

    public GeoOBBDataProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        this.output = output;
        this.existingFileHelper = existingFileHelper;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput pOutput) {
        return CompletableFuture.runAsync(() -> {
            try {
                String workingDir = System.getProperty("user.dir").replace("\\run-data", "").replace("/run-data", "");
                Path geoPath = Path.of(workingDir).resolve("src/main/resources/assets/dragonrise_reforge/geo");
                Path bedrockPath = Path.of(workingDir).resolve("src/main/resources/assets/dragonrise_reforge/models/bedrock/vehicle");
                Path dragonriseOutputPath = Path.of(workingDir).resolve("src/main/resources/data/dragonrise_reforge/sbw/vehicles");
                Path dragonriseAssetOutputPath = Path.of(workingDir).resolve("src/main/resources/assets/dragonrise_reforge/sbw/vehicles");

                if (!Files.exists(geoPath) && !Files.exists(bedrockPath)) {
                    return;
                }

                // 同时支持 geo/ 与 models/bedrock/vehicle/ 两个输入目录，按文件名去重（SBM 模型优先放 models/bedrock/vehicle/）
                Set<Path> inputFiles = new LinkedHashSet<>();
                if (Files.exists(geoPath)) {
                    try (DirectoryStream<Path> stream = Files.newDirectoryStream(geoPath, "*.geo.json")) {
                        for (Path p : stream) {
                            inputFiles.add(p);
                        }
                    }
                }
                if (Files.exists(bedrockPath)) {
                    try (DirectoryStream<Path> stream = Files.newDirectoryStream(bedrockPath, "*.geo.json")) {
                        for (Path p : stream) {
                            boolean duplicate = inputFiles.stream()
                                    .anyMatch(e -> e.getFileName().equals(p.getFileName()));
                            if (!duplicate) {
                                inputFiles.add(p);
                            }
                        }
                    }
                }

                for (Path geoFile : inputFiles) {
                    if (SKIN_VARIANT_MODELS.contains(geoFile.getFileName().toString().replace(".geo.json", ""))) {
                        continue;
                    }
                    processGeoFile(geoFile, dragonriseOutputPath, dragonriseAssetOutputPath);
                }
            } catch (Exception e) {
                throw new RuntimeException("Failed to process geo files", e);
            }
        });
    }

    private void processGeoFile(Path geoFile, Path dragonriseOutputPath, Path dragonriseAssetOutputPath) {
        String content;
        try {
            content = Files.readString(geoFile);
        } catch (Exception e) {
            System.err.println("GeoOBBDataProvider: cannot read " + geoFile.getFileName() + ", skipped: " + e.getMessage());
            return;
        }

        JsonObject geoJson;
        try {
            geoJson = JsonParser.parseString(content).getAsJsonObject();
        } catch (Exception e) {
            // 单个模型损坏/非 JSON 时跳过，避免整个 runData 崩溃
            System.err.println("GeoOBBDataProvider: malformed model " + geoFile.getFileName() + " (" + e.getMessage() + "), skipped");
            return;
        }

        try {
            // 入口闸门：只有 Obb 组下存在 Build 骨骼的模型才会生成（飞机/坦克统一规则）——
            // 即 Blockbench 中把 Build 骨骼挂在 Obb 组下。无 Build 或 Build 不在 Obb 组下的一律跳过。
            if (!hasBuildUnderObb(geoJson)) {
                return;
            }

            String baseName = geoFile.getFileName().toString().replace(".geo.json", "");
            Path vehicleFile = dragonriseOutputPath.resolve(baseName + ".json");
            Path manifestFile = dragonriseAssetOutputPath.resolve(baseName + ".json");
            JsonObject vehicle = readOrCreate(vehicleFile);
            JsonObject manifest = readOrCreate(manifestFile);
            JsonObject originalVehicle = vehicle.deepCopy();
            JsonObject originalManifest = manifest.deepCopy();
            if (vehicle.has("VehicleIcon")) {
                vehicle.addProperty("VehicleIcon", "dragonrise_reforge:textures/vehicle_icon/" + baseName + "_icon.png");
            }
            separateResources(vehicle, manifest, baseName);
            bindModelBones(geoJson, vehicle, baseName);

            String turret = null;
            for (JsonElement entry : asArray(vehicle.get("Turrets"))) {
                JsonObject definition = entry.getAsJsonObject();
                if (definition.has("Id")) {
                    turret = definition.get("Id").getAsString();
                    if ("main".equals(turret)) break;
                }
            }
            // 0.8.10 的 Bone 绑定以清单中的运行时模型为准。旧版源模型的 Obb 组
            // 不包含这些挂点，重新提取会丢失炮塔、炮管和履带的部件归属。
            String engine = vehicle.has("EngineType") ? vehicle.get("EngineType").getAsString() : "";
            JsonArray existingBoxes = asArray(vehicle.get("OBB"));
            boolean boneBound = existingBoxes.asList().stream()
                    .anyMatch(box -> box.isJsonObject() && box.getAsJsonObject().has("Bone"));
            // 数值盒也会承载刚体质量。仅含 MassBody 的条目可能按 Wheels 下标绑定，
            // 从模型重新提取碰撞盒或追加起落架都会破坏已配置的质量分配。
            boolean hasMassData = existingBoxes.asList().stream()
                    .anyMatch(box -> box.isJsonObject() && (box.getAsJsonObject().has("Mass")
                            || box.getAsJsonObject().has("MassBody")));
            // 地面载具的车头斜面按运行时模型单独校准，旧版模型中的矩形盒会盖住斜面。
            boolean fittedHull = Set.of("Track", "Wheel", "WheelChair").contains(engine)
                    && vehicle.has("Physics") && vehicle.has("Wheels") && !existingBoxes.isEmpty();
            if (!hasMassData && !boneBound && !fittedHull) {
                JsonArray turretPos = turret == null ? null : extractTurretPos(geoJson);
                JsonArray obb = extractOBBList(geoJson, turretPos, extractTurretCustomPitch(geoJson), turret);
                if (!obb.isEmpty()) vehicle.add("OBB", obb);
            }

            // SBW 0.8.10 takes wheel hubs. Existing measured radii, suspension and track definitions win.
            if (!hasMassData && !vehicle.has("Wheels") && (isAircraft(geoJson)
                    || Set.of("Aircraft", "Helicopter", "AirShip").contains(engine))) {
                List<JsonArray> contacts = extractTerrainCompatPositions(geoJson);
                if (!contacts.isEmpty()) vehicle.add("Wheels", landingGear(contacts, engine));
            }
            if (vehicle.has("Wheels")) {
                vehicle.remove("TerrainCompat");
                vehicle.remove("TerrainCompatRotateRate");
            }

            // Never copy render-only data into data/<namespace>/sbw/vehicles.
            if (!manifest.equals(originalManifest)) writeJson(manifestFile, manifest);
            if (!vehicle.equals(originalVehicle)) writeJson(vehicleFile, vehicle);
        } catch (Exception e) {
            throw new RuntimeException("Failed to process: " + geoFile.getFileName(), e);
        }
    }

    private static JsonObject readOrCreate(Path path) throws java.io.IOException {
        return Files.exists(path) ? JsonParser.parseString(Files.readString(path)).getAsJsonObject() : new JsonObject();
    }

    private static void writeJson(Path path, JsonObject json) throws java.io.IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, compactJson(GSON.toJson(json)));
    }

    private static JsonArray asArray(JsonElement value) {
        if (value != null && value.isJsonArray()) return value.getAsJsonArray();
        JsonArray array = new JsonArray();
        if (value != null && !value.isJsonNull()) array.add(value);
        return array;
    }

    private static JsonObject object(JsonObject parent, String name) {
        if (!parent.has(name)) parent.add(name, new JsonObject());
        return parent.getAsJsonObject(name);
    }

    private static void separateResources(JsonObject vehicle, JsonObject manifest, String id) {
        for (String key : List.of("Models", "Model", "Animation")) {
            JsonElement previous = vehicle.remove(key);
            if (previous != null && !manifest.has(key)) manifest.add(key, previous);
        }
        for (String key : List.of("EngineType", "ContainerIcon", "EngineAudio")) {
            JsonElement previous = manifest.remove(key);
            if (previous != null && !vehicle.has(key)) vehicle.add(key, previous);
        }
        manifest.remove("MouseSpeed");
        if (vehicle.has("EngineAudio")) {
            JsonObject info = object(vehicle, "EngineInfo");
            JsonElement audio = vehicle.remove("EngineAudio");
            if (!info.has("EngineAudio")) info.add("EngineAudio", audio);
        }
        for (String key : List.of("UpStep", "RotateOffsetHeight", "InertiaRotateRate", "OverlayTexture")) {
            vehicle.remove(key);
        }
        if (vehicle.has("DestroyInfo")) vehicle.getAsJsonObject("DestroyInfo").remove("ParticleType");

        // Retain authored aliases, runtime/ variants, texture overrides and multiple LODs.
        // SBW 5fc11614 only accepts Models, with Animation at the manifest root.
        JsonElement legacy = manifest.remove("Model");
        JsonObject entry = legacy != null && legacy.isJsonObject() ? legacy.getAsJsonObject() : new JsonObject();
        JsonElement animation = entry.remove("Animation");
        if (animation != null && !manifest.has("Animation")) manifest.add("Animation", animation);
        if (asArray(manifest.get("Models")).isEmpty()) {
            if (!entry.has("Model")) entry.addProperty("Model", "dragonrise_reforge:models/bedrock/vehicle/" + id + ".geo.json");
            if (!entry.has("Texture")) entry.addProperty("Texture", "dragonrise_reforge:textures/entity/" + id + ".png");
            manifest.add("Models", asArray(entry));
        }
    }

    /** Keep explicit bindings. New locations reference model bones, never numeric arrays. */
    private static void bindModelBones(JsonObject geometry, JsonObject vehicle, String id) {
        Set<String> names = new LinkedHashSet<>();
        for (JsonElement part : geometry.getAsJsonArray("minecraft:geometry")) {
            for (JsonElement b : asArray(part.getAsJsonObject().get("bones"))) {
                JsonObject bone = b.getAsJsonObject();
                if (bone.has("pivot")) names.add(bone.get("name").getAsString());
            }
        }
        JsonObject engineInfo = vehicle.has("EngineInfo") && vehicle.get("EngineInfo").isJsonObject()
                ? vehicle.getAsJsonObject("EngineInfo") : null;
        JsonObject legacyOverlays = engineInfo != null && engineInfo.has("SeatOverlays")
                && engineInfo.get("SeatOverlays").isJsonObject()
                ? engineInfo.getAsJsonObject("SeatOverlays") : null;
        if (engineInfo != null && engineInfo.has("SeatOverlays")) {
            engineInfo.remove("SeatOverlays");
            if (engineInfo.size() == 0) vehicle.remove("EngineInfo");
        }
        JsonArray seats = asArray(vehicle.get("Seats"));
        for (int i = 0; i < seats.size(); i++) {
            JsonObject seat = seats.get(i).getAsJsonObject();
            if (legacyOverlays != null && !seat.has("OverlayTexture")) {
                JsonElement overlay = legacyOverlays.get(Integer.toString(i));
                if (overlay != null && !overlay.isJsonNull()) seat.add("OverlayTexture", overlay);
            }
            String stem = "seat" + i;
            String position = findBone(names, id, stem, "SeatsPos" + (i + 1));
            if (position != null && !seat.has("Position")) seat.addProperty("Position", position);
            String eye = findBone(names, id, stem + "_eye", "SeatsCameraPos" + (i + 1));
            if (eye != null && !seat.has("CameraPos")) object(seat, "CameraPos").addProperty("Position", eye);
        }
        if (!vehicle.has("Weapons")) return;
        JsonObject weapons = vehicle.getAsJsonObject("Weapons");
        for (var entry : weapons.entrySet()) {
            String key = entry.getKey();
            JsonObject weapon = entry.getValue().getAsJsonObject();
            for (String oldKey : List.of("RecoilTime", "ShootAnimationTime", "BoundBonesPitch", "BoundBonesYaw",
                    "IsArmorPiercingProjectile", "IsHighExplosiveProjectile")) {
                weapon.remove(oldKey);
            }
            if (weapon.has("Template") || (weapon.has("ShootPos")
                    && weapon.getAsJsonObject("ShootPos").has("Positions"))) continue;
            JsonArray positions = new JsonArray();
            for (int seatIndex = 0; seatIndex < seats.size(); seatIndex++) {
                JsonArray bindings = asArray(seats.get(seatIndex).getAsJsonObject().get("Weapons"));
                for (int i = 0; i < bindings.size(); i++) {
                    if (!key.equals(bindings.get(i).getAsString())) continue;
                    String prefix = "dummy_" + seatIndex + "_" + i + "_";
                    for (String bone : names) if (bone.startsWith(prefix)) positions.add(bone);
                }
            }
            if (positions.isEmpty()) {
                for (String bone : names) {
                    if (bone.matches(Pattern.quote(key) + "Pos\\d*")
                            || bone.matches("dummy_dr_(?:" + Pattern.quote(id) + "_)?" + Pattern.quote(key) + "_muzzle\\d+")) {
                        positions.add(bone);
                    }
                }
            }
            if (!positions.isEmpty()) object(weapon, "ShootPos").add("Positions", positions);
        }
    }

    private static String findBone(Set<String> names, String id, String suffix, String fallback) {
        for (String candidate : List.of("dummy_dr_" + id + "_" + suffix, "dummy_dr_" + suffix, fallback)) {
            if (names.contains(candidate)) return candidate;
        }
        return null;
    }

    /**
     * 生成判定：模型存在名为 "Build" 的骨骼，且其父骨骼链上存在名字含 "obb" 的组。
     * 即 Blockbench 中把 Build 骨骼挂在 Obb 组下（飞机/坦克统一规则）。
     */
    private static boolean hasBuildUnderObb(JsonObject geoJson) {
        if (!geoJson.has("minecraft:geometry")) {
            return false;
        }

        Map<String, JsonObject> boneMap = new HashMap<>();
        for (JsonElement geomElement : geoJson.getAsJsonArray("minecraft:geometry")) {
            JsonObject geometry = geomElement.getAsJsonObject();
            if (!geometry.has("bones")) {
                continue;
            }
            for (JsonElement boneElement : geometry.getAsJsonArray("bones")) {
                JsonObject bone = boneElement.getAsJsonObject();
                boneMap.put(bone.get("name").getAsString(), bone);
            }
        }

        for (JsonObject bone : boneMap.values()) {
            if (!bone.get("name").getAsString().equals("Build")) {
                continue;
            }
            String parent = bone.has("parent") ? bone.get("parent").getAsString() : null;
            Set<String> visited = new java.util.HashSet<>();
            while (parent != null && visited.add(parent)) {
                if (parent.toLowerCase().contains("obb")) {
                    return true;
                }
                JsonObject parentBone = boneMap.get(parent);
                if (parentBone == null) {
                    break;
                }
                parent = parentBone.has("parent") ? parentBone.get("parent").getAsString() : null;
            }
        }
        return false;
    }

    private static boolean isAircraft(JsonObject geoJson) {
        if (!geoJson.has("minecraft:geometry")) {
            return false;
        }

        Map<String, JsonObject> boneMap = new HashMap<>();
        boolean hasPlane = false;
        boolean hasObb = false;
        for (JsonElement geomElement : geoJson.getAsJsonArray("minecraft:geometry")) {
            JsonObject geometry = geomElement.getAsJsonObject();
            if (!geometry.has("bones")) {
                continue;
            }
            for (JsonElement boneElement : geometry.getAsJsonArray("bones")) {
                JsonObject bone = boneElement.getAsJsonObject();
                String name = bone.get("name").getAsString();
                boneMap.put(name, bone);
                if (name.equalsIgnoreCase("Plane")) {
                    hasPlane = true;
                }
                if (name.toLowerCase().contains("obb")) {
                    hasObb = true;
                }
            }
        }
        if (!hasPlane || !hasObb) {
            return false;
        }

        // 旧结构：沿 Plane 的父骨骼链向上查找 Obb 组
        for (JsonObject bone : boneMap.values()) {
            if (!bone.get("name").getAsString().equalsIgnoreCase("Plane")) {
                continue;
            }
            String parent = bone.has("parent") ? bone.get("parent").getAsString() : null;
            Set<String> visited = new java.util.HashSet<>();
            while (parent != null && visited.add(parent)) {
                if (parent.toLowerCase().contains("obb")) {
                    return true;
                }
                JsonObject parentBone = boneMap.get(parent);
                if (parentBone == null) {
                    break;
                }
                parent = parentBone.has("parent") ? parentBone.get("parent").getAsString() : null;
            }
        }

        // 新结构：Plane 与 Obb 平级（如 fa18e），模型同时存在 Plane 与 Obb 即按飞机生成
        return true;
    }

    private static String compactJson(String json) {
        // 把跨行的纯数字数组压缩成单行, 例如 [\n  1.0,\n  2.0\n] -> [1.0, 2.0]
        Pattern pattern = Pattern.compile("\\[\\s*\\n((?:\\s*[-\\d.]+,\\s*\\n)*\\s*[-\\d.]+\\s*)\\]");
        Matcher matcher = pattern.matcher(json);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String inner = matcher.group(1).replaceAll("\\s+", "");
            matcher.appendReplacement(sb, "[" + inner + "]");
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private JsonArray extractOBBList(JsonObject geoJson, JsonArray turretPos, double theta, String turretId) {
        JsonArray obbList = new JsonArray();
        JsonArray fallbackBody = new JsonArray();

        // 计算炮塔枢轴在Blockbench中的原始坐标（用于TurretObb子骨骼的相对位置计算）
        double turretPivotX = turretPos != null ? turretPos.get(0).getAsDouble() * 16.0 : 0.0;
        double turretPivotY = turretPos != null ? turretPos.get(1).getAsDouble() * 16.0 : 0.0;
        double turretPivotZ = turretPos != null ? -turretPos.get(2).getAsDouble() * 16.0 : 0.0;

        if (!geoJson.has("minecraft:geometry")) {
            return obbList;
        }

        JsonArray geometries = geoJson.getAsJsonArray("minecraft:geometry");
        for (JsonElement geomElement : geometries) {
            JsonObject geometry = geomElement.getAsJsonObject();
            if (!geometry.has("bones")) {
                continue;
            }

            JsonArray bones = geometry.getAsJsonArray("bones");
            for (JsonElement boneElement : bones) {
                JsonObject bone = boneElement.getAsJsonObject();
                String boneName = bone.get("name").getAsString();

                // 只处理包含"obb"关键字的骨骼
                if (!boneName.toLowerCase().contains("obb")) {
                    continue;
                }

                // 跳过基础的Obb骨骼（不生成碰撞盒）
                if (boneName.equals("Obb") || !bone.has("pivot") || !bone.has("cubes")
                        || bone.getAsJsonArray("cubes").isEmpty()) {
                    continue;
                }

                JsonObject obbEntry = new JsonObject();
                // 提取OBB尺寸
                obbEntry.add("Size", extractSize(bone));
                // 提取OBB位置（带有炮塔偏移处理）
                obbEntry.add("Position", extractOBBPosition(bone, turretPivotX, turretPivotY, turretPivotZ, boneName, theta));

                // 提取OBB角度（CustomRotate，单位度；Z 轴与 Position 一致取反）。
                // Y（水平）旋转经游戏内实测（jas39e 机翼 OBB 前后镜像）确认需取反：
                // 游戏 OBB 旋转空间与模型渲染空间的 Y 方向相反。
                if (bone.has("rotation")) {
                    JsonArray rotation = bone.getAsJsonArray("rotation");
                    if (rotation.size() >= 3) {
                        double rx = rotation.get(0).getAsDouble();
                        double ry = -rotation.get(1).getAsDouble();
                        double rz = -rotation.get(2).getAsDouble();
                        if (rx != 0 || ry != 0 || rz != 0) {
                            JsonArray customRotate = new JsonArray();
                            customRotate.add(round(rx, 3));
                            customRotate.add(round(ry, 3));
                            customRotate.add(round(rz, 3));
                            obbEntry.add("CustomRotate", customRotate);
                        }
                    }
                }

                // 根据骨骼名称设置特殊部件属性（支持带编号后缀的变体如 MainEngineObb1、WheelLeftObb2 等）
                if (boneName.startsWith("MainEngineObb")) {
                    obbEntry.addProperty("Part", "MainEngine");
                } else if (boneName.startsWith("SubEngineObb")) {
                    // 副引擎（双发载具的第二个引擎，如双尾蝎的两台发动机）
                    obbEntry.addProperty("Part", "SubEngine");
                } else if (boneName.startsWith("WheelRightObb")) {
                    obbEntry.addProperty("Part", "WheelRight");
                } else if (boneName.startsWith("WheelLeftObb")) {
                    obbEntry.addProperty("Part", "WheelLeft");
                } else if (boneName.startsWith("TurretObb")) {
                    obbEntry.addProperty("Part", "Turret");
                    // 如果不是主炮塔OBB，设置为跟随炮塔旋转
                    if (turretId != null) obbEntry.addProperty("Turret", turretId);
                    if (turretId != null && !boneName.equals("TurretObb")) {
                        obbEntry.addProperty("Transform", "Turret:" + turretId);
                        obbEntry.addProperty("Rotation", "Turret:" + turretId);
                    }
                } else if (boneName.contains("CollisionObb")) {
                    // SBW 0.8.10 removed Part.Collision. Only use the coarse
                    // hull if this model has no detailed hit boxes.
                    obbEntry.addProperty("Part", "Body");
                    fallbackBody.add(obbEntry);
                    continue;
                }

                obbList.add(obbEntry);
            }
        }

        return obbList.isEmpty() ? fallbackBody : obbList;
    }

    private JsonArray extractOBBPosition(JsonObject bone, double turretPivotX, double turretPivotY, double turretPivotZ, String boneName, double theta) {
        JsonArray position = new JsonArray();
        if (bone.has("pivot")) {
            JsonArray pivot = bone.getAsJsonArray("pivot");
            double xValue = pivot.get(0).getAsDouble();
            double yValue = pivot.get(1).getAsDouble();
            double zValue = pivot.get(2).getAsDouble();

            // 如果是炮塔相关的OBB（除了主炮塔OBB本身），需要减去炮塔枢轴进行偏移
            if (boneName.startsWith("TurretObb") && !boneName.equals("TurretObb")) {
                xValue = xValue - turretPivotX;
                yValue = yValue - turretPivotY;
                zValue = zValue - turretPivotZ;
                // 炮塔倾斜补偿：绕炮塔枢轴反向旋转 -theta
                if (theta != 0) {
                    double rad = Math.toRadians(theta);
                    double c = Math.cos(rad), s = Math.sin(rad);
                    double ny = yValue * c + zValue * s;
                    double nz = -yValue * s + zValue * c;
                    yValue = ny;
                    zValue = nz;
                }
            }

            // X轴：直接除以16转换单位
            position.add(round(xValue / 16.0, 3));
            // Y轴：根据需要处理后除以16转换单位
            position.add(round(yValue / 16.0, 3));
            // Z轴：除以16转换单位后取反（Minecraft坐标系差异）
            position.add(round(-zValue / 16.0, 3));
        }
        return position;
    }

    /**
     * 从模型提取炮塔倾斜角：优先取 turret 父骨骼（如 turretRot）的 X 旋转，
     * 其次取 turret 自身的 X 旋转；无倾斜时返回 0。
     */
    private double extractTurretCustomPitch(JsonObject geoJson) {
        if (!geoJson.has("minecraft:geometry")) {
            return 0;
        }

        Map<String, JsonObject> boneMap = new HashMap<>();
        for (JsonElement geomElement : geoJson.getAsJsonArray("minecraft:geometry")) {
            JsonObject geometry = geomElement.getAsJsonObject();
            if (!geometry.has("bones")) {
                continue;
            }
            for (JsonElement boneElement : geometry.getAsJsonArray("bones")) {
                JsonObject bone = boneElement.getAsJsonObject();
                boneMap.put(bone.get("name").getAsString(), bone);
            }
        }

        JsonObject turret = boneMap.get("turret");
        if (turret == null) {
            return 0;
        }

        JsonArray rotation = null;
        if (turret.has("parent")) {
            JsonObject tiltBone = boneMap.get(turret.get("parent").getAsString());
            if (tiltBone != null && tiltBone.has("rotation")) {
                rotation = tiltBone.getAsJsonArray("rotation");
            }
        }
        if (rotation == null && turret.has("rotation")) {
            rotation = turret.getAsJsonArray("rotation");
        }

        return rotation != null && rotation.size() >= 1 ? rotation.get(0).getAsDouble() : 0;
    }

    private JsonArray extractTurretPos(JsonObject geoJson) {
        if (!geoJson.has("minecraft:geometry")) {
            return null;
        }

        JsonArray geometries = geoJson.getAsJsonArray("minecraft:geometry");
        for (JsonElement geomElement : geometries) {
            JsonObject geometry = geomElement.getAsJsonObject();
            if (!geometry.has("bones")) {
                continue;
            }

            JsonArray bones = geometry.getAsJsonArray("bones");
            for (JsonElement boneElement : bones) {
                JsonObject bone = boneElement.getAsJsonObject();
                String boneName = bone.get("name").getAsString();

                // 查找名为"turret"的骨骼
                if (boneName.equalsIgnoreCase("turret") && bone.has("pivot")) {
                    JsonArray pivot = bone.getAsJsonArray("pivot");
                    JsonArray position = new JsonArray();
                    // X轴：直接除以16转换单位
                    position.add(round(pivot.get(0).getAsDouble() / 16.0, 3));
                    // Y轴：直接除以16转换单位
                    position.add(round(pivot.get(1).getAsDouble() / 16.0, 3));
                    // Z轴：除以16转换单位后取反（Minecraft坐标系差异）
                    position.add(round(-pivot.get(2).getAsDouble() / 16.0, 3));
                    return position;
                }
            }
        }

        return null;
    }

    private JsonArray landingGear(List<JsonArray> contacts, String engine) {
        JsonArray wheels = new JsonArray();
        var span = contacts.stream().mapToDouble(p -> p.get(2).getAsDouble()).summaryStatistics();
        boolean skids = "Helicopter".equals(engine) && contacts.size() == 4;
        double radius = skids ? 0.08 : Math.max(0.16, Math.min(0.47, (span.getMax() - span.getMin()) * 0.05));
        int left = 0, right = 0;
        for (JsonArray contact : contacts) {
            boolean isLeft = contact.get(0).getAsDouble() >= 0;
            JsonArray hub = new JsonArray();
            hub.add(contact.get(0));
            hub.add(round(contact.get(1).getAsDouble() + radius, 6));
            hub.add(contact.get(2));
            JsonObject wheel = new JsonObject();
            wheel.addProperty("Side", isLeft ? "Left" : "Right");
            wheel.addProperty("Index", isLeft ? left++ : right++);
            wheel.add("Position", hub);
            wheel.addProperty("Radius", round(radius, 6));
            wheel.addProperty("Width", skids ? 0.08 : round(radius * 0.3, 6));
            wheels.add(wheel);
        }
        return wheels;
    }

    private List<JsonArray> extractTerrainCompatPositions(JsonObject geoJson) {
        Map<Integer, JsonArray> tempMap = new HashMap<>();

        if (!geoJson.has("minecraft:geometry")) {
            return new ArrayList<>();
        }

        JsonArray geometries = geoJson.getAsJsonArray("minecraft:geometry");
        for (JsonElement geomElement : geometries) {
            JsonObject geometry = geomElement.getAsJsonObject();
            if (!geometry.has("bones")) {
                continue;
            }

            JsonArray bones = geometry.getAsJsonArray("bones");
            for (JsonElement boneElement : bones) {
                JsonObject bone = boneElement.getAsJsonObject();
                String boneName = bone.get("name").getAsString();

                if (boneName.startsWith("TerrainCompatPos") && bone.has("pivot")) {
                    int index = extractIndex(boneName, "TerrainCompatPos");
                    if (index > 0) {
                        JsonArray pivot = bone.getAsJsonArray("pivot");
                        JsonArray position = new JsonArray();
                        // X轴：直接除以16转换单位
                        position.add(round(pivot.get(0).getAsDouble() / 16.0, 3));
                        // Y轴：直接除以16转换单位（不需要高度偏移）
                        position.add(round(pivot.get(1).getAsDouble() / 16.0, 3));
                        // Z轴：除以16转换单位后取反（Minecraft坐标系差异）
                        position.add(round(-pivot.get(2).getAsDouble() / 16.0, 3));
                        tempMap.put(index, position);
                    }
                }
            }
        }

        List<JsonArray> terrainCompatPositions = new ArrayList<>();
        int maxIndex = tempMap.keySet().stream().max(Integer::compareTo).orElse(0);
        for (int i = 1; i <= maxIndex; i++) {
            if (tempMap.containsKey(i)) {
                terrainCompatPositions.add(tempMap.get(i));
            }
        }
        return terrainCompatPositions;
    }

    private int extractIndex(String boneName, String prefix) {
        try {
            String numberPart = boneName.substring(prefix.length());
            return Integer.parseInt(numberPart);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private JsonArray extractSize(JsonObject bone) {
        JsonArray size = new JsonArray();
        if (bone.has("cubes") && bone.getAsJsonArray("cubes").size() > 0) {
            JsonObject cube = bone.getAsJsonArray("cubes").get(0).getAsJsonObject();
            if (cube.has("size")) {
                JsonArray originalSize = cube.getAsJsonArray("size");
                for (JsonElement element : originalSize) {
                    size.add(round(element.getAsDouble() / 32.0, 3));
                }
            }
        }
        return size;
    }

    private double round(double value, int places) {
        double scale = Math.pow(10, places);
        return Math.round(value * scale) / scale;
    }

    @Override
    public String getName() {
        return "Geo OBB Data Provider";
    }
}
