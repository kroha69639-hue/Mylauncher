package com.hackw;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.*;

/** Random world glitches that get stronger the longer you play: symbols in the sky, vanishing ore and chunks. */
final class Glitch {
    static final Random R = new Random();

    static final class Job {
        ServerLevel level;
        int cx, cz, y, yMin;
    }

    static final List<Job> jobs = new ArrayList<>();
    static final Set<Long> gone = new HashSet<>();

    static void started(ServerPlayer p) {
        State.progress.putIfAbsent(p.getUUID(), 0);
        State.save();
    }

    static boolean active(ServerPlayer p) {
        return !State.collapsed
            && p.level().dimension() == Level.OVERWORLD
            && State.introDone.contains(p.getUUID())
            && !Intro.busy(p) && !Finale.busy(p);
    }

    static float intensity(ServerPlayer p) {
        int prog = State.progress.getOrDefault(p.getUUID(), 0);
        return 0.15f + 0.85f * Math.min(1f, prog / 12000f);
    }

    static void tick(MinecraftServer server) {
        int now = server.getTickCount();
        processJobs();
        if (now % 20 != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!active(p)) continue;
            State.progress.merge(p.getUUID(), 20, Integer::sum);
            if (now % 1200 == 0) State.save();
            burst(p, intensity(p), false);
        }
    }

    static void burst(ServerPlayer p, float pr, boolean force) {
        ServerLevel lv = p.level();
        if (force || R.nextFloat() < 0.05f + 0.40f * pr) skySymbols(p, pr);
        if (force || R.nextFloat() < 0.30f * pr) {
            int n = 1 + R.nextInt(3);
            for (int i = 0; i < n; i++) vanishOre(lv, p.blockPosition(), 18, 900);
        }
        int prog = State.progress.getOrDefault(p.getUUID(), 0);
        if (force || (prog > 2400 && R.nextFloat() < 0.035f * pr)) vanishChunk(p);
        if (force || R.nextFloat() < 0.25f * pr) screenGlitch(p);
        if (!force && R.nextFloat() < 0.01f * pr) lv.setWeatherParameters(0, 100 + R.nextInt(200), true, R.nextBoolean());
    }

    static void skySymbols(ServerPlayer p, float pr) {
        ServerLevel lv = p.level();
        int n = 2 + R.nextInt(1 + (int) (5 * pr));
        for (int i = 0; i < n; i++) {
            double a = R.nextDouble() * Math.PI * 2, d = 6 + R.nextDouble() * 26;
            double x = p.getX() + Math.cos(a) * d, z = p.getZ() + Math.sin(a) * d;
            double y = p.getY() + 6 + R.nextInt(26);
            String text;
            if (R.nextInt(3) == 0) text = Sym.rnd(2 + R.nextInt(5)) + "\n" + Sym.rnd(2 + R.nextInt(5)) + "\n" + Sym.rnd(2 + R.nextInt(5));
            else text = Sym.rnd(1 + R.nextInt(3));
            Sym.spawn(lv, x, y, z, text, 2.5f + R.nextFloat() * 5f, 30 + R.nextInt(90), "#00ff41");
        }
        Util.sound(lv, p.getX(), p.getY() + 10, p.getZ(), SoundEvents.NOTE_BLOCK_BIT, 0.4f, 0.5f + R.nextFloat());
    }

    static boolean isOre(BlockState s) {
        return s.is(BlockTags.COAL_ORES) || s.is(BlockTags.IRON_ORES) || s.is(BlockTags.COPPER_ORES)
            || s.is(BlockTags.GOLD_ORES) || s.is(BlockTags.REDSTONE_ORES) || s.is(BlockTags.LAPIS_ORES)
            || s.is(BlockTags.EMERALD_ORES);
    }

    static boolean vanishOre(ServerLevel lv, BlockPos c, int radius, int tries) {
        for (int i = 0; i < tries; i++) {
            BlockPos pos = c.offset(R.nextInt(radius * 2 + 1) - radius, R.nextInt(radius * 3) - radius * 2, R.nextInt(radius * 2 + 1) - radius);
            if (!lv.hasChunkAt(pos)) continue;
            BlockState st = lv.getBlockState(pos);
            if (!isOre(st)) continue;
            BlockState rep = pos.getY() < 0 ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.STONE.defaultBlockState();
            lv.setBlock(pos, rep, 2);
            lv.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 12, 0.4, 0.4, 0.4, 0.02);
            Util.sound(lv, pos.getX(), pos.getY(), pos.getZ(), SoundEvents.NOTE_BLOCK_PLING, 0.5f, 0.5f + R.nextFloat());
            return true;
        }
        return false;
    }

    static void vanishChunk(ServerPlayer p) {
        ServerLevel lv = p.level();
        int pcx = p.blockPosition().getX() >> 4, pcz = p.blockPosition().getZ() >> 4;
        for (int tries = 0; tries < 12; tries++) {
            int dx = R.nextInt(9) - 4, dz = R.nextInt(9) - 4;
            if (Math.max(Math.abs(dx), Math.abs(dz)) < 2) continue;
            int cx = pcx + dx, cz = pcz + dz;
            if (!lv.hasChunk(cx, cz)) continue;
            long key = ((long) cx << 32) ^ (cz & 0xffffffffL);
            if (!gone.add(key)) continue;
            Job j = new Job();
            j.level = lv;
            j.cx = cx;
            j.cz = cz;
            int top = lv.getHeight(Heightmap.Types.WORLD_SURFACE, cx * 16 + 8, cz * 16 + 8) + 14;
            j.y = top;
            j.yMin = Math.max(lv.getMinY(), top - 80);
            jobs.add(j);
            Util.sound(lv, cx * 16 + 8, top, cz * 16 + 8, SoundEvents.GLASS_BREAK, 1f, 0.5f);
            Util.actionbar(p, "§kCHUNK " + cx + ":" + cz + " NOT FOUND");
            return;
        }
    }

    static void processJobs() {
        if (jobs.isEmpty()) return;
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (Iterator<Job> it = jobs.iterator(); it.hasNext(); ) {
            Job j = it.next();
            for (int layer = 0; layer < 8 && j.y >= j.yMin; layer++, j.y--) {
                for (int x = 0; x < 16; x++)
                    for (int z = 0; z < 16; z++) {
                        m.set(j.cx * 16 + x, j.y, j.cz * 16 + z);
                        if (!j.level.getBlockState(m).isAir()) j.level.setBlock(m, air, 2);
                    }
            }
            if (j.y < j.yMin) it.remove();
        }
    }

    static void screenGlitch(ServerPlayer p) {
        ServerLevel lv = p.level();
        switch (R.nextInt(5)) {
            case 0 -> Util.actionbar(p, "ERROR 0x" + Integer.toHexString(R.nextInt(0xFFFFFF)) + " " + Sym.rnd(10));
            case 1 -> p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 50, 0, false, false, false));
            case 2 -> p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 12, 0, false, false, false));
            case 3 -> Util.title(p, Sym.rnd(3 + R.nextInt(5)), 0, 4, 6);
            default -> Util.sound(lv, p.getX(), p.getY(), p.getZ(), SoundEvents.AMBIENT_CAVE, 1f, 0.5f + R.nextFloat() * 0.5f);
        }
    }
}
