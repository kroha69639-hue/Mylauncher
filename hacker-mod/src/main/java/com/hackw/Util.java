package com.hackw;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.ChatFormatting;
import net.minecraft.world.level.Level;

final class Util {
    /** Plays either a SoundEvent or a Holder<SoundEvent>. */
    static void sound(Level level, double x, double y, double z, Object snd, float vol, float pitch) {
        SoundEvent ev = snd instanceof Holder<?> h ? (SoundEvent) h.value() : (SoundEvent) snd;
        level.playSound(null, x, y, z, ev, SoundSource.MASTER, vol, pitch);
    }

    static void title(ServerPlayer p, String text, int in, int stay, int out) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(text).withStyle(ChatFormatting.GREEN)));
    }

    static void say(ServerPlayer p, String who, String msg) {
        p.sendSystemMessage(Component.literal("<" + who + "> " + msg).withStyle(ChatFormatting.GREEN));
    }

    static void actionbar(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.GREEN, ChatFormatting.OBFUSCATED), true);
    }

    static float yawTo(double dx, double dz) {
        return (float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f;
    }

    static float pitchTo(double dx, double dy, double dz) {
        return (float) -(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180.0 / Math.PI);
    }

    static float lerpAngle(float a, float b, float t) {
        float d = ((b - a + 540f) % 360f) - 180f;
        return a + d * t;
    }

    static void actionbar2(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text).withStyle(ChatFormatting.GREEN), true);
    }
}
