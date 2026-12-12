package com.xphys;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;

/** Автотест на сервере CI: XPHYS_SELFTEST=1. Печатает XPHYS-TEST ALL OK, если физика работает. */
public class SelfTest {
    static final boolean ON = "1".equals(System.getenv("XPHYS_SELFTEST"));
    static int step = -1, t = 0, gy;
    static Tsunami tsu;
    static BlockPos door, glass, brick;

    static void onStarted(MinecraftServer s) { if (ON) step = 0; }

    static void say(String m) { System.out.println("XPHYS-TEST " + m); }

    static void fail(MinecraftServer s, String m) {
        say("FAIL: " + m);
        step = 99;
        s.halt(false);
    }

    static void tick(MinecraftServer s) {
        if (!ON || step < 0 || step >= 90) return;
        try { run(s); } catch (Throwable e) { e.printStackTrace(); fail(s, "exception " + e); }
    }

    static void run(MinecraftServer s) {
        ServerLevel w = s.overworld();
        t++;
        if (step == 0) {
            for (int cx = -5; cx <= 5; cx++) for (int cz = -5; cz <= 5; cz++) { w.getChunk(cx, cz); w.setChunkForced(cx, cz, true); }
            step = 1; t = 0;
        } else if (step == 1 && t == 20) {
            gy = w.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0) - 1;
            say("ground y=" + gy);
            // дерево
            for (int i = 1; i <= 6; i++) w.setBlock(new BlockPos(5, gy + i, 0), Blocks.OAK_LOG.defaultBlockState(), 3);
            BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = 5; dy <= 7; dy++) {
                BlockPos p = new BlockPos(5 + dx, gy + dy, dz);
                if (w.getBlockState(p).isAir()) w.setBlock(p, leaf, 3);
            }
            BlockPos cut = new BlockPos(5, gy + 3, 0);
            w.setBlock(cut, Blocks.AIR.defaultBlockState(), 3);
            Gravity.check(w, cut, null);
            say("queued falling blocks: " + Gravity.QUEUE.size());
            if (Gravity.QUEUE.isEmpty()) { fail(s, "nothing queued for falling tree"); return; }
            step = 2; t = 0;
        } else if (step == 2 && t == 120) {
            boolean topGone = !w.getBlockState(new BlockPos(5, gy + 6, 0)).is(BlockTags.LOGS);
            boolean stump = w.getBlockState(new BlockPos(5, gy + 1, 0)).is(BlockTags.LOGS)
                && w.getBlockState(new BlockPos(5, gy + 2, 0)).is(BlockTags.LOGS);
            int logs = 0, leaves = 0;
            for (int x = -2; x <= 12; x++) for (int z = -6; z <= 6; z++) for (int y = gy + 1; y <= gy + 9; y++) {
                BlockState b = w.getBlockState(new BlockPos(x, y, z));
                if (b.is(BlockTags.LOGS)) logs++;
                if (b.is(BlockTags.LEAVES)) leaves++;
            }
            int falling = w.getEntitiesOfClass(FallingBlockEntity.class, new net.minecraft.world.phys.AABB(-20, gy - 5, -20, 30, gy + 40, 20)).size();
            say("tree: topGone=" + topGone + " stump=" + stump + " logs=" + logs + " leaves=" + leaves + " falling=" + falling);
            if (!topGone) { fail(s, "top log still in the air"); return; }
            if (!stump) { fail(s, "stump missing"); return; }
            if (falling > 0) { fail(s, "blocks still falling after 6s"); return; }
            if (logs < 4) { fail(s, "logs vanished"); return; }
            say("gravity OK");
            // стена с дверью и стеклом
            BlockState brickS = Blocks.STONE_BRICKS.defaultBlockState();
            for (int x = 10; x <= 30; x++) for (int y = 1; y <= 5; y++) w.setBlock(new BlockPos(x, gy + y, 0), brickS, 3);
            door = new BlockPos(20, gy + 1, 0);
            w.setBlock(door, Blocks.OAK_DOOR.defaultBlockState(), 3);
            w.setBlock(door.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 3);
            glass = new BlockPos(24, gy + 3, 0);
            w.setBlock(glass, Blocks.GLASS.defaultBlockState(), 3);
            brick = new BlockPos(14, gy + 2, 0);
            tsu = Tsunami.start(w, new BlockPos(20, gy + 1, -24), Direction.SOUTH, 8, 21, 55);
            if (tsu == null) { fail(s, "tsunami did not start"); return; }
            step = 3; t = 0;
        } else if (step == 3) {
            if (tsu.finished) {
                boolean doorGone = !w.getBlockState(door).is(BlockTags.DOORS) && !w.getBlockState(door.above()).is(BlockTags.DOORS);
                boolean glassGone = !w.getBlockState(glass).is(Blocks.GLASS);
                boolean brickOk = w.getBlockState(brick).is(Blocks.STONE_BRICKS);
                say("tsunami: water=" + tsu.placedTotal + " broken=" + tsu.brokenTotal + " doorGone=" + doorGone + " glassGone=" + glassGone + " brickOk=" + brickOk);
                if (tsu.placedTotal < 500) { fail(s, "too little water"); return; }
                if (!doorGone) { fail(s, "door survived"); return; }
                if (!glassGone) { fail(s, "glass survived"); return; }
                if (!brickOk) { fail(s, "stone wall was destroyed"); return; }
                say("ALL OK");
                step = 99;
                s.halt(false);
            } else if (t > 1500) {
                fail(s, "tsunami timeout");
            }
        }
    }
}
