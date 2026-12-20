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
        FabricDefaultAttributeRegistry.register(ModEntities.SCP_049, ModEntities.create049Attributes());
        FabricDefaultAttributeRegistry.register(ModEntities.SCP_096, ModEntities.create096Attributes());
        FabricDefaultAttributeRegistry.register(ModEntities.SCIENTIST, ModEntities.createNpcAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.CLASS_D, ModEntities.createNpcAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.GUARD, ModEntities.createGuardAttributes());
        ModBlocks.register();
        Net.registerServer();

        // SCP больше не появляются случайно. Поиск и эвакуация запускаются из консоли директора.

        // Экономический цикл
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % FoundationData.CYCLE_TICKS != 0) return;
            FoundationState st = FoundationState.get(server);
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                FoundationData d = st.of(p.getUuid());
                int oldStaff = d.staff;
                int oldDClass = d.dclass;
                d.runCycle();
                if (d.dclass < oldDClass) FoundationBuilder.removeRecruits(server.getOverworld(), d, 2, oldDClass - d.dclass);
                if (d.staff < oldStaff) {
                    int losses = oldStaff - d.staff;
                    int removed = FoundationBuilder.removeRecruits(server.getOverworld(), d, 0, losses);
                    if (removed < losses) FoundationBuilder.removeRecruits(server.getOverworld(), d, 1, losses - removed);
                }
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
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.RESEARCH_TERMINAL.asItem()));
                st.markDirty();
                p.sendMessage(Text.literal("Добро пожаловать, Директор. Нажмите K или ПКМ по Консоли Директора.").formatted(Formatting.RED), false);
            }
            boolean newFacility = !d.facilityBuilt;
            FoundationBuilder.ensureStarter(server.getOverworld(), d);
            st.markDirty();
            if (newFacility) {
                p.sendMessage(Text.literal("Стартовый объект Фонда создан рядом с точкой спавна. Консоль Директора → вкладка «Объект» для улучшений.").formatted(Formatting.GOLD), false);
                if (p.getServerWorld() == server.getOverworld())
                    p.requestTeleport(d.facilityX + 8.5D, d.facilityY + 1.0D, d.facilityZ + 6.5D);
            }
            Net.sendState(p, d, -1);
        });
    }
}
