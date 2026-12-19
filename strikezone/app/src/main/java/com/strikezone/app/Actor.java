package com.strikezone.app;

/** Игрок или бот. */
final class Actor {
    boolean player; int team; String name;
    float x, y, z, yaw, pitch, vy, vx, vz; boolean ground = true;
    float hp = 100, armor = 0; boolean alive = true;
    final int[] wep = {-1, Weapons.P9, Weapons.KNIFE};   // слоты: основное, пистолет, нож
    final int[] mag = new int[Weapons.COUNT], res = new int[Weapons.COUNT];
    final int[] skin = new int[Weapons.COUNT];
    int cur = 1;
    float cd, reloadT, switchT, walk, deadT, flash, spd;
    boolean reloading, scoped;
    int kills, deaths, money = 800, assists;
    // ИИ
    float think, react, strafeT, strafeDir = 1, stuckT, lastX, lastZ, repathT, seenT, burstT, skill = 0.5f, lookT;
    int[] path; int pi; Actor target; boolean hasLast; float lastSeenX, lastSeenZ; boolean sees;
    float goalX, goalZ; float holdT;

    int curW() { int w = wep[cur]; return w < 0 ? wep[1] : w; }
    float eyeY() { return y + 1.6f; }

    void giveWeapon(int w) {
        int slot = Weapons.SLOT[w]; wep[slot] = w;
        mag[w] = Weapons.MAG[w]; res[w] = Weapons.RES[w];
        cur = slot; reloading = false; reloadT = 0; switchT = 0.5f; cd = 0.2f;
    }
    void resetLoadout() {
        wep[0] = -1; wep[1] = Weapons.P9; wep[2] = Weapons.KNIFE; armor = 0;
        mag[Weapons.P9] = Weapons.MAG[Weapons.P9]; res[Weapons.P9] = Weapons.RES[Weapons.P9];
        cur = 1; reloading = false; reloadT = 0;
    }
}
