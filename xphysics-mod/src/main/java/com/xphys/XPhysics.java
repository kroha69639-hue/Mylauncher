package com.xphys;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.phys.Vec3;

public class XPhysics implements ModInitializer {
    public static final String ID = "xphysics";

    @Override
    public void onInitialize() {
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (level instanceof ServerLevel sl && !player.isCreative()) {
                Gravity.check(sl, pos, player.position());
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Gravity.tick();
            Tsunami.tickAll();
            Gush.tickAll();
            waves(server);
            SelfTest.tick(server);
        });

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level instanceof ServerLevel sl && player.getItemInHand(hand).is(Items.WATER_BUCKET)) {
                Gush.bucketUsed(sl, hit.getBlockPos(), hit.getBlockPos().relative(hit.getDirection()));
            }
            return InteractionResult.PASS;
        });

        ServerLifecycleEvents.SERVER_STARTED.register(SelfTest::onStarted);

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> {
            dispatcher.register(Commands.literal("xphys")
                .then(Commands.literal("tsunami")
                    .executes(c -> tsunami(c.getSource().getPlayerOrException(), 8))
                    .then(Commands.argument("height", IntegerArgumentType.integer(2, 20))
                        .executes(c -> tsunami(c.getSource().getPlayerOrException(),
                            IntegerArgumentType.getInteger(c, "height"))))));
            dispatcher.register(Commands.literal("xphys")
                .then(Commands.literal("bucket").executes(c -> {
                    Gush.enabled = !Gush.enabled;
                    c.getSource().sendSuccess(() -> Component.literal("XPhysics: сильная вода из ведра " + (Gush.enabled ? "включена" : "выключена")), false);
                    return 1;
                })));
            // проверить, держится ли постройка рядом с точкой (используется автотестом)
            dispatcher.register(Commands.literal("xphys")
                .then(Commands.literal("check")
                    .then(Commands.argument("x", IntegerArgumentType.integer())
                    .then(Commands.argument("y", IntegerArgumentType.integer())
                    .then(Commands.argument("z", IntegerArgumentType.integer())
                        .executes(c -> {
                            Gravity.check(c.getSource().getLevel(), new BlockPos(
                                IntegerArgumentType.getInteger(c, "x"),
                                IntegerArgumentType.getInteger(c, "y"),
                                IntegerArgumentType.getInteger(c, "z")), null);
                            return 1;
                        }))))));
        });
    }

    static int tsunami(ServerPlayer p, int height) {
        ServerLevel level = p.level();
        Direction look = p.getDirection();
        Direction travel = look.getOpposite();
        BlockPos start = p.blockPosition().relative(look, 45);
        Tsunami t = Tsunami.start(level, start, travel, height, 41, 100);
        if (t == null) {
            p.sendSystemMessage(Component.literal("XPhysics: уже идёт слишком много цунами"));
            return 0;
        }
        p.sendSystemMessage(Component.literal("XPhysics: цунами! Высота " + height + ". Беги или прячься выше!"));
        return 1;
    }

    /** Лёгкое покачивание всего, что плавает в воде рядом с игроками. */
    static void waves(net.minecraft.server.MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            long time = level.getGameTime();
            if (time % 4 != 0) continue;
            double t = time * 0.1;
            for (ServerPlayer p : level.players()) {
                var box = p.getBoundingBox().inflate(16);
                for (Entity e : level.getEntitiesOfClass(Entity.class, box, x -> x.isInWater() && !x.isSpectator())) {
                    double wx = Math.sin(t + e.getZ() * 0.35) * 0.012;
                    double wz = Math.cos(t * 0.8 + e.getX() * 0.35) * 0.012;
                    double wy = Math.sin(t * 1.3 + (e.getX() + e.getZ()) * 0.5) * 0.01;
                    Vec3 v = e.getDeltaMovement();
                    e.setDeltaMovement(v.x + wx, v.y + wy, v.z + wz);
                    if (e instanceof ServerPlayer) e.hurtMarked = true;
                }
            }
        }
    }
}
