package dev.scp.tycoon;

import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/** Кинематографичная камера: игрок на время сцены становится наблюдателем и летит по маршруту. Shift — пропустить. */
public final class Cutscene {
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
