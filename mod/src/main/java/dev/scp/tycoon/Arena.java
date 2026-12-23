package dev.scp.tycoon;

import dev.scp.tycoon.entity.ScpEntity;
import dev.scp.tycoon.entity.StaffEntity;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/** Бой двух SCP на арене. Проигравший не гибнет: «выведен из строя» и возвращается в камеру. */
public final class Arena {
    private static final List<Arena> ACTIVE = new ArrayList<>();
    private final UUID owner; private final int cellA, cellB; private UUID a, b;
    private int state, timer;
    private final List<UUID> escorts = new ArrayList<>();

    private Arena(UUID owner, int cellA, int cellB) { this.owner = owner; this.cellA = cellA; this.cellB = cellB; }

    public static void clear() { ACTIVE.clear(); }
    public static boolean busy(int cell) { for (Arena a : ACTIVE) if (a.cellA == cell || a.cellB == cell) return true; return false; }

    public static void start(ServerWorld w, FoundationData d, UUID owner, int ca, int cb) {
        if (busy(ca) || busy(cb) || Experiment.running(ca) || Experiment.running(cb)) { d.log("Бой отменён: камера занята."); return; }
        ScpEntity ea = find(w, d, ca), eb = find(w, d, cb);
        if (ea == null || eb == null) { d.log("Бой отменён: бойцы недоступны."); return; }
        Arena ar = new Arena(owner, ca, cb); ar.a = ea.getUuid(); ar.b = eb.getUuid(); ACTIVE.add(ar);
    }

    private static ScpEntity find(ServerWorld w, FoundationData d, int cell) {
        for (ScpEntity e : w.getEntitiesByClass(ScpEntity.class, WorldOps.baseBox(d), s -> s.getCellIndex() == cell && s.getState() == ScpEntity.CONTAINED)) return e;
        return null;
    }

    public static void tickAll(MinecraftServer server) {
        if (ACTIVE.isEmpty()) return;
        ServerWorld w = server.getOverworld();
        for (Iterator<Arena> it = ACTIVE.iterator(); it.hasNext(); ) {
            Arena ar = it.next(); boolean done;
            try { done = ar.tick(server, w); } catch (Exception ex) { ex.printStackTrace(); done = true; }
            if (done) it.remove();
        }
    }

    private ScpEntity get(ServerWorld w, UUID id) { Entity e = id == null ? null : w.getEntity(id); return e instanceof ScpEntity s && s.isAlive() ? s : null; }
    private void say(ServerWorld w, String s) { for (ServerPlayerEntity p : w.getPlayers()) p.sendMessage(Text.literal(s), false); }

    private boolean tick(MinecraftServer server, ServerWorld w) {
        FoundationState st = FoundationState.get(server);
        FoundationData d = st.of(owner);
        ScpEntity ea = get(w, a), eb = get(w, b);
        if (ea == null || eb == null) { if (ea != null) ea.recontain(); if (eb != null) eb.recontain(); return true; }
        Vec3d c = Structures.arenaCenter(Structures.under(WorldOps.baseOrigin(d)));
        timer++;
        if (state == 0) { // церемония: титры, обратный отсчёт, конвой охраны, камера
            ServerPlayerEntity pl = server.getPlayerManager().getPlayer(owner);
            if (timer == 1) {
                say(w, "§6Арена: " + ea.getCustomName().getString() + " против " + eb.getCustomName().getString() + "!");
                if (pl != null) {
                    Cutscene.title(pl, "АРЕНА", ea.getCustomName().getString() + "  vs  " + eb.getCustomName().getString());
                    if (d.cutscenes) {
                        Vec3d[] path = new Vec3d[9]; for (int i = 0; i < 9; i++) { double t = i * Math.PI / 4; path[i] = new Vec3d(c.x + Math.cos(t) * 15, c.y + 8, c.z + Math.sin(t) * 15); }
                        Cutscene.start(pl, path, new Vec3d[]{c.add(0, 1.2, 0)}, 700);
                    }
                }
            }
            if (timer == 20) { // конвой: по два охранника у каждого входа
                for (int i = 0; i < 4; i++) { StaffEntity g = WorldOps.spawnNpc(w, d, owner, StaffEntity.GUARD, new Vec3d(c.x + (i < 2 ? -8 : 8), c.y, c.z + (i % 2 == 0 ? -3 : 3)), true, null); if (g != null) escorts.add(g.getUuid()); }
            }
            if (timer == 50) {
                ea.refreshPositionAndAngles(c.x - 5, c.y, c.z, -90f, 0); eb.refreshPositionAndAngles(c.x + 5, c.y, c.z, 90f, 0);
                w.spawnParticles(ParticleTypes.PORTAL, c.x - 5, c.y + 1, c.z, 30, 0.5, 1, 0.5, 0.2); w.spawnParticles(ParticleTypes.PORTAL, c.x + 5, c.y + 1, c.z, 30, 0.5, 1, 0.5, 0.2);
            }
            if (pl != null && (timer == 80 || timer == 100 || timer == 120)) { Cutscene.title(pl, String.valueOf(3 - (timer - 80) / 20), "Охрана покидает арену"); w.playSound(null, BlockPos.ofFloored(c), SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.BLOCKS, 1f, 1f); }
            if (timer == 140) {
                for (UUID id : escorts) { Entity g = w.getEntity(id); if (g != null) { w.spawnParticles(ParticleTypes.POOF, g.getX(), g.getY() + 1, g.getZ(), 8, 0.3, 0.5, 0.3, 0.02); g.discard(); } }
                escorts.clear();
                ea.setState(ScpEntity.ARENA); eb.setState(ScpEntity.ARENA); ea.setTarget(eb); eb.setTarget(ea);
                if (pl != null) Cutscene.title(pl, "БОЙ!", "");
                w.playSound(null, BlockPos.ofFloored(c), SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 1.5f, 0.8f);
                state = 1; timer = 0;
            }
            return false;
        }
        if (timer % 20 == 0) { ea.setTarget(eb); eb.setTarget(ea); w.spawnParticles(ParticleTypes.CRIT, c.x, c.y + 1, c.z, 6, 4, 0.5, 4, 0.1); }
        boolean aOut = ea.getState() != ScpEntity.ARENA, bOut = eb.getState() != ScpEntity.ARENA;
        if (aOut || bOut || timer > 1400) {
            int winner = aOut && bOut ? -1 : aOut ? 1 : bOut ? 0 : -1;
            int ca = ea.getCode(), cb = eb.getCode();
            ea.setHealth(ea.getMaxHealth()); eb.setHealth(eb.getMaxHealth()); ea.recontain(); eb.recontain();
            d.fightResult(ca, cb, winner);
            say(w, winner < 0 ? "§eБой окончен вничью." : "§aПобедитель боя: " + (winner == 0 ? ea : eb).getCustomName().getString());
            ServerPlayerEntity pw = server.getPlayerManager().getPlayer(owner);
            if (pw != null) Cutscene.title(pw, winner < 0 ? "НИЧЬЯ" : "ПОБЕДА", winner < 0 ? "" : (winner == 0 ? ea : eb).getCustomName().getString());
            st.markDirty(); WorldOps.push(server, owner);
            return true;
        }
        return false;
    }
}
