package dev.scp.tycoon;

import dev.scp.tycoon.entity.StaffEntity;
import net.minecraft.block.Blocks;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Мировая часть событий: блэкаут, пожар, бунт, поломка камеры, сирена тревоги. */
public final class Events {
    public static volatile boolean POWER_OUT;
    private static final String[] PA = {
        "Персоналу напоминают: не смотрите в глаза тому, чего не понимаете.", "Смена караула в секторах содержания.",
        "Класс-D, вернитесь в свои камеры.", "Доктор Кляйн, вас ожидают в лаборатории.", "Плановая проверка шлюзов завершена.",
        "Обо всех аномальных звуках сообщайте охране.", "Столовая закрыта. Причина засекречена."};
    private Events() { }

    /** Вызывается при наступлении события (ev &lt; 0 — завершение). */
    public static void apply(ServerWorld w, ServerPlayerEntity p, FoundationData d, int ev) {
        BlockPos o = WorldOps.baseOrigin(d), u = Structures.under(o);
        switch (Math.abs(ev)) {
            case FoundationData.EV_RIOT -> {
                List<StaffEntity> ds = w.getEntitiesByClass(StaffEntity.class, WorldOps.baseBox(d), e -> e.getRole() == StaffEntity.DCLASS && !e.isTemp() && e.isAlive());
                if (ev < 0) { for (StaffEntity e : ds) if (e.rioter) e.setRioter(false); return; }
                int n = Math.max(2, ds.size() * 2 / 5);
                for (int i = 0; i < n && i < ds.size(); i++) ds.get(i).setRioter(true);
                p.sendMessage(net.minecraft.text.Text.literal("§c⚠ БУНТ КЛАССА-D в блоке содержания! Охрана и МОГ реагируют."), false);
            }
            case FoundationData.EV_RAID -> WorldOps.startRaid(w, d, p.getUuid());
            case FoundationData.EV_BLACKOUT -> p.sendMessage(net.minecraft.text.Text.literal("§e⚠ БЛЭКАУТ: питание отключено, камеры и шлюзы не работают!"), false);
            case FoundationData.EV_FIRE -> p.sendMessage(net.minecraft.text.Text.literal("§6⚠ ПОЖАР в генераторной!"), false);
            case FoundationData.EV_INSPECT -> p.sendMessage(net.minecraft.text.Text.literal("§bПроверка Совета О5 завершена — см. журнал."), false);
            case FoundationData.EV_CAMERA -> {
                for (int tries = 0; tries < 12; tries++) {
                    int c = ThreadLocalRandom.current().nextInt(Math.max(1, d.cellSlots()));
                    BlockPos cam = Structures.cameraPos(u, c);
                    if (d.cells[c] != 0 && w.getBlockState(cam).isOf(ModBlocks.SECURITY_CAMERA)) {
                        w.setBlockState(cam, Blocks.AIR.getDefaultState(), 3);
                        d.log("Камера наблюдения в камере " + (c + 1) + " разбита!");
                        p.sendMessage(net.minecraft.text.Text.literal("§c⚠ Вышла из строя камера наблюдения в камере " + (c + 1) + "!"), false);
                        if (d.engineers > 0) Scheduler.after(1200, () -> { if (w.getBlockState(cam).isAir()) w.setBlockState(cam, ModBlocks.SECURITY_CAMERA.getDefaultState(), 3); });
                        break;
                    }
                }
            }
            default -> { }
        }
    }

    public static void repairCamera(ServerWorld w, FoundationData d, int cell) {
        BlockPos cam = Structures.cameraPos(Structures.under(WorldOps.baseOrigin(d)), cell);
        if (d.cells[cell] != 0 && w.getBlockState(cam).isAir()) { w.setBlockState(cam, ModBlocks.SECURITY_CAMERA.getDefaultState(), 3); d.log("Камера наблюдения в камере " + (cell + 1) + " восстановлена."); }
    }

    /** Раз в секунду: питание, темнота, огонь, сирена. */
    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 20 != 0) return;
        FoundationState st = FoundationState.get(server);
        boolean out = false;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            FoundationData d = st.of(p.getUuid());
            if (!d.baseBuilt) continue;
            ServerWorld w = p.getServerWorld();
            BlockPos o = WorldOps.baseOrigin(d), u = Structures.under(o);
            if (d.outage > 0) {
                out = true;
                if (p.getY() < o.getY() - 6) p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60, 0, false, false));
            }
            if (d.fire > 0) {
                double x = u.getX() - 15, z = u.getZ() - 17;
                w.spawnParticles(ParticleTypes.FLAME, x, u.getY() + 1.5, z, 25, 2, 1, 2, 0.02);
                w.spawnParticles(ParticleTypes.LARGE_SMOKE, x, u.getY() + 3, z, 15, 2, 1, 2, 0.02);
            }
            if (d.alert >= 3 && server.getTicks() % 60 == 0) p.playSound(SoundEvents.BLOCK_BELL_USE, SoundCategory.MASTER, 1.0f, 0.5f);
            else if (d.alert == 2 && server.getTicks() % 120 == 0) p.playSound(SoundEvents.BLOCK_BELL_USE, SoundCategory.MASTER, 0.7f, 0.8f);
            // атмосфера подземелья и объявления по громкой связи
            if (p.getY() < o.getY() - 6) {
                if (server.getTicks() % 200 == 0) p.playSound(SoundEvents.BLOCK_BEACON_AMBIENT, SoundCategory.AMBIENT, 0.35f, 0.6f);
                if (server.getTicks() % 1800 == 0) {
                    String msg = PA[ThreadLocalRandom.current().nextInt(PA.length)];
                    p.sendMessage(net.minecraft.text.Text.literal("§8[Громкая связь] §7" + msg), false);
                    p.playSound(SoundEvents.BLOCK_BELL_RESONATE, SoundCategory.AMBIENT, 0.5f, 1.3f);
                }
            }
        }
        POWER_OUT = out;
    }
}
