package com.actest;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Modules2 {
    private Modules2() {}
    static Vec3 closest(AABB b, Vec3 v) {
        return new Vec3(Math.max(b.minX, Math.min(v.x, b.maxX)), Math.max(b.minY, Math.min(v.y, b.maxY)), Math.max(b.minZ, Math.min(v.z, b.maxZ)));
    }
}
