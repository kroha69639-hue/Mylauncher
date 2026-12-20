package com.actest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** ACTest: тестовый клиент для проверки собственного античита. Меню — правый Shift. */
public class ACTestClient implements ClientModInitializer {
    private boolean wasDown;
    @Override public void onInitializeClient() {
        ClientTickEvents.START_CLIENT_TICK.register(ModuleManager::pre);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.getWindow() == null) return;
            ModuleManager.tick(mc);
            boolean down = GLFW.glfwGetKey(mc.getWindow().handle(), GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
            if (down && !wasDown && mc.player != null && mc.screen == null) mc.setScreen(new ACScreen());
            wasDown = down;
        });
    }
}
