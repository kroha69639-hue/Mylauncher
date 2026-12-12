package com.xphys.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

public class WaterShots implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            TestServerContext srv = sp.getServer();
            srv.runCommand("gamemode creative @p");
            srv.runCommand("fill -12 -63 3 12 -61 30 minecraft:water");
            srv.runCommand("fill -4 -60 8 4 -57 8 minecraft:stone_bricks");
            srv.runCommand("tp @p 0 -59 0 0 22");
            sp.getClientWorld().waitForChunksRender();
            ctx.waitTicks(30);
            ctx.takeScreenshot("pool_a");
            ctx.waitTicks(25);
            ctx.takeScreenshot("pool_b");
            srv.runCommand("tp @p 0 -59 -2 0 6");
            srv.runCommand("time set 11800");
            ctx.waitTicks(20);
            ctx.takeScreenshot("sunset");
            srv.runCommand("time set 1000");
            // дерево и цунами
            srv.runCommand("tp @p -80 -60 -80 0 8");
            srv.runCommand("fill -80 -60 -60 -80 -54 -60 minecraft:oak_log");
            srv.runCommand("fill -81 -54 -61 -79 -52 -59 minecraft:oak_leaves[persistent=true]");
            srv.runCommand("fill -86 -60 -70 -74 -57 -70 minecraft:stone_bricks");
            srv.runCommand("setblock -80 -60 -70 minecraft:oak_door");
            srv.runCommand("setblock -80 -59 -70 minecraft:oak_door[half=upper]");
            ctx.waitTicks(20);
            srv.runCommand("setblock -80 -58 -60 minecraft:air");
            srv.runCommand("xphys check -80 -58 -60");
            srv.runCommand("execute as @p run xphys tsunami 8");
            ctx.waitTicks(45);
            ctx.takeScreenshot("tree_fall");
            ctx.waitTicks(60);
            ctx.takeScreenshot("tsunami_a");
            ctx.waitTicks(25);
            ctx.takeScreenshot("tsunami_b");
        }
    }
}
