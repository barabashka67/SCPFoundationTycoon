package dev.scp.tycoon;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

public class ScpTycoon implements ModInitializer {
    public static final String ID = "scptycoon";

    public static Identifier id(String path) { return new Identifier(ID, path); }

    @Override
    public void onInitialize() {
        ModBlocks.register();
        ModEntities.register();
        Net.registerServer();
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((disp, access, env) -> Commands.register(disp));

        // Экономический цикл
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Scheduler.tick(); Experiment.tickAll(server); Arena.tickAll(server); Cutscene.tickAll(server); Events.tick(server);
            if (server.getTicks() % FoundationData.CYCLE_TICKS != 0) return;
            FoundationState st = FoundationState.get(server);
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                FoundationData d = st.of(p.getUuid());
                d.runCycle();
                WorldOps.run(p, d);
                WorldOps.upkeep(p, d);
                Net.sendState(p, d, -1);
            }
            st.markDirty();
        });

        // Выход из мира: сцены и отложенные задачи не должны переезжать в другой мир
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Cutscene.end(handler.getPlayer()));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            Scheduler.clear(); Experiment.clear(); Arena.clear(); Cutscene.clear(); Events.POWER_OUT = false;
        });

        // Вход игрока: выдаём стартовый набор один раз и синхронизируем состояние
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity p = handler.getPlayer();
            FoundationState st = FoundationState.get(server);
            FoundationData d = st.of(p.getUuid());
            if (!d.welcomed) {
                d.welcomed = true;
                d.log("Вы назначены Директором Фонда. Совет О5 ждёт результатов.");
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.BEACON, 2));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.SECURITY_CAMERA.asItem(), 2));
                p.sendMessage(Text.literal("Добро пожаловать, Директор. Ищем ровное место и строим Фонд…").formatted(Formatting.RED), false);
                WorldOps.ensureBase(p, d);
                st.markDirty();
                p.sendMessage(Text.literal("Консоль Директора — в штабе (север базы), либо клавиша K. /scp help — тестовые команды.").formatted(Formatting.GOLD), false);
            }
            // восстановление после выхода посреди сцены или стройки
            if (p.isSpectator() && !server.isHardcore()) p.changeGameMode(server.getDefaultGameMode());
            if (d.baseBuilt) {
                d.doors = 0; WorldOps.syncDoors(p.getServerWorld(), d);
                for (int i = 0; i < Structures.SECS.length; i++)
                    if ((d.building & (1 << i)) != 0) d.pending.add(new int[]{FoundationData.OP_BUILD, i, 0});
                WorldOps.run(p, d);
            }
            Net.sendState(p, d, -1);
        });
    }
}
