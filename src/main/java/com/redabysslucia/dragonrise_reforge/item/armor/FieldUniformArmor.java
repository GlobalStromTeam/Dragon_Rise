package com.redabysslucia.dragonrise_reforge.item.armor;

import com.atsuishio.superbwarfare.Mod;
import com.atsuishio.superbwarfare.init.ModAttributes;
import com.atsuishio.superbwarfare.tiers.ModArmorMaterial;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.renderer.armor.FrogmanHose;
import com.redabysslucia.dragonrise_reforge.client.renderer.armor.SbmArmorItemRenderer;
import com.redabysslucia.dragonrise_reforge.client.renderer.armor.SbmArmorRenderer;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.UUID;
import java.util.function.Consumer;

public final class FieldUniformArmor extends ArmorItem {
    private final ResourceLocation texture;
    private final ResourceLocation geometry;

    public FieldUniformArmor(Type type, String setId) {
        super(ModArmorMaterial.CEMENTED_CARBIDE, type, new Properties());
        String part = switch (type) {
            case HELMET -> "helmet";
            case CHESTPLATE -> "chest";
            case LEGGINGS -> "pants";
            default -> throw new IllegalArgumentException("Unsupported Soviet field piece " + type);
        };
        texture = ResourceLocation.fromNamespaceAndPath(Dragonrise_reforge.MODID,
                "textures/armor/" + setId + ".png");
        geometry = ResourceLocation.fromNamespaceAndPath(Dragonrise_reforge.MODID,
                "models/bedrock/armor/" + setId + "_" + part + ".geo.json");
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack,
                                                           EquipmentSlot slot, HumanoidModel<?> original) {
                SbmArmorRenderer renderer = SbmArmorRenderer.get(geometry, slot, texture);
                if (renderer == null) return original;
                renderer.preparePose(entity, stack, slot, original);
                if (slot == EquipmentSlot.CHEST && stack.is(ModItems.RU_FROGMAN_CHEST.get())) {
                    FrogmanHose.pose(renderer, entity, original);
                }
                return renderer;
            }

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return SbmArmorItemRenderer.get(geometry, texture);
            }
        });
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        var defaults = super.getDefaultAttributeModifiers(slot);
        if (slot != getEquipmentSlot()) return defaults;

        // Match the MSV / FAST durability curve and per-slot modifier identity.
        var modifiers = HashMultimap.create(defaults);
        double remaining = Math.max(0, 1.0 - (double) stack.getDamageValue() / stack.getMaxDamage());
        modifiers.put(ModAttributes.BULLET_RESISTANCE.get(), new AttributeModifier(
                new UUID(slot.toString().hashCode(), 0), Mod.ATTRIBUTE_MODIFIER,
                0.5 * remaining, AttributeModifier.Operation.ADDITION));
        return modifiers;
    }
}
