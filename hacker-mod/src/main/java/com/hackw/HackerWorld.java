package com.hackw;

import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

public class HackerWorld implements ModInitializer {
    public static final String ID = "hackerworld";
    public static final Logger LOG = LoggerFactory.getLogger(ID);
    public static Item MASK;
    public static final ResourceKey<Level> VOID = ResourceKey.create(Registries.DIMENSION, id("void"));
    static final Map<UUID, Integer> pendingJoin = new HashMap<>();

    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(ID, path); }

    @Override
    public void onInitialize() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id("hacker_mask"));
        ResourceKey<EquipmentAsset> assetKey = ResourceKey.create(EquipmentAssets.ROOT_ID, id("hacker_mask"));
        MASK = Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key)
            .component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD).setAsset(assetKey).build())));

        PayloadTypeRegistry.playS2C().register(CutscenePayload.TYPE, CutscenePayload.CODEC);
        ServerLifecycleEvents.SERVER_STARTED.register(State::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            Intro.abortAll();
            Story.abortAll();
            Npc.clearAll(server);
            Sym.clearAll(server);
            State.save();
        });
        ServerEntityEvents.ENTITY_LOAD.register((e, level) -> { Sym.onLoad(e); Npc.onLoad(e); });

        // the story rooms are untouchable (except the iron rod at the right moment)
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) ->
            !House.inZone(level, pos) || Story.mayBreak(player, pos));
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (House.inZone(level, pos)) Story.onBroken(player, pos);
        });
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, level, hand, pos, dir) ->
            House.inZone(level, pos) && !Story.mayBreak(player, pos) ? InteractionResult.FAIL : InteractionResult.PASS);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            BlockPos pos = hit.getBlockPos();
            if (!House.inZone(level, pos) && !House.inZone(level, pos.relative(hit.getDirection()))) return InteractionResult.PASS;
            if (level.isClientSide()) return InteractionResult.PASS;
            if (Story.isPc(pos)) return hand == InteractionHand.MAIN_HAND ? Story.onUse(player, pos) : InteractionResult.SUCCESS;
            net.minecraft.world.item.ItemStack st = player.getItemInHand(hand);
            if (st.getItem() instanceof net.minecraft.world.item.BlockItem || st.getItem() instanceof net.minecraft.world.item.BucketItem
                || st.getItem() instanceof net.minecraft.world.item.FlintAndSteelItem) return InteractionResult.FAIL;
            return InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            if (!target.getTags().contains("hw_npc")) return InteractionResult.PASS;
            if (!level.isClientSide()) Story.onAttack(player, target);
            return InteractionResult.FAIL;
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
            pendingJoin.put(handler.getPlayer().getUUID(), server.getTickCount() + 70));

        ServerPlayerEvents.AFTER_RESPAWN.register((oldP, newP, alive) -> {
            if (State.collapsed) VoidWorld.queue(newP);
        });

        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp
                && state.is(BlockTags.DIAMOND_ORES)
                && sl.dimension() == Level.OVERWORLD
                && !State.collapsed && !Finale.busy(sp) && !Intro.busy(sp)) {
                Finale.start(sp);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(HackerWorld::tick);

        CommandRegistrationCallback.EVENT.register((d, access, env) -> d.register(Commands.literal("hackerworld")
            .then(Commands.literal("intro").executes(c -> { Intro.start(me(c)); return 1; }))
            .then(Commands.literal("glitch").executes(c -> { Glitch.burst(me(c), 1f, true); return 1; }))
            .then(Commands.literal("ore").executes(c -> {
                ServerPlayer p = me(c);
                return Glitch.vanishOre(p.level(), p.blockPosition(), 18, 3000) ? 1 : 0;
            }))
            .then(Commands.literal("finale").executes(c -> { Finale.start(me(c)); return 1; }))
            .then(Commands.literal("void").executes(c -> { State.collapsed = true; VoidWorld.sendTo(me(c)); return 1; }))
            .then(Commands.literal("sit").then(Commands.argument("dy", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(-3f, 3f)).executes(c -> {
                sitDummy(me(c), com.mojang.brigadier.arguments.FloatArgumentType.getFloat(c, "dy"));
                return 1;
            })))
            .then(Commands.literal("story")
                .then(Commands.literal("begin").then(Commands.argument("n", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 7)).executes(c -> {
                    State.collapsed = true;
                    Story.begin(me(c), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "n"));
                    return 1;
                })))
                .then(Commands.literal("do").then(Commands.argument("a", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(c -> {
                    Story s = Story.of(me(c));
                    if (s == null) return 0;
                    switch (com.mojang.brigadier.arguments.StringArgumentType.getString(c, "a")) {
                        case "rodbreak" -> s.rodBroken = true;
                        case "hit" -> s.hit = true;
                        case "pc" -> s.openPc();
                        case "bin" -> s.pcBin();
                        case "world" -> s.pcWorld();
                        default -> { return 0; }
                    }
                    return 1;
                })))
                .then(Commands.literal("pc")
                    .then(Commands.literal("bin").executes(c -> { Story s = Story.of(me(c)); if (s != null) s.pcBin(); return 1; }))
                    .then(Commands.literal("world").then(Commands.argument("i", com.mojang.brigadier.arguments.IntegerArgumentType.integer()).executes(c -> {
                        Story s = Story.of(me(c)); if (s != null) s.pcWorld(); return 1;
                    })))))
            .then(Commands.literal("dummy").executes(c -> { dummy(me(c)); return 1; }))
            .then(Commands.literal("reset").executes(c -> {
                State.reset();
                ServerPlayer p = me(c);
                if (VoidWorld.in(p)) {
                    ServerLevel ow = p.level().getServer().overworld();
                    p.teleportTo(ow, 0.5, ow.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 0, 0) + 1.0, 0.5, Set.of(), 0f, 0f, true);
                }
                p.sendSystemMessage(Component.literal("Hacker World: состояние сброшено (разрушенные блоки не вернутся)."));
                return 1;
            }))));
    }

    static ServerPlayer me(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return c.getSource().getPlayerOrException();
    }

    static String uuidNbt(UUID u) {
        long m = u.getMostSignificantBits(), l = u.getLeastSignificantBits();
        return "[I;" + (int) (m >> 32) + "," + (int) m + "," + (int) (l >> 32) + "," + (int) l + "]";
    }

    /** summons the hacker: a mannequin (player model) with our own skin */
    static UUID summonHacker(ServerLevel lv, double x, double y, double z, float yaw) {
        return Npc.spawn(lv, "hackerworld:entity/hacker", null, x, y, z, yaw).id;
    }

    static Entity find(ServerLevel lv, UUID id) {
        List<? extends Entity> l = lv.getEntities(EntityTypeTest.forClass(Entity.class), e -> e.getUUID().equals(id));
        return l.isEmpty() ? null : l.get(0);
    }

    /** debug: a hacker sitting on an invisible armor stand 6 blocks south of the player; dy = stand height above the floor */
    static void sitDummy(ServerPlayer p, float dy) {
        ServerLevel lv = p.level();
        double x = p.getX(), y = p.getY(), z = p.getZ() + 6;
        lv.setBlock(net.minecraft.core.BlockPos.containing(x, y, z), net.minecraft.world.level.block.Blocks.STONE_SLAB.defaultBlockState(), 2);
        net.minecraft.world.entity.decoration.ArmorStand st = new net.minecraft.world.entity.decoration.ArmorStand(lv, x, y + dy, z);
        st.setInvisible(true);
        st.setNoGravity(true);
        st.snapTo(x, y + dy, z, -90f, 0f);
        lv.addFreshEntity(st);
        UUID id = summonHacker(lv, x, y, z, -90f);
        Entity h = find(lv, id);
        if (h != null) h.startRiding(st, true, false);
    }

    /** debug: spawn a standing hacker in front of the player */
    static void dummy(ServerPlayer p) {
        double a = Math.toRadians(p.getYRot());
        summonHacker(p.level(), p.getX() - Math.sin(a) * 2.5, p.getY(), p.getZ() + Math.cos(a) * 2.5, p.getYRot() + 180f);
    }

    static void tick(MinecraftServer server) {
        int now = server.getTickCount();
        if (!pendingJoin.isEmpty()) {
            for (Iterator<Map.Entry<UUID, Integer>> it = pendingJoin.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, Integer> e = it.next();
                if (now < e.getValue()) continue;
                it.remove();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p == null) continue;
                if (State.collapsed) {
                    if (!VoidWorld.in(p)) VoidWorld.queue(p);
                    else if (!Story.busy(p) && State.story < Story.END) Story.scheduleBegin(p, now + 20);
                }
                else if (!State.introDone.contains(p.getUUID())) Intro.start(p);
            }
        }
        Intro.tickAll(server);
        Finale.tickAll(server);
        Glitch.tick(server);
        VoidWorld.tick(server);
        Sym.tick(server);
        Story.tickAll(server);
    }
}
