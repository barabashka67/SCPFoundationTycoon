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
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Всё, что меняет мир: база, постройки, NPC, SCP, вертолёты. Вызывается только на сервере. */
public final class WorldOps {
    private WorldOps() { }

    public static BlockPos baseOrigin(FoundationData d) { return new BlockPos(d.baseX, d.baseY, d.baseZ); }

    // ---------- поиск ровного места и создание базы ----------
    public static void ensureBase(ServerPlayerEntity p, FoundationData d) {
        if (d.baseBuilt) return;
        ServerWorld w = p.getServerWorld();
        BlockPos spawn = w.getSpawnPos();
        BlockPos best = null; int bestScore = Integer.MAX_VALUE;
        double[] angles = {0, 90, 180, 270, 45, 135, 225, 315};
        outer:
        for (int ring = 0; ring < 4; ring++) {
            for (double a : angles) {
                double rad = Math.toRadians(a + ring * 20);
                int dist = 70 + ring * 35;
                int cx = spawn.getX() + (int) (Math.cos(rad) * dist), cz = spawn.getZ() + (int) (Math.sin(rad) * dist);
                int min = 999, max = -999; boolean bad = false; int[] hs = new int[25]; int k = 0;
                for (int i = -2; i <= 2 && !bad; i++) for (int j = -2; j <= 2; j++) {
                    int x = cx + i * 20, z = cz + j * 20;
                    int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
                    BlockState below = w.getBlockState(new BlockPos(x, y - 1, z));
                    if (!below.getFluidState().isEmpty() || below.isOf(net.minecraft.block.Blocks.ICE)) { bad = true; break; }
                    min = Math.min(min, y); max = Math.max(max, y); hs[k++] = y;
                }
                if (bad) continue;
                int score = max - min;
                if (score < bestScore) {
                    bestScore = score;
                    java.util.Arrays.sort(hs, 0, k);
                    best = new BlockPos(cx, hs[k / 2] - 12, cz);
                }
                if (score <= 3) break outer;
            }
        }
        if (best == null) best = new BlockPos(spawn.getX() + 70, w.getTopY(Heightmap.Type.WORLD_SURFACE, spawn.getX() + 70, spawn.getZ()) - 12, spawn.getZ());
        buildBaseAt(w, p, d, best);
    }

    public static void buildBaseAt(ServerWorld w, ServerPlayerEntity p, FoundationData d, BlockPos o) {
        d.baseX = o.getX(); d.baseY = o.getY(); d.baseZ = o.getZ(); d.baseBuilt = true;
        Structures.level(w, o);
        rebuildAll(w, d);
        for (ServerPlayerEntity pl : w.getPlayers()) pl.sendMessage(Text.literal("§6Подземный комплекс Фонда построен. Наземный КПП и периметр активны: X " + o.getX() + "  Z " + o.getZ() + ". Идите к воротам (юг базы)."), false);
        d.log("Построена стартовая база Фонда.");
    }

    public static void rebuildAll(ServerWorld w, FoundationData d) {
        BlockPos o = baseOrigin(d);
        Structures.base(w, o, d.style, d.wallLevel);
        for (int i = 0; i < Structures.SECS.length; i++) if (d.has(i)) Structures.buildSector(w, o, i, d.style);
        for (int cell = 0; cell < d.cellSlots(); cell++) if (d.cellOpen[cell]) Structures.cellDoors(w, o, cell, true);
        Structures.lockdown(w, o, d.lockdown);
    }

    /** Запускает строительную бригаду и закрывает периметр участка. */
    private static void startConstruction(ServerWorld w, FoundationData d, int sector, UUID owner) {
        if (d.constructionStarted) return;
        d.constructionStarted = true;
        BlockPos o = baseOrigin(d);
        Structures.constructionSite(w, o, sector, 0);
        Structures.Sec sec = Structures.SECS[sector];
        BlockPos work = o.add(sec.ox + sec.w / 2, 1, sec.oz + sec.d / 2);
        for (int i = 0; i < 3; i++) {
            StaffEntity builder = spawnNpc(w, d, owner, StaffEntity.ENGINEER,
                    new Vec3d(work.getX() + i - 1 + 0.5, work.getY(), work.getZ() + 0.5), true, null);
            if (builder != null) builder.assignConstruction(work);
        }
        w.spawnParticles(ParticleTypes.CLOUD, work.getX() + 0.5, work.getY() + 1, work.getZ() + 0.5, 24, 2, 0.4, 2, 0.02);
    }

    /** Строительство сохраняется в NBT и завершается после четырёх этапов. */
    public static void tickConstruction(ServerPlayerEntity p, FoundationData d) {
        if (!d.baseBuilt || d.constructionSector < 0) return;
        ServerWorld w = p.getServerWorld(); BlockPos o = baseOrigin(d);
        if (!w.isChunkLoaded(o)) return;
        int sector = d.constructionSector;
        if (!d.constructionStarted) startConstruction(w, d, sector, p.getUuid());
        d.constructionTicks = Math.min(1200, d.constructionTicks + 20);
        int stage = Math.min(4, d.constructionTicks / 300);
        if (d.constructionTicks % 300 == 0) {
            Structures.constructionSite(w, o, sector, stage);
            Structures.Sec sec = Structures.SECS[sector];
            BlockPos work = o.add(sec.ox + sec.w / 2, 1, sec.oz + sec.d / 2);
            w.spawnParticles(ParticleTypes.HAPPY_VILLAGER, work.getX() + 0.5, work.getY() + 1, work.getZ() + 0.5, 12, 1.5, 0.5, 1.5, 0.02);
            d.log("СТРОИТЕЛЬСТВО: " + Structures.SECS[sector].name + " — этап " + stage + "/4 (" + d.constructionPercent() + "%).");
        }
        if (d.constructionTicks >= 1200) {
            Structures.clearConstructionSite(w, o, sector);
            Structures.buildSector(w, o, sector, d.style);
            d.sectors |= 1 << sector;
            Structures.Sec sec = Structures.SECS[sector];
            Box area = new Box(o.getX() + sec.ox - 3, o.getY(), o.getZ() + sec.oz - 3,
                    o.getX() + sec.ox + sec.w + 3, o.getY() + 16, o.getZ() + sec.oz + sec.d + 3);
            for (StaffEntity e : w.getEntitiesByClass(StaffEntity.class, area, StaffEntity::isConstructionWorker)) e.discard();
            d.log("ОБЪЕКТ СДАН: " + sec.name + ". Ограждение снято, сектор открыт для персонала.");
            d.constructionSector = -1; d.constructionTicks = 0; d.constructionStarted = false;
            w.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, o.getX() + sec.ox + sec.w / 2.0,
                    o.getY() + 2, o.getZ() + sec.oz + sec.d / 2.0, 36, 2, 1, 2, 0.1);
        }
    }

    // ---------- выполнение очереди ----------
    public static void run(ServerPlayerEntity p, FoundationData d) {
        ServerWorld w = p.getServerWorld();
        List<int[]> ops = new ArrayList<>(d.pending); d.pending.clear();
        for (int[] op : ops) {
            switch (op[0]) {
                case FoundationData.OP_HELI -> callHelicopter(w, d, p.getUuid(), op[1]);
                case FoundationData.OP_BUILD -> { if (d.baseBuilt && d.constructionSector == op[1]) startConstruction(w, d, op[1], p.getUuid()); }
                case FoundationData.OP_SCP -> spawnDelivery(w, d, p.getUuid(), op[1], op[2]);
                case FoundationData.OP_NPC -> spawnNpcs(w, d, p.getUuid(), op[1], op[2]);
                case FoundationData.OP_REMOVE_NPC -> removeNpcs(w, d, op[1], op[2]);
                case FoundationData.OP_BREACH -> breachCell(w, d, op[1]);
                case FoundationData.OP_REBUILD -> { if (d.baseBuilt) rebuildAll(w, d); }
                case FoundationData.OP_ITEM -> p.getInventory().offerOrDrop(new ItemStack(op[1] == 0 ? ModBlocks.BEACON : ModBlocks.SECURITY_CAMERA.asItem(), op[2]));
                case FoundationData.OP_EXPERIMENT -> startExperiment(w, d, p.getUuid(), op[1], op[2]);
                case FoundationData.OP_CELL_DOOR -> { if (d.baseBuilt) Structures.cellDoors(w, baseOrigin(d), op[1], op[2] == 1); }
                default -> { }
            }
        }
    }

    private static Box baseBox(FoundationData d) {
        BlockPos o = baseOrigin(d);
        return new Box(o.getX() - 46, o.getY() - 5, o.getZ() - 46, o.getX() + 46, o.getY() + 20, o.getZ() + 62);
    }

    private static Vec3d yardPos(FoundationData d) {
        ThreadLocalRandom r = ThreadLocalRandom.current(); BlockPos o = baseOrigin(d);
        return new Vec3d(o.getX() + 0.5 + r.nextInt(-1, 2), o.getY() + 1, o.getZ() + 0.5 + r.nextInt(-15, 37));
    }

    public static StaffEntity spawnNpc(ServerWorld w, FoundationData d, UUID owner, int role, Vec3d at, boolean temp, UUID escort) {
        StaffEntity e = ModEntities.STAFF.create(w);
        if (e == null) return null;
        e.refreshPositionAndAngles(at.x, at.y, at.z, w.random.nextFloat() * 360f, 0);
        e.setup(role, owner, baseOrigin(d), temp, escort);
        w.spawnEntity(e);
        return e;
    }

    private static void spawnNpcs(ServerWorld w, FoundationData d, UUID owner, int role, int n) {
        if (!d.baseBuilt) return;
        for (int i = 0; i < n; i++) spawnNpc(w, d, owner, role, yardPos(d), false, null);
    }

    private static void removeNpcs(ServerWorld w, FoundationData d, int role, int n) {
        List<StaffEntity> l = w.getEntitiesByClass(StaffEntity.class, baseBox(d), e -> e.getRole() == role && !e.isTemp() && e.isAlive());
        for (int i = 0; i < n && i < l.size(); i++) l.get(i).discard();
    }

    public static void unloadDClass(ServerWorld w, BlockPos pad, int count, UUID owner) {
        FoundationState st = FoundationState.get(w.getServer());
        FoundationData d = owner == null ? null : st.of(owner);
        if (d == null) return;
        for (int i = 0; i < count; i++)
            spawnNpc(w, d, owner, StaffEntity.DCLASS, new Vec3d(pad.getX() + 0.5 + (i % 3 - 1) * 1.6, pad.getY() + 1, pad.getZ() + 0.5 + (i / 3 - 0.5) * 1.8), false, null);
    }

    public static void callHelicopter(ServerWorld w, FoundationData d, UUID owner, int count) {
        if (!d.baseBuilt) return;
        BlockPos o = baseOrigin(d);
        HelicopterEntity h = ModEntities.HELI.create(w);
        if (h == null) return;
        h.refreshPositionAndAngles(o.getX() + 0.5, o.getY() + 30, o.getZ() + 140, 180f, 0);
        h.setup(o, count, owner);
        w.spawnEntity(h);
    }

    // ---------- SCP ----------
    public static ScpEntity makeScp(ServerWorld w, FoundationData d, int code, int state, Vec3d at) {
        ScpEntity e = ModEntities.SCP.create(w);
        if (e == null) return null;
        int base = code, cls; int scale; String label = d.nameOf(code);
        if (code >= Scp.CUSTOM_BASE) {
            int[] c = d.custom.get(code - Scp.CUSTOM_BASE); base = c[0]; cls = c[1]; scale = c[2];
        } else { cls = Scp.base(code).cls; scale = (int) (Scp.base(code).scale * 100); }
        e.refreshPositionAndAngles(at.x, at.y, at.z, w.random.nextFloat() * 360f, 0);
        e.configure(code, base, cls, scale, label);
        e.setState(state);
        w.spawnEntity(e);
        return e;
    }

    private static void spawnDelivery(ServerWorld w, FoundationData d, UUID owner, int code, int cell) {
        if (!d.baseBuilt) return;
        BlockPos o = baseOrigin(d);
        Vec3d drop = new Vec3d(o.getX() + 0.5, o.getY() + 1, o.getZ() + 44.5);
        ScpEntity e = makeScp(w, d, code, ScpEntity.ARRIVING, drop);
        if (e == null) return;
        e.assignCell(Structures.cellCenter(o, cell), Structures.cameraPos(o, cell));
        for (int i = 0; i < 2; i++) spawnNpc(w, d, owner, StaffEntity.GUARD, drop.add(i * 2 - 1, 0, 2), true, e.getUuid());
        spawnNpc(w, d, owner, StaffEntity.MTF, drop.add(0, 0, 3), true, e.getUuid());
        w.spawnParticles(ParticleTypes.END_ROD, drop.x, drop.y + 1, drop.z, 30, 0.6, 1.0, 0.6, 0.05);
    }

    private static void startExperiment(ServerWorld w, FoundationData d, UUID owner, int code, int cell) {
        if (!d.baseBuilt || cell < 0 || cell >= d.cellSlots()) return;
        BlockPos o = baseOrigin(d);
        Vec3d staging = new Vec3d(o.getX() - 30.5, o.getY() + 1, o.getZ() - 5.5);
        ScpEntity target = null;
        Vec3d center = Structures.cellCenter(o, cell);
        Box search = new Box(center.x - 5, center.y - 3, center.z - 5, center.x + 5, center.y + 5, center.z + 5);
        for (ScpEntity e : w.getEntitiesByClass(ScpEntity.class, search, s -> s.getCode() == code && s.getState() == ScpEntity.CONTAINED)) { target = e; break; }
        if (target == null) {
            target = makeScp(w, d, code, ScpEntity.CONTAINED, center);
            if (target != null) target.assignCell(center, Structures.cameraPos(o, cell));
        }
        if (target == null) { d.dclass++; d.log("Процедура отменена: объект содержания недоступен."); return; }
        List<StaffEntity> available = w.getEntitiesByClass(StaffEntity.class, baseBox(d),
                e -> e.getRole() == StaffEntity.DCLASS && !e.isTemp() && e.isAlive() && owner.equals(e.getOwner()));
        if (available.isEmpty()) {
            d.dclass++; d.log("Процедура отменена: в блоке Класса-D нет доступного заключённого."); return;
        }
        StaffEntity subject = available.get(0);
        subject.beginEscort(target.getUuid());
        StaffEntity doctor = spawnNpc(w, d, owner, StaffEntity.SCIENTIST, subject.getPos().add(1, 0, 1), true, subject.getUuid());
        for (int i = 0; i < 2; i++) spawnNpc(w, d, owner, StaffEntity.GUARD, subject.getPos().add(i * 2 - 1, 0, 2), true, target.getUuid());
        if (doctor == null) {
            subject.cancelEscort();
            d.dclass++; d.log("Процедура отменена: не удалось назначить врача."); return;
        }
        subject.setCustomName(Text.literal("Класс-D — испытуемый"));
        doctor.setCustomName(Text.literal("Врач-исследователь"));
        d.log("ГРУППА ВЫШЛА: врач сопровождает испытуемого через шлюзы к " + d.nameOf(code) + ".");
    }

    /** Вызывается один раз, когда испытуемый дошёл до камеры. */
    public static void completeExperiment(ServerWorld w, UUID owner, ScpEntity target, StaffEntity subject) {
        if (owner == null || !subject.isAlive()) return;
        FoundationState state = FoundationState.get(w.getServer());
        FoundationData d = state.of(owner);
        int code = target.getCode(), cls = d.clsOf(code);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double mortality = Math.max(0.05, new double[]{0.25, 0.50, 0.80}[cls] - d.level * 0.02 - d.security * 0.0015 - (d.has(8) ? 0.08 : 0));
        int rp = (int)((new int[]{4, 10, 25}[cls] + r.nextInt(5)) * (1 + d.staff() * 0.01) * (d.has(1) ? 1.25 : 1.0));
        long gain = new long[]{8_000, 25_000, 70_000}[cls];
        d.experiments++; d.research += rp; d.money += gain; d.favor = Math.min(100, d.favor + 1);
        boolean fatal = r.nextDouble() < mortality;
        if (fatal) {
            d.dclassDead++;
            d.log("ОПЫТ ЗАВЕРШЁН: " + d.nameOf(code) + " — испытуемый погиб. +" + rp + " ОИ, " + FoundationData.fmt(gain) + ".");
        } else {
            d.log("ОПЫТ ЗАВЕРШЁН: " + d.nameOf(code) + " — испытуемый выжил и возвращён в блок Класса-D. +" + rp + " ОИ, " + FoundationData.fmt(gain) + ".");
            subject.discard();
            spawnNpc(w, d, owner, StaffEntity.DCLASS, new Vec3d(d.baseX - 30.5, d.baseY + 1, d.baseZ - 5.5), false, null);
            d.dclass++;
        }
        if (fatal) subject.discard();
        if (cls == 2 && d.scientists > 0 && r.nextDouble() < 0.12) {
            d.scientists--; d.favor = Math.max(0, d.favor - 2);
            d.log("КРИТИЧЕСКИЙ ИНЦИДЕНТ: врач погиб во время процедуры.");
        }
        for (StaffEntity e : w.getEntitiesByClass(StaffEntity.class, subject.getBoundingBox().expand(16), n -> n.isTemp() && n.getOwner() != null && n.getOwner().equals(owner))) e.discard();
        state.markDirty();
    }

    private static void breachCell(ServerWorld w, FoundationData d, int cell) {
        if (!d.baseBuilt || cell < 0 || cell >= d.cellSlots() || d.cells[cell] == 0) return;
        Vec3d center = Structures.cellCenter(baseOrigin(d), cell);
        Box targetCell = new Box(center.x - 4, center.y - 3, center.z - 4, center.x + 4, center.y + 5, center.z + 4);
        for (ScpEntity e : w.getEntitiesByClass(ScpEntity.class, targetCell,
                s -> s.getState() == ScpEntity.CONTAINED && s.getCode() == d.cells[cell] - 1)) {
            e.breach(); return;
        }
    }

    /** Захват найденной в мире аномалии маяком. Возвращает текст ошибки или null. */
    public static String captureWild(ServerPlayerEntity p, FoundationData d, ScpEntity scp) {
        if (!d.baseBuilt) return "База ещё не построена.";
        if (d.anomalies() >= d.capacity()) return "Нет свободных камер.";
        int cell = -1;
        for (int i = 0; i < d.cellSlots(); i++) if (d.cells[i] == 0) { cell = i; break; }
        if (cell < 0) return "Постройте сектор содержания.";
        ServerWorld w = p.getServerWorld(); BlockPos o = baseOrigin(d);
        d.cells[cell] = scp.getCode() + 1;
        scp.assignCell(Structures.cellCenter(o, cell), Structures.cameraPos(o, cell));
        scp.setState(ScpEntity.ARRIVING);
        for (int i = 0; i < 2; i++) spawnNpc(w, d, p.getUuid(), StaffEntity.GUARD, scp.getPos().add(i * 2 - 1, 0, 2), true, scp.getUuid());
        spawnNpc(w, d, p.getUuid(), StaffEntity.MTF, scp.getPos().add(0, 0, 3), true, scp.getUuid());
        d.log("Найденная аномалия захвачена: " + d.nameOf(scp.getCode()) + ". Группа сопровождает её в камеру.");
        return null;
    }

    // ---------- обслуживание раз в «день» ----------
    public static void upkeep(ServerPlayerEntity p, FoundationData d) {
        if (!d.baseBuilt) return;
        ServerWorld w = p.getServerWorld(); BlockPos o = baseOrigin(d);
        if (!w.isChunkLoaded(o) || !w.isChunkLoaded(o.add(30, 0, 30)) || !w.isChunkLoaded(o.add(-30, 0, -30)) || !w.isChunkLoaded(o.add(0, 0, 38))) return;
        Box box = baseBox(d);
        int[] target = {d.scientists, Math.min(d.guards(), 14), 0, Math.min(d.mtf * 2, 12), d.engineers};
        for (int role : new int[]{0, 1, 3, 4}) {
            List<StaffEntity> have = w.getEntitiesByClass(StaffEntity.class, box, e -> e.getRole() == role && !e.isTemp() && e.isAlive());
            for (int i = have.size(); i < target[role]; i++) spawnNpc(w, d, p.getUuid(), role, yardPos(d), false, null);
            for (int i = target[role]; i < have.size(); i++) have.get(i).discard();
        }
        List<StaffEntity> ds = w.getEntitiesByClass(StaffEntity.class, box, e -> e.getRole() == 2 && !e.isTemp() && e.isAlive());
        for (int i = d.dclass; i < ds.size(); i++) ds.get(i).discard();
        // восстановление камер: SCP без сущности (после багов/чанков) появляется заново
        for (int i = 0; i < d.cellSlots(); i++) {
            if (d.cells[i] == 0) continue;
            final int code = d.cells[i] - 1;
            List<ScpEntity> found = w.getEntitiesByClass(ScpEntity.class, box.expand(40), e -> e.getCode() == code && e.getState() != ScpEntity.WILD);
            if (found.isEmpty() && w.isChunkLoaded(new BlockPos((int) Structures.cellCenter(o, i).x, o.getY(), (int) Structures.cellCenter(o, i).z))) {
                ScpEntity e = makeScp(w, d, code, ScpEntity.CONTAINED, Structures.cellCenter(o, i));
                if (e != null) e.assignCell(Structures.cellCenter(o, i), Structures.cameraPos(o, i));
            }
        }
        // дикая аномалия рядом с игроком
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
