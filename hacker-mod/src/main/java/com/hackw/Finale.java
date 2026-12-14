package com.hackw;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/** Mined a diamond: the world collapses toward the player, symbols everywhere, the player dies. */
final class Finale {
    static final Map<UUID, Finale> active = new HashMap<>();
    static final Random R = new Random();
    static final double START_R = 46.0;

    final ServerPlayer p;
    final ServerLevel level;
    int t = 0;

    Finale(ServerPlayer p) { this.p = p; this.level = p.level(); }

    static boolean busy(ServerPlayer p) { return active.containsKey(p.getUUID()); }

    static void start(ServerPlayer p) {
        if (busy(p)) return;
        active.put(p.getUUID(), new Finale(p));
    }

    static double radius(int t) { return START_R - (t - 10) * 0.28; }

    void tick() {
        t++;
        if (p.isRemoved() || p.hasDisconnected() || p.level() != level) { active.remove(p.getUUID()); return; }
        double px = p.getX(), py = p.getY(), pz = p.getZ();

        if (t == 1) {
            State.collapsed = true;
            State.save();
            Util.title(p, "ОШИБКА", 0, 50, 10);
            Util.say(p, "???", "Ты не должен был это находить.");
            Util.sound(level, px, py, pz, SoundEvents.WITHER_SPAWN, 1f, 0.5f);
            p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 220, 0, false, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160, 0, false, false, false));
            level.setWeatherParameters(0, 6000, true, true);
        }
        if (t == 60) Util.say(p, "???", "Мир удаляется...");
        if (t == 120) Util.say(p, "???", "Ничего не останется.");

        if (t % 2 == 0) {
            for (int i = 0; i < 2; i++) {
                double a = R.nextDouble() * Math.PI * 2, d = 3 + R.nextDouble() * 12;
                Sym.spawn(level, px + Math.cos(a) * d, py - 2 + R.nextDouble() * 16, pz + Math.sin(a) * d,
                    Sym.rnd(1 + R.nextInt(4)), 2f + t / 25f, 25, R.nextInt(6) == 0 ? "#ff2020" : "#00ff41");
            }
        }
        if (t % 4 == 0) Util.sound(level, px, py, pz, SoundEvents.NOTE_BLOCK_BIT, 0.8f, 0.4f + R.nextFloat() * 1.4f);
        if (t % 25 == 0) Util.sound(level, px, py, pz, SoundEvents.LIGHTNING_BOLT_THUNDER, 1f, 0.6f);
        if (t % 40 == 5) Util.sound(level, px, py, pz, SoundEvents.ENDER_DRAGON_GROWL, 0.8f, 0.5f);
        if (t % 3 == 0) level.sendParticles(ParticleTypes.HAPPY_VILLAGER, px, py + 1, pz, 20, 6, 4, 6, 0.1);

        if (t >= 10 && t <= 172) {
            double rNow = Math.max(0, radius(t)), rPrev = radius(t - 1) + 1.0;
            if (t == 172) rNow = 0;
            collapse(px, py, pz, rNow, rPrev);
        }
        if (t == 178) {
            p.kill(level);
            level.setWeatherParameters(6000, 0, false, false);
            active.remove(p.getUUID());
        }
    }

    void collapse(double cx, double cy, double cz, double rNow, double rPrev) {
        BlockState air = Blocks.AIR.defaultBlockState();
        int yMin = Math.max(level.getMinY(), (int) cy - 48), yMax = Math.min(level.getMaxY(), (int) cy + 56);
        int R0 = (int) Math.ceil(rPrev);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        double r2n = rNow * rNow, r2p = rPrev * rPrev;
        for (int dx = -R0; dx <= R0; dx++)
            for (int dz = -R0; dz <= R0; dz++) {
                double d2 = (double) dx * dx + (double) dz * dz;
                if (d2 < r2n || d2 > r2p) continue;
                int x = (int) Math.floor(cx) + dx, z = (int) Math.floor(cz) + dz;
                if (!level.hasChunk(x >> 4, z >> 4)) continue;
                for (int y = yMin; y <= yMax; y++) {
                    m.set(x, y, z);
                    if (!level.getBlockState(m).isAir()) level.setBlock(m, air, 2);
                }
            }
    }

    static void tickAll(MinecraftServer server) {
        for (Finale f : new ArrayList<>(active.values())) f.tick();
    }
}
