package com.xsize;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Collection;

/** Меню по правому Shift, падающие символы на главном экране, очередь команд и спам. */
public class XSizeClient implements ClientModInitializer {

    private static final ArrayDeque<String> QUEUE = new ArrayDeque<>();
    private static int wait = 0;
    private boolean wasDown = false;

    /** Поставить команды в очередь: уходят по одной раз в 3 тика, чтобы сервер не кикнул за спам. */
    public static void enqueue(Collection<String> commands) {
        QUEUE.addAll(commands);
    }

    public static int queued() {
        return QUEUE.size();
    }

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof TitleScreen) {
                ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) ->
                        MatrixRain.draw(g, client.font, s.width, s.height, 0.55f));
            }
        });
    }

    private void tick(Minecraft mc) {
        if (mc.getWindow() == null) return;

        var conn = mc.getConnection();
        if (conn == null) QUEUE.clear();
        else if (!QUEUE.isEmpty()) {
            if (wait > 0) wait--;
            else { conn.sendCommand(QUEUE.poll()); wait = 2; }
        }
        Spam.tick(mc);

        boolean down = GLFW.glfwGetKey(mc.getWindow().handle(), GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
        if (down && !wasDown && mc.player != null && mc.screen == null) {
            mc.setScreen(new XSizeScreen());
        }
        wasDown = down;
    }
}
