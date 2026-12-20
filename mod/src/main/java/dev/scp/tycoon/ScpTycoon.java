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
        ModBlocks.register();
        Net.registerServer();

        // Поиск SCP-173 в мире: аномалия может появиться в тёмных подземных местах.
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            if (world.getTime() % 200L != 0L || world.getPlayers().isEmpty()) return;
            if (world.getRandom().nextInt(900) != 0) return;
            ServerPlayerEntity target = world.getPlayers().get(world.getRandom().nextInt(world.getPlayers().size()));
            int dx = world.getRandom().nextBetween(-28, 28);
            int dz = world.getRandom().nextBetween(-28, 28);
            if (Math.abs(dx) + Math.abs(dz) < 12) return;
            net.minecraft.util.math.BlockPos pos = target.getBlockPos().add(dx, 0, dz);
            pos = world.getTopPosition(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, pos);
            if (world.getLightLevel(pos) > 7 || !world.getBlockState(pos).isAir()
                    || !world.getBlockState(pos.up()).isAir()
                    || !world.getBlockState(pos.down()).isSolidBlock(world, pos.down())) return;
            int anomalyRoll = world.getRandom().nextInt(3);
            if (anomalyRoll == 0) ModEntities.SCP_173.spawn(world, pos, net.minecraft.entity.SpawnReason.EVENT);
            else if (anomalyRoll == 1) ModEntities.SCP_049.spawn(world, pos, net.minecraft.entity.SpawnReason.EVENT);
            else ModEntities.SCP_096.spawn(world, pos, net.minecraft.entity.SpawnReason.EVENT);
        });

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
