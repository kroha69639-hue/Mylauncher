package com.xphys;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** Всё, что ни на чём не держится, падает. Дерево с подрубленным стволом тоже. */
public class Gravity {
    record Task(ServerLevel level, BlockPos pos, double dx, double dz) {}

    static final ArrayDeque<Task> QUEUE = new ArrayDeque<>();
    static final int LIMIT = 3000;
    static final int PER_TICK = 600;
    static final int IMMEDIATE = 800;
    public static int spawned = 0;

    /** 0 = пусто/проходимо, 1 = постройка (может упасть), 2 = земля/опора. */
    static int kind(ServerLevel l, BlockPos p) {
        BlockState s = l.getBlockState(p);
        if (s.isAir() || !s.getFluidState().isEmpty() || s.canBeReplaced()) return 0;
        if (s.getCollisionShape(l, p).isEmpty()) return 0;
        if (s.getDestroySpeed(l, p) < 0) return 2;
        if (l.getBlockEntity(p) != null) return 2;
        if (s.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES) || s.is(BlockTags.NETHER_CARVER_REPLACEABLES)
            || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER)
            || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(Blocks.END_STONE)) return 2;
        String path = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        if (path.endsWith("_ore") || path.equals("ancient_debris") || path.equals("obsidian")) return 2;
        return 1;
    }

    public static void check(ServerLevel level, BlockPos broken, Vec3 from) {
        Set<Long> done = new HashSet<>();
        for (Direction d : Direction.values()) {
            BlockPos start = broken.relative(d);
            if (done.contains(start.asLong())) continue;
            if (!level.hasChunkAt(start) || kind(level, start) != 1) continue;
            Set<Long> comp = new HashSet<>();
            ArrayDeque<BlockPos> q = new ArrayDeque<>();
            q.add(start);
            comp.add(start.asLong());
            boolean supported = false;
            while (!q.isEmpty() && !supported) {
                BlockPos p = q.poll();
                for (Direction n : Direction.values()) {
                    BlockPos np = p.relative(n);
                    if (np.getY() < level.getMinY() || !level.hasChunkAt(np)) { supported = true; break; }
                    long key = np.asLong();
                    if (comp.contains(key)) continue;
                    int k = kind(level, np);
                    if (k == 2) { supported = true; break; }
                    if (k == 1) {
                        comp.add(key);
                        q.add(np);
                        if (comp.size() > LIMIT) { supported = true; break; }
                    }
                }
            }
            done.addAll(comp);
            if (supported) continue;
            double bx = 0, bz = 0;
            if (from != null) {
                bx = broken.getX() + 0.5 - from.x;
                bz = broken.getZ() + 0.5 - from.z;
                double len = Math.sqrt(bx * bx + bz * bz);
                if (len > 0.01) { bx /= len; bz /= len; } else { bx = 0; bz = 0; }
            }
            java.util.List<BlockPos> list = new java.util.ArrayList<>();
            for (long k : comp) list.add(BlockPos.of(k));
            list.sort((a, b) -> Integer.compare(a.getY(), b.getY()));
            int count = 0;
            for (BlockPos p : list) {
                // чем выше над местом слома, тем сильнее наклон: дерево валится, а не просто падает
                double lean = Math.min(0.25, 0.03 + 0.012 * Math.max(0, p.getY() - broken.getY()));
                Task t = new Task(level, p, bx * lean, bz * lean);
                if (count++ < IMMEDIATE) drop(t); else QUEUE.add(t);
            }
        }
    }

    static void drop(Task t) {
        if (kind(t.level, t.pos) != 1) return;
        BlockState s = t.level.getBlockState(t.pos);
        FallingBlockEntity e = FallingBlockEntity.fall(t.level, t.pos, s);
        e.setHurtsEntities(1.5f, 30);
        e.setDeltaMovement(t.dx, 0.04, t.dz);
        spawned++;
    }

    public static void tick() {
        int n = 0;
        while (n < PER_TICK && !QUEUE.isEmpty()) { n++; drop(QUEUE.poll()); }
    }
}
