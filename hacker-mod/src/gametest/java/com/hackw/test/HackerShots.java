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
            ctx.takeScreenshot("after_intro");

            // close-up of the hacker model
            srv.runCommand("tp @p 0 -60 0 0 0");
            srv.runCommand("execute as @p run hackerworld dummy");
            ctx.waitTicks(20);
            ctx.takeScreenshot("hacker_closeup");
            srv.runCommand("tp @p 0 -60 5 180 0");
            ctx.waitTicks(10);
            ctx.takeScreenshot("hacker_back");
            srv.runCommand("tp @p -3 -60 2.5 -90 0");
            ctx.waitTicks(10);
            ctx.takeScreenshot("hacker_side");
            srv.runCommand("tp @p 0 -60 0 0 0");

            // seat height calibration: three sitting hackers
            srv.runCommand("kill @e[tag=hw_hacker]");
            srv.runCommand("tp @p -4 -60 0 0 0");
            srv.runCommand("execute as @p run hackerworld sit -0.5");
            srv.runCommand("tp @p 0 -60 0 0 0");
            srv.runCommand("execute as @p run hackerworld sit -0.9");
            srv.runCommand("tp @p 4 -60 0 0 0");
            srv.runCommand("execute as @p run hackerworld sit -1.3");
            srv.runCommand("tp @p 0 -60 -4 0 0");
            ctx.waitTicks(15);
            ctx.takeScreenshot("sit_calibration");

            // glitches in the sky
            srv.runCommand("tp @p 0 -60 0 0 -25");
            srv.runCommand("execute as @p run hackerworld glitch");
            srv.runCommand("execute as @p run hackerworld glitch");
            ctx.waitTicks(12);
            ctx.takeScreenshot("glitch_sky");

            // finale
            srv.runCommand("execute as @p run hackerworld finale");
            ctx.waitTicks(50);
            ctx.takeScreenshot("finale_a");
            ctx.waitTicks(70);
            ctx.takeScreenshot("finale_b");
            ctx.waitTicks(50);
            ctx.takeScreenshot("finale_c");
            ctx.waitTicks(40);
            ctx.takeScreenshot("death");
            try {
                ctx.clickScreenButton("deathScreen.respawn");
            } catch (Throwable t) {
                System.out.println("HACKW-TEST respawn click failed: " + t);
                srv.runCommand("execute as @p run hackerworld void");
            }
            ctx.waitTicks(80);
            ctx.takeScreenshot("void");
            System.out.println("HACKW-TEST DONE");
        }
    }
}
