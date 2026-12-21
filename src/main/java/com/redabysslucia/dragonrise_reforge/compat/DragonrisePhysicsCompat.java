package com.redabysslucia.dragonrise_reforge.compat;

import com.atsuishio.superbwarfare.api.event.RegisterVehiclePhysicsEvent;
import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsModel;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;

import java.util.Set;

/**
 * 龙腾载具接入 SuperbWarfare 0.8.10 官方多体物理 API 的白名单控制。
 *
 * <p>SBW 0.8.10 上游会按 {@code EngineType} 对所有附属 Mod 载具自动推导物理模型。
 * 为避免尚未完成物理迁移的龙腾旧载具被自动接入多体物理导致姿态/操控异常，
 * 这里通过 {@link RegisterVehiclePhysicsEvent#registerModelResolver} 对本模组命名空间做渐进式放行：
 * <ul>
 *     <li>位于 {@link #MIGRATED_VEHICLES} 中的载具：返回 {@code null}，交由 SBW 按 JSON / EngineType 自动推导。</li>
 *     <li>后续任何在自身 JSON 中显式声明 {@code "Physics": { "Model": "..." }} 的载具：JSON 优先级高于本解析器，也会自动生效。</li>
 *     <li>其余未迁移的 {@code dragonrise_reforge:*} 载具：返回 {@link VehiclePhysicsModel#NONE}，沿用原版逻辑。</li>
 *     <li>非本模组命名空间（如 {@code superbwarfare:*}）：返回 {@code null}，完全不干涉。</li>
 * </ul>
 */
public final class DragonrisePhysicsCompat {

    private static final String MOD_PREFIX = Dragonrise_reforge.MODID + ":";

    /** 已完成 SBW 0.8.10 多体物理迁移的龙腾载具白名单（迁一台加一台）。 */
    private static final Set<String> MIGRATED_VEHICLES = Set.of(
            "dragonrise_reforge:9m133",
            "dragonrise_reforge:dgsw_mk_l2",
            "dragonrise_reforge:dshk",
            "dragonrise_reforge:hj8",
            "dragonrise_reforge:lcm",
            "dragonrise_reforge:m2",
            "dragonrise_reforge:milan_f1",
            "dragonrise_reforge:mk19",
            "dragonrise_reforge:motuo",
            "dragonrise_reforge:npds114",
            "dragonrise_reforge:npds514",
            "dragonrise_reforge:npds810",
            "dragonrise_reforge:pak40",
            "dragonrise_reforge:qjz89",
            "dragonrise_reforge:sd905",
            "dragonrise_reforge:shield",
            "dragonrise_reforge:shuangweixie",
            "dragonrise_reforge:spg9",
            "dragonrise_reforge:strv103",
            "dragonrise_reforge:test_ship",
            "dragonrise_reforge:zu23",
            "dragonrise_reforge:2s25m",
            "dragonrise_reforge:2s38",
            "dragonrise_reforge:625e",
            "dragonrise_reforge:aav7a1",
            "dragonrise_reforge:aavc7c1",
            "dragonrise_reforge:ac130",
            "dragonrise_reforge:ah1f",
            "dragonrise_reforge:ah64",
            "dragonrise_reforge:akm",
            "dragonrise_reforge:amx56",
            "dragonrise_reforge:av8b",
            "dragonrise_reforge:ba10",
            "dragonrise_reforge:bkan1c",
            "dragonrise_reforge:bm13n",
            "dragonrise_reforge:bmd4m",
            "dragonrise_reforge:bmp3",
            "dragonrise_reforge:bmpt72",
            "dragonrise_reforge:brdm2",
            "dragonrise_reforge:btr90",
            "dragonrise_reforge:camel",
            "dragonrise_reforge:cav",
            "dragonrise_reforge:ch53e",
            "dragonrise_reforge:challenger_ds",
            "dragonrise_reforge:chonmaho5",
            "dragonrise_reforge:churchill_vii",
            "dragonrise_reforge:cm34",
            "dragonrise_reforge:comet",
            "dragonrise_reforge:csk181",
            "dragonrise_reforge:cv90",
            "dragonrise_reforge:cyborg_tank",
            "dragonrise_reforge:darkbear",
            "dragonrise_reforge:ec665",
            "dragonrise_reforge:ef2000",
            "dragonrise_reforge:f14",
            "dragonrise_reforge:f15e",
            "dragonrise_reforge:f16c",
            "dragonrise_reforge:f4u",
            "dragonrise_reforge:fa18e",
            "dragonrise_reforge:fav_a",
            "dragonrise_reforge:flarakpz1",
            "dragonrise_reforge:humvee",
            "dragonrise_reforge:humveetow",
            "dragonrise_reforge:hyr0",
            "dragonrise_reforge:ik_fightcat",
            "dragonrise_reforge:ik_locust",
            "dragonrise_reforge:is2",
            "dragonrise_reforge:j10",
            "dragonrise_reforge:j10c",
            "dragonrise_reforge:j11",
            "dragonrise_reforge:j15t",
            "dragonrise_reforge:j16",
            "dragonrise_reforge:j20",
            "dragonrise_reforge:j20vtol",
            "dragonrise_reforge:j35",
            "dragonrise_reforge:j8",
            "dragonrise_reforge:jas39e",
            "dragonrise_reforge:jf17",
            "dragonrise_reforge:jh7",
            "dragonrise_reforge:k1a1",
            "dragonrise_reforge:ka50",
            "dragonrise_reforge:kamaz_typhoon",
            "dragonrise_reforge:kozak5",
            "dragonrise_reforge:kraka_commander",
            "dragonrise_reforge:kraka_milan_f1",
            "dragonrise_reforge:kv1",
            "dragonrise_reforge:kv2",
            "dragonrise_reforge:l1a2",
            "dragonrise_reforge:leopard2a4",
            "dragonrise_reforge:leopard2a7",
            "dragonrise_reforge:lvt",
            "dragonrise_reforge:m10booker",
            "dragonrise_reforge:m1126",
            "dragonrise_reforge:m1128",
            "dragonrise_reforge:m113",
            "dragonrise_reforge:m1296",
            "dragonrise_reforge:m1a1hc",
            "dragonrise_reforge:m1a2sepv1",
            "dragonrise_reforge:m1a2sepv2",
            "dragonrise_reforge:m270",
            "dragonrise_reforge:m3a3",
            "dragonrise_reforge:m3stuart",
            "dragonrise_reforge:m4a2",
            "dragonrise_reforge:m4a2_105",
            "dragonrise_reforge:marder_1a1_milan_f1",
            "dragonrise_reforge:marder_1a2_milan_f1",
            "dragonrise_reforge:markv",
            "dragonrise_reforge:maus",
            "dragonrise_reforge:merkava_mk4",
            "dragonrise_reforge:mi24p",
            "dragonrise_reforge:mi24v",
            "dragonrise_reforge:mig29m",
            "dragonrise_reforge:mirage2000",
            "dragonrise_reforge:mv3",
            "dragonrise_reforge:mv3_armed",
            "dragonrise_reforge:mv3_supply",
            "dragonrise_reforge:nh90",
            "dragonrise_reforge:panzer4",
            "dragonrise_reforge:pershing",
            "dragonrise_reforge:project640",
            "dragonrise_reforge:puma",
            "dragonrise_reforge:pzbjy",
            "dragonrise_reforge:q5",
            "dragonrise_reforge:refale",
            "dragonrise_reforge:refaleaa",
            "dragonrise_reforge:santana",
            "dragonrise_reforge:sba60k2",
            "dragonrise_reforge:sbc",
            "dragonrise_reforge:silverhand_mk_iv",
            "dragonrise_reforge:spacebag",
            "dragonrise_reforge:su24m",
            "dragonrise_reforge:su25",
            "dragonrise_reforge:su30sm",
            "dragonrise_reforge:sx1",
            "dragonrise_reforge:syy651",
            "dragonrise_reforge:t26b",
            "dragonrise_reforge:t3476",
            "dragonrise_reforge:t3485",
            "dragonrise_reforge:t72b3",
            "dragonrise_reforge:t80",
            "dragonrise_reforge:t80b",
            "dragonrise_reforge:t90mh",
            "dragonrise_reforge:tiger",
            "dragonrise_reforge:tjgc",
            "dragonrise_reforge:toyota_seiki",
            "dragonrise_reforge:tunguska",
            "dragonrise_reforge:type100",
            "dragonrise_reforge:type3",
            "dragonrise_reforge:type97",
            "dragonrise_reforge:type97q",
            "dragonrise_reforge:uh60",
            "dragonrise_reforge:ural4320",
            "dragonrise_reforge:ural4320_supply",
            "dragonrise_reforge:ural4320_zu23",
            "dragonrise_reforge:vn20",
            "dragonrise_reforge:vt4a1",
            "dragonrise_reforge:vt4b",
            "dragonrise_reforge:wlhgzu23",
            "dragonrise_reforge:wlsc",
            "dragonrise_reforge:z10a",
            "dragonrise_reforge:z10me",
            "dragonrise_reforge:z20",
            "dragonrise_reforge:z9",
            "dragonrise_reforge:zbd04a",
            "dragonrise_reforge:zbd05",
            "dragonrise_reforge:zbl08",
            "dragonrise_reforge:zlt11",
            "dragonrise_reforge:zsd05",
            "dragonrise_reforge:zsd89a",
            "dragonrise_reforge:zsd89a_covered",
            "dragonrise_reforge:zsl10",
            "dragonrise_reforge:zsl92b",
            "dragonrise_reforge:zsu234",
            "dragonrise_reforge:ztd05",
            "dragonrise_reforge:ztq15",
            "dragonrise_reforge:ztz59a",
            "dragonrise_reforge:ztz96a",
            "dragonrise_reforge:ztz99a",
            "dragonrise_reforge:ztz99ah",
            "dragonrise_reforge:ztz99bh"
    );

    private DragonrisePhysicsCompat() {
    }

    public static void onRegisterVehiclePhysics(RegisterVehiclePhysicsEvent event) {
        event.registerModelResolver((vehicleId, data) -> {
            if (vehicleId != null
                    && vehicleId.startsWith(MOD_PREFIX)
                    && !MIGRATED_VEHICLES.contains(vehicleId)) {
                return VehiclePhysicsModel.NONE;
            }
            return null;
        });
        Dragonrise_reforge.LOGGER.info(
                "[DragonrisePhysics] 已注册多体物理迁移白名单（当前放行 {} 台载具：{}）",
                MIGRATED_VEHICLES.size(), MIGRATED_VEHICLES);
    }
}
