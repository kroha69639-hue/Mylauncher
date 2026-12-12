package com.xphys;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.lwjgl.glfw.GLFW;

/** Кнопка B = цунами, двойной прыжок, скольжение. */
public class XPhysicsClient implements ClientModInitializer {
    static boolean bWas = false;
    static int cooldown = 0;
    static int airJumps = 0;
    static boolean jumpWas = false;
    static boolean sprintedRecently = false;
    static int sprintTicks = 0;
    static int slide = 0;
    static double sx, sz;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        if (cooldown > 0) cooldown--;

        if (mc.screen == null) {
            boolean b = GLFW.glfwGetKey(mc.getWindow().handle(), GLFW.GLFW_KEY_B) == GLFW.GLFW_PRESS;
            if (b && !bWas && cooldown == 0 && mc.getConnection() != null) {
                mc.getConnection().sendCommand("xphys tsunami");
                cooldown = 200;
            }
            bWas = b;
        }

        boolean ground = p.onGround();
        boolean jump = mc.options.keyJump.isDown() && mc.screen == null;
        boolean busy = p.isInWater() || p.isFallFlying() || p.onClimbable() || p.getAbilities().flying || p.isPassenger();

        // двойной прыжок
        if (ground || busy) airJumps = 0;
        else if (jump && !jumpWas && airJumps < 1) {
            var v = p.getDeltaMovement();
            p.setDeltaMovement(v.x, 0.45, v.z);
            airJumps++;
        }
        jumpWas = jump;

        // скольжение: присел на бегу
        if (p.isSprinting()) sprintTicks = 6; else if (sprintTicks > 0) sprintTicks--;
        boolean sneak = mc.options.keyShift.isDown() && mc.screen == null;
        if (slide == 0 && sneak && ground && sprintTicks > 0 && !busy) {
            slide = 14;
            double yaw = Math.toRadians(p.getYRot());
            sx = -Math.sin(yaw);
            sz = Math.cos(yaw);
        }
        if (slide > 0) {
            if (!ground || !sneak || busy) slide = 0;
            else {
                double s = 0.5 * slide / 14.0 + 0.08;
                p.setDeltaMovement(sx * s, p.getDeltaMovement().y, sz * s);
                slide--;
            }
        }
    }
}
