package com.actest.mixin;

import com.actest.SilentRot;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Подменяет поворот только на время отправки пакета позиции: камера игрока не двигается. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "sendPosition", at = @At("HEAD"))
    private void actest$pre(CallbackInfo ci) { SilentRot.begin((LocalPlayer) (Object) this); }

    @Inject(method = "sendPosition", at = @At("RETURN"))
    private void actest$post(CallbackInfo ci) { SilentRot.end((LocalPlayer) (Object) this); }
}
