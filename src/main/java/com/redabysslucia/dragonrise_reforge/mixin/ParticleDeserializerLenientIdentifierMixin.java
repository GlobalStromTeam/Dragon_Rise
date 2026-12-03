package com.redabysslucia.dragonrise_reforge.mixin;

import com.github.mcmodderanchor.simplebedrockmodel.v1.particle.data.ParticleEffectDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.Locale;

/**
 * 让 SBM 的粒子解析器接受<b>基岩版原样的大写 identifier</b>（如 {@code "Dragonrise:smoker"}）。
 *
 * <p>问题：{@code ParticleEffectDeserializer#parseDescription} 里是
 * {@code new ResourceLocation(identifier)}，而 {@link net.minecraft.resources.ResourceLocation}
 * 只允许 {@code [a-z0-9/._-]}，大写字母会直接抛 {@code ResourceLocationException}。
 * 该异常被 {@code ParticleDefinitionLoader#apply} 的 try/catch 吞掉，结果是
 * <b>整个粒子定义静默不加载</b>（日志里只有一行 ERROR），JSON 里写什么纹理都看不到。
 *
 * <p>做法：在 {@code parse} 入口把 identifier 里的大写统一转小写后再交给原解析逻辑，
 * 这样 JSON 文件可以保留 {@code "Dragonrise:smoker"} 原样，内部 ResourceLocation 变成
 * {@code dragonrise:smoker}（Java 版的资源标识本来就只能小写）。
 * 定义在 loader 里的键仍然是文件路径（{@code dragonrise_reforge:smoker}），不受影响。
 *
 * <p>只在确实含大写时才 {@code deepCopy} 出一份改过的 JSON，其余定义原样透传，
 * 不会污染 {@code ParticleDefinitionLoader} 缓存的原始 JSON。
 */
@Mixin(value = ParticleEffectDeserializer.class, remap = false)
public class ParticleDeserializerLenientIdentifierMixin {

    private static final String PARTICLE_EFFECT = "particle_effect";
    private static final String DESCRIPTION = "description";
    private static final String IDENTIFIER = "identifier";

    @ModifyVariable(method = "parse", at = @At("HEAD"), argsOnly = true, index = 1, remap = false)
    private JsonElement dragonrise$lenientIdentifier(JsonElement json) {
        if (json == null || !json.isJsonObject()) {
            return json;
        }

        JsonObject root = json.getAsJsonObject();
        JsonObject effect = childObject(root, PARTICLE_EFFECT);
        JsonObject description = effect == null ? null : childObject(effect, DESCRIPTION);
        JsonElement identifier = description == null ? null : description.get(IDENTIFIER);
        if (identifier == null || !identifier.isJsonPrimitive()) {
            return json;
        }

        String raw = identifier.getAsString();
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.equals(raw)) {
            return json;
        }

        JsonObject patched = root.deepCopy();
        patched.getAsJsonObject(PARTICLE_EFFECT)
                .getAsJsonObject(DESCRIPTION)
                .addProperty(IDENTIFIER, lower);
        return patched;
    }

    private static JsonObject childObject(JsonObject parent, String key) {
        JsonElement child = parent.get(key);
        return child != null && child.isJsonObject() ? child.getAsJsonObject() : null;
    }
}
