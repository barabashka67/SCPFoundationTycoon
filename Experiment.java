package dev.scp.tycoon;

import dev.scp.tycoon.entity.ScpEntity;
import dev.scp.tycoon.entity.StaffEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Опыт как целое событие: врач ведёт Класс-D через кабинет и два шлюза в камеру, учёные наблюдают. */
public final class Experiment {
    private static final List<Experiment> ACTIVE = new ArrayList<>();

    private final UUID owner; private final int cell, code;
    private UUID doctor, subject;
    private int state, timer;
    private boolean died;

    private Experiment(UUID owner, int cell, int code) { this.owner = owner; this.cell = cell; this.code = code; }

    public static boolean running(int cell) { for (Experiment e : ACTIVE) if (e.cell == cell) return true; return false; }

    public static void start(ServerWorld w, FoundationData d, UUID owner, int cell) {
        if (running(cell)) return;
        BlockPos o = WorldOps.baseOrigin(d);
        List<StaffEntity> sci = w.getEntitiesByClass(StaffEntity.class, WorldOps.baseBox(d), e -> e.getRole() == StaffEntity.SCIENTIST && !e.busy && !e.isTemp() && e.isAlive());
        List<StaffEntity> ds = w.getEntitiesByClass(StaffEntity.class, WorldOps.baseBox(d), e -> e.getRole() == StaffEntity.DCLASS && !e.busy && !e.isTemp() && e.isAlive() && !e.rioter);
        int code = d.cells[cell] - 1;
        if (sci.isEmpty() || ds.isEmpty()) { // нет исполнителей на месте — быстрый результат
            boolean died = ThreadLocalRandom.current().nextDouble() < d.mortality(code);
            d.finishExperiment(code, died); return;
        }
        Vec3d cab = Structures.cabinetPos(Structures.under(o), cell);
        sci.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(cab))); ds.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(cab)));
        Experiment ex = new Experiment(owner, cell, code);
        StaffEntity doc = sci.get(0), sub = ds.get(0);
        doc.busy = true; sub.busy = true; ex.doctor = doc.getUuid(); ex.subject = sub.getUuid();
        ACTIVE.add(ex);
    }

    public static void tickAll(MinecraftServer server) {
        if (ACTIVE.isEmpty()) return;
        ServerWorld w = server.getOverworld();
        for (Iterator<Experiment> it = ACTIVE.iterator(); it.hasNext(); ) {
            Experiment e = it.next();
            boolean done;
            try { done = e.tick(server, w); } catch (Exception ex) { ex.printStackTrace(); done = true; e.release(w); }
            if (done) it.remove();
        }
    }

    private StaffEntity staff(ServerWorld w, UUID id) { Entity e = id == null ? null : w.getEntity(id); return e instanceof StaffEntity s && s.isAlive() ? s : null; }

    private void release(ServerWorld w) {
        StaffEntity a = staff(w, doctor), b = staff(w, subject);
        if (a != null) a.busy = false; if (b != null) b.busy = false;
    }

    private void door(ServerWorld w, FoundationData d, int which, boolean open) {
        d.setDoor(cell, which, open);
        Structures.setAirlock(w, Structures.under(WorldOps.baseOrigin(d)), cell, which, open);
        w.playSound(null, Structures.panelPos(Structures.under(WorldOps.baseOrigin(d)), cell), net.minecraft.sound.SoundEvents.BLOCK_IRON_DOOR_OPEN, net.minecraft.sound.SoundCategory.BLOCKS, 1f, open ? 0.8f : 0.6f);
    }

    private void go(StaffEntity e, Vec3d p) { e.getNavigation().startMovingTo(p.x, p.y, p.z, 1.0); }

    private void tp(ServerWorld w, StaffEntity e, Vec3d p) {
        w.spawnParticles(ParticleTypes.POOF, e.getX(), e.getY() + 1, e.getZ(), 6, 0.3, 0.5, 0.3, 0.01);
        e.getNavigation().stop(); e.refreshPositionAndAngles(p.x, p.y, p.z, e.getYaw(), 0);
    }

    private void say(ServerWorld w, String s) { for (ServerPlayerEntity p : w.getPlayers()) p.sendMessage(Text.literal(s), true); }

    private boolean tick(MinecraftServer server, ServerWorld w) {
        FoundationState st = FoundationState.get(server);
        FoundationData d = st.of(owner);
        BlockPos u = Structures.under(WorldOps.baseOrigin(d));
        StaffEntity doc = staff(w, doctor), sub = staff(w, subject);
        ScpEntity scp = null;
        for (ScpEntity s : w.getEntitiesByClass(ScpEntity.class, new net.minecraft.util.math.Box(Structures.cellCenter(u, cell), Structures.cellCenter(u, cell)).expand(6), x -> x.getCode() == code)) scp = s;
        if (doc == null || sub == null || scp == null || d.outage > 0 || (scp.getState() != ScpEntity.CONTAINED && state < 6)) {
            door(w, d, 0, false); door(w, d, 1, false);
            if (sub == null && state >= 5) { died = true; finish(server, w, d, st); return true; }
            release(w); d.log("Опыт прерван (авария, блэкаут или побег)."); WorldOps.push(server, owner); return true;
        }
        timer++;
        Vec3d cab = Structures.cabinetPos(u, cell), cham = Structures.chamberPos(u, cell), cellC = Structures.cellCenter(u, cell);
        switch (state) {
            case 0 -> { // сбор в кабинете
                if (timer % 20 == 1) { go(doc, cab); go(sub, cab.add(1, 0, 0)); }
                if (timer == 1) say(w, "§bВрач сопровождает Класс-D к камере " + (cell + 1) + "…");
                boolean near = doc.squaredDistanceTo(cab) < 16 && sub.squaredDistanceTo(cab) < 25;
                if (near || timer > 400) { if (!near) { tp(w, doc, cab); tp(w, sub, cab.add(1, 0, 0)); } next(); }
            }
            case 1 -> { if (timer == 1) door(w, d, 0, true); if (timer == 30) { tp(w, sub, cham); } if (timer == 45) { door(w, d, 0, false); next(); } }
            case 2 -> { if (timer == 20) { door(w, d, 1, true); say(w, "§eШлюз 2 открыт. Класс-D входит в камеру."); } if (timer == 50) tp(w, sub, cellC.add(1.2, 0, 0)); if (timer == 70) { door(w, d, 1, false); next(); } }
            case 3 -> { // опыт
                if (timer == 1) say(w, "§cОпыт начался: " + d.nameOf(code));
                if (timer % 20 == 0) { w.spawnParticles(ParticleTypes.END_ROD, cellC.x, cellC.y + 1.5, cellC.z, 6, 1, 0.5, 1, 0.02); sub.getLookControl().lookAt(scp); }
                if (timer == 100) {
                    died = ThreadLocalRandom.current().nextDouble() < d.mortality(code);
                    if (died) { sub.setPosition(cellC.x + 0.8, cellC.y, cellC.z); w.spawnParticles(ParticleTypes.CRIT, sub.getX(), sub.getY() + 1, sub.getZ(), 25, 0.4, 0.6, 0.4, 0.3); sub.kill(); say(w, "§4Класс-D не пережил опыт."); }
                }
                if (timer > 140) { if (died) { door(w, d, 0, false); door(w, d, 1, false); finish(server, w, d, st); return true; } next(); }
            }
            case 4 -> { if (timer == 1) door(w, d, 1, true); if (timer == 30) tp(w, sub, cham); if (timer == 45) { door(w, d, 1, false); next(); } }
            case 5 -> { if (timer == 15) door(w, d, 0, true); if (timer == 40) tp(w, sub, cab.add(1, 0, 0)); if (timer == 60) { door(w, d, 0, false); finish(server, w, d, st); return true; } }
            default -> { return true; }
        }
        return false;
    }

    private void next() { state++; timer = 0; }

    private void finish(MinecraftServer server, ServerWorld w, FoundationData d, FoundationState st) {
        d.finishExperiment(code, died);
        release(w);
        StaffEntity sub = staff(w, subject); if (sub != null) { sub.getNavigation().stop(); }
        st.markDirty(); WorldOps.push(server, owner);
    }
}
