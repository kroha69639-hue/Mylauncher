package com.dulik;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Winter: реалистичный снегопад, тонкий слой снега на блоках, сундуки как подарки, мечи как новогодние леденцы.
 * Снег — только на клиенте (частицы и слой снега толщиной 1, он без коллизии, сервер о нём не знает).
 * Подарки и леденцы — встроенный ресурспак «dulik:winter», который включается вместе с модулем (игра перезагрузит ресурсы).
 */
final class Winter extends Module {
    final Setting density = add(Setting.num("Snowfall", 1, 30, 10, 1));
    final Setting radius = add(Setting.num("Radius", 8, 28, 18, 1));
    final Setting wind = add(Setting.num("Wind", 0, 1, 0.3, 0.05));
    final Setting layer = add(Setting.bool("Snow on blocks", true));
    final Setting clear = add(Setting.num("Clear zone", 2, 8, 4, 1));
    final Setting gifts = add(Setting.bool("Gifts & candy canes", true));

    private final Set<BlockPos> placed = new HashSet<>();
    private ClientLevel lastLevel; private boolean packOn, startupChecked; private long clock;

    Winter() { super("Winter", "Visuals", "Snowfall, snow on blocks, chests as gifts, swords as candy canes"); }

    // ---------------------------------------------------------------- ресурспак
    private static String packId(PackRepository repo) {
        for (String id : repo.getAvailableIds()) { String l = id.toLowerCase(); if (l.contains("dulik") && l.contains("winter")) return id; }
        return null;
    }
    private static void setPack(Minecraft mc, boolean on) {
        PackRepository repo = mc.getResourcePackRepository(); String id = packId(repo);
        if (id == null) { Config.say("ресурспак Winter не найден (подарки и леденцы не включатся)"); return; }
        List<String> sel = new ArrayList<>(repo.getSelectedIds());
        boolean has = sel.contains(id);
        if (on == has) return;
        if (on) sel.add(id); else sel.remove(id);
        repo.setSelected(sel);
        mc.options.updateResourcePacks(repo);   // сохранит настройки и перезагрузит ресурсы, если список изменился
    }
    static boolean packSelected(Minecraft mc) { PackRepository r = mc.getResourcePackRepository(); String id = packId(r); return id != null && r.getSelectedIds().contains(id); }

    @Override protected void onEnable(Minecraft mc) { if (gifts.b()) { setPack(mc, true); packOn = true; } }
    @Override protected void onDisable(Minecraft mc) { revert(mc); if (packOn) { setPack(mc, false); packOn = false; } }

    /** Если в прошлый раз игру закрыли с включённой зимой — на старте пак выключаем, модуль ведь выключен. */
    static void startupCleanup(Minecraft mc) {
        try { Winter w = ModuleManager.get(Winter.class); if (w != null && !w.on && packSelected(mc)) setPack(mc, false); } catch (Throwable ignored) {}
    }

    // ---------------------------------------------------------------- снег
    private void revert(Minecraft mc) {
        ClientLevel lv = mc.level;
        if (lv != null) for (BlockPos p : placed) if (lv.getBlockState(p).is(Blocks.SNOW)) lv.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
        placed.clear();
    }

    @Override public void tick(Minecraft mc) {
        clock++;
        ClientLevel lv = mc.level; if (lv == null || mc.player == null) return;
        if (lv != lastLevel) { placed.clear(); lastLevel = lv; }
        if (!startupChecked) startupChecked = true;
        // переключили «Gifts & candy canes» при включённом модуле
        if (gifts.b() != packOn && clock % 20 == 0) { setPack(mc, gifts.b()); packOn = gifts.b(); }

        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ(); int R = (int) radius.d();
        // снегопад
        double w = wind.d() * 0.04, base = Math.sin(clock * 0.01) * 0.5 + 0.5;
        int n = (int) density.d();
        for (int i = 0; i < n; i++) {
            double x = px + (Util.RND.nextDouble() * 2 - 1) * R, z = pz + (Util.RND.nextDouble() * 2 - 1) * R, y = py + 6 + Util.RND.nextDouble() * 8;
            if (!lv.canSeeSky(BlockPos.containing(x, y, z))) continue;
            lv.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, w * (0.6 + base * 0.8) + (Util.RND.nextDouble() - 0.5) * 0.01, -0.04 - Util.RND.nextDouble() * 0.04, (Util.RND.nextDouble() - 0.5) * 0.02);
        }
        if (!layer.b()) { if (!placed.isEmpty()) revert(mc); return; }
        // слой снега на поверхностях: берём случайные столбцы, ставим слой 1 толщиной 2/16 (без коллизии)
        double minD = clear.d(), maxD = R + 4;
        int budget = 3; if (placed.size() > 500) budget = 0;
        for (int i = 0; i < 10 && budget > 0; i++) {
            int x = (int) Math.floor(px + (Util.RND.nextDouble() * 2 - 1) * R), z = (int) Math.floor(pz + (Util.RND.nextDouble() * 2 - 1) * R);
            double dd = Math.hypot(x + 0.5 - px, z + 0.5 - pz); if (dd < minD) continue;
            BlockPos top = lv.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
            if (placed.contains(top) || !lv.getBlockState(top).isAir()) continue;
            BlockPos below = top.below(); BlockState b = lv.getBlockState(below);
            if (b.is(BlockTags.LEAVES) || !b.isFaceSturdy(lv, below, Direction.UP) || !b.getFluidState().isEmpty() || b.is(Blocks.SNOW) || b.is(Blocks.ICE)) continue;
            if (!lv.canSeeSky(top)) continue;
            lv.setBlock(top, Blocks.SNOW.defaultBlockState(), 2 | 16 | 32); placed.add(top.immutable()); budget--;
        }
        // убираем слой рядом с игроком (там можно ставить блоки) и вдали от него
        if (clock % 6 == 0) {
            List<BlockPos> drop = new ArrayList<>();
            for (BlockPos p : placed) { double d = Math.hypot(p.getX() + 0.5 - px, p.getZ() + 0.5 - pz); if (d < minD - 0.5 || d > maxD + 6 || !lv.getBlockState(p).is(Blocks.SNOW)) drop.add(p); }
            int lim = 5; for (BlockPos p : drop) { if (lim-- <= 0) break; if (lv.getBlockState(p).is(Blocks.SNOW)) lv.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16 | 32); placed.remove(p); }
        }
    }
}
