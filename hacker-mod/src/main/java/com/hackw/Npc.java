package com.hackw;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.entity.EntityTypeTest;

import java.util.*;

/** A scripted character: a mannequin (player model) with its own skin. */
final class Npc {
    static final Set<UUID> live = new HashSet<>();

    final ServerLevel lv;
    final UUID id;
    Entity e;

    private Npc(ServerLevel lv, UUID id) { this.lv = lv; this.id = id; }

    static Npc spawn(ServerLevel lv, String texture, String name, double x, double y, double z, float yaw) {
        UUID id = UUID.randomUUID();
        live.add(id);
        String nm = name == null ? "" : ",CustomName:{text:\"" + Sym.esc(name) + "\"},CustomNameVisible:1b";
        Sym.cmd(lv, String.format(Locale.ROOT,
            "summon minecraft:mannequin %.3f %.3f %.3f {UUID:%s,Tags:[\"hw_npc\"],NoGravity:1b,Silent:1b,Invulnerable:1b,PersistenceRequired:1b,"
                + "Rotation:[%.1ff,0.0f],immovable:1b,hide_description:1b%s,profile:{texture:\"%s\",model:\"wide\"}}",
            x, y, z, uuid(id), yaw, nm, texture));
        Npc n = new Npc(lv, id);
        n.get();
        return n;
    }

    static String uuid(UUID u) {
        long m = u.getMostSignificantBits(), l = u.getLeastSignificantBits();
        return "[I;" + (int) (m >> 32) + "," + (int) m + "," + (int) (l >> 32) + "," + (int) l + "]";
    }

    Entity get() {
        if (e == null || e.isRemoved()) {
            List<? extends Entity> l = lv.getEntities(EntityTypeTest.forClass(Entity.class), x -> x.getUUID().equals(id));
            e = l.isEmpty() ? null : l.get(0);
        }
        return e;
    }

    double x() { Entity q = get(); return q == null ? 0 : q.getX(); }
    double y() { Entity q = get(); return q == null ? 0 : q.getY(); }
    double z() { Entity q = get(); return q == null ? 0 : q.getZ(); }

    void setPos(double x, double y, double z) {
        Entity q = get();
        if (q != null) q.setPos(x, y, z);
    }

    void face(float yaw) {
        Entity q = get();
        if (q == null) return;
        q.setYRot(yaw);
        q.setYHeadRot(yaw);
        q.setYBodyRot(yaw);
    }

    void faceTo(double tx, double tz) {
        Entity q = get();
        if (q != null) face(Util.yawTo(tx - q.getX(), tz - q.getZ()));
    }

    /** one walking step toward the target; true when arrived */
    boolean step(double tx, double ty, double tz, double speed) {
        Entity q = get();
        if (q == null) return true;
        double dx = tx - q.getX(), dz = tz - q.getZ();
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d <= speed) {
            q.setPos(tx, ty, tz);
            return true;
        }
        q.setPos(q.getX() + dx / d * speed, ty, q.getZ() + dz / d * speed);
        face(Util.yawTo(dx, dz));
        return false;
    }

    void pose(Pose p) {
        Entity q = get();
        if (q != null) q.setPose(p);
    }

    void swing() {
        Entity q = get();
        if (q instanceof LivingEntity le) le.swing(InteractionHand.MAIN_HAND);
    }

    void ride(Entity vehicle) {
        Entity q = get();
        if (q != null) q.startRiding(vehicle, true, false);
    }

    void remove() {
        Entity q = get();
        if (q != null) q.discard();
        live.remove(id);
    }

    static void onLoad(Entity e) {
        if (e.getTags().contains("hw_npc") && !live.contains(e.getUUID())) e.discard();
    }

    static void clearAll(net.minecraft.server.MinecraftServer s) {
        for (ServerLevel lv : s.getAllLevels())
            lv.getEntities(EntityTypeTest.forClass(Entity.class), x -> x.getTags().contains("hw_npc")).forEach(Entity::discard);
        live.clear();
    }
}
