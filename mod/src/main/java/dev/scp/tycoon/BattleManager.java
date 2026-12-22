package dev.scp.tycoon;

import dev.scp.tycoon.entity.ScpEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Сценарий контролируемого столкновения двух содержимых SCP. */
public final class BattleManager {
    private static final Map<UUID, Fight> ACTIVE = new HashMap<>();
    private BattleManager() { }
    private static final class Fight {
        final UUID owner, first, second;
        final int firstCell, secondCell;
        int ticks;
        boolean combatStarted;
        Fight(UUID owner, ScpEntity a, ScpEntity b, int ac, int bc) {
            this.owner = owner; first = a.getUuid(); second = b.getUuid(); firstCell = ac; secondCell = bc;
        }
    }

    public static void start(ServerWorld world, FoundationData data, UUID owner, int firstCell, int secondCell) {
        if (ACTIVE.containsKey(owner)) { data.log("У вас уже идёт испытание SCP."); return; }
        ScpEntity a = find(world, data, firstCell), b = find(world, data, secondCell);
        if (a == null || b == null) { data.log("Не удалось найти обе аномалии в камерах."); return; }
        if (data.alert >= 2 || data.outage > 0) { data.log("Испытание запрещено при тревоге или блэкауте."); return; }
        Vec3d arena = Structures.under(WorldOps.baseOrigin(data)).toCenterPos().add(0, 1, 0);
        a.refreshPositionAndAngles(arena.x - 4, arena.y, arena.z, 0, 0);
        b.refreshPositionAndAngles(arena.x + 4, arena.y, arena.z, 180, 0);
        a.setState(ScpEntity.BREACHED); b.setState(ScpEntity.BREACHED);
        ACTIVE.put(owner, new Fight(owner, a, b, firstCell, secondCell));
        data.setDoor(firstCell, 0, false); data.setDoor(firstCell, 1, false);
        data.setDoor(secondCell, 0, false); data.setDoor(secondCell, 1, false);
        for (ServerPlayerEntity p : world.getPlayers()) p.sendMessage(Text.literal("§4[О5] Протокол испытания активирован. Персонал эвакуирован с арены."), false);
        world.playSound(null, a.getBlockPos(), net.minecraft.sound.SoundEvents.BLOCK_BELL_USE,
                net.minecraft.sound.SoundCategory.HOSTILE, 1.0f, 0.5f);
        data.log("Началась подготовка арены для столкновения двух SCP.");
    }

    private static ScpEntity find(ServerWorld world, FoundationData data, int cell) {
        for (ScpEntity e : world.getEntitiesByClass(ScpEntity.class, WorldOps.baseBox(data),
                x -> x.getCellIndex() == cell && x.getState() == ScpEntity.CONTAINED)) return e;
        return null;
    }

    public static void tick(MinecraftServer server) {
        if (ACTIVE.isEmpty() || server.getTicks() % 20 != 0) return;
        ServerWorld world = server.getOverworld();
        ACTIVE.entrySet().removeIf(entry -> {
            Fight f = entry.getValue();
            ScpEntity a = world.getEntity(f.first) instanceof ScpEntity e && e.isAlive() ? e : null;
            ScpEntity b = world.getEntity(f.second) instanceof ScpEntity e && e.isAlive() ? e : null;
            FoundationData d = FoundationState.get(server).of(f.owner);
            f.ticks++;
            if (!f.combatStarted && a != null && b != null) {
                if (f.ticks == 1) announce(world, "§eСцена 1/3: наблюдатели заняли места за бронированным стеклом.");
                if (f.ticks == 3) announce(world, "§6Сцена 2/3: шлюзы арены закрыты. Запись камер включена.");
                if (f.ticks == 5) {
                    announce(world, "§cСцена 3/3: внутренний шлюз открыт. Начать столкновение!");
                    a.beginDuel(); b.beginDuel(); f.combatStarted = true;
                }
                return false;
            }
            if (a != null && b != null) return false;
            if (a != null) a.endDuel();
            if (b != null) b.endDuel();
            int winnerCell = a == null ? f.secondCell : f.firstCell;
            d.research += 25; d.money += 25_000; d.favor = Math.max(0, d.favor - 1);
            d.log("Испытание завершено. Победитель: " + d.nameOf(d.cells[winnerCell] - 1) + ". Награда $25K и 25 ОИ.");
            FoundationState.get(server).markDirty();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(f.owner);
            if (player != null) {
                player.sendMessage(Text.literal("§aИспытание завершено. Победитель определён. +$25,000 и +25 ОИ."), false);
                Net.sendState(player, d, -1);
            }
            return true;
        });
    }

    private static void announce(ServerWorld world, String message) {
        for (ServerPlayerEntity p : world.getPlayers()) p.sendMessage(Text.literal(message), false);
    }
}
