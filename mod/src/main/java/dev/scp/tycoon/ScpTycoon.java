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
            FoundationState st = FoundationState.get(server);
            if (server.getTicks() % 20 == 0) {
                for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) WorldOps.tickConstruction(p, st.of(p.getUuid()));
                st.markDirty();
            }
            if (server.getTicks() % FoundationData.CYCLE_TICKS != 0) return;
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                FoundationData d = st.of(p.getUuid());
                d.runCycle();
                WorldOps.run(p, d);
                WorldOps.upkeep(p, d);
                Net.sendState(p, d, -1);
            }
            st.markDirty();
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
            Net.sendState(p, d, -1);
        });
    }
}
