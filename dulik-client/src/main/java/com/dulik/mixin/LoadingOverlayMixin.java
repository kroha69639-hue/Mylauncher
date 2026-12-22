package com.dulik.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Поверх стандартной загрузки рисуем свою: планеты, слияние, надпись. */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
    @Shadow private long fadeOutStart;

    @Inject(method = "render", at = @At("TAIL"))
    private void dulik$draw(GuiGraphics g, int mx, int my, float dt, CallbackInfo ci) { com.dulik.Loading.draw(g, fadeOutStart); }
}
