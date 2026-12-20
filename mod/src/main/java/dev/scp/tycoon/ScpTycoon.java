package dev.scp.tycoon;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.item.ItemStack;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import dev.scp.tycoon.entity.ModEntities;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

public class ScpTycoon implements ModInitializer {
    public static final String ID = "scptycoon";

    public static Identifier id(String path) { return new Identifier(ID, path); }

    @Override
    public void onInitialize() {
        ModEntities.register();
        FabricDefaultAttributeRegistry.register(ModEntities.SCP_173, ModEntities.create173Attributes());
        ModBlocks.register();
        Net.registerServer();

        // Экономический цикл
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % FoundationData.CYCLE_TICKS != 0) return;
            FoundationState st = FoundationState.get(server);
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                FoundationData d = st.of(p.getUuid());
                d.runCycle();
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
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.DIRECTOR_CONSOLE.asItem()));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.CONTAINMENT_CELL.asItem(), 4));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.RESEARCH_TERMINAL.asItem()));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.STEEL_PLATE.asItem(), 64));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.INDUSTRIAL_LIGHT.asItem(), 16));
                st.markDirty();
                p.sendMessage(Text.literal("Добро пожаловать, Директор. Нажмите K или ПКМ по Консоли Директора.").formatted(Formatting.RED), false);
            }
            Net.sendState(p, d, -1);
        });
    }
}
