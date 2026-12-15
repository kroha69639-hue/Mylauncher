package com.hackw.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

public class HackerShots implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            TestServerContext srv = sp.getServer();
            // intro starts ~70 ticks after joining
            ctx.waitTicks(120);
            ctx.takeScreenshot("intro1_walk");
            ctx.waitTicks(60);
            ctx.takeScreenshot("intro2_sit");
            ctx.waitTicks(140);
            ctx.takeScreenshot("intro3_typing");
            ctx.waitTicks(105);
            ctx.takeScreenshot("intro4_turn");
            ctx.waitTicks(40);
            ctx.takeScreenshot("intro5_end");
            ctx.waitTicks(80);

            // ---- finale and the collapse (short)
            srv.runCommand("execute as @p run hackerworld finale");
            ctx.waitTicks(120);
            ctx.takeScreenshot("finale_b");

            // ---- story, scene by scene
            srv.runCommand("execute as @p run hackerworld story begin 1");
            shots(ctx, "s1", new int[]{140, 90, 120, 100, 110, 80, 90, 180, 120, 150, 110, 140, 150});
            srv.runCommand("execute as @p run hackerworld story begin 2");
            ctx.waitTicks(60);
            ctx.takeScreenshot("s2_rod_marker");
            srv.runCommand("execute as @p run hackerworld story do rodbreak");
            ctx.waitTicks(60);
            ctx.takeScreenshot("s2_rod_dropped");
            srv.runCommand("execute as @p run hackerworld story begin 3");
            ctx.waitTicks(80);
            ctx.takeScreenshot("s3_to_cage");
            srv.runCommand("execute in hackerworld:void run tp @p 505.5 101 504.5 0 0");
            ctx.waitTicks(100);
            ctx.takeScreenshot("s3_hacker_comes");
            srv.runCommand("execute as @p run hackerworld story do hit");
            ctx.waitTicks(40);
            ctx.takeScreenshot("s3_hacker_down");
            srv.runCommand("execute as @p run hackerworld story begin 4");
            ctx.waitTicks(60);
            ctx.takeScreenshot("s4_room");
            srv.runCommand("execute as @p run hackerworld story do pc");
            ctx.waitTicks(10);
            srv.runCommand("execute as @p run hackerworld story do bin");
            ctx.waitTicks(10);
            ctx.takeScreenshot("s4_bin");
            srv.runCommand("execute as @p run hackerworld story do world");
            shots(ctx, "s4b", new int[]{70, 60, 60});
            shots(ctx, "s5", new int[]{80, 100, 200, 260, 120});
            shots(ctx, "s6", new int[]{80, 120, 100, 60});
            shots(ctx, "s7", new int[]{300, 500, 600});
            srv.runCommand("execute in hackerworld:void run tp @p 2011.5 95 2000.5 -90 5");
            shots(ctx, "s7w", new int[]{150, 100, 100, 150, 200, 200, 250, 300});
            System.out.println("HACKW-TEST DONE");
        }
    }

    static void shots(ClientGameTestContext ctx, String name, int[] waits) {
        for (int i = 0; i < waits.length; i++) {
            ctx.waitTicks(waits[i]);
            ctx.takeScreenshot(name + "_" + i);
        }
    }
}
