package com.dulik.mixin;

import com.dulik.Swing;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Размер и положение предмета в руке и вид замаха (только отображение, на сервер не влияет). */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandMixin {
    @Inject(method = "applyItemArmTransform", at = @At("TAIL"))
    private void dulik$pos(PoseStack pose, HumanoidArm arm, float equip, CallbackInfo ci) { Swing.place(pose, arm); }

    @Inject(method = "applyItemArmAttackTransform", at = @At("HEAD"), cancellable = true)
    private void dulik$swing(PoseStack pose, HumanoidArm arm, float swing, CallbackInfo ci) { if (Swing.attack(pose, arm, swing)) ci.cancel(); }
}
