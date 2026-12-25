package dev.scp.tycoon;

import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import java.util.Comparator;
import java.util.Iterator;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.GameMode;

/** Отложенные задачи (стройка, шлюзы, события) — тикается из серверного тика. */
final class Scheduler {
    private static final class Task { int t; final Runnable r; Task(int t, Runnable r) { this.t = t; this.r = r; } }
    private static final List<Task> TASKS = new ArrayList<>();
    private Scheduler() { }

    public static void after(int ticks, Runnable r) { TASKS.add(new Task(ticks, r)); }

    public static void tick() {
        if (TASKS.isEmpty()) return;
        for (Task t : new ArrayList<>(TASKS)) {
            if (--t.t <= 0) { TASKS.remove(t); try { t.r.run(); } catch (Exception e) { e.printStackTrace(); } }
        }
    }

    public static void clear() { TASKS.clear(); }
}

/**
 * Опыт как катсцена: врач ведёт Класс-D, за ними идёт охранник; двое охранников остаются снаружи кабинета.
 * Внутри — врач, Класс-D и охранник: два шлюза, камера. Класс-D подходит к SCP, врач и охранник наблюдают и записывают.
 */
final class Experiment {
    private static final List<Experiment> ACTIVE = new ArrayList<>();
    private static final String[] NOTES = {"§7Врач делает записи в журнале…", "§7Охранник держит объект на прицеле.", "§7Класс-D приближается к объекту.", "§7Фиксируются реакции SCP."};

    private final UUID owner; private final int cell, code;
    private UUID doctor, subject, g1, g2, g3;
    private final List<UUID> temps = new ArrayList<>();
    private int state, timer;
    private boolean died;

    private Experiment(UUID owner, int cell, int code) { this.owner = owner; this.cell = cell; this.code = code; }

    public static void clear() { ACTIVE.clear(); }

    public static boolean running(int cell) { for (Experiment e : ACTIVE) if (e.cell == cell) return true; return false; }

    public static void start(ServerWorld w, FoundationData d, UUID owner, int cell) {
        if (running(cell) || Arena.busy(cell)) return;
        BlockPos u = WorldOps.under(d);
        int code = d.cells[cell] - 1;
        Vec3d corr = Structures.corridorPos(u, cell, 0);
        List<StaffEntity> sci = w.getEntitiesByClass(StaffEntity.class, WorldOps.baseBox(d), e -> e.getRole() == StaffEntity.SCIENTIST && !e.busy && !e.isTemp() && e.isAlive());
        List<StaffEntity> ds = w.getEntitiesByClass(StaffEntity.class, WorldOps.baseBox(d), e -> e.getRole() == StaffEntity.DCLASS && !e.busy && !e.isTemp() && e.isAlive() && !e.rioter);
        if (sci.isEmpty() || ds.isEmpty()) { d.finishExperiment(code, ThreadLocalRandom.current().nextDouble() < d.mortality(code)); return; }
        sci.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(corr))); ds.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(corr)));
        List<StaffEntity> gs = new ArrayList<>(w.getEntitiesByClass(StaffEntity.class, WorldOps.baseBox(d), e -> e.getRole() == StaffEntity.GUARD && !e.busy && !e.isTemp() && e.isAlive()));
        gs.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(corr)));
        Experiment ex = new Experiment(owner, cell, code);
        StaffEntity doc = sci.get(0), sub = ds.get(0);
        doc.busy = true; sub.busy = true; ex.doctor = doc.getUuid(); ex.subject = sub.getUuid();
        UUID[] gu = new UUID[3];
        for (int i = 0; i < 3; i++) {
            StaffEntity g;
            if (i < gs.size()) g = gs.get(i);
            else { g = WorldOps.spawnNpc(w, d, owner, StaffEntity.GUARD, corr.add(i - 1, 0, 0), true, null); if (g != null) ex.temps.add(g.getUuid()); }
            if (g != null) { g.busy = true; gu[i] = g.getUuid(); }
        }
        ex.g1 = gu[0]; ex.g2 = gu[1]; ex.g3 = gu[2];
        ACTIVE.add(ex);
    }

    public static void tickAll(MinecraftServer server) {
        if (ACTIVE.isEmpty()) return;
        ServerWorld w = server.getOverworld();
        for (Iterator<Experiment> it = ACTIVE.iterator(); it.hasNext(); ) {
            Experiment e = it.next(); boolean done;
            try { done = e.tick(server, w); } catch (Exception ex) { ex.printStackTrace(); done = true; e.release(w); }
            if (done) it.remove();
        }
    }

    private StaffEntity staff(ServerWorld w, UUID id) { Entity e = id == null ? null : w.getEntity(id); return e instanceof StaffEntity s && s.isAlive() ? s : null; }

    private void release(ServerWorld w) {
        for (UUID id : new UUID[]{doctor, subject, g1, g2, g3}) {
            StaffEntity s = staff(w, id); if (s == null) continue;
            s.busy = false; if (temps.contains(id)) s.discard();
        }
    }

    private void door(ServerWorld w, FoundationData d, int which, boolean open) {
        BlockPos u = WorldOps.under(d);
        d.setDoor(cell, which, open); Structures.setAirlock(w, u, cell, which, open);
        w.playSound(null, Structures.panelPos(u, cell), open ? SoundEvents.BLOCK_PISTON_EXTEND : SoundEvents.BLOCK_PISTON_CONTRACT, SoundCategory.BLOCKS, 1f, 0.7f);
    }

    private void go(StaffEntity e, Vec3d p) { if (e != null) e.getNavigation().startMovingTo(p.x, p.y, p.z, 1.0); }
    private void follow(StaffEntity e, StaffEntity t) { if (e != null && t != null) e.getNavigation().startMovingTo(t, 1.0); }
    private void tp(ServerWorld w, StaffEntity e, Vec3d p) {
        if (e == null) return;
        w.spawnParticles(ParticleTypes.POOF, e.getX(), e.getY() + 1, e.getZ(), 5, 0.3, 0.5, 0.3, 0.01);
        e.getNavigation().stop(); e.refreshPositionAndAngles(p.x, p.y, p.z, e.getYaw(), 0);
    }
    private void say(ServerWorld w, String s) { for (ServerPlayerEntity p : w.getPlayers()) p.sendMessage(Text.literal(s), true); }
    private void next() { state++; timer = 0; }

    private boolean tick(MinecraftServer server, ServerWorld w) {
        FoundationState st = FoundationState.get(server);
        FoundationData d = st.of(owner);
        BlockPos u = WorldOps.under(d);
        StaffEntity doc = staff(w, doctor), sub = staff(w, subject), a = staff(w, g1), b = staff(w, g2), c = staff(w, g3);
        ScpEntity scp = null;
        Vec3d cellC = Structures.cellCenter(u, cell);
        for (ScpEntity s : w.getEntitiesByClass(ScpEntity.class, new Box(cellC, cellC).expand(6), x -> x.getCode() == code)) scp = s;
        if (doc == null || scp == null || d.outage > 0 || (sub == null && state < 4) || (scp.getState() != ScpEntity.CONTAINED && state < 5)) {
            door(w, d, 0, false); door(w, d, 1, false);
            if (sub == null && state >= 4 && doc != null && scp != null) { died = true; finish(server, w, d, st); return true; }
            release(w); d.log("Опыт прерван (авария, блэкаут или побег)."); WorldOps.push(server, owner); return true;
        }
        timer++;
        int toward = Structures.entryDir(cell) > 0 ? -1 : 1;  // направление из коридора в кабинет по оси Z
        int dir = Structures.entryDir(cell);
        Vec3d corr = Structures.corridorPos(u, cell, 0), cab = Structures.cabinetPos(u, cell), cham = Structures.chamberPos(u, cell);
        switch (state) {
            case 0 -> { // сбор в коридоре: врач впереди, Класс-D за ним, охранник замыкает; двое охранников у входа
                if (timer % 20 == 1) { go(doc, corr); follow(sub, doc); follow(a, sub); go(b, Structures.corridorPos(u, cell, -1)); go(c, Structures.corridorPos(u, cell, 1)); }
                if (timer == 1) say(w, "§bОпыт: врач ведёт Класс-D к камере " + (cell + 1) + ", охрана сопровождает.");
                boolean near = doc.squaredDistanceTo(corr) < 12;
                if (near || timer > 500) {
                    if (!near) { tp(w, doc, corr); tp(w, sub, corr.add(1, 0, 0)); tp(w, a, corr.add(-1, 0, 0)); tp(w, b, Structures.corridorPos(u, cell, -1)); tp(w, c, Structures.corridorPos(u, cell, 1)); }
                    startCamera(w, d, u, cab, corr, cellC, toward); next();
                }
            }
            case 1 -> { // трио входит в кабинет, двое охранников остаются снаружи
                if (timer % 15 == 1) { go(doc, cab); go(sub, cab.add(1, 0, 0)); go(a, cab.add(-1, 0, 0)); }
                if (b != null) b.getLookControl().lookAt(cab.x, cab.y + 1.5, cab.z);
                if (c != null) c.getLookControl().lookAt(cab.x, cab.y + 1.5, cab.z);
                boolean near = doc.squaredDistanceTo(cab) < 6 && (sub == null || sub.squaredDistanceTo(cab) < 12);
                if (near || timer > 140) { if (!near) { tp(w, doc, cab); tp(w, sub, cab.add(1, 0, 0)); tp(w, a, cab.add(-1, 0, 0)); } next(); }
            }
            case 2 -> { // шлюз 1 → тамбур
                if (timer == 1) { door(w, d, 0, true); say(w, "§eШлюз 1 открыт."); }
                if (timer == 30) { tp(w, doc, cham.add(-1.2, 0, 0)); tp(w, sub, cham); tp(w, a, cham.add(1.2, 0, 0)); }
                if (timer == 45) { door(w, d, 0, false); next(); }
            }
            case 3 -> { // шлюз 2 → камера с SCP
                if (timer == 20) { door(w, d, 1, true); say(w, "§eШлюз 2 открыт. Группа входит к SCP."); }
                if (timer == 45) {
                    tp(w, doc, new Vec3d(cellC.x - 1.3, cellC.y, cellC.z + dir * 1.7)); tp(w, a, new Vec3d(cellC.x + 1.3, cellC.y, cellC.z + dir * 1.7));
                    tp(w, sub, new Vec3d(cellC.x, cellC.y, cellC.z + dir * 1.2));
                }
                if (timer == 65) { door(w, d, 1, false); next(); }
            }
            case 4 -> { // опыт: Класс-D идёт к SCP, врач и охранник наблюдают и записывают
                if (timer == 1) say(w, "§cОпыт начался: " + d.nameOf(code));
                if (timer % 10 == 1 && sub != null && sub.squaredDistanceTo(scp) > 4) sub.getNavigation().startMovingTo(scp, 0.9);
                if (timer % 5 == 0) { doc.getLookControl().lookAt(scp); if (a != null) a.getLookControl().lookAt(scp); scp.getLookControl().lookAt(sub != null ? sub : doc); }
                if (timer % 20 == 0) {
                    doc.swingHand(Hand.MAIN_HAND);
                    w.spawnParticles(ParticleTypes.ENCHANT, doc.getX(), doc.getY() + 1.4, doc.getZ(), 8, 0.4, 0.3, 0.4, 0.5);
                    say(w, NOTES[(timer / 20) % NOTES.length]);
                }
                if (timer % 40 == 0 && a != null) { a.swingHand(Hand.MAIN_HAND); w.playSound(null, a.getBlockPos(), SoundEvents.BLOCK_DISPENSER_FAIL, SoundCategory.NEUTRAL, 0.6f, 1.4f); }
                if (timer == 100 && sub != null) {
                    died = ThreadLocalRandom.current().nextDouble() < d.mortality(code);
                    if (died) { w.spawnParticles(ParticleTypes.CRIT, sub.getX(), sub.getY() + 1, sub.getZ(), 25, 0.4, 0.6, 0.4, 0.3); sub.kill(); say(w, "§4Класс-D не пережил опыт."); }
                    else say(w, "§aСубъект выдержал контакт.");
                }
                if (timer > 150) next();
            }
            case 5 -> { // возвращение
                if (timer == 1) { door(w, d, 1, true); }
                if (timer == 25) { tp(w, doc, cham.add(-1.2, 0, 0)); tp(w, a, cham.add(1.2, 0, 0)); tp(w, sub, cham); }
                if (timer == 45) door(w, d, 1, false);
                if (timer == 60) door(w, d, 0, true);
                if (timer == 85) { tp(w, doc, cab); tp(w, a, cab.add(-1, 0, 0)); tp(w, sub, cab.add(1, 0, 0)); }
                if (timer == 105) { door(w, d, 0, false); finish(server, w, d, st); return true; }
            }
            default -> { return true; }
        }
        return false;
    }

    private void startCamera(ServerWorld w, FoundationData d, BlockPos u, Vec3d cab, Vec3d corr, Vec3d cellC, int toward) {
        if (!d.cutscenes) return;
        ServerPlayerEntity p = w.getServer().getPlayerManager().getPlayer(owner);
        if (p == null) return;
        Vec3d dv = new Vec3d(0, 0, toward);
        Vec3d[] path = {corr.subtract(dv.multiply(1.6)).add(0, 2.0, 0), cab.subtract(dv.multiply(0.8)).add(0, 2.4, 0), cab.add(dv.multiply(1.2)).add(0, 2.3, 0), cab.add(dv.multiply(1.6)).add(1.5, 2.2, 0)};
        Vec3d[] look = {corr.add(dv.multiply(2)).add(0, 1.4, 0), cab.add(0, 1.4, 0), cellC.add(0, 1.3, 0), cellC.add(0, 1.2, 0)};
        Cutscene.start(p, path, look, 430);
    }

    private void finish(MinecraftServer server, ServerWorld w, FoundationData d, FoundationState st) {
        d.finishExperiment(code, died);
        release(w);
        st.markDirty(); WorldOps.push(server, owner);
    }
}

/** Бой двух SCP на арене. Проигравший не гибнет: «выведен из строя» и возвращается в камеру. */
final class Arena {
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

/** Кинематографичная камера: игрок на время сцены становится наблюдателем и летит по маршруту. Shift — пропустить. */
final class Cutscene {
    private static final List<Cutscene> ACTIVE = new ArrayList<>();
    private final UUID id; private final Vec3d[] path; private final Vec3d[] look; private final int ticks;
    private final Vec3d backPos; private final float backYaw, backPitch; private final GameMode backMode; private int t;

    private Cutscene(ServerPlayerEntity p, Vec3d[] path, Vec3d[] look, int ticks) {
        this.id = p.getUuid(); this.path = path; this.look = look; this.ticks = ticks;
        this.backPos = p.getPos(); this.backYaw = p.getYaw(); this.backPitch = p.getPitch(); this.backMode = p.interactionManager.getGameMode();
    }

    public static void clear() { ACTIVE.clear(); }

    /** Прерывает сцену (например, при выходе из мира), чтобы игрок не остался наблюдателем. */
    public static void end(ServerPlayerEntity p) {
        for (Iterator<Cutscene> it = ACTIVE.iterator(); it.hasNext(); ) {
            Cutscene c = it.next();
            if (!c.id.equals(p.getUuid())) continue;
            p.changeGameMode(c.backMode);
            p.teleport(p.getServerWorld(), c.backPos.x, c.backPos.y, c.backPos.z, c.backYaw, c.backPitch);
            it.remove();
        }
    }

    public static boolean active(UUID id) { for (Cutscene c : ACTIVE) if (c.id.equals(id)) return true; return false; }

    /** path — точки камеры, look — точки взгляда (той же длины или одна). */
    public static void start(ServerPlayerEntity p, Vec3d[] path, Vec3d[] look, int ticks) {
        if (active(p.getUuid()) || path.length == 0) return;
        Cutscene c = new Cutscene(p, path, look, ticks);
        ACTIVE.add(c);
        p.changeGameMode(GameMode.SPECTATOR);
        p.sendMessage(Text.literal("§7Катсцена: Shift — пропустить."), true);
    }

    public static void title(ServerPlayerEntity p, String title, String sub) {
        p.networkHandler.sendPacket(new TitleFadeS2CPacket(5, 30, 10));
        p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal(sub)));
        p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal(title)));
    }

    private static Vec3d at(Vec3d[] a, double f) {
        if (a.length == 1) return a[0];
        double x = Math.max(0, Math.min(0.9999, f)) * (a.length - 1); int i = (int) x; double k = x - i; k = k * k * (3 - 2 * k);
        return a[i].lerp(a[i + 1], k);
    }

    public static void tickAll(MinecraftServer server) {
        if (ACTIVE.isEmpty()) return;
        for (Iterator<Cutscene> it = ACTIVE.iterator(); it.hasNext(); ) {
            Cutscene c = it.next();
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(c.id);
            if (p == null) { it.remove(); continue; }
            c.t++;
            if (c.t >= c.ticks || p.isSneaking()) {
                p.changeGameMode(c.backMode);
                p.teleport(p.getServerWorld(), c.backPos.x, c.backPos.y, c.backPos.z, c.backYaw, c.backPitch);
                it.remove(); continue;
            }
            double f = (double) c.t / c.ticks;
            Vec3d pos = at(c.path, f), tgt = at(c.look, f);
            double dx = tgt.x - pos.x, dy = tgt.y - pos.y, dz = tgt.z - pos.z;
            float yaw = (float) (MathHelper.atan2(dz, dx) * 57.29578) - 90f;
            float pitch = (float) -(MathHelper.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 57.29578);
            p.teleport(p.getServerWorld(), pos.x, pos.y, pos.z, yaw, pitch);
        }
    }
}
