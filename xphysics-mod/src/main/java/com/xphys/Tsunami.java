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
    static final int THICK = 7;
    static final double[] PROF = {1.0, 0.9, 0.78, 0.66, 0.55, 0.45, 0.35};

    final ServerLevel level;
    final BlockPos start;
    final Direction dir, perp;
    final int height, half, maxLayers;
    int front = 0, age = 0, ref = Integer.MIN_VALUE, top;
    public boolean finished = false;
    public int placedTotal = 0, brokenTotal = 0;
    static final class Layer { final List<Long> cells = new ArrayList<>(); int ref, h, curTop; }
    final ArrayDeque<Layer> layers = new ArrayDeque<>();
    final List<BlockPos> brokenNow = new ArrayList<>();

    Tsunami(ServerLevel level, BlockPos start, Direction dir, int height, int width, int maxLayers) {
        this.level = level; this.start = start; this.dir = dir; this.perp = dir.getClockWise();
        this.height = height; this.half = width / 2; this.maxLayers = maxLayers;
    }

    public static Tsunami start(ServerLevel level, BlockPos start, Direction dir, int height, int width, int maxLayers) {
        if (ACTIVE.size() >= 3) return null;
        Tsunami t = new Tsunami(level, start, dir, height, width, maxLayers);
        ACTIVE.add(t);
        Flow.acquire(level.getServer());
        return t;
    }

    public static void tickAll() {
        Iterator<Tsunami> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Tsunami t = it.next();
            try { t.tick(); } catch (Exception e) { e.printStackTrace(); t.finished = true; }
            if (t.finished) { it.remove(); Flow.release(t.level.getServer()); }
        }
    }

    void tick() {
        age++;
        pushEntities();
        if (age % 6 == 0 && front > 0) {
            BlockPos c = start.relative(dir, front - 1);
            level.playSound(null, c.getX() + 0.5, top, c.getZ() + 0.5,
                net.minecraft.sounds.SoundEvents.GENERIC_SPLASH, net.minecraft.sounds.SoundSource.AMBIENT, 4.0f, 0.5f);
        }
        if (age % 3 != 0) return;
        if (front < maxLayers) {
            Layer l = placeLayer();
            layers.addLast(l);
            front++;
            shrink();
            if (layers.size() > THICK) removeLayer(layers.pollFirst());
        } else if (!layers.isEmpty()) {
            shrink();
            removeLayer(layers.pollFirst());
        } else {
            finished = true;
        }
    }

    /** Гребень впереди самый высокий, дальше волна оседает. */
    void shrink() {
        int j = 0;
        BlockState air = Blocks.AIR.defaultBlockState();
        for (Iterator<Layer> it = layers.descendingIterator(); it.hasNext(); j++) {
            Layer l = it.next();
            int nt = l.ref + Math.max(1, (int) Math.round(l.h * PROF[Math.min(j, PROF.length - 1)])) - 1;
            if (nt >= l.curTop) continue;
            Iterator<Long> ci = l.cells.iterator();
            while (ci.hasNext()) {
                long k = ci.next();
                BlockPos p = BlockPos.of(k);
                if (p.getY() > nt) {
                    BlockState s = level.getBlockState(p);
                    if (s.is(Blocks.WATER) && s.getFluidState().isSource()) level.setBlock(p, air, 3);
                    ci.remove();
                }
            }
            l.curTop = nt;
        }
    }

    /** Высота настоящей земли (или воды), а не крыши дома или кроны дерева. */
    int groundY(int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 64 && y > level.getMinY(); i++, y--) {
            m.set(x, y, z);
            BlockState s = level.getBlockState(m);
            if (!s.getFluidState().isEmpty() || Gravity.kind(level, m) == 2) return y + 1;
        }
        return y + 1;
    }

    Layer placeLayer() {
        BlockPos c = start.relative(dir, front);
        int target = Integer.MAX_VALUE;
        int[] samples = {0, -half * 3 / 4, half * 3 / 4};
        for (int w : samples) {
            BlockPos p = c.relative(perp, w);
            if (level.hasChunkAt(p)) target = Math.min(target, groundY(p.getX(), p.getZ()));
        }
        if (ref == Integer.MIN_VALUE) ref = target == Integer.MAX_VALUE ? start.getY() : target;
        else if (target != Integer.MAX_VALUE) ref += Math.max(-1, Math.min(1, target - ref));
        int maxY = level.getMinY() + level.getHeight() - 1;
        top = Math.min(maxY, ref + height - 1);
        int bot = Math.max(level.getMinY(), ref - 3);
        Layer layer = new Layer();
        layer.ref = ref; layer.h = height; layer.curTop = top;
        brokenNow.clear();
        for (int w = -half; w <= half; w++) {
            BlockPos col = c.relative(perp, w);
            if (!level.hasChunkAt(col)) continue;
            double aw = Math.abs(w) / (double) half;
            double taper = aw < 0.75 ? 1.0 : 1.0 - (aw - 0.75) / 0.25 * 0.6;
            int colTop = Math.min(maxY, ref + Math.max(2, (int) Math.round(height * taper)) - 1);
            column(col.getX(), col.getZ(), colTop, bot, layer.cells);
        }
        // обрушение того, что держалось на сломанном
        Vec3 from = new Vec3(c.getX() + 0.5 - dir.getStepX() * 10, ref, c.getZ() + 0.5 - dir.getStepZ() * 10);
        int n = 0;
        for (BlockPos b : brokenNow) { if (n++ % 2 == 0 && n < 90) Gravity.check(level, b, from); }
        level.sendParticles(ParticleTypes.SPLASH, c.getX() + 0.5, top + 0.6, c.getZ() + 0.5, 80,
            perp.getAxis() == Direction.Axis.X ? half : 0.5, 0.8, perp.getAxis() == Direction.Axis.Z ? half : 0.5, 0.25);
        level.sendParticles(ParticleTypes.CLOUD, c.getX() + 0.5, top + 1.0, c.getZ() + 0.5, 16,
            perp.getAxis() == Direction.Axis.X ? half : 0.5, 0.3, perp.getAxis() == Direction.Axis.Z ? half : 0.5, 0.02);
        return layer;
    }

    void column(int x, int z, int top, int bot, List<Long> placed) {
        boolean blocked = false;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int y = top; y >= bot; y--) {
            m.set(x, y, z);
            BlockState s = level.getBlockState(m);
            if (Breaker.canBreak(level, m, s, height)) {
                BlockPos p = m.immutable();
                boolean leaves = s.is(BlockTags.LEAVES);
                if (level.destroyBlock(p, !leaves)) { brokenTotal++; brokenNow.add(p); }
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

    void removeLayer(Layer layer) {
        List<Long> l = layer.cells;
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
            double push = 0.2 + height * 0.015;
            if (along < 0.5 + height * 0.04) e.setDeltaMovement(v.x + dir.getStepX() * push, v.y + 0.03, v.z + dir.getStepZ() * push);
            if (e instanceof ServerPlayer) e.hurtMarked = true;
        }
    }
}
