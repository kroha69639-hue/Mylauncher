package com.xphys;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Стена воды, которая идёт по земле, толкает всех и ломает двери и стёкла. */
public class Tsunami {
    static final List<Tsunami> ACTIVE = new ArrayList<>();
    static final int THICK = 5;

    final ServerLevel level;
    final BlockPos start;
    final Direction dir, perp;
    final int height, half, maxLayers;
    int front = 0, age = 0, ref = Integer.MIN_VALUE, top;
    public boolean finished = false;
    public int placedTotal = 0, brokenTotal = 0;
    final ArrayDeque<List<Long>> layers = new ArrayDeque<>();

    Tsunami(ServerLevel level, BlockPos start, Direction dir, int height, int width, int maxLayers) {
        this.level = level; this.start = start; this.dir = dir; this.perp = dir.getClockWise();
        this.height = height; this.half = width / 2; this.maxLayers = maxLayers;
    }

    public static Tsunami start(ServerLevel level, BlockPos start, Direction dir, int height, int width, int maxLayers) {
        if (ACTIVE.size() >= 3) return null;
        Tsunami t = new Tsunami(level, start, dir, height, width, maxLayers);
        ACTIVE.add(t);
        return t;
    }

    public static void tickAll() {
        Iterator<Tsunami> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Tsunami t = it.next();
            try { t.tick(); } catch (Exception e) { e.printStackTrace(); t.finished = true; }
            if (t.finished) it.remove();
        }
    }

    boolean weak(BlockState s) {
        if (height >= 3) {
            if (s.is(BlockTags.DOORS) || s.is(BlockTags.TRAPDOORS) || s.is(BlockTags.FENCE_GATES)) return true;
            if (BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().contains("glass")) return true;
        }
        return height >= 4 && s.is(BlockTags.LEAVES);
    }

    void tick() {
        age++;
        pushEntities();
        if (age % 3 != 0) return;
        if (front < maxLayers) {
            List<Long> placed = placeLayer();
            layers.addLast(placed);
            front++;
            if (layers.size() > THICK) removeLayer(layers.pollFirst());
        } else if (!layers.isEmpty()) {
            removeLayer(layers.pollFirst());
        } else {
            finished = true;
        }
    }

    List<Long> placeLayer() {
        BlockPos c = start.relative(dir, front);
        int target = Integer.MAX_VALUE;
        int[] samples = {0, -half * 3 / 4, half * 3 / 4};
        for (int w : samples) {
            BlockPos p = c.relative(perp, w);
            if (level.hasChunkAt(p)) target = Math.min(target, level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()));
        }
        if (ref == Integer.MIN_VALUE) ref = target == Integer.MAX_VALUE ? start.getY() : target;
        else if (target != Integer.MAX_VALUE) ref += Math.max(-1, Math.min(1, target - ref));
        int maxY = level.getMinY() + level.getHeight() - 1;
        top = Math.min(maxY, ref + height - 1);
        int bot = Math.max(level.getMinY(), ref - 3);
        List<Long> placed = new ArrayList<>();
        for (int w = -half; w <= half; w++) {
            BlockPos col = c.relative(perp, w);
            if (!level.hasChunkAt(col)) continue;
            column(col.getX(), col.getZ(), top, bot, placed);
        }
        level.sendParticles(ParticleTypes.SPLASH, c.getX() + 0.5, top + 0.6, c.getZ() + 0.5, 60,
            perp.getAxis() == Direction.Axis.X ? half : 0.5, 0.6, perp.getAxis() == Direction.Axis.Z ? half : 0.5, 0.2);
        level.sendParticles(ParticleTypes.CLOUD, c.getX() + 0.5, top + 1.0, c.getZ() + 0.5, 12,
            perp.getAxis() == Direction.Axis.X ? half : 0.5, 0.3, perp.getAxis() == Direction.Axis.Z ? half : 0.5, 0.02);
        return placed;
    }

    void column(int x, int z, int top, int bot, List<Long> placed) {
        boolean blocked = false;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int y = top; y >= bot; y--) {
            m.set(x, y, z);
            BlockState s = level.getBlockState(m);
            if (weak(s)) {
                BlockPos p = m.immutable();
                boolean leaves = s.is(BlockTags.LEAVES);
                if (level.destroyBlock(p, !leaves)) brokenTotal++;
                setWater(p, placed);
                continue;
            }
            if (blocked) continue;
            if (s.getFluidState().is(FluidTags.LAVA)) { blocked = true; continue; }
            if (s.getFluidState().isSource()) continue;
            if (s.isAir() || s.canBeReplaced() || !s.getFluidState().isEmpty()
                || s.getCollisionShape(level, m).isEmpty()) {
                setWater(m.immutable(), placed);
            } else {
                blocked = true;
            }
        }
    }

    void setWater(BlockPos p, List<Long> placed) {
        level.setBlock(p, Blocks.WATER.defaultBlockState(), 3);
        placed.add(p.asLong());
        placedTotal++;
    }

    void removeLayer(List<Long> l) {
        BlockState air = Blocks.AIR.defaultBlockState();
        for (long k : l) {
            BlockPos p = BlockPos.of(k);
            BlockState s = level.getBlockState(p);
            if (s.is(Blocks.WATER) && s.getFluidState().isSource()) level.setBlock(p, air, 3);
        }
    }

    void pushEntities() {
        if (front <= 0) return;
        BlockPos a = start.relative(dir, front - 1);
        BlockPos b = start.relative(dir, Math.max(0, front - THICK));
        int ex = dir.getAxis() == Direction.Axis.Z ? half : 1;
        int ez = dir.getAxis() == Direction.Axis.X ? half : 1;
        AABB box = new AABB(Math.min(a.getX(), b.getX()) - ex, ref - 1, Math.min(a.getZ(), b.getZ()) - ez,
            Math.max(a.getX(), b.getX()) + ex + 1, top + 2, Math.max(a.getZ(), b.getZ()) + ez + 1);
        for (Entity e : level.getEntitiesOfClass(Entity.class, box, x -> !x.isSpectator())) {
            Vec3 v = e.getDeltaMovement();
            double along = v.x * dir.getStepX() + v.z * dir.getStepZ();
            if (along < 0.9) e.setDeltaMovement(v.x + dir.getStepX() * 0.28, v.y + 0.03, v.z + dir.getStepZ() * 0.28);
            if (e instanceof ServerPlayer) e.hurtMarked = true;
        }
    }
}
