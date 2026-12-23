package com.dulik;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import org.lwjgl.glfw.GLFW;

/** Dulik Client: тестовый клиент для проверки собственного античита. Меню: правый Shift. */
public class DulikClient implements ClientModInitializer {
    private boolean wintChecked; private boolean wasShift; private final boolean[] wasKey = new boolean[ModuleManager.ALL.size()];
    @Override public void onInitializeClient() {
        try { net.fabricmc.fabric.api.resource.v1.ResourceLoader.registerBuiltinPack(Identifier.fromNamespaceAndPath("dulik", "winter"), net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("dulik").orElseThrow(), net.minecraft.network.chat.Component.literal("Dulik Winter"), net.fabricmc.fabric.api.resource.v1.pack.PackActivationType.NORMAL); } catch (Throwable ignored) {}
        if (BotClient.active()) BotClient.init();
        ClientTickEvents.START_CLIENT_TICK.register(ModuleManager::pre);
        ClientTickEvents.START_CLIENT_TICK.register(mc -> { Account.load(); Config.init(); if (!wintChecked && mc.getOverlay() == null) { wintChecked = true; Winter.startupCleanup(mc); } });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.getWindow() == null) return;
            if (mc.screen != null && mc.screen.getClass() == net.minecraft.client.gui.screens.TitleScreen.class) mc.setScreen(new TitleMenu());
            ModuleManager.tick(mc);
            long h = mc.getWindow().handle();
            boolean down = GLFW.glfwGetKey(h, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
            if (down && !wasShift && mc.player != null && mc.screen == null) mc.setScreen(new DulikScreen());
            wasShift = down;
            // клавиши модулей
            for (int i = 0; i < ModuleManager.ALL.size(); i++) {
                Module m = ModuleManager.ALL.get(i);
                if (m.key < 0) { wasKey[i] = false; continue; }
                boolean d = mc.screen == null && GLFW.glfwGetKey(h, m.key) == GLFW.GLFW_PRESS;
                if (d && !wasKey[i]) m.toggle();
                wasKey[i] = d;
            }
        });
        ClientReceiveMessageEvents.ALLOW_GAME.register((msg, overlay) -> !ChessMod.onText(msg.getString()));
        ClientReceiveMessageEvents.ALLOW_CHAT.register((msg, signed, sender, params, ts) -> !ChessMod.onText(msg.getString()));
        ClientSendMessageEvents.ALLOW_CHAT.register(msg -> !(Commands.handle(msg) || Config.command(msg) || ChessMod.command(msg)));
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("dulik", "hud"), (g, tick) -> { Patrick.drawWorld(g); Overlay.draw(g); Hud.render(g); });
    }
}
