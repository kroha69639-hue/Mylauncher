package com.hackw;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** After the collapse every respawn leads to an empty void dimension. */
final class VoidWorld {
    static final Set<UUID> pending = new HashSet<>();
    static final Random R = new Random();

    static boolean in(ServerPlayer p) { return p.level().dimension().equals(HackerWorld.VOID); }

    static void sendTo(ServerPlayer p) {
        ServerLevel v = p.level().getServer().getLevel(HackerWorld.VOID);
        HackerWorld.LOG.info("HACKW sendTo void: level=" + v + " from=" + p.level().dimension());
        if (v == null) { HackerWorld.LOG.warn("void dimension missing"); return; }
        v.setBlock(new BlockPos(0, 99, 0), Blocks.BEDROCK.defaultBlockState(), 2);
        p.teleportTo(v, 0.5, 100.0, 0.5, Set.of(), 0f, 0f, true);
        HackerWorld.LOG.info("HACKW after teleport dim=" + p.level().dimension());
        p.removeAllEffects();
    }

    static void queue(ServerPlayer p) { HackerWorld.LOG.info("HACKW queue void"); pending.add(p.getUUID()); }

    static void tick(MinecraftServer server) {
        if (!pending.isEmpty()) {
            for (UUID id : new ArrayList<>(pending)) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p != null && !in(p) && p.isAlive()) {
                    sendTo(p);
                    if (State.story < Story.END) Story.scheduleBegin(p, server.getTickCount() + 140);
                }
                pending.remove(id);
            }
        }
        int now = server.getTickCount();
        if (now % 20 != 0) return;
        ServerLevel v = server.getLevel(HackerWorld.VOID);
        if (v == null) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() != v) continue;
            if (p.getY() < 40) { p.teleportTo(v, 0.5, 100.0, 0.5, Set.of(), p.getYRot(), p.getXRot(), true); p.setDeltaMovement(Vec3.ZERO); }
            if (R.nextInt(8) == 0) {
                double a = R.nextDouble() * Math.PI * 2, d = 12 + R.nextDouble() * 30;
                Sym.spawn(v, p.getX() + Math.cos(a) * d, p.getY() + R.nextInt(20) - 6, p.getZ() + Math.sin(a) * d,
                    Sym.rnd(1 + R.nextInt(2)), 3f + R.nextFloat() * 4f, 60 + R.nextInt(80), "#0a8a2a");
            }
        }
    }
}
