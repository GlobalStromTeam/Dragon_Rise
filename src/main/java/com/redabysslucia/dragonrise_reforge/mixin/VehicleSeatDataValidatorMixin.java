package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.data.DataValidator;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 只处理 SBW 严格校验用的副本。数据包原文留给 DR 座位加载器。 */
@Mixin(value = DataValidator.class, remap = false)
public abstract class VehicleSeatDataValidatorMixin {
    @Inject(method = "withoutToleratedKeys", at = @At("RETURN"), cancellable = true)
    private void dr$validateSeatExtensions(String source, CallbackInfoReturnable<String> cir) {
        String text = cir.getReturnValue();
        if (!text.contains("\"HasNightVision\"") && !text.contains("\"OverlayTexture\"")) return;
        JsonElement root;
        try {
            root = JsonParser.parseString(text);
        } catch (JsonParseException invalid) {
            return; // 原样交给 SBW 报错
        }
        if (!root.isJsonObject()) return;
        JsonElement seats = root.getAsJsonObject().get("Seats");
        if (seats == null) return;
        if (seats.isJsonArray()) {
            for (JsonElement seat : seats.getAsJsonArray()) dr$removeKnownFields(seat);
        } else {
            dr$removeKnownFields(seats);
        }
        cir.setReturnValue(root.toString());
    }

    @Unique
    private static void dr$removeKnownFields(JsonElement element) {
        if (!element.isJsonObject()) return;
        var seat = element.getAsJsonObject();
        var vision = seat.get("HasNightVision");
        if (vision != null && vision.isJsonPrimitive() && vision.getAsJsonPrimitive().isBoolean()) {
            seat.remove("HasNightVision");
        }
        var overlay = seat.get("OverlayTexture");
        if (overlay != null && overlay.isJsonPrimitive() && overlay.getAsJsonPrimitive().isString()) {
            seat.remove("OverlayTexture");
        }
    }
}
