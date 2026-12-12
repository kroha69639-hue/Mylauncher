package com.xphys;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.FluidTags;

import java.util.*;

/** Вода из ведра растекается как настоящая: вниз по склонам, потом вширь, ломает хрупкое, потом уходит. */
public class Gush {
    record Cell(int x, int y, int z, int d) {}
    record Pending(ServerLevel level, BlockPos a, BlockPos b) {}

    public static boolean enabled = true;
    static final List<Gush> ACTIVE = new ArrayList<>();
    static final List<Pending> PENDING = new ArrayList<>();

    final ServerLevel level;
    final BlockPos origin;
    final int volume, life;
    final double force;
    final PriorityQueue<Cell> pq = new PriorityQueue<>(
        Comparator.<Cell>comparingInt(c -> c.y).thenComparingInt(c -> c.d));
    final Set<Long> seen = new HashSet<>();
    final ArrayList<Long> cells = new ArrayList<>();
    int age = 0, filled = 0;
    public int placedTotal = 0, brokenTotal = 0;
    public boolean finished = false;

    Gush(ServerLevel level, BlockPos origin, int volume, int life) {
        this.level = level; this.origin = origin; this.volume = volume; this.life = life;
        this.force = 3 + volume / 200.0;
        pq.add(new Cell(origin.getX(), origin.getY(), origin.getZ(), 0));
        seen.add(origin.asLong());
    }

    public static Gush start(ServerLevel level, BlockPos origin, int volume, int life) {
        if (ACTIVE.size() >= 6) return null;
        Gush g = new Gush(level, origin, volume, life);
        ACTIVE.add(g);
        Flow.acquire(level.getServer());
        return g;
    }

    /** Вызывается, когда игрок использует ведро с водой: на следующем тике ищем появившийся источник. */
    public static void bucketUsed(ServerLevel level, BlockPos hit, BlockPos placed) {
        if (enabled) PENDING.add(new Pending(level, hit, placed));
    }

    public static void tickAll() {
        for (Pending p : PENDING) {
            for (BlockPos c : new BlockPos[]{p.b, p.a}) {
                BlockState s = p.level.getBlockState(c);
                if (s.is(Blocks.WATER) && s.getFluidState().isSource()) { start(p.level, c, 250, 400); break; }
            }
        }
        PENDING.clear();
        Iterator<Gush> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Gush g = it.next();
            try { g.tick(); } catch (Exception e) { e.printStackTrace(); g.finished = true; }
            if (g.finished) { it.remove(); Flow.release(g.level.getServer()); }
        }
    }

    void tick() {
        age++;
        if (age < life) {
            for (int i = 0; i < 12 && filled < volume && !pq.isEmpty(); i++) expand(pq.poll());
        } else {
            BlockState air = Blocks.AIR.defaultBlockState();
            for (int i = 0; i < 12 && !cells.isEmpty(); i++) {
                BlockPos p = BlockPos.of(cells.remove(cells.size() - 1));
                BlockState s = level.getBlockState(p);
                if (s.is(Blocks.WATER) && s.getFluidState().isSource()) level.setBlock(p, air, 3);
            }
            if (cells.isEmpty()) finished = true;
        }
    }

    void expand(Cell c) {
        BlockPos p = new BlockPos(c.x, c.y, c.z);
        if (!level.hasChunkAt(p) || p.getY() < level.getMinY()) return;
        BlockState s = level.getBlockState(p);
        if (s.getFluidState().is(FluidTags.LAVA)) return;
        if (s.is(Blocks.WATER) && s.getFluidState().isSource()) {
            // уже вода, просто идём дальше
        } else if (s.isAir() || s.canBeReplaced() || !s.getFluidState().isEmpty()
            || s.getCollisionShape(level, p).isEmpty()) {
            place(p);
        } else if (Breaker.canBreak(level, p, s, force)) {
            level.destroyBlock(p, !s.is(net.minecraft.tags.BlockTags.LEAVES));
            brokenTotal++;
            place(p);
            Gravity.check(level, p, null);
        } else {
            return;
        }
        add(c.x, c.y - 1, c.z, c.d + 1);
        if (c.y <= origin.getY()) {
            add(c.x + 1, c.y, c.z, c.d + 1);
            add(c.x - 1, c.y, c.z, c.d + 1);
            add(c.x, c.y, c.z + 1, c.d + 1);
            add(c.x, c.y, c.z - 1, c.d + 1);
        }
    }

    void add(int x, int y, int z, int d) {
        if (seen.add(BlockPos.asLong(x, y, z))) pq.add(new Cell(x, y, z, d));
    }

    void place(BlockPos p) {
        level.setBlock(p, Blocks.WATER.defaultBlockState(), 3);
        cells.add(p.asLong());
        placedTotal++;
        filled++;
    }
}
