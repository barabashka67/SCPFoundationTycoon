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

        // Поиск SCP-173 в мире: аномалия может появиться в тёмных подземных местах.
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            if (world.getTime() % 200L != 0L || world.getPlayers().isEmpty()) return;
            if (world.getRandom().nextInt(70) != 0) return;
            ServerPlayerEntity target = world.getPlayers().get(world.getRandom().nextInt(world.getPlayers().size()));
            net.minecraft.util.math.BlockPos pos = null;
            for (int attempt = 0; attempt < 12; attempt++) {
                int dx = world.getRandom().nextBetween(-24, 24);
                int dz = world.getRandom().nextBetween(-24, 24);
                if (Math.abs(dx) + Math.abs(dz) < 10) continue;
                int dy = target.getY() > world.getSeaLevel() ? -world.getRandom().nextBetween(8, 28) : world.getRandom().nextBetween(-6, 6);
                net.minecraft.util.math.BlockPos candidate = target.getBlockPos().add(dx, dy, dz);
                net.minecraft.util.math.BlockPos facilitySpawn = world.getSpawnPos();
                // Random encounters must never materialize inside or beside the player's starting site.
                if (candidate.getSquaredDistance(facilitySpawn) < 96.0D * 96.0D) continue;
                if (candidate.getY() <= world.getBottomY() + 2 || candidate.getY() >= world.getTopY() - 2) continue;
                if (world.getLightLevel(candidate) <= 7 && world.getBlockState(candidate).isAir()
                        && world.getBlockState(candidate.up()).isAir()
                        && world.getBlockState(candidate.down()).isSolidBlock(world, candidate.down())) {
                    pos = candidate;
                    break;
                }
            }
            if (pos == null) return;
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
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.CONTAINMENT_CELL.asItem(), 4));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.RESEARCH_TERMINAL.asItem()));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.STEEL_PLATE.asItem(), 64));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.INDUSTRIAL_LIGHT.asItem(), 16));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.CCTV_CAMERA.asItem(), 4));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.CCTV_MONITOR.asItem(), 1));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.POWER_GENERATOR.asItem(), 1));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.SCIENTIST_SPAWN_EGG, 2));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.GUARD_SPAWN_EGG, 2));
                p.getInventory().offerOrDrop(new ItemStack(ModBlocks.CLASS_D_SPAWN_EGG, 2));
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
