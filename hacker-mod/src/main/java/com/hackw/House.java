package com.hackw;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.UUID;

/** The hacker's house in the void dimension, plus the other story locations. */
final class House {
    static final int HX = 500, HY = 100, HZ = 500;
    static boolean built = false;
    static UUID screenId;

    // creature arena and laoa292's world
    static final int CX = -600, CY = 100, CZ = -600;
    static final int LX = 2000, LY = 100, LZ = 2000;
    static boolean laoaBuilt = false;

    static double wx(double x) { return HX + x; }
    static double wy(double y) { return HY + y; }
    static double wz(double z) { return HZ + z; }
    static BlockPos bp(int x, int y, int z) { return new BlockPos(HX + x, HY + y, HZ + z); }

    static final AABB ZONE = new AABB(HX - 1, HY - 1, HZ - 1, HX + 44, HY + 13, HZ + 16);
    static final AABB LAOA_ZONE = new AABB(LX - 30, LY - 20, LZ - 30, LX + 30, LY + 20, LZ + 30);

    // key points (house-relative)
    static final BlockPos ROD = bp(29, 1, 5);
    static final BlockPos DOOR_LOWER = bp(5, 1, 6), DOOR_UPPER = bp(5, 2, 6);

    static void fill(ServerLevel lv, int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    lv.setBlock(bp(x, y, z), s, 2);
    }

    static void light(ServerLevel lv, int x, int y, int z, int l) {
        lv.setBlock(bp(x, y, z), Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, l), 2);
    }

    static void ensure(ServerLevel lv) {
        if (built) return;
        built = true;
        BlockState wall = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState bars = Blocks.IRON_BARS.defaultBlockState();
        fill(lv, 0, 0, 0, 42, 11, 14, wall);
        // cage room + attic
        fill(lv, 1, 1, 1, 9, 6, 9, air);
        fill(lv, 4, 8, 3, 6, 10, 5, air);
        // hall and rooms
        fill(lv, 12, 1, 1, 20, 6, 9, air);
        fill(lv, 23, 1, 1, 31, 6, 9, air);
        fill(lv, 1, 1, 11, 38, 4, 13, air);
        fill(lv, 5, 1, 10, 6, 3, 10, air);
        fill(lv, 15, 1, 10, 16, 3, 10, air);
        fill(lv, 26, 1, 10, 27, 3, 10, air);
        // floors
        fill(lv, 1, 0, 1, 9, 0, 9, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        fill(lv, 12, 0, 1, 20, 0, 9, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        fill(lv, 23, 0, 1, 31, 0, 9, Blocks.SPRUCE_PLANKS.defaultBlockState());
        fill(lv, 1, 0, 11, 38, 0, 13, Blocks.BLACK_CONCRETE.defaultBlockState());
        // hacker's room
        new Room(lv, HX + 32, HY, HZ).build();
        fill(lv, 1, 1, 11, 38, 4, 13, air);
        // cage: perimeter of bars around x 3..7, z 2..6, interior x 4..6, z 3..5
        for (int x = 3; x <= 7; x++)
            for (int z = 2; z <= 6; z++) {
                boolean edge = x == 3 || x == 7 || z == 2 || z == 6;
                if (edge) fill(lv, x, 1, z, x, 3, z, bars);
            }
        fill(lv, 3, 4, 2, 7, 4, 6, bars);
        lv.setBlock(DOOR_LOWER, bars, 2);
        lv.setBlock(DOOR_UPPER, bars, 2);
        // sofa in the cage
        BlockState sofa = Blocks.RED_TERRACOTTA.defaultBlockState();
        fill(lv, 4, 1, 5, 6, 1, 5, Blocks.CRIMSON_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        // living room: sofa, carpet
        fill(lv, 13, 1, 2, 17, 1, 2, Blocks.CRIMSON_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
        fill(lv, 14, 1, 4, 18, 1, 6, Blocks.RED_CARPET.defaultBlockState());
        fill(lv, 19, 1, 8, 19, 1, 8, Blocks.BOOKSHELF.defaultBlockState());
        // dining room: table and chairs, the iron rod
        fill(lv, 25, 1, 3, 28, 1, 5, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        for (int z = 3; z <= 5; z++) {
            lv.setBlock(bp(24, 1, z), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST), 2);
            lv.setBlock(bp(29, 1, z == 5 ? 3 : z), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST), 2);
        }
        lv.setBlock(ROD, bars, 2);
        // lights
        light(lv, 5, 5, 5, 8);
        light(lv, 5, 3, 8, 7);
        light(lv, 16, 5, 5, 9);
        light(lv, 27, 5, 5, 9);
        for (int x = 4; x <= 36; x += 8) light(lv, x, 3, 12, 7);
        int[][] ls = {{2,5,2},{8,5,2},{2,5,8},{8,5,8},{14,5,3},{18,5,7},{25,5,3},{29,5,8},{34,5,2},{40,5,2},{34,5,8},{40,5,8},{5,5,11}};
        for (int[] l : ls) light(lv, l[0], l[1], l[2], 12);
        screenId = Sym.screen(lv, wx(32 + 5.5), wy(3.0), wz(2.02), 0f, "\n\n   > _", 0.55f);
    }

    static void openHatch(ServerLevel lv) {
        fill(lv, 4, 7, 3, 6, 7, 5, Blocks.AIR.defaultBlockState());
    }

    static void closeHatch(ServerLevel lv) {
        fill(lv, 4, 7, 3, 6, 7, 5, Blocks.DEEPSLATE_TILES.defaultBlockState());
    }

    static void setDoor(ServerLevel lv, boolean closed) {
        BlockState s = closed ? Blocks.IRON_BARS.defaultBlockState() : Blocks.AIR.defaultBlockState();
        lv.setBlock(DOOR_LOWER, s, 2);
        lv.setBlock(DOOR_UPPER, s, 2);
    }

    static boolean inZone(Level lv, BlockPos p) {
        return lv.dimension().equals(HackerWorld.VOID) && (ZONE.contains(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5)
            || LAOA_ZONE.contains(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5));
    }

    /** the platform for the creature scene */
    static void buildArena(ServerLevel lv) {
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++)
                lv.setBlock(new BlockPos(CX + x, CY - 1, CZ + z), Blocks.BEDROCK.defaultBlockState(), 2);
    }

    /** laoa292's small survival world: island with trees and a mine shaft with a diamond */
    static void buildLaoa(ServerLevel lv) {
        if (laoaBuilt) return;
        laoaBuilt = true;
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState();
        for (int x = -16; x <= 16; x++)
            for (int z = -16; z <= 16; z++) {
                if (x * x + z * z > 16 * 16) continue;
                for (int y = LY - 8; y <= LY - 1; y++) lv.setBlock(new BlockPos(LX + x, y, LZ + z), Blocks.STONE.defaultBlockState(), 2);
                lv.setBlock(new BlockPos(LX + x, LY - 0, LZ + z), dirt, 2);
                lv.setBlock(new BlockPos(LX + x, LY + 0, LZ + z), grass, 2);
            }
        // trees
        int[][] trees = {{-6, -4}, {-9, 3}, {-3, 8}, {6, -9}};
        for (int[] t : trees) {
            for (int y = 1; y <= 5; y++) lv.setBlock(new BlockPos(LX + t[0], LY + y, LZ + t[1]), Blocks.OAK_LOG.defaultBlockState(), 2);
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++)
                    for (int dy = 4; dy <= 6; dy++) {
                        if (Math.abs(dx) + Math.abs(dz) + (dy - 4) > 4) continue;
                        BlockPos lp = new BlockPos(LX + t[0] + dx, LY + dy, LZ + t[1] + dz);
                        if (lv.getBlockState(lp).isAir()) lv.setBlock(lp, Blocks.OAK_LEAVES.defaultBlockState(), 2);
                    }
        }
        // mine: slope going down along z = 0 from x = 8 to x = 13, ore at the end
        for (int i = 0; i <= 5; i++)
            for (int dy = 0; dy <= 2; dy++)
                lv.setBlock(new BlockPos(LX + 8 + i, LY - i + dy, LZ), Blocks.AIR.defaultBlockState(), 2);
        lv.setBlock(new BlockPos(LX + 14, LY - 5, LZ), Blocks.DIAMOND_ORE.defaultBlockState(), 2);
        lv.setBlock(new BlockPos(LX + 14, LY - 4, LZ), Blocks.STONE.defaultBlockState(), 2);
        lv.setBlock(new BlockPos(LX + 8, LY + 3, LZ), Blocks.TORCH.defaultBlockState(), 2);
        for (int x = -18; x <= 18; x += 6)
            for (int z = -18; z <= 18; z += 6)
                lv.setBlock(new BlockPos(LX + x, LY + 10, LZ + z), Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15), 2);
        for (int i = 0; i <= 5; i++)
            lv.setBlock(new BlockPos(LX + 9 + i, LY - i + 2, LZ), Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 12), 2);
    }
}
