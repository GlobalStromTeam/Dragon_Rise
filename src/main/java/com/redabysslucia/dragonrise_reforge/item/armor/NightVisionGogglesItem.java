package com.redabysslucia.dragonrise_reforge.item.armor;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.renderer.armor.SbmArmorRenderer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.List;
import java.util.function.Consumer;

/** 轻型头带。开关和视野只在佩戴者客户端生效。 */
public final class NightVisionGogglesItem extends ArmorItem {
    private final int lenses;
    private final ResourceLocation model;
    private final ResourceLocation texture;

    public NightVisionGogglesItem(String id, int lenses) {
        super(ArmorMaterials.LEATHER, Type.HELMET, new Properties());
        this.lenses = lenses;
        model = new ResourceLocation(Dragonrise_reforge.MODID, "models/bedrock/armor/" + id + ".geo.json");
        texture = new ResourceLocation(Dragonrise_reforge.MODID, "textures/armor/" + id + ".png");
    }

    @Override
    public boolean canBeDepleted() {
        return false;
    }

    // 旧存档可能仍有 Damage 标签，读取时忽略，直接写入耐久时也不累积损耗。
    @Override
    public int getDamage(ItemStack stack) {
        return 0;
    }

    @Override
    public void setDamage(ItemStack stack, int damage) {
        stack.removeTagKey("Damage");
    }

    public int lenses() {
        return lenses;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("dragonrise_reforge.night_vision.wear",
                Component.keybind("dragonrise_reforge.keyinfo.nightvisionkey")).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("dragonrise_reforge.night_vision.eye_protection")
                .withStyle(ChatFormatting.DARK_GREEN));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack,
                                                          EquipmentSlot slot, HumanoidModel<?> original) {
                SbmArmorRenderer renderer = SbmArmorRenderer.get(model, slot, texture);
                if (renderer == null) return original;
                renderer.preparePose(entity, stack, slot, original);
                return renderer;
            }
        });
    }
}
