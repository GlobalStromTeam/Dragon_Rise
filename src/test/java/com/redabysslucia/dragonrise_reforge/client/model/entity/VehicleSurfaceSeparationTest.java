package com.redabysslucia.dragonrise_reforge.client.model.entity;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.GsonUtil;
import com.github.mcmodderanchor.simplebedrockmodel.v1.common.resource.pojo.BedrockModelPOJO;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakerOptions;

import com.redabysslucia.dragonrise_reforge.datagen.VehicleSurfaceSeparation;
import com.redabysslucia.dragonrise_reforge.datagen.VehicleModelGenerator;
import com.google.gson.JsonParser;
import java.util.Arrays;
import java.util.Set;

/** Runs under vehicleDataTest using the same baked buffers as the client. */
public final class VehicleSurfaceSeparationTest {
    private VehicleSurfaceSeparationTest() {}

    private static final String PLATE = """
            {"origin":[0,0,0],"size":[4,0,4],"uv":{"up":{"uv":[0,0],"uv_size":[4,4]}}}
            """;

    private static String model(String bones) {
        return """
                {"format_version":"1.12.0","minecraft:geometry":[{
                  "description":{"identifier":"geometry.test","texture_width":16,"texture_height":16},
                  "bones":[%s]}]}
                """.formatted(bones);
    }

    private static BakedBedrockModel bake(String bones) {
        return BakedBedrockModel.bake(GsonUtil.CLIENT_GSON.fromJson(model(bones), BedrockModelPOJO.class),
                BakerOptions.defaults().withPreservedBoneRegexes(Set.of(".*")));
    }

    public static void check() {
        checkGeneratedModel();
        // A shared edge, hidden hitbox and two link templates at the same origin are all intentional.
        var joined = bake("""
                {"name":"base","pivot":[0,0,0],"cubes":[%s,%s]},
                {"name":"obb_box","pivot":[0,0,0],"cubes":[%s]},
                {"name":"trackRotL1","pivot":[0,0,0],"cubes":[%s]},
                {"name":"trackRotL2","pivot":[0,0,0],"cubes":[%s]}
                """.formatted(PLATE, PLATE.replace("[0,0,0]", "[4,0,0]"), PLATE, PLATE, PLATE));
        if (VehicleSurfaceSeparation.apply(joined) != 0) throw new AssertionError("Moved a joint or hidden face");

        // The same footprint with the opposite winding is still a coincident face.
        // The projection test must not depend on which side the baked normal points.
        var reversed = bake("""
                {"name":"front","pivot":[0,0,0],"cubes":[%s]},
                {"name":"back","pivot":[2,0,2],"rotation":[180,0,0],"cubes":[%s]}
                """.formatted(PLATE, PLATE));
        if (VehicleSurfaceSeparation.apply(reversed) != 1 || VehicleSurfaceSeparation.apply(reversed) != 0)
            throw new AssertionError("Opposite winding was not separated");

        // Two-sided geometry can flash even if the second polygon faces away. An adjacent
        // layer one full step away must not become the new coincident surface.
        var layers = bake("""
                {"name":"hull","cubes":[%s,%s,%s]}
                """.formatted(PLATE.replace("[4,0,4]", "[8,0,8]"),
                PLATE.replace("\"up\"", "\"down\""), PLATE.replace("[0,0,0]", "[0,-0.004,0]")));
        var planes = layers.chunks()[0].quads().positions();
        var saved = planes.clone();
        if (VehicleSurfaceSeparation.apply(layers) != 1 || VehicleSurfaceSeparation.apply(layers) != 0)
            throw new AssertionError("Opposite sides or adjacent layer handled incorrectly");
        for (int i = 0; i < planes.length; i++) {
            if (i >= 12 && i < 24 && i % 3 == 1) {
                if (planes[i] >= saved[25] || Math.abs(planes[i] - saved[i]) > 0.00801f / 16)
                    throw new AssertionError("Face moved too far or in the wrong direction");
            } else if (planes[i] != saved[i]) throw new AssertionError("An unrelated coordinate moved");
        }

        // A link can carry a decal of its own. Never resolve two independently moving links
        // against each other, even when both links have identical geometry in the bind pose.
        var links = bake("""
                {"name":"trackRotR0","cubes":[%s,%s]},
                {"name":"trackRotR1","cubes":[%s,%s]},
                {"name":"obb_hidden","cubes":[%s,%s]}
                """.formatted(PLATE, PLATE, PLATE, PLATE, PLATE, PLATE));
        if (VehicleSurfaceSeparation.apply(links) != 2 || VehicleSurfaceSeparation.apply(links) != 0)
            throw new AssertionError("Track link separation was not local");
        if (!Arrays.equals(links.chunks()[0].quads().positions(), links.chunks()[1].quads().positions()))
            throw new AssertionError("Identical track links no longer match");

        // An inclined panel with the same plate repeated on its child. Preserve both UVs and the base.
        var stack = bake("""
                {"name":"turret","pivot":[0,0,0],"rotation":[34,15,3],"cubes":[%s]},
                {"name":"panel","pivot":[0,0,0],"parent":"turret","cubes":[%s]}
                """.formatted(PLATE.replace("[4,0,4]", "[8,0,8]"), (PLATE + ",").repeat(9) + PLATE));
        var base = Arrays.stream(stack.chunks()).filter(c -> c.attachBoneIndex() == stack.getIndex("turret"))
                .findFirst().orElseThrow().quads();
        var panel = Arrays.stream(stack.chunks()).filter(c -> c.attachBoneIndex() == stack.getIndex("panel"))
                .findFirst().orElseThrow().quads();
        var original = base.positions().clone();
        var texture = panel.uvs().clone();
        if (VehicleSurfaceSeparation.apply(stack) != 10 || !Arrays.equals(original, base.positions())
                || !Arrays.equals(texture, panel.uvs()) || VehicleSurfaceSeparation.apply(stack) != 0)
            throw new AssertionError("Unstable plate layers");

        var mixed = bake("""
                {"name":"base","pivot":[0,0,0],"cubes":[%s],"poly_mesh":{
                  "normalized_uvs":true,"positions":[[1,0,1],[1,0,3],[3,0,3],[3,0,1]],
                  "uvs":[[0,0],[0,1],[1,1],[1,0]],"polys":[[[0,0,0],[1,0,1],[2,0,2],[3,0,3]]]}}
                """.formatted(PLATE));
        if (VehicleSurfaceSeparation.apply(mixed) != 1 || VehicleSurfaceSeparation.apply(mixed) != 0)
            throw new AssertionError("Expected a single mesh plate");
        float[] p = mixed.meshChunks()[0].vertices().positions();
        for (int i = 1; i < p.length; i += 3) {
            if (p[i] == 0 || p[i] != p[1]) throw new AssertionError("Mesh quad split at its diagonal");
        }
    }

    private static void checkGeneratedModel() {
        String source = model("""
                {"name":"body","rotation":[12,20,30],"cubes":[%s,
                  {"origin":[0,-1,0],"size":[4,1,4],"uv":{
                    "up":{"uv":[0,0],"uv_size":[4,4]},
                    "west":{"uv":[1,1],"uv_size":[4,1]}}}]},
                {"name":"TurretObb1","cubes":[%s,%s]}
                """.formatted(PLATE.replace("[4,0,4]", "[8,0,8]"), PLATE, PLATE));
        var original = JsonParser.parseString(source).getAsJsonObject();
        var output = original.deepCopy();
        if (VehicleModelGenerator.generate(output) != 1) throw new AssertionError("Expected one shifted face");
        var bones = output.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
        var cubes = bones.get(0).getAsJsonObject().getAsJsonArray("cubes");
        if (cubes.size() != 3 || cubes.get(1).getAsJsonObject().getAsJsonArray("origin").get(1).getAsDouble() != -0.996
                || cubes.get(2).getAsJsonObject().getAsJsonArray("origin").get(1).getAsDouble() != -1
                || !bones.get(1).equals(original.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
                        .getAsJsonArray("bones").get(1)))
            throw new AssertionError("Expected 0.004 model pixels on the top face only");
        var saved = output.toString();
        if (VehicleModelGenerator.generate(output) != 0 || !saved.equals(output.toString()))
            throw new AssertionError("Generated geometry drifts on repeat");
    }
}
