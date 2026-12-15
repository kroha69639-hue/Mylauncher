package com.hackw;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** The hacker's dark computer room (also reused inside the hacker's house). */
final class Room {
    final ServerLevel level;
    final int ox, oy, oz;

    Room(ServerLevel level, int ox, int oy, int oz) {
        this.level = level;
        this.ox = ox; this.oy = oy; this.oz = oz;
    }

    BlockPos bp(int x, int y, int z) { return new BlockPos(ox + x, oy + y, oz + z); }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    level.setBlock(bp(x, y, z), s, 2);
    }

    void light(int x, int y, int z, int lvl) {
        level.setBlock(bp(x, y, z), Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, lvl), 2);
    }

    void build() {
        BlockState wall = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        fill(0, 0, 0, 10, 5, 8, wall);
        fill(4, 0, 8, 7, 4, 13, wall);
        fill(1, 1, 1, 9, 4, 7, air);
        fill(5, 1, 8, 6, 3, 12, air);
        fill(1, 0, 1, 9, 0, 7, Blocks.BLACK_CONCRETE.defaultBlockState());
        fill(5, 0, 8, 6, 0, 12, Blocks.BLACK_CONCRETE.defaultBlockState());
        // desk with monitor and keyboard
        fill(3, 1, 1, 7, 1, 3, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        fill(4, 2, 1, 6, 3, 1, Blocks.BLACK_CONCRETE.defaultBlockState());
        level.setBlock(bp(5, 2, 3), Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE.defaultBlockState(), 2);
        level.setBlock(bp(3, 2, 2), Blocks.LIGHT_GRAY_CARPET.defaultBlockState(), 2);
        level.setBlock(bp(7, 2, 2), Blocks.GREEN_CARPET.defaultBlockState(), 2);
        level.setBlock(bp(5, 1, 4), Blocks.POLISHED_BLACKSTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH), 2);
        // server racks
        fill(9, 1, 1, 9, 3, 2, Blocks.BLACK_CONCRETE.defaultBlockState());
        fill(9, 2, 4, 9, 3, 6, Blocks.BLACK_CONCRETE.defaultBlockState());
        level.setBlock(bp(9, 2, 1), Blocks.LIME_STAINED_GLASS.defaultBlockState(), 2);
        level.setBlock(bp(9, 3, 2), Blocks.LIME_STAINED_GLASS.defaultBlockState(), 2);
        level.setBlock(bp(9, 2, 5), Blocks.LIME_STAINED_GLASS.defaultBlockState(), 2);
        light(5, 4, 5, 9);
        light(5, 3, 4, 10);
        light(5, 3, 10, 7);
        light(7, 3, 6, 9);
        light(2, 3, 5, 7);
    }

    void clear() {
        BlockState air = Blocks.AIR.defaultBlockState();
        fill(0, 0, 0, 10, 5, 8, air);
        fill(4, 0, 8, 7, 4, 13, air);
    }
}
