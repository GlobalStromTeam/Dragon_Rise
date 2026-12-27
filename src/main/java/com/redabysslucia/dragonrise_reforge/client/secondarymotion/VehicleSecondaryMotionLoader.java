package com.redabysslucia.dragonrise_reforge.client.secondarymotion;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

import javax.annotation.Nullable;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 加载 assets/<namespace>/vehicle_secondary_motion/<vehicle_path>.json，支持客户端 F3+T 热重载。
 */
public final class VehicleSecondaryMotionLoader implements ResourceManagerReloadListener {

    public static final VehicleSecondaryMotionLoader INSTANCE = new VehicleSecondaryMotionLoader();

    private static final String FOLDER = "vehicle_secondary_motion";
    private static final Gson GSON = new GsonBuilder().create();
    private static final Map<ResourceLocation, VehicleSecondaryMotionConfig> CONFIGS = new ConcurrentHashMap<>();

    private VehicleSecondaryMotionLoader() {
    }

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        CONFIGS.clear();
        VehicleSecondaryMotionRuntime.clearAll();

        Map<ResourceLocation, Resource> found = resourceManager.listResources(
                FOLDER,
                loc -> loc.getPath().endsWith(".json")
        );

        for (Map.Entry<ResourceLocation, Resource> entry : found.entrySet()) {
            ResourceLocation fileLoc = entry.getKey();
            String path = fileLoc.getPath();
            String prefix = FOLDER + "/";
            if (!path.startsWith(prefix) || !path.endsWith(".json")) continue;
            String vehiclePath = path.substring(prefix.length(), path.length() - ".json".length());
            ResourceLocation vehicleId = new ResourceLocation(fileLoc.getNamespace(), vehiclePath);

            try (Reader reader = new InputStreamReader(entry.getValue().open(), StandardCharsets.UTF_8)) {
                VehicleSecondaryMotionConfig cfg = GSON.fromJson(reader, VehicleSecondaryMotionConfig.class);
                if (cfg != null && cfg.bones != null && !cfg.bones.isEmpty()) {
                    CONFIGS.put(vehicleId, cfg);
                }
            } catch (Exception e) {
                Dragonrise_reforge.LOGGER.error(
                        "Failed to load vehicle secondary motion config {}: {}", fileLoc, e.getMessage(), e
                );
            }
        }

        if (!CONFIGS.isEmpty()) {
            Dragonrise_reforge.LOGGER.info(
                    "Loaded {} vehicle secondary motion config(s): {}", CONFIGS.size(), CONFIGS.keySet()
            );
        }
    }

    @Nullable
    public static VehicleSecondaryMotionConfig get(ResourceLocation vehicleId) {
        return CONFIGS.get(vehicleId);
    }
}
