package com.redabysslucia.dragonrise_reforge.init;

import com.redabysslucia.dragonrise_reforge.item.armor.FieldUniformArmor;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;

/** Cold War and Vietnam series in creative-tab order. */
final class ColdWarUniforms {
    private ColdWarUniforms() {}

    static List<RegistryObject<Item>> register(DeferredRegister<Item> registry) {
        var pieces = new ArrayList<RegistryObject<Item>>();
        for (String set : List.of(
                "usareur_m81",
                "us_82nd_grenada",
                "us_rangers_panama",
                "us_cvc",
                "us_dbdu",
                "us_seal_cw",
                "uk_para_1982",
                "uk_rm_1982",
                "uk_baor",
                "uk_sas_1980",
                "uk_rac",
                "bw_grenadier",
                "bw_mountain",
                "bw_airborne",
                "bgs_gsg9",
                "bw_panzer",
                "fr_2rep",
                "fr_tap",
                "fr_f1",
                "ca_cmbg",
                "it_bersaglieri",
                "nl_mech",
                "be_para",
                "no_snow",
                "su_m69",
                "su_gsfg",
                "su_tanker",
                "su_marines",
                "su_gru",
                "su_alpha",
                "su_winter",
                "su_ozk",
                "su_border",
                "vn_cav",
                "vn_hue",
                "vn_sog",
                "vn_pavn",
                "vn_sasr")) {
            pieces.add(registry.register(set + "_helmet", () -> new FieldUniformArmor(ArmorItem.Type.HELMET, set)));
            pieces.add(registry.register(set + "_chest", () -> new FieldUniformArmor(ArmorItem.Type.CHESTPLATE, set)));
            pieces.add(registry.register(set + "_pants", () -> new FieldUniformArmor(ArmorItem.Type.LEGGINGS, set)));
        }
        return List.copyOf(pieces);
    }
}
