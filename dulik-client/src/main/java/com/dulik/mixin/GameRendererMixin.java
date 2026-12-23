package com.dulik.mixin;

import com.dulik.Overlay;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Запоминает настоящий угол обзора мира (с бегом, эффектами и зумом), чтобы ESP и Target совпадали с картинкой. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "getFov", at = @At("RETURN"))
    private void dulik$fov(Camera camera, float partial, boolean useFovSetting, CallbackInfoReturnable<Float> cir) { if (useFovSetting) Overlay.worldFov = cir.getReturnValue(); }
}
