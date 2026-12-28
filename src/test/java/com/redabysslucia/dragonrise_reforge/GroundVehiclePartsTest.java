package com.redabysslucia.dragonrise_reforge;

import com.atsuishio.superbwarfare.data.vehicle.DefaultVehicleData;
import com.atsuishio.superbwarfare.physics.WeaponRecoilFormula;
import com.atsuishio.superbwarfare.tools.OBB;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Spot checks on decoded vehicles, run by vehicleDataTest. */
final class GroundVehiclePartsTest {
    static void check(DefaultVehicleData data, JsonObject source) {
        String id = data.getId().substring(data.getId().indexOf(':') + 1);
        switch (id) {
            case "ztz99a", "m1a2sepv1", "pzbjy" -> {
                checkParts(data, 100, 150);
                checkRecoil(data, source, "Cannon", 1f / 3f);
            }
            case "zbd04a" -> {
                checkParts(data, 70, 100);
                checkRecoil(data, source, "100MM_Cannon", 0.85f);
            }
            case "ztz96a" -> {
                checkParts(data, 100, 150);
                checkRecoil(data, source, "Cannon", 1f / 3f);
                var ammo = source.getAsJsonObject("Weapons").getAsJsonObject("Cannon").getAsJsonArray("AmmoType");
                boolean preserved = ammo.asList().stream().filter(JsonElement::isJsonObject)
                        .map(a -> a.getAsJsonObject().getAsJsonObject("Override"))
                        .anyMatch(o -> o != null && o.has("Name") && o.get("Name").getAsString().equals("dragonrise_reforge:gp125")
                                && o.has("RecoilForce") && o.get("RecoilForce").getAsFloat() == 1f);
                if (!preserved) throw new IllegalStateException("ZTZ96A must retain its GP125 recoil override");
            }
            case "btr90" -> checkParts(data, 50, 80);
            case "markv" -> checkParts(data, 100, 150);
            case "motuo", "toyota_seiki" -> checkParts(data, 30, 50);
            default -> { return; }
        }

        // The four wheel boxes on the breaching vehicle used to all damage the left side.
        if (id.equals("pzbjy")) {
            for (var box : data.getObb()) {
                if (box.getPart() == OBB.Part.WHEEL_LEFT && box.getPosition().x <= 0
                        || box.getPart() == OBB.Part.WHEEL_RIGHT && box.getPosition().x >= 0)
                    throw new IllegalStateException("Wrong wheel hit side at " + box.getPosition());
            }
        }
    }

    private static void checkParts(DefaultVehicleData data, int wheel, int engine) {
        var hp = data.getPartHealth();
        if (hp.getLeftWheel() != wheel || hp.getRightWheel() != wheel
                || hp.getMainEngine() != engine || hp.getSubEngine() != engine)
            throw new IllegalStateException("Expected PartHealth per side " + wheel + ", per engine " + engine);

        // A MassBody reference without geometry does not receive direct hits.
        for (var part : new OBB.Part[]{OBB.Part.WHEEL_LEFT, OBB.Part.WHEEL_RIGHT, OBB.Part.MAIN_ENGINE}) {
            if (data.getObb().stream().noneMatch(box -> box.getPart() == part
                    && box.getSize().x > 0 && box.getSize().y > 0 && box.getSize().z > 0))
                throw new IllegalStateException("Missing hit volume for " + part);
        }
    }

    private static void checkRecoil(DefaultVehicleData data, JsonObject source, String key, float expected) {
        var gun = data.weapons().get(key);
        if (gun == null) throw new IllegalStateException("Missing " + key);
        float factor = gun.getRecoilFactor() >= 0 ? gun.getRecoilFactor() : gun.getRecoilForce();
        if (!Float.isFinite(factor) || Math.abs(factor - expected) > 1e-6
                || WeaponRecoilFormula.resolveVehicleFactor(data.getPhysics()) <= 0)
            throw new IllegalStateException("Expected active " + key + " recoil factor " + expected + ", got " + factor);

        // The missile in the same launcher must not inherit shell recoil.
        var ammo = source.getAsJsonObject("Weapons").getAsJsonObject(key).getAsJsonArray("AmmoType");
        for (var entry : ammo) {
            if (!entry.isJsonObject()) continue;
            var override = entry.getAsJsonObject().getAsJsonObject("Override");
            if (override == null || !override.has("Projectile")
                    || !"superbwarfare:wire_guide_missile".equals(override.get("Projectile").getAsString())) continue;
            if (!override.has("RecoilForce") || override.get("RecoilForce").getAsFloat() != 0.05f)
                throw new IllegalStateException("Expected independent missile recoil on " + key);
        }
    }
}
