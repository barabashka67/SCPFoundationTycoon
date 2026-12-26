package dev.scp.tycoon;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.scp.tycoon.entity.ScpEntity;
import dev.scp.tycoon.entity.StaffEntity;
import net.minecraft.command.CommandSource;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.Arrays;

/** Тестовые команды /scp ... (работают без включённых читов). */
public final class Commands {
    private Commands() { }

    private static FoundationData data(ServerPlayerEntity p) { return FoundationState.get(p.server).of(p.getUuid()); }

    private static void done(ServerPlayerEntity p, FoundationData d, String msg) {
        WorldOps.run(p, d);
        FoundationState.get(p.server).markDirty();
        Net.sendState(p, d, -1);
        p.sendMessage(Text.literal("§a[SCP] " + msg), false);
    }

    public static void register(CommandDispatcher<ServerCommandSource> disp) {
        var kinds = Arrays.stream(Scp.values()).map(s -> s.key).toList();
        disp.register(CommandManager.literal("scp")
            .then(CommandManager.literal("help").executes(c -> {
                c.getSource().sendFeedback(() -> Text.literal("§e/scp money|research|level|favor <n> · fullbase · sandbox · event <1-6> · alert <0-3> · spawn <scp> · wild · cell <scp> · npc <0-6> <n> · heli · breach · tp · rebuild · reset · list"), false);
                return 1;
            }))
            .then(CommandManager.literal("money").then(CommandManager.argument("n", IntegerArgumentType.integer()).executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p); d.money += IntegerArgumentType.getInteger(c, "n"); done(p, d, "Баланс: " + FoundationData.fmt(d.money)); return 1; })))
            .then(CommandManager.literal("research").then(CommandManager.argument("n", IntegerArgumentType.integer()).executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p); d.research += IntegerArgumentType.getInteger(c, "n"); done(p, d, "ОИ: " + d.research); return 1; })))
            .then(CommandManager.literal("favor").then(CommandManager.argument("n", IntegerArgumentType.integer(0, 100)).executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p); d.favor = IntegerArgumentType.getInteger(c, "n"); done(p, d, "Доверие О5: " + d.favor); return 1; })))
            .then(CommandManager.literal("level").then(CommandManager.argument("n", IntegerArgumentType.integer(1, FoundationData.MAX_LEVEL)).executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p); d.level = IntegerArgumentType.getInteger(c, "n"); done(p, d, "Уровень Фонда: " + d.level); return 1; })))
            .then(CommandManager.literal("fullbase").executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p);
                WorldOps.ensureBase(p, d);
                d.level = Math.max(d.level, 8); d.sectors = (1 << Structures.SECS.length) - 1; d.building = 0;
                d.scientists = 8; d.engineers = 4; d.dclass = 24; d.mtf = 3; d.security = 80; d.money = Math.max(d.money, 5_000_000);
                var w = p.getServerWorld(); WorldOps.rebuildAll(w, d);
                java.util.Arrays.fill(d.cells, 0);
                int[] show = {5, 0, 1, 2, 7, 10, 3, 8, 9, 4, 6, 11, 0, 5, 10, 11, 6, 7};
                for (var e : w.getEntitiesByClass(ScpEntity.class, WorldOps.baseBox(d), x -> x.getState() != ScpEntity.WILD)) e.discard();
                for (int i = 0; i < FoundationData.MAX_CELLS; i++) {
                    d.cells[i] = show[i % show.length] % Scp.values().length + 1; d.cellStat[i] = 1;
                    ScpEntity e = WorldOps.makeScp(w, d, d.cells[i] - 1, ScpEntity.CONTAINED, Structures.cellCenter(WorldOps.under(d), i));
                    if (e != null) WorldOps.assign(e, d, i);
                }
                d.starter = 31; d.log("Тестовая команда: построен полный Фонд.");
                WorldOps.upkeep(p, d);
                done(p, d, "Полный Фонд готов. /scp tp — телепорт к базе, лифт — ПКМ по площадке."); return 1; }))
            .then(CommandManager.literal("sandbox").executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p); d.act(20, 0); done(p, d, d.sandbox ? "Песочница включена." : "Кампания включена."); return 1; }))
            .then(CommandManager.literal("event").then(CommandManager.argument("n", IntegerArgumentType.integer(1, 6)).executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p); d.startEvent(IntegerArgumentType.getInteger(c, "n")); done(p, d, "Событие запущено (1 блэкаут, 2 пожар, 3 бунт, 4 проверка, 5 камера, 6 нападение)."); return 1; })))
            .then(CommandManager.literal("alert").then(CommandManager.argument("n", IntegerArgumentType.integer(0, 3)).executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p); d.act(14, IntegerArgumentType.getInteger(c, "n")); done(p, d, "Тревога изменена."); return 1; })))
            .then(CommandManager.literal("spawn").then(CommandManager.argument("scp", StringArgumentType.word())
                .suggests((c, b) -> CommandSource.suggestMatching(kinds, b)).executes(c -> {
                    ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p);
                    Scp s = Scp.byKey(StringArgumentType.getString(c, "scp"));
                    if (s == null) { c.getSource().sendError(Text.literal("Неизвестная аномалия. Список: /scp list")); return 0; }
                    Vec3d at = p.getPos().add(p.getRotationVec(1f).multiply(4, 0, 4));
                    WorldOps.makeScp(p.getServerWorld(), d, s.ordinal(), ScpEntity.WILD, at);
                    done(p, d, s.title + " создан рядом (дикий)."); return 1; })))
            .then(CommandManager.literal("cell").then(CommandManager.argument("scp", StringArgumentType.word())
                .suggests((c, b) -> CommandSource.suggestMatching(kinds, b)).executes(c -> {
                    ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p);
                    Scp s = Scp.byKey(StringArgumentType.getString(c, "scp"));
                    if (s == null) return 0;
                    int cell = -1; for (int i = 0; i < d.cellSlots(); i++) if (d.cells[i] == 0) { cell = i; break; }
                    if (cell < 0) { c.getSource().sendError(Text.literal("Нет свободной камеры (постройте сектор содержания).")); return 0; }
                    d.cells[cell] = s.ordinal() + 1; d.cellStat[cell] = 3; d.pending.add(new int[]{FoundationData.OP_SCP, s.ordinal(), cell});
                    done(p, d, s.title + " везут в камеру " + (cell + 1) + "."); return 1; })))
            .then(CommandManager.literal("wild").executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); WorldOps.spawnWild(p, data(p)); return 1; }))
            .then(CommandManager.literal("npc").then(CommandManager.argument("role", IntegerArgumentType.integer(0, 6)).then(CommandManager.argument("n", IntegerArgumentType.integer(1, 20)).executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p);
                for (int i = 0; i < IntegerArgumentType.getInteger(c, "n"); i++)
                    WorldOps.spawnNpc(p.getServerWorld(), d, p.getUuid(), IntegerArgumentType.getInteger(c, "role"), p.getPos().add(i % 4, 0, i / 4 + 2), true, null);
                p.sendMessage(Text.literal("§a[SCP] NPC созданы (временные)."), false); return 1; }))))
            .then(CommandManager.literal("heli").executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p);
                WorldOps.callHelicopter(p.getServerWorld(), d, p.getUuid(), 6); p.sendMessage(Text.literal("§a[SCP] Вертолёт вылетел."), false); return 1; }))
            .then(CommandManager.literal("breach").executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p);
                for (int i = 0; i < d.cellSlots(); i++) if (d.cells[i] != 0) { d.pending.add(new int[]{FoundationData.OP_BREACH, i, 0}); break; }
                done(p, d, "Прорыв спровоцирован."); return 1; }))
            .then(CommandManager.literal("tp").executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p);
                if (!d.baseBuilt) { c.getSource().sendError(Text.literal("База ещё не построена.")); return 0; }
                BlockPos o = WorldOps.baseOrigin(d); p.teleport(p.getServerWorld(), o.getX() + 0.5, o.getY() + 1, o.getZ() + 30.5, p.getYaw(), p.getPitch()); return 1; }))
            .then(CommandManager.literal("rebuild").executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p);
                if (d.baseBuilt) WorldOps.rebuildAll(p.getServerWorld(), d); return 1; }))
            .then(CommandManager.literal("reset").executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); FoundationData d = data(p);
                d.money = 250_000; d.research = 0; d.level = 1; d.favor = 50; d.starter = 0; d.sectors = 0; d.building = 0; d.tech = 0; d.alert = 0; d.scientists = 0; d.engineers = 0; d.dclass = 0; d.mtf = 0;
                java.util.Arrays.fill(d.cells, 0); d.log("Прогресс сброшен (постройки в мире остаются).");
                done(p, d, "Прогресс Фонда сброшен."); return 1; }))
            .then(CommandManager.literal("list").executes(c -> {
                for (Scp s : Scp.values()) c.getSource().sendFeedback(() -> Text.literal(s.key + " — " + s.title + " [" + Scp.CLS_NAMES[s.cls] + ", ур." + s.tier + "]"), false);
                return 1; })));
    }
}
