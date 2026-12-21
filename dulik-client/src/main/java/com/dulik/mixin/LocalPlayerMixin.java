package com.dulik.mixin;

import com.dulik.SilentRot;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Подменяет поворот / onGround только на время отправки пакета позиции: камера и физика клиента не меняются. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "sendPosition", at = @At("HEAD"))
    private void dulik$pre(CallbackInfo ci) { LocalPlayer p = (LocalPlayer) (Object) this; SilentRot.begin(p); com.dulik.RotStats.onSend(p.getYRot(), p.getXRot()); }

    @Inject(method = "sendPosition", at = @At("RETURN"))
    private void dulik$post(CallbackInfo ci) { SilentRot.end((LocalPlayer) (Object) this); }
}
