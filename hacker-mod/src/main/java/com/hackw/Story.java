package com.hackw;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** The story after the collapse: the hacker's house, the neighbor, the quest, the creature, laoa292's world. */
final class Story {
    static final Map<UUID, Story> active = new HashMap<>();
    static final Map<UUID, Integer> pendingBegin = new HashMap<>();
    static final Random R = new Random();
    static final int END = 99;
    static final String HACKER_SKIN = "hackerworld:entity/hacker";
    static final String CAT_SKIN = "hackerworld:entity/neighbor";
    static final String STEVE_SKIN = "minecraft:entity/player/wide/steve";

    interface Step { boolean tick(); }

    final ServerPlayer p;
    final ServerLevel lv;
    final MinecraftServer server;
    int stage;
    int tickN = 0;
    final ArrayDeque<Step> q = new ArrayDeque<>();
    Npc hacker, neighbor, laoa;
    UUID marker;
    double mx, my, mz;
    boolean oldInv;
    GameType oldMode;
    boolean rodBroken, hit, worldPicked, pcOpened;
    int ambushStart;
    double sx, sy, sz;
    final List<UUID> syms = new ArrayList<>();
    final List<String> symText = new ArrayList<>();

    Story(ServerPlayer p, ServerLevel lv, int stage) {
        this.p = p; this.lv = lv; this.server = lv.getServer(); this.stage = stage;
    }

    // ---------------------------------------------------------------- entry points

    static boolean busy(ServerPlayer p) { return active.containsKey(p.getUUID()); }

    static void begin(ServerPlayer p, int stage) {
        MinecraftServer server = p.level().getServer();
        ServerLevel lv = server.getLevel(HackerWorld.VOID);
        if (lv == null) { HackerWorld.LOG.warn("void dimension missing, story cannot start"); return; }
        Story old = active.remove(p.getUUID());
        boolean fresh = old == null;
        if (old != null) old.dispose(false);
        House.ensure(lv);
        Story s = new Story(p, lv, stage);
        if (!fresh) { s.oldInv = old.oldInv; s.oldMode = old.oldMode; }
        else { s.oldInv = p.isInvulnerable(); s.oldMode = p.gameMode.getGameModeForPlayer(); }
        p.setInvulnerable(true);
        p.setGameMode(GameType.SURVIVAL);
        active.put(p.getUUID(), s);
        s.startStage(stage);
    }

    static void scheduleBegin(ServerPlayer p, int atTick) { pendingBegin.put(p.getUUID(), atTick); }

    static void tickAll(MinecraftServer server) {
        int now = server.getTickCount();
        if (!pendingBegin.isEmpty()) {
            for (Iterator<Map.Entry<UUID, Integer>> it = pendingBegin.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, Integer> e = it.next();
                if (now < e.getValue()) continue;
                it.remove();
                ServerPlayer pl = server.getPlayerList().getPlayer(e.getKey());
                if (pl != null && State.collapsed && State.story < END) begin(pl, Math.max(1, State.story));
            }
        }
        for (Story s : new ArrayList<>(active.values())) s.tick();
    }

    static void abortAll() {
        for (Story s : new ArrayList<>(active.values())) s.dispose(true);
        active.clear();
    }

    // ---------------------------------------------------------------- engine

    void tick() {
        tickN++;
        if (stage == 7 && tickN % 100 == 0) HackerWorld.LOG.info("HACKW story7 t=" + tickN + " laoa=" + (laoa == null ? "null" : laoa.x() + "," + laoa.y() + "," + laoa.z()) + " q=" + q.size() + " player=" + p.getX() + "," + p.getY() + "," + p.getZ());
        if (p.isRemoved() || server.getPlayerList().getPlayer(p.getUUID()) == null) { dispose(true); active.remove(p.getUUID()); return; }
        if (tickN % 20 == 0) {
            p.getFoodData().setFoodLevel(20);
            p.setHealth(p.getMaxHealth());
            if (p.onGround() && p.getY() > lv.getMinY() + 10) { sx = p.getX(); sy = p.getY(); sz = p.getZ(); }
            if (stage == 2 && !rodBroken) p.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 60, 0, false, false, false));
            else if (p.hasEffect(MobEffects.MINING_FATIGUE)) p.removeEffect(MobEffects.MINING_FATIGUE);
            if (stage == 7 && laoa != null && !near(laoa, 9) && tickN % 60 == 0) Util.actionbar2(p, "Иди за laoa292!");
            if (marker != null) {
                lv.sendParticles(ParticleTypes.END_ROD, mx, my - 0.8, mz, 6, 0.3, 0.6, 0.3, 0.02);
                double d = Math.sqrt(sq(p.getX() - mx) + sq(p.getZ() - mz));
                Util.actionbar2(p, "Цель: " + (int) d + " м");
            }
        }
        if (p.getY() < Math.min(House.HY, House.LY) - 40 && sy != 0)
            p.teleportTo(lv, sx, sy, sz, Set.of(), p.getYRot(), p.getXRot(), true);
        for (int guard = 0; guard < 50 && !q.isEmpty(); guard++) {
            Step s = q.poll();
            if (!s.tick()) { q.addFirst(s); break; }
        }
    }

    static double sq(double v) { return v * v; }

    void dispose(boolean restore) {
        for (Npc n : new Npc[]{hacker, neighbor, laoa}) if (n != null) n.remove();
        hacker = neighbor = laoa = null;
        clearMarker();
        for (UUID id : syms) Sym.remove(lv, id);
        syms.clear();
        if (restore) {
            p.removeEffect(MobEffects.MINING_FATIGUE);
            p.setInvulnerable(oldInv);
            if (oldMode != null) p.setGameMode(oldMode);
        }
        try { net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, new CutscenePayload(false)); } catch (Exception ignored) {}
    }

    void then(Runnable r) { q.add(() -> { r.run(); return true; }); }

    void pause(int n) { q.add(new Step() { int c = n; public boolean tick() { return --c <= 0; } }); }

    void until(BooleanSupplier c) { q.add(c::getAsBoolean); }

    void loop(int n, IntConsumer body) {
        q.add(new Step() { int i = 0; public boolean tick() { body.accept(i++); return i >= n; } });
    }

    void walk(java.util.function.Supplier<Npc> n, double x, double y, double z, double speed) {
        q.add(() -> n.get().step(x, y, z, speed));
    }

    /** replaces the rest of the queue by the steps built in body, then keeps the old ones after them */
    void inject(Runnable body) {
        ArrayDeque<Step> old = new ArrayDeque<>(q);
        q.clear();
        body.run();
        q.addAll(old);
    }

    void line(String who, String text, int pause) {
        then(() -> Util.say(p, who, text));
        pause(pause);
    }

    boolean near(Npc n, double d) {
        return n != null && n.get() != null && sq(p.getX() - n.x()) + sq(p.getZ() - n.z()) + sq(p.getY() - n.y()) < d * d;
    }

    boolean playerIn(double x1, double z1, double x2, double z2) {
        return p.getX() >= x1 && p.getX() <= x2 && p.getZ() >= z1 && p.getZ() <= z2;
    }

    void blind(int ticks) { p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, ticks, 0, false, false, false)); }

    void tp(double x, double y, double z, float yaw, float pitch) { p.teleportTo(lv, x, y, z, Set.of(), yaw, pitch, true); }

    boolean has(Item it) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(it)) return true;
        return false;
    }

    static ItemStack rodItem() {
        ItemStack s = new ItemStack(Items.BREEZE_ROD);
        s.set(DataComponents.CUSTOM_NAME, Component.literal("Железная палка"));
        return s;
    }

    static ItemStack driveItem() {
        ItemStack s = new ItemStack(Items.AMETHYST_SHARD);
        s.set(DataComponents.CUSTOM_NAME, Component.literal("Флешка"));
        return s;
    }

    void setMarker(double x, double y, double z, String text) {
        clearMarker();
        mx = x; my = y; mz = z;
        marker = Sym.spawn(lv, x, y, z, "▼\n" + text, 1.4f, 0, "#ff4040");
    }

    void clearMarker() {
        if (marker != null) { Sym.remove(lv, marker); marker = null; }
    }

    void stage(int n) {
        stage = n;
        State.story = n;
        State.save();
    }

    // positions
    static double hx(double x) { return House.wx(x); }
    static double hz(double z) { return House.wz(z); }
    static final double FLOOR = House.HY + 1.0;

    // ---------------------------------------------------------------- stages

    void startStage(int n) {
        if (n >= 2) then(() -> {
            if (n == 2) tp(hx(26.5), FLOOR, hz(8.0), 0f, 0f);
            else if (n == 3) tp(hx(24.5), FLOOR, hz(8.0), 0f, 0f);
            else if (n == 4) tp(hx(32 + 5.5), FLOOR, hz(8.0), 180f, 0f);
            if (n >= 3 && n < 5 && !has(Items.BREEZE_ROD)) p.getInventory().add(rodItem());
            if (n == 4 && !has(Items.AMETHYST_SHARD)) p.getInventory().add(driveItem());
        });
        switch (n) {
            case 1 -> scene1();
            case 2 -> scene2();
            case 3 -> scene3();
            case 4 -> scene4();
            case 5 -> scene5();
            case 6 -> scene6();
            case 7 -> scene7();
            default -> scene1();
        }
    }

    /** wake up in the cage, the hacker, the neighbor drops from the ceiling */
    void scene1() {
        then(() -> {
            stage(1);
            House.setDoor(lv, true);
            House.closeHatch(lv);
            tp(hx(5.5), FLOOR, hz(4.0), 0f, 5f);
            blind(100);
            Util.title(p, "...", 10, 40, 30);
        });
        pause(110);
        then(() -> hacker = Npc.spawn(lv, HACKER_SKIN, null, hx(5.5), FLOOR, hz(12.5), 180f));
        pause(5);
        walk(() -> hacker, hx(5.5), FLOOR, hz(7.4), 0.1);
        line("Хакер", "Мир удалён.", 60);
        line("Хакер", "Ты будешь тут.", 70);
        then(() -> hacker.faceTo(hx(5.5), hz(13)));
        walk(() -> hacker, hx(5.5), FLOOR, hz(12.8), 0.1);
        then(() -> { hacker.remove(); hacker = null; });
        pause(50);
        then(() -> {
            House.openHatch(lv);
            Util.sound(lv, hx(5), FLOOR + 5, hz(4), SoundEvents.IRON_TRAPDOOR_OPEN, 1.5f, 0.6f);
            neighbor = Npc.spawn(lv, CAT_SKIN, "Сосед", hx(5.5), House.HY + 9.0, hz(4.5), 180f);
        });
        q.add(new Step() {
            double y = House.HY + 9.0, v = 0;
            public boolean tick() {
                v += 0.05; y -= v;
                if (y <= FLOOR) {
                    neighbor.setPos(hx(5.5), FLOOR, hz(4.5));
                    Util.sound(lv, hx(5.5), FLOOR, hz(4.5), SoundEvents.PLAYER_BIG_FALL, 1f, 1f);
                    return true;
                }
                neighbor.setPos(hx(5.5), y, hz(4.5));
                return false;
            }
        });
        pause(30);
        then(() -> neighbor.faceTo(p.getX(), p.getZ()));
        line("Сосед", "Привет! Я твой сосед.", 70);
        line("Сосед", "Я тут уже давно... очень давно.", 80);
        line("Сосед", "У меня есть план, как отсюда сбежать.", 80);
        line("Сосед", "Смотри: тебе нужно найти предмет, которым можно ударить хакера.", 90);
        line("Сосед", "Тогда он упадёт, и мы заберём флешку от его компьютера. Она у него в кармане.", 100);
        line("Сосед", "Я тут много чего знаю. Ладно, давай ищи.", 70);
        walk(() -> neighbor, hx(5.5), FLOOR, hz(4.9), 0.08);
        then(() -> { neighbor.pose(Pose.SWIMMING); neighbor.setPos(hx(5.5), FLOOR + 0.55, hz(4.9)); neighbor.face(0f); });
        pause(100);
        then(() -> hacker = Npc.spawn(lv, HACKER_SKIN, null, hx(5.5), FLOOR, hz(12.5), 180f));
        walk(() -> hacker, hx(5.5), FLOOR, hz(7.4), 0.1);
        then(() -> { House.setDoor(lv, false); Util.sound(lv, hx(5.5), FLOOR, hz(6.5), SoundEvents.IRON_DOOR_OPEN, 1.5f, 0.7f); });
        line("Хакер", "Проходите в столовую.", 50);
        then(() -> { neighbor.pose(Pose.STANDING); neighbor.setPos(hx(5.5), FLOOR, hz(4.9)); });
        walk(() -> hacker, hx(3.5), FLOOR, hz(8.0), 0.1);
        walk(() -> neighbor, hx(5.5), FLOOR, hz(8.0), 0.12);
        walk(() -> neighbor, hx(5.5), FLOOR, hz(12.0), 0.12);
        then(() -> { hacker.remove(); hacker = null; });
        walk(() -> neighbor, hx(26.5), FLOOR, hz(12.0), 0.12);
        walk(() -> neighbor, hx(26.5), FLOOR, hz(7.5), 0.12);
        walk(() -> neighbor, hx(27.5), FLOOR, hz(7.0), 0.12);
        then(() -> neighbor.faceTo(hx(24), hz(7)));
        line("Сосед", "Вот мы и пришли. Давай ищи.", 20);
        then(this::scene2);
    }

    /** find the iron rod, break it for 30 seconds */
    void scene2() {
        then(() -> {
            stage(2);
            rodBroken = false;
            House.setDoor(lv, false);
            if (neighbor == null) neighbor = Npc.spawn(lv, CAT_SKIN, "Сосед", hx(27.5), FLOOR, hz(7.0), 90f);
            else neighbor.setPos(hx(27.5), FLOOR, hz(7.0));
            lv.setBlock(House.ROD, net.minecraft.world.level.block.Blocks.IRON_BARS.defaultBlockState(), 2);
            setMarker(hx(29.5), FLOOR + 2.2, hz(5.5), "железная палка");
            Util.say(p, "Сосед", "Палка где-то здесь. Ломай её — это долго, секунд тридцать.");
        });
        until(() -> rodBroken);
        then(() -> {
            clearMarker();
            Util.sound(lv, hx(29.5), FLOOR + 1, hz(5.5), SoundEvents.ANVIL_LAND, 1f, 1.4f);
            ItemEntity it = new ItemEntity(lv, hx(29.5), FLOOR + 0.4, hz(5.5), rodItem());
            lv.addFreshEntity(it);
            Util.say(p, "Сосед", "Выпала! Подбери и покажи мне.");
        });
        until(() -> has(Items.BREEZE_ROD) && near(neighbor, 4.5));
        then(() -> { neighbor.faceTo(p.getX(), p.getZ()); Util.say(p, "Сосед", "Молодец, что нашёл! Пойдём в клетку, сделаем наш план."); });
        pause(80);
        then(this::scene3);
    }

    /** the ambush at the cage */
    void scene3() {
        then(() -> {
            stage(3);
            hit = false;
            if (neighbor == null) neighbor = Npc.spawn(lv, CAT_SKIN, "Сосед", hx(5.5), FLOOR, hz(11.0), 180f);
            if (!has(Items.BREEZE_ROD)) p.getInventory().add(rodItem());
            setMarker(hx(5.5), FLOOR + 2.4, hz(4.5), "клетка");
        });
        walk(() -> neighbor, hx(5.5), FLOOR, hz(12.0), 0.13);
        walk(() -> neighbor, hx(5.5), FLOOR, hz(8.5), 0.13);
        walk(() -> neighbor, hx(4.8), FLOOR, hz(4.5), 0.13);
        then(() -> neighbor.faceTo(hx(5.5), hz(8)));
        ambush();
    }

    void ambush() {
        until(() -> playerIn(hx(4.0), hz(3.0), hx(7.0), hz(6.0)));
        then(() -> {
            clearMarker();
            hit = false;
            hacker = Npc.spawn(lv, HACKER_SKIN, null, hx(5.5), FLOOR, hz(12.5), 180f);
        });
        walk(() -> hacker, hx(5.5), FLOOR, hz(7.3), 0.12);
        then(() -> {
            Util.say(p, "Хакер", "Хватит гулять. Сидите тихо.");
            Util.actionbar2(p, "Ударь хакера палкой! Быстро!");
            ambushStart = tickN;
        });
        until(() -> hit || tickN - ambushStart > 160);
        then(() -> {
            if (hit) {
                inject(() -> {
                    then(this::fallHacker);
                    pause(40);
                    then(() -> Util.say(p, "Сосед", "Получилось! Бери флешку и бегом в его комнату!"));
                    then(() -> setMarker(hx(37.5), FLOOR + 2.6, hz(4.0), "компьютер"));
                    then(this::scene4);
                });
            } else {
                inject(() -> {
                    then(() -> { House.setDoor(lv, true); Util.sound(lv, hx(5.5), FLOOR, hz(6.5), SoundEvents.IRON_DOOR_CLOSE, 1.5f, 0.7f); });
                    line("Хакер", "Вот и умница.", 50);
                    then(() -> hacker.faceTo(hx(5.5), hz(13)));
                    walk(() -> hacker, hx(5.5), FLOOR, hz(12.8), 0.12);
                    then(() -> { hacker.remove(); hacker = null; });
                    line("Сосед", "Не успели... Подождём, он откроет снова. В следующий раз бей сразу!", 120);
                    then(() -> { House.setDoor(lv, false); });
                    ambush();
                });
            }
        });
    }

    void fallHacker() {
        if (hacker == null) return;
        hacker.pose(Pose.SWIMMING);
        hacker.setPos(hacker.x(), FLOOR + 0.3, hacker.z());
        Util.sound(lv, hacker.x(), FLOOR, hacker.z(), SoundEvents.PLAYER_BIG_FALL, 1f, 0.8f);
        lv.sendParticles(ParticleTypes.CRIT, hacker.x(), FLOOR + 1, hacker.z(), 25, 0.4, 0.5, 0.4, 0.2);
        lv.addFreshEntity(new ItemEntity(lv, hacker.x() + 0.6, FLOOR + 0.5, hacker.z() - 0.6, driveItem()));
    }

    /** the computer: recycle bin, any world */
    void scene4() {
        then(() -> {
            stage(4);
            worldPicked = false;
            pcOpened = false;
        });
        until(() -> worldPicked);
        then(() -> {
            clearMarker();
            if (hacker != null) hacker.remove();
            hacker = Npc.spawn(lv, HACKER_SKIN, null, hx(32 + 5.5), FLOOR, hz(12.0), 180f);
        });
        walk(() -> hacker, hx(32 + 5.5), FLOOR, hz(7.0), 0.16);
        then(() -> hacker.faceTo(p.getX(), p.getZ()));
        line("Хакер", "Хороший план!", 45);
        line("Хакер", "Спасибо, что помог. Дальше я сам.", 40);
        then(() -> {
            for (int i = 0; i < 6; i++)
                lv.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 1, p.getZ(), 60, 2.5, 1.5, 2.5, 0.02);
            Util.sound(lv, p.getX(), p.getY(), p.getZ(), SoundEvents.GENERIC_EXPLODE, 0.7f, 0.6f);
            blind(80);
        });
        pause(40);
        then(this::scene5);
    }

    void openPc() {
        if (stage != 4) { Util.say(p, "ПК", "Компьютер не отвечает."); return; }
        if (!has(Items.AMETHYST_SHARD)) { Util.say(p, "ПК", "Доступ закрыт. Нужна флешка."); return; }
        pcOpened = true;
        Sym.setText(lv, House.screenId, "\n  C:\\ХАКЕР\\\n\n  [Файлы]\n  [Корзина]\n  [Миры]", "#00ff41");
        Util.sound(lv, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_PLING, 1f, 1.8f);
        p.sendSystemMessage(Component.literal("Флешка подключена.").withStyle(ChatFormatting.GREEN));
        p.sendSystemMessage(link("[ Открыть корзину ]", "hackerworld story pc bin"));
    }

    void pcBin() {
        if (stage != 4 || !pcOpened) return;
        Sym.setText(lv, House.screenId, "\n  КОРЗИНА\n\n  мир_0417 (удалён)\n  мир_0933 (удалён)\n  мир_старый (удалён)", "#00ff41");
        p.sendSystemMessage(Component.literal("В корзине найдены удалённые миры:").withStyle(ChatFormatting.GREEN));
        p.sendSystemMessage(link("[ мир_0417 ]", "hackerworld story pc world 1"));
        p.sendSystemMessage(link("[ мир_0933 ]", "hackerworld story pc world 2"));
        p.sendSystemMessage(link("[ мир_старый ]", "hackerworld story pc world 3"));
    }

    void pcWorld() {
        if (stage != 4 || !pcOpened || worldPicked) return;
        Sym.setText(lv, House.screenId, "\n\n  ВОССТАНОВЛЕНИЕ МИРА...\n  ██████████ 100%", "#00ff41");
        worldPicked = true;
    }

    static Component link(String text, String cmd) {
        return Component.literal(text).withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
            .withClickEvent(new ClickEvent.RunCommand(cmd)));
    }

    /** the creature of code in the void */
    void scene5() {
        then(() -> {
            stage(5);
            if (neighbor != null) { neighbor.remove(); neighbor = null; }
            if (hacker != null) { hacker.remove(); hacker = null; }
            House.buildArena(lv);
            tp(House.CX + 0.5, House.CY, House.CZ + 0.5, 0f, -5f);
            blind(50);
            p.removeEffect(MobEffects.BLINDNESS);
            blind(40);
            double cx = House.CX + 0.5, cy = House.CY + 4.5, cz = House.CZ + 12.5;
            int n = 90;
            for (int i = 0; i < n; i++) {
                double yy = 1 - 2.0 * (i + 0.5) / n, rr = Math.sqrt(1 - yy * yy), th = Math.PI * (1 + Math.sqrt(5)) * i;
                String ch = Sym.rnd(1);
                UUID id = Sym.spawn(lv, cx + Math.cos(th) * rr * 4.4, cy + yy * 4.4, cz + Math.sin(th) * rr * 4.4, ch, 1.9f, 0, "#00ff41");
                syms.add(id); symText.add(ch);
            }
            for (int s = -1; s <= 1; s += 2) {
                UUID id = Sym.spawn(lv, cx + s * 1.4, cy + 0.8, cz - 4.7, "◉", 4.0f, 0, "#00ff41");
                syms.add(id); symText.add("◉");
            }
            Util.sound(lv, cx, cy, cz, SoundEvents.AMBIENT_CAVE, 1f, 0.5f);
        });
        pause(80);
        line("???", "Ты попал в мир, где никого и никогда не было.", 90);
        line("???", "Молодец. Ты первый.", 70);
        line("???", "Сейчас я расскажу тебе правду...", 60);
        loop(90, i -> {
            if (i % 2 == 0) {
                for (int k = 0; k < 18; k++) {
                    int j = R.nextInt(syms.size());
                    String t = i % 6 == 0 ? Sym.rnd(1) : symText.get(j);
                    symText.set(j, t);
                    Sym.setText(lv, syms.get(j), t, R.nextInt(3) == 0 ? "#00ff41" : "#ff1010");
                }
                Util.sound(lv, House.CX, House.CY + 4, House.CZ + 12, SoundEvents.NOTE_BLOCK_BIT, 0.7f, 0.3f + R.nextFloat() * 1.5f);
            }
            if (i == 20) Util.actionbar(p, "ERROR ERROR ERROR");
        });
        loop(40, i -> {
            for (int k = 0; k < 3 && !syms.isEmpty(); k++) {
                int j = R.nextInt(syms.size());
                Sym.remove(lv, syms.remove(j));
                symText.remove(j);
            }
            if (i % 5 == 0) Util.sound(lv, House.CX, House.CY + 4, House.CZ + 12, SoundEvents.GLASS_BREAK, 0.8f, 0.5f);
        });
        then(() -> {
            for (UUID id : syms) Sym.remove(lv, id);
            syms.clear(); symText.clear();
            blind(80);
        });
        pause(60);
        then(this::scene6);
    }

    /** back in the hacker's room; the neighbor takes our hand and they press "new world" together */
    void scene6() {
        then(() -> {
            stage(6);
            double rx = hx(32 + 5.5);
            tp(rx, FLOOR, hz(6.6), 180f, 5f);
            blind(60);
            hacker = Npc.spawn(lv, HACKER_SKIN, null, hx(32 + 3.2), FLOOR, hz(5.2), 150f);
            neighbor = Npc.spawn(lv, CAT_SKIN, "Сосед", hx(32 + 8.0), FLOOR, hz(6.8), 90f);
            Sym.setText(lv, House.screenId, "\n\n  МИР УДАЛЁН\n\n  > _", "#ff2020");
        });
        pause(70);
        then(() -> hacker.faceTo(p.getX(), p.getZ()));
        line("Хакер", "Понравилась?", 80);
        then(() -> { neighbor.faceTo(p.getX(), p.getZ()); });
        walk(() -> neighbor, hx(32 + 6.6), FLOOR, hz(6.6), 0.12);
        then(() -> {
            Util.say(p, "Сосед", "Держись за меня! Быстрее!");
            lv.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 1.2, p.getZ(), 10, 0.3, 0.3, 0.3, 0.1);
        });
        pause(25);
        loop(35, i -> {
            double tx = hx(32 + 5.5), tz = hz(4.7);
            double nx = p.getX() + (tx - p.getX()) * 0.18, nz = p.getZ() + (tz - p.getZ()) * 0.18;
            tp(nx, FLOOR, nz, 180f, 10f);
            neighbor.setPos(nx + 0.9, FLOOR, nz + 0.1);
            neighbor.face(180f);
        });
        then(() -> {
            hacker.faceTo(p.getX(), p.getZ());
            Util.say(p, "Хакер", "Стойте!");
            Sym.setText(lv, House.screenId, "\n\n  НОВЫЙ МИР\n\n  [ СОЗДАТЬ ]", "#00ff41");
            lv.sendParticles(ParticleTypes.CRIT, hx(32 + 5.5), FLOOR + 2.4, hz(3.0), 30, 0.4, 0.3, 0.2, 0.2);
            Util.sound(lv, hx(32 + 5.5), FLOOR + 2, hz(3), SoundEvents.NOTE_BLOCK_PLING, 1f, 2f);
        });
        pause(30);
        then(() -> blind(60));
        pause(30);
        then(this::scene7);
    }

    /** laoa292 chops wood and mines the diamond; the end */
    void scene7() {
        then(() -> {
            stage(7);
            House.buildLaoa(lv);
            if (hacker != null) { hacker.remove(); hacker = null; }
            tp(House.LX - 3.5, House.LY + 1.0, House.LZ + 2.5, -60f, 5f);
            blind(50);
            if (neighbor == null) neighbor = Npc.spawn(lv, CAT_SKIN, "Сосед", House.LX - 2.5, House.LY + 1.0, House.LZ + 3.0, 0f);
            else neighbor.setPos(House.LX - 2.5, House.LY + 1.0, House.LZ + 3.0);
            laoa = Npc.spawn(lv, STEVE_SKIN, "laoa292", House.LX - 1.5, House.LY + 1.0, House.LZ - 1.5, 0f);
            Sym.cmd(lv, "time set day");
        });
        pause(70);
        then(() -> { neighbor.faceTo(p.getX(), p.getZ()); });
        line("Сосед", "Мы в другом мире. Видишь игрока? Это laoa292.", 90);
        line("Сосед", "Хакер допустил ошибку: он удалил защиту своего мира — алмаз.", 100);
        line("Сосед", "Если этот игрок добудет алмаз, хакер и весь его мир исчезнут. И всё будет хорошо.", 110);
        line("Сосед", "Просто ждём и идём за ним.", 40);
        then(() -> neighbor.setPos(House.LX - 2.5, House.LY + 1.0, House.LZ + 3.0));
        // laoa chops the first tree
        walk(() -> laoa, House.LX - 5.5, House.LY + 1.0, House.LZ - 2.8, 0.09);
        then(() -> laoa.face(Util.yawTo(-0.5, -1.2)));
        until(() -> near(laoa, 16));
        loop(80, i -> { if (i % 10 == 0) { laoa.swing(); Util.sound(lv, House.LX - 6, House.LY + 2, House.LZ - 4, SoundEvents.WOOD_HIT, 1f, 1f); } });
        then(() -> {
            lv.destroyBlock(new BlockPos(House.LX - 6, House.LY + 1, House.LZ - 4), false);
            lv.destroyBlock(new BlockPos(House.LX - 6, House.LY + 2, House.LZ - 4), false);
        });
        pause(30);
        // walk to the mine
        walk(() -> laoa, House.LX + 3.5, House.LY + 1.0, House.LZ + 0.5, 0.09);
        until(() -> near(laoa, 9));
        walk(() -> laoa, House.LX + 7.5, House.LY + 1.0, House.LZ + 0.5, 0.09);
        for (int i = 0; i <= 5; i++) {
            final int k = i;
            until(() -> near(laoa, 10));
            walk(() -> laoa, House.LX + 8.5 + k, House.LY - k, House.LZ + 0.5, 0.07);
        }
        then(() -> laoa.face(-90f));
        until(() -> near(laoa, 9));
        loop(110, i -> { if (i % 11 == 0) { laoa.swing(); Util.sound(lv, House.LX + 14, House.LY - 4, House.LZ, SoundEvents.STONE_HIT, 1f, 1f); } });
        then(() -> {
            lv.destroyBlock(new BlockPos(House.LX + 14, House.LY - 5, House.LZ), false);
            for (int i = 0; i < 7; i++) {
                double a = i * 0.9;
                Sym.spawn(lv, House.LX + 13.4, House.LY - 3.5 + (i % 3) * 0.8, House.LZ + 0.5 + Math.sin(a) * 0.4,
                    Sym.rnd(7) + "\n" + Sym.rnd(7) + "\n" + Sym.rnd(7), 1.6f, 45, "#00ff41");
            }
            lv.sendParticles(ParticleTypes.PORTAL, House.LX + 13.5, House.LY - 4, House.LZ + 0.5, 80, 0.6, 0.8, 0.6, 0.6);
            Util.sound(lv, House.LX + 13, House.LY - 4, House.LZ, SoundEvents.ENDER_DRAGON_GROWL, 1f, 0.6f);
        });
        pause(55);
        walk(() -> neighbor, House.LX + 12.5, House.LY - 4, House.LZ + 0.5, 0.12);
        then(() -> neighbor.face(-90f));
        line("Сосед", "Молодец.", 50);
        then(() -> Util.say(p, "laoa292", "Вы кто?"));
        then(() -> laoa.faceTo(neighbor.x(), neighbor.z()));
        pause(60);
        line("Сосед", "Уже не важно.", 50);
        then(() -> {
            lv.sendParticles(ParticleTypes.LARGE_SMOKE, neighbor.x(), neighbor.y() + 1, neighbor.z(), 60, 0.3, 0.8, 0.3, 0.05);
            Util.sound(lv, neighbor.x(), neighbor.y(), neighbor.z(), SoundEvents.GLASS_BREAK, 1f, 0.5f);
            neighbor.remove(); neighbor = null;
            Util.title(p, "КОНЕЦ", 10, 70, 20);
            blind(120);
        });
        pause(90);
        then(this::finish);
    }

    void finish() {
        stage(END);
        State.collapsed = false;
        State.save();
        Story me = active.remove(p.getUUID());
        dispose(true);
        p.kill(lv);
    }

    // ---------------------------------------------------------------- events from the game

    static boolean mayBreak(net.minecraft.world.entity.player.Player pl, BlockPos pos) {
        Story s = active.get(pl.getUUID());
        return s != null && s.stage == 2 && !s.rodBroken && pos.equals(House.ROD);
    }

    static void onBroken(net.minecraft.world.entity.player.Player pl, BlockPos pos) {
        Story s = active.get(pl.getUUID());
        if (s != null && s.stage == 2 && pos.equals(House.ROD)) s.rodBroken = true;
    }

    static boolean isPc(BlockPos pos) {
        return pos.getX() >= House.HX + 35 && pos.getX() <= House.HX + 39 && pos.getY() >= House.HY + 1 && pos.getY() <= House.HY + 3
            && pos.getZ() >= House.HZ + 1 && pos.getZ() <= House.HZ + 3;
    }

    static InteractionResult onUse(net.minecraft.world.entity.player.Player pl, BlockPos pos) {
        Story s = active.get(pl.getUUID());
        if (s != null && isPc(pos)) { s.openPc(); return InteractionResult.SUCCESS; }
        return InteractionResult.PASS;
    }

    /** returns true when the hit was a story hit */
    static boolean onAttack(net.minecraft.world.entity.player.Player pl, Entity target) {
        Story s = active.get(pl.getUUID());
        if (s == null || s.stage != 3 || s.hacker == null || s.hit) return false;
        if (!target.getUUID().equals(s.hacker.id)) return false;
        if (!pl.getMainHandItem().is(Items.BREEZE_ROD)) { Util.say(s.p, "Сосед", "Бей палкой, держи её в руке!"); return false; }
        s.hit = true;
        return true;
    }

    static Story of(ServerPlayer p) { return active.get(p.getUUID()); }
}
