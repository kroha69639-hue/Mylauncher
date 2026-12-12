package com.xphys;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

/** Что вода может сломать. Чем больше воды (сила), тем крепче блоки она ломает. */
public final class Breaker {
    private Breaker() {}

    /** force: примерно высота волны в блоках. */
    public static boolean canBreak(ServerLevel l, BlockPos p, BlockState s, double force) {
        if (Gravity.kind(l, p) != 1) return false; // земля, камень с рудами, сундуки и т.п. не трогаем
        if (force >= 3 && (s.is(BlockTags.DOORS) || s.is(BlockTags.TRAPDOORS) || s.is(BlockTags.FENCE_GATES))) return true;
        if (force >= 3 && BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().contains("glass")) return true;
        if (force >= 4 && s.is(BlockTags.LEAVES)) return true;
        double hardness = s.getDestroySpeed(l, p);
        if (hardness < 0) return false;
        boolean stone = s.is(BlockTags.MINEABLE_WITH_PICKAXE);
        if (stone && force < 15) return false;
        return hardness <= (force - 2) * 0.25;
    }
}
