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
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Опыт как катсцена: врач ведёт Класс-D, за ними идёт охранник; двое охранников остаются снаружи кабинета.
 * Внутри — врач, Класс-D и охранник: два шлюза, камера. Класс-D подходит к SCP, врач и охранник наблюдают и записывают.
 */
public final class Experiment {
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
