package com.hackw;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

public class HackerWorldClient implements ClientModInitializer {
    static boolean old = false;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(CutscenePayload.TYPE, (payload, ctx) -> {
            Minecraft mc = ctx.client();
            if (payload.on()) { old = mc.options.hideGui; mc.options.hideGui = true; }
            else mc.options.hideGui = old;
        });
    }
}
