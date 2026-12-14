package com.hackw;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** The opening cutscene: a hacker in a dark room walks to his computer and starts "hacking" the world. */
final class Intro {
    static final Map<UUID, Intro> active = new HashMap<>();
    static final int END = 430;

    final ServerPlayer p;
    final ServerLevel level;
    final int ox, oy, oz;
    int t = 0;
    Zombie hacker;
    ArmorStand seat, cam;
    UUID screenId;
    final List<String> lines = new ArrayList<>();
    final Random r = new Random();
    boolean wasInvulnerable;
    net.minecraft.world.level.GameType oldMode;
    double ex, ey, ez;
    float eyaw, epitch;
    float camYaw, camPitch;

    Intro(ServerPlayer p) {
        this.p = p;
        this.level = p.level();
        BlockPos b = p.blockPosition();
        this.ox = b.getX() - 5;
        this.oz = b.getZ() - 6;
        this.oy = level.getMaxY() - 32;
        this.ex = p.getX();
        this.ey = p.getY();
        this.ez = p.getZ();
        this.eyaw = p.getYRot();
        this.epitch = p.getXRot();
    }

    static boolean busy(ServerPlayer p) { return active.containsKey(p.getUUID()); }

    static void start(ServerPlayer p) {
        if (busy(p)) return;
        State.introDone.add(p.getUUID());
        State.save();
        Intro in = new Intro(p);
        active.put(p.getUUID(), in);
        in.setup();
    }

    BlockPos bp(int x, int y, int z) { return new BlockPos(ox + x, oy + y, oz + z); }
    double wx(double x) { return ox + x; }
    double wy(double y) { return oy + y; }
    double wz(double z) { return oz + z; }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    level.setBlock(bp(x, y, z), s, 2);
    }

    void light(int x, int y, int z, int lvl) {
        level.setBlock(bp(x, y, z), Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, lvl), 2);
    }

    void setup() {
        BlockState wall = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        // room shell and corridor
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
        // chair
        level.setBlock(bp(5, 1, 4), Blocks.POLISHED_BLACKSTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH), 2);
        // server racks on the east wall (decor)
        fill(9, 1, 1, 9, 3, 2, Blocks.BLACK_CONCRETE.defaultBlockState());
        fill(9, 2, 4, 9, 3, 6, Blocks.BLACK_CONCRETE.defaultBlockState());
        level.setBlock(bp(9, 2, 1), Blocks.LIME_STAINED_GLASS.defaultBlockState(), 2);
        level.setBlock(bp(9, 3, 2), Blocks.LIME_STAINED_GLASS.defaultBlockState(), 2);
        level.setBlock(bp(9, 2, 5), Blocks.LIME_STAINED_GLASS.defaultBlockState(), 2);
        // dim light
        light(5, 4, 5, 9);
        light(5, 3, 4, 10);
        light(5, 3, 10, 7);
        light(7, 3, 6, 9);
        light(2, 3, 5, 7);

        // monitor screen
        screenId = Sym.screen(level, wx(5.5), wy(3.0), wz(2.02), 0f, screenText(), 0.55f);

        // hacker
        hacker = EntityType.ZOMBIE.create(level, EntitySpawnReason.EVENT);
        hacker.snapTo(wx(5.5), wy(1.0), wz(12.5), 180f, 0f);
        hacker.setNoAi(true);
        hacker.setNoGravity(true);
        hacker.setSilent(true);
        hacker.setInvulnerable(true);
        hacker.setPersistenceRequired();
        hacker.setCanPickUpLoot(false);
        equip(hacker);
        level.addFreshEntity(hacker);

        // seat (invisible armor stand he will ride) and camera
        seat = new ArmorStand(level, wx(5.5), wy(0.85) - 1.975, wz(4.5));
        seat.setInvisible(true);
        seat.setNoGravity(true);
        seat.setSilent(true);
        seat.setInvulnerable(true);
        level.addFreshEntity(seat);

        cam = new ArmorStand(level, wx(8.6), wy(3.3) - 1.7075, wz(6.9));
        cam.setInvisible(true);
        cam.setNoGravity(true);
        cam.setSilent(true);
        cam.setInvulnerable(true);
        camYaw = 150f;
        camPitch = 10f;
        cam.snapTo(wx(8.6), wy(3.3) - 1.7075, wz(6.9), camYaw, camPitch);
        level.addFreshEntity(cam);

        wasInvulnerable = p.isInvulnerable();
        p.setInvulnerable(true);
        oldMode = p.gameMode.getGameModeForPlayer();
        p.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
        Util.sound(level, wx(5), wy(2), wz(5), SoundEvents.AMBIENT_CAVE, 1.0f, 0.6f);
    }

    static void equip(Zombie z) {
        int[] cols = {0x0c0c0c, 0x0c0c0c, 0x0c0c0c};
        EquipmentSlot[] slots = {EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        net.minecraft.world.item.Item[] items = {Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS};
        for (int i = 0; i < 3; i++) {
            ItemStack s = new ItemStack(items[i]);
            s.set(DataComponents.DYED_COLOR, new DyedItemColor(cols[i]));
            z.setItemSlot(slots[i], s);
            z.setDropChance(slots[i], 0f);
        }
        z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(HackerWorld.MASK));
        z.setDropChance(EquipmentSlot.HEAD, 0f);
    }

    String screenText() {
        while (lines.size() < 9) lines.add("");
        return String.join("\n", lines.subList(lines.size() - 9, lines.size()));
    }

    void pushLine() {
        String l;
        int k = r.nextInt(8);
        if (k == 0) l = "[+] injecting payload 0x" + Integer.toHexString(r.nextInt(0xFFFFFF));
        else if (k == 1) l = "root@world:~# ./exploit --chunk " + r.nextInt(999);
        else if (k == 2) l = "[ OK ] bypass seed_guard";
        else if (k == 3) l = "scanning ports... " + r.nextInt(65535);
        else if (k == 4) l = "dump 0x" + Integer.toHexString(r.nextInt(0xFFFFFF)) + " " + Sym.rnd(10);
        else l = Sym.rnd(24);
        lines.add(l);
    }

    boolean finished() { return t > END; }

    void tick() {
        t++;
        if (t == 4 || t == 12) p.setCamera(cam);
        if (p.isRemoved() || p.hasDisconnected()) { cleanup(); return; }

        // walk in
        if (t <= 80) {
            double z = 12.5 - t * 0.085;
            hacker.setPos(wx(5.5), wy(1.0), wz(z));
            hacker.setYRot(180f);
            hacker.setYHeadRot(180f);
            hacker.setYBodyRot(180f);
        } else if (t == 92) {
            hacker.setPos(wx(5.5), wy(0.85), wz(4.5));
            hacker.startRiding(seat, true, false);
            hacker.setAggressive(true);
            Util.sound(level, wx(5.5), wy(1), wz(4.5), SoundEvents.NOTE_BLOCK_BIT, 1f, 0.5f);
        }
        if (t > 92 && t < 330) {
            hacker.setYRot(180f);
            hacker.setYHeadRot(180f + (float) Math.sin(t * 0.13) * 6f);
            hacker.setYBodyRot(180f);
        }
        // turn toward the camera at the end
        if (t >= 335) {
            float target = Util.yawTo(wx(8.6) - hacker.getX(), wz(6.9) - hacker.getZ());
            float y = Util.lerpAngle(hacker.getYRot(), target, 0.12f);
            hacker.setYRot(y);
            hacker.setYBodyRot(y);
            hacker.setYHeadRot(y);
            if (t == 335) hacker.setAggressive(false);
        }
        hacker.clearFire();

        // screen
        if (t > 92 && t < 330 && t % 3 == 0) {
            pushLine();
            Sym.setText(level, screenId, screenText(), "#00ff41");
            if (t % 6 == 0) Util.sound(level, wx(5.5), wy(2.2), wz(3), SoundEvents.NOTE_BLOCK_PLING, 0.15f, 1.6f + r.nextFloat() * 0.4f);
        }
        if (t == 330) {
            Sym.setText(level, screenId, "\n\n   ACCESS GRANTED\n\n   LOADING WORLD...\n\n   ██████████ 100%", "#00ff41");
            Util.sound(level, wx(5.5), wy(2), wz(3), SoundEvents.BEACON_DEACTIVATE, 1f, 0.5f);
        }
        if (t == 350) Util.say(p, "???", "Добро пожаловать в мой мир.");
        if (t == 392) {
            Util.say(p, "???", "Он тебя уже ждёт.");
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false, false));
        }

        // camera: smooth look at hacker (walk) / screen+hacker (typing) / face (end)
        double tx, ty, tz;
        if (t < 92) { tx = hacker.getX(); ty = hacker.getY() + 1.4; tz = hacker.getZ(); }
        else if (t < 335) { tx = wx(5.5); ty = wy(2.7); tz = wz(3.0); }
        else { tx = hacker.getX(); ty = hacker.getY() + 1.6; tz = hacker.getZ(); }
        double cx = wx(8.6) + Math.sin(t * 0.021) * 0.12, cy = wy(3.3), cz = wz(6.9);
        float wantYaw = Util.yawTo(tx - cx, tz - cz);
        float wantPitch = Util.pitchTo(tx - cx, ty - cy, tz - cz);
        camYaw = Util.lerpAngle(camYaw, wantYaw, t < 30 ? 0.25f : 0.08f);
        camPitch = camPitch + (wantPitch - camPitch) * (t < 30 ? 0.25f : 0.08f);
        cam.snapTo(cx, cy - 1.7075, cz, camYaw, camPitch);
        cam.setYHeadRot(camYaw);

        if (t > END) cleanup();
    }

    void cleanup() {
        active.remove(p.getUUID());
        try { p.setCamera(p); } catch (Exception ignored) {}
        if (!p.isRemoved() && !p.hasDisconnected()) {
            p.teleportTo(level, ex, ey, ez, java.util.Set.of(), eyaw, epitch, true);
            p.resetFallDistance();
            p.setDeltaMovement(Vec3.ZERO);
            if (oldMode != null) p.setGameMode(oldMode);
        }
        p.setInvulnerable(wasInvulnerable);
        Sym.remove(level, screenId);
        if (hacker != null) hacker.discard();
        if (seat != null) seat.discard();
        if (cam != null) cam.discard();
        BlockState air = Blocks.AIR.defaultBlockState();
        fill(0, 0, 0, 10, 5, 8, air);
        fill(4, 0, 8, 7, 4, 13, air);
        Glitch.started(p);
    }

    static void tickAll(MinecraftServer server) {
        for (Intro in : new ArrayList<>(active.values())) in.tick();
    }

    static void abortAll() {
        for (Intro in : new ArrayList<>(active.values())) in.cleanup();
    }
}
