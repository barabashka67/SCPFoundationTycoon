package dev.scp.tycoon;

import dev.scp.tycoon.entity.HelicopterEntity;
import dev.scp.tycoon.entity.ScpEntity;
import dev.scp.tycoon.entity.StaffEntity;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Всё, что меняет мир: подземная база, стройка, NPC, SCP, вертолёты. Только на сервере. */
public final class WorldOps {
    private WorldOps() { }

    public static BlockPos baseOrigin(FoundationData d) { return new BlockPos(d.baseX, d.baseY, d.baseZ); }
    public static BlockPos under(FoundationData d) { return Structures.under(baseOrigin(d)); }

    public static Box baseBox(FoundationData d) {
        BlockPos o = baseOrigin(d), u = Structures.under(o);
        return new Box(o.getX() - 66, u.getY() - 4, o.getZ() - 50, o.getX() + 66, o.getY() + 24, o.getZ() + 48);
    }

    public static void push(MinecraftServer server, UUID owner) {
        ServerPlayerEntity p = server.getPlayerManager().getPlayer(owner);
        if (p != null) Net.sendState(p, FoundationState.get(server).of(owner), -1);
    }

    // ---------- поиск места и создание базы ----------
    public static void ensureBase(ServerPlayerEntity p, FoundationData d) {
        if (d.baseBuilt) return;
        ServerWorld w = p.getServerWorld();
        BlockPos spawn = w.getSpawnPos();
        BlockPos best = null; int bestScore = Integer.MAX_VALUE;
        outer:
        for (int ring = 0; ring < 4; ring++) {
            for (int k = 0; k < 8; k++) {
                double rad = Math.toRadians(k * 45 + ring * 20);
                int dist = 90 + ring * 40;
                int cx = spawn.getX() + (int) (Math.cos(rad) * dist), cz = spawn.getZ() + (int) (Math.sin(rad) * dist);
                int min = 999, max = -999; boolean bad = false; int[] hs = new int[25]; int n = 0;
                for (int i = -2; i <= 2 && !bad; i++) for (int j = -2; j <= 2; j++) {
                    int x = cx + i * 24, z = cz + j * 24;
                    int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
                    BlockState below = w.getBlockState(new BlockPos(x, y - 1, z));
                    if (!below.getFluidState().isEmpty() || below.isOf(net.minecraft.block.Blocks.ICE)) { bad = true; break; }
                    min = Math.min(min, y); max = Math.max(max, y); hs[n++] = y;
                }
                if (bad) continue;
                int score = max - min;
                if (score < bestScore) { bestScore = score; java.util.Arrays.sort(hs, 0, n); best = new BlockPos(cx, hs[n / 2] - 1, cz); }
                if (score <= 4) break outer;
            }
        }
        if (best == null) best = new BlockPos(spawn.getX() + 90, w.getTopY(Heightmap.Type.WORLD_SURFACE, spawn.getX() + 90, spawn.getZ()) - 1, spawn.getZ());
        buildBaseAt(w, d, best);
    }

    public static void buildBaseAt(ServerWorld w, FoundationData d, BlockPos o) {
        d.baseX = o.getX(); d.baseY = o.getY(); d.baseZ = o.getZ(); d.baseBuilt = true;
        BlockPos u = Structures.under(o);
        Structures.levelSurface(w, o);
        Structures.buildAll(w, o, d.style, d.sectors);
        for (ServerPlayerEntity pl : w.getPlayers())
            pl.sendMessage(Text.literal("§6Секретная база Фонда построена: X " + o.getX() + "  Z " + o.getZ() + ". На поверхности — «заброшенный склад» с лифтом, внизу — комплекс."), false);
        d.log("Построена база Фонда (под землёй).");
    }

    public static void rebuildAll(ServerWorld w, FoundationData d) { Structures.buildAll(w, baseOrigin(d), d.style, d.sectors); syncDoors(w, d); }

    // ---------- очередь операций ----------
    public static void run(ServerPlayerEntity p, FoundationData d) {
        ServerWorld w = p.getServerWorld();
        List<int[]> ops = new ArrayList<>(d.pending); d.pending.clear();
        for (int[] op : ops) {
            switch (op[0]) {
                case FoundationData.OP_HELI -> callHelicopter(w, d, p.getUuid(), op[1]);
                case FoundationData.OP_BUILD -> { if (d.baseBuilt) construct(w, d, p.getUuid(), op[1]); }
                case FoundationData.OP_SCP -> spawnDelivery(w, d, p.getUuid(), op[1], op[2]);
                case FoundationData.OP_NPC -> spawnNpcs(w, d, p.getUuid(), op[1], op[2]);
                case FoundationData.OP_REMOVE_NPC -> removeNpcs(w, d, op[1], op[2]);
                case FoundationData.OP_BREACH -> breachCell(w, d, op[1]);
                case FoundationData.OP_REBUILD -> { if (d.baseBuilt) rebuildAll(w, d); }
                case FoundationData.OP_ITEM -> p.getInventory().offerOrDrop(new ItemStack(op[1] == 0 ? ModBlocks.BEACON : ModBlocks.SECURITY_CAMERA.asItem(), op[2]));
                case FoundationData.OP_EXPERIMENT -> { if (d.baseBuilt) Experiment.start(w, d, p.getUuid(), op[1]); }
                case FoundationData.OP_EVENT -> { if (d.baseBuilt) Events.apply(w, p, d, op[1]); }
                case FoundationData.OP_DOORS -> { if (d.baseBuilt) syncDoors(w, d); }
                case FoundationData.OP_CAMERA -> { if (d.baseBuilt) Events.repairCamera(w, d, op[1]); }
                case FoundationData.OP_VIEW -> { if (d.baseBuilt) viewCamera(p, d, op[1]); }
                case FoundationData.OP_FIGHT -> { if (d.baseBuilt) Arena.start(w, d, p.getUuid(), op[1], op[2]); }
                default -> { }
            }
        }
    }

    public static void syncDoors(ServerWorld w, FoundationData d) {
        BlockPos u = under(d);
        for (int c = 0; c < d.cellSlots(); c++) { Structures.setAirlock(w, u, c, 0, d.cellDoor(c, 0)); Structures.setAirlock(w, u, c, 1, d.cellDoor(c, 1)); }
    }

    // ---------- стройка бригадой ----------
    private static void construct(ServerWorld w, FoundationData d, UUID owner, int idx) {
        BlockPos u = under(d); Structures.Sec s = Structures.SECS[idx];
        Structures.fence(w, u, idx, true);
        Vec3d site = new Vec3d(u.getX() + s.ox + s.w / 2.0, u.getY() + 1, u.getZ() + s.oz + s.d + 3.0);
        List<StaffEntity> crew = new ArrayList<>();
        for (int i = 0; i < 3; i++) { StaffEntity b = spawnNpc(w, d, owner, StaffEntity.BUILDER, site.add(i * 1.5 - 1.5, 0, 0), true, null); if (b != null) crew.add(b); }
        for (ServerPlayerEntity pl : w.getPlayers()) pl.sendMessage(Text.literal("§eСтроительная бригада огородила участок: " + s.name + "."), false);
        for (int t = 20; t < 280; t += 20) {
            final int tt = t;
            Scheduler.after(t, () -> {
                w.playSound(null, BlockPos.ofFloored(site), SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 0.5f, 1.4f);
                w.spawnParticles(ParticleTypes.CRIT, u.getX() + s.ox + s.w / 2.0, u.getY() + 2 + (tt % 40) / 20.0, u.getZ() + s.oz + s.d / 2.0, 8, s.w / 3.0, 0.5, s.d / 3.0, 0.1);
            });
        }
        Scheduler.after(290, () -> {
            Structures.buildSector(w, u, idx, d.style);
            Structures.fence(w, u, idx, false);
            for (StaffEntity b : crew) b.discard();
            MinecraftServer server = w.getServer();
            FoundationState st = FoundationState.get(server);
            FoundationData dd = st.of(owner);
            dd.sectors |= 1 << idx; dd.building &= ~(1 << idx);
            dd.log("Строительство завершено: " + s.name + ".");
            st.markDirty();
            for (ServerPlayerEntity pl : w.getPlayers()) pl.sendMessage(Text.literal("§aСтроительство завершено: " + s.name + "."), false);
            push(server, owner);
        });
    }

    // ---------- NPC ----------
    private static Vec3d yardPos(FoundationData d) {
        ThreadLocalRandom r = ThreadLocalRandom.current(); BlockPos u = under(d);
        return new Vec3d(u.getX() + 0.5 + r.nextInt(-2, 3), u.getY() + 1, u.getZ() + r.nextInt(-5, 32) + 0.5);
    }
    private static Vec3d surfacePos(FoundationData d) {
        ThreadLocalRandom r = ThreadLocalRandom.current(); BlockPos o = baseOrigin(d);
        return new Vec3d(o.getX() + 0.5 + r.nextInt(-8, 9), o.getY() + 1, o.getZ() + 12.5 + r.nextInt(0, 7));
    }

    public static StaffEntity spawnNpc(ServerWorld w, FoundationData d, UUID owner, int role, Vec3d at, boolean temp, UUID escort) {
        StaffEntity e = ModEntities.STAFF.create(w);
        if (e == null) return null;
        BlockPos home = at.y < baseOrigin(d).getY() - 5 ? under(d) : baseOrigin(d);
        e.refreshPositionAndAngles(at.x, at.y, at.z, w.random.nextFloat() * 360f, 0);
        e.setup(role, owner, home, temp, escort);
        w.spawnEntity(e);
        return e;
    }

    private static void spawnNpcs(ServerWorld w, FoundationData d, UUID owner, int role, int n) {
        if (!d.baseBuilt) return;
        for (int i = 0; i < n; i++) spawnNpc(w, d, owner, role, yardPos(d), false, null);
    }

    private static void removeNpcs(ServerWorld w, FoundationData d, int role, int n) {
        List<StaffEntity> l = w.getEntitiesByClass(StaffEntity.class, baseBox(d), e -> e.getRole() == role && !e.isTemp() && e.isAlive() && !e.busy);
        for (int i = 0; i < n && i < l.size(); i++) l.get(i).discard();
    }

    public static void unloadDClass(ServerWorld w, BlockPos pad, int count, UUID owner) {
        FoundationState st = FoundationState.get(w.getServer());
        FoundationData d = owner == null ? null : st.of(owner);
        if (d == null) return;
        Vec3d reception = Structures.receptionPos(under(d));
        for (int i = 0; i < count; i++) {
            StaffEntity e = spawnNpc(w, d, owner, StaffEntity.DCLASS, new Vec3d(pad.getX() + 0.5 + (i % 3 - 1) * 1.6, pad.getY() + 1, pad.getZ() + 0.5 + (i / 3 - 0.5) * 1.8), false, null);
            if (e != null) e.descendLater(100 + i * 8, reception, under(d));
        }
    }

    public static void callHelicopter(ServerWorld w, FoundationData d, UUID owner, int count) {
        if (!d.baseBuilt) return;
        BlockPos o = baseOrigin(d);
        HelicopterEntity h = ModEntities.HELI.create(w);
        if (h == null) return;
        h.refreshPositionAndAngles(o.getX() + 0.5, o.getY() + 32, o.getZ() + 150, 180f, 0);
        h.setup(o.add(0, 0, 5), count, owner);
        w.spawnEntity(h);
    }

    // ---------- нападение Повстанцев Хаоса ----------
    public static void startRaid(ServerWorld w, FoundationData d, UUID owner) {
        if (!d.baseBuilt || !chaos(w, d).isEmpty()) return;
        BlockPos o = baseOrigin(d), u = under(d);
        int n = Math.min(12, 3 + d.level);
        for (int i = 0; i < n; i++) {
            StaffEntity e = spawnNpc(w, d, owner, StaffEntity.CHAOS, new Vec3d(o.getX() + 0.5 + (i % 5) - 2, o.getY() + 1, o.getZ() + 26.5 + i / 5), true, null);
            if (e != null) e.descendLater(300 + i * 20, Structures.receptionPos(u), u);
        }
        for (ServerPlayerEntity p : w.getPlayers()) {
            Cutscene.title(p, "§cНАПАДЕНИЕ", "Повстанцы Хаоса у КПП");
            p.playSound(SoundEvents.BLOCK_BELL_USE, SoundCategory.MASTER, 1f, 0.5f);
        }
        watchRaid(w, owner, 0);
    }

    private static List<StaffEntity> chaos(ServerWorld w, FoundationData d) {
        return w.getEntitiesByClass(StaffEntity.class, baseBox(d), e -> e.getRole() == StaffEntity.CHAOS && e.isAlive());
    }

    private static void watchRaid(ServerWorld w, UUID owner, int elapsed) {
        Scheduler.after(100, () -> {
            MinecraftServer server = w.getServer();
            FoundationState st = FoundationState.get(server);
            FoundationData d = st.of(owner);
            // база не загружена — исход пока неизвестен
            if (!w.isChunkLoaded(under(d))) { watchRaid(w, owner, elapsed); return; }
            List<StaffEntity> left = chaos(w, d);
            if (!left.isEmpty() && elapsed < 2400) { watchRaid(w, owner, elapsed + 100); return; }
            String msg;
            if (left.isEmpty()) {
                long reward = 50_000L * d.level;
                d.money += reward; d.research += 5 * d.level; d.favor = Math.min(100, d.favor + 5);
                msg = "Нападение отбито! Награда " + FoundationData.fmt(reward);
            } else {
                long loss = 40_000L * d.level;
                d.money = Math.max(0, d.money - loss); d.secrecy = Math.max(0, d.secrecy - 15); d.favor = Math.max(0, d.favor - 8);
                for (StaffEntity e : left) e.discard();
                msg = "Повстанцы ушли с добычей. Потери " + FoundationData.fmt(loss);
            }
            d.alert = 1; d.log(msg); st.markDirty();
            for (ServerPlayerEntity p : w.getPlayers()) p.sendMessage(Text.literal("§6" + msg), false);
            push(server, owner);
        });
    }

    // ---------- просмотр камеры наблюдения ----------
    public static void viewCamera(ServerPlayerEntity p, FoundationData d, int cell) {
        BlockPos u = under(d), cam = Structures.cameraPos(u, cell);
        if (d.outage > 0 || !p.getServerWorld().getBlockState(cam).isOf(ModBlocks.SECURITY_CAMERA)) {
            p.sendMessage(Text.literal("§cКамера " + (cell + 1) + " не даёт сигнала."), false); return;
        }
        Vec3d pos = new Vec3d(cam.getX() + 0.5, cam.getY() + 0.5 - 1.62, cam.getZ() + 0.5 + Structures.entryDir(cell) * 0.8);
        Cutscene.start(p, new Vec3d[]{pos}, new Vec3d[]{Structures.cellCenter(u, cell).add(0, 1, 0)}, 300);
    }

    // ---------- SCP ----------
    public static ScpEntity makeScp(ServerWorld w, FoundationData d, int code, int state, Vec3d at) {
        ScpEntity e = ModEntities.SCP.create(w);
        if (e == null) return null;
        int base = code, cls, scale; String label = d.nameOf(code);
        if (code >= Scp.CUSTOM_BASE) { int[] c = d.custom.get(code - Scp.CUSTOM_BASE); base = c[0]; cls = c[1]; scale = c[2]; }
        else { cls = Scp.base(code).cls; scale = (int) (Scp.base(code).scale * 100); }
        e.refreshPositionAndAngles(at.x, at.y, at.z, w.random.nextFloat() * 360f, 0);
        e.configure(code, base, cls, scale, label);
        e.setState(state);
        w.spawnEntity(e);
        return e;
    }

    public static void assign(ScpEntity e, FoundationData d, int cell) {
        BlockPos o = baseOrigin(d), u = Structures.under(o);
        e.assignCell(cell, Structures.cellCenter(u, cell), Structures.cameraPos(u, cell), Structures.liftPos(o, false), Structures.liftPos(o, true));
        if (e.getWorld() instanceof ServerWorld sw) Structures.setPlate(sw, u, cell, e.getCls());
    }

    private static void spawnDelivery(ServerWorld w, FoundationData d, UUID owner, int code, int cell) {
        if (!d.baseBuilt) return;
        BlockPos o = baseOrigin(d);
        Vec3d drop = new Vec3d(o.getX() + 0.5, o.getY() + 1, o.getZ() + 27.5);
        ScpEntity e = makeScp(w, d, code, ScpEntity.ARRIVING, drop);
        if (e == null) return;
        assign(e, d, cell);
        for (int i = 0; i < 2; i++) spawnNpc(w, d, owner, StaffEntity.GUARD, drop.add(i * 2 - 1, 0, 2), true, e.getUuid());
        spawnNpc(w, d, owner, StaffEntity.MTF, drop.add(0, 0, 3), true, e.getUuid());
        w.spawnParticles(ParticleTypes.END_ROD, drop.x, drop.y + 1, drop.z, 30, 0.6, 1.0, 0.6, 0.05);
    }

    private static void breachCell(ServerWorld w, FoundationData d, int cell) {
        if (!d.baseBuilt || cell < 0 || cell >= FoundationData.MAX_CELLS) return;
        for (ScpEntity e : w.getEntitiesByClass(ScpEntity.class, baseBox(d), s -> s.getState() == ScpEntity.CONTAINED && s.getCellIndex() == cell)) { e.breach(); return; }
    }

    /** Вызывается из ScpEntity: SCP помещён в камеру. */
    public static void onContained(ServerWorld w, int cell, int code) {
        if (cell < 0) return;
        FoundationState st = FoundationState.get(w.getServer());
        for (var en : st.all().entrySet()) {
            FoundationData d = en.getValue();
            if (!d.baseBuilt || d.cells[cell] != code + 1) continue;
            d.cellStat[cell] = 1; d.setDoor(cell, 0, false); d.setDoor(cell, 1, false);
            Structures.setAirlock(w, under(d), cell, 0, false); Structures.setAirlock(w, under(d), cell, 1, false);
            if (d.alert >= 2) d.log("Объект возвращён в камеру: " + d.nameOf(code) + ".");
            st.markDirty(); push(w.getServer(), en.getKey());
        }
    }

    /** Вызывается из ScpEntity: прорыв — шлюзы вскрыты, тревога. */
    public static void onBreached(ServerWorld w, int cell, int code) {
        if (cell < 0) return;
        FoundationState st = FoundationState.get(w.getServer());
        for (var en : st.all().entrySet()) {
            FoundationData d = en.getValue();
            if (!d.baseBuilt || d.cells[cell] != code + 1) continue;
            d.cellStat[cell] = 2; d.alert = Math.max(d.alert, 2);
            d.setDoor(cell, 0, true); d.setDoor(cell, 1, true);
            Structures.setAirlock(w, under(d), cell, 0, true); Structures.setAirlock(w, under(d), cell, 1, true);
            st.markDirty(); push(w.getServer(), en.getKey());
        }
    }

    public static String captureWild(ServerPlayerEntity p, FoundationData d, ScpEntity scp) {
        if (!d.baseBuilt) return "База ещё не построена.";
        if (d.cellSlots() == 0) return "Постройте сектор содержания.";
        if (!d.sandbox && d.anomalies() >= d.capacity()) return "Нет свободных камер.";
        int cell = -1;
        for (int i = 0; i < d.cellSlots(); i++) if (d.cells[i] == 0) { cell = i; break; }
        if (cell < 0) return "Нет свободных камер.";
        ServerWorld w = p.getServerWorld();
        d.cells[cell] = scp.getCode() + 1; d.cellStat[cell] = 3;
        assign(scp, d, cell);
        scp.setState(ScpEntity.ARRIVING);
        for (int i = 0; i < 2; i++) spawnNpc(w, d, p.getUuid(), StaffEntity.GUARD, scp.getPos().add(i * 2 - 1, 0, 2), true, scp.getUuid());
        spawnNpc(w, d, p.getUuid(), StaffEntity.MTF, scp.getPos().add(0, 0, 3), true, scp.getUuid());
        d.questEvent(6);
        d.log("Найденная аномалия захвачена: " + d.nameOf(scp.getCode()) + ". Группа ведёт её на базу.");
        return null;
    }

    // ---------- обслуживание раз в «день» ----------
    public static void upkeep(ServerPlayerEntity p, FoundationData d) {
        if (!d.baseBuilt) return;
        ServerWorld w = p.getServerWorld(); BlockPos o = baseOrigin(d), u = under(d);
        if (!w.isChunkLoaded(u) || !w.isChunkLoaded(u.add(30, 0, 20)) || !w.isChunkLoaded(u.add(-30, 0, -20)) || !w.isChunkLoaded(o)) return;
        Box box = baseBox(d);
        int[] target = {d.scientists, Math.min(d.guards(), 14), 0, Math.min(d.mtf * 2, 12), d.engineers};
        for (int role : new int[]{0, 1, 3, 4}) {
            List<StaffEntity> have = w.getEntitiesByClass(StaffEntity.class, box, e -> e.getRole() == role && !e.isTemp() && e.isAlive());
            for (int i = have.size(); i < target[role]; i++) spawnNpc(w, d, p.getUuid(), role, role == 1 && i % 2 == 0 ? surfacePos(d) : yardPos(d), false, null);
            for (int i = target[role]; i < have.size(); i++) if (!have.get(i).busy) have.get(i).discard();
        }
        List<StaffEntity> ds = w.getEntitiesByClass(StaffEntity.class, box, e -> e.getRole() == 2 && !e.isTemp() && e.isAlive());
        for (int i = d.dclass; i < ds.size(); i++) ds.get(i).discard();
        // синхронизация статусов камер и восстановление «потерянных» SCP
        for (int i = 0; i < d.cellSlots(); i++) {
            if (d.cells[i] == 0) { d.cellStat[i] = 0; continue; }
            final int code = d.cells[i] - 1, ci = i;
            List<ScpEntity> found = w.getEntitiesByClass(ScpEntity.class, box, e -> e.getCode() == code && e.getCellIndex() == ci && e.getState() != ScpEntity.WILD);
            if (found.isEmpty()) {
                Vec3d c = Structures.cellCenter(u, i);
                if (w.isChunkLoaded(BlockPos.ofFloored(c))) { ScpEntity e = makeScp(w, d, code, ScpEntity.CONTAINED, c); if (e != null) { assign(e, d, i); d.cellStat[i] = 1; } }
            } else if (found.get(0).getState() >= ScpEntity.ARENA && !Arena.busy(i)) { found.get(0).recontain(); d.cellStat[i] = 1; }
            else d.cellStat[i] = found.get(0).getState() == ScpEntity.CONTAINED ? 1 : found.get(0).getState() == ScpEntity.BREACHED ? 2 : 3;
        }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        if (r.nextDouble() < 0.06 && w.getEntitiesByClass(ScpEntity.class, p.getBoundingBox().expand(160), e -> e.getState() == ScpEntity.WILD).isEmpty()) spawnWild(p, d);
    }

    public static ScpEntity spawnWild(ServerPlayerEntity p, FoundationData d) {
        ServerWorld w = p.getServerWorld(); ThreadLocalRandom r = ThreadLocalRandom.current();
        List<Integer> ok = new ArrayList<>();
        for (int i = 0; i < Scp.values().length; i++) if (Scp.base(i).tier <= d.level + 2) ok.add(i);
        int code = ok.get(r.nextInt(ok.size()));
        double a = r.nextDouble() * Math.PI * 2; int dist = 45 + r.nextInt(35);
        int x = (int) (p.getX() + Math.cos(a) * dist), z = (int) (p.getZ() + Math.sin(a) * dist);
        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        ScpEntity e = makeScp(w, d, code, ScpEntity.WILD, new Vec3d(x + 0.5, y, z + 0.5));
        if (e != null) p.sendMessage(Text.literal("§e⚠ Обнаружена аномалия: " + Scp.base(code).title + " (подсвечена). Используйте Маяк содержания (ПКМ по ней)."), false);
        return e;
    }
}
