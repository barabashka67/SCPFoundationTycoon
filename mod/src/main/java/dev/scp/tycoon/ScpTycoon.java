package dev.scp.tycoon;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import dev.scp.tycoon.entity.ModEntities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.item.ItemStack;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

public class ScpTycoon implements ModInitializer {
    public static final String ID = "scptycoon";
    public static Identifier id(String path) { return new Identifier(ID, path); }

    @Override
    public void onInitialize() {
        ModEntities.register();
        FabricDefaultAttributeRegistry.register(ModEntities.SCP_173, ModEntities.create173Attributes());
        FabricDefaultAttributeRegistry.register(ModEntities.SCP_049, ModEntities.create049Attributes());
        FabricDefaultAttributeRegistry.register(ModEntities.SCP_096, ModEntities.create096Attributes());
        for (var anomaly : java.util.List.of(ModEntities.SCP_106,ModEntities.SCP_682,ModEntities.SCP_939,ModEntities.SCP_999,
                ModEntities.SCP_008,ModEntities.SCP_035,ModEntities.SCP_131,ModEntities.SCP_076,ModEntities.SCP_087_1,
                ModEntities.SCP_1048,ModEntities.SCP_1048_A,ModEntities.SCP_457,ModEntities.SCP_3199,ModEntities.SCP_966,ModEntities.SCP_1507)) {
            FabricDefaultAttributeRegistry.register(anomaly, ModEntities.createAnomalyAttributes());
        }
        FabricDefaultAttributeRegistry.register(ModEntities.SCIENTIST, ModEntities.createNpcAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.CLASS_D, ModEntities.createNpcAttributes());
        FabricDefaultAttributeRegistry.register(ModEntities.GUARD, ModEntities.createGuardAttributes());
        ModBlocks.register();
        Net.registerServer();
        registerTestCommands();

        // SCP больше не появляются случайно. Обнаружение и операции по их захвату запускаются из консоли директора.
        ServerTickEvents.END_SERVER_TICK.register(RecoveryManager::tick);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % FoundationData.CYCLE_TICKS != 0) return;
            FoundationState st = FoundationState.get(server);
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                FoundationData d = st.of(p.getUuid());
                int oldStaff = d.staff, oldDClass = d.dclass;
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
                p.sendMessage(Text.literal("Стартовый объект Фонда создан на ровной площадке. Откройте Консоль Директора → «Запуск».").formatted(Formatting.GOLD), false);
                if (p.getServerWorld() == server.getOverworld())
                    p.requestTeleport(d.facilityX + 8.5D, d.facilityY + 1.0D, d.facilityZ + 6.5D);
            }
            Net.sendState(p, d, -1);
        });
    }

    private static void registerTestCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(CommandManager.literal("scp")
                .requires(source -> source.hasPermissionLevel(2))
                .then(CommandManager.literal("test")
                    .then(CommandManager.literal("full").executes(ctx -> {
                        ServerPlayerEntity player = ctx.getSource().getPlayer();
                        FoundationState state = FoundationState.get(player.getServer());
                        FoundationData data = state.of(player.getUuid());
                        data.money = 1_000_000_000L;
                        FoundationBuilder.ensureStarter(player.getServer().getOverworld(), data);
                        if (!data.starterDDelivered) FoundationBuilder.perform(player, data, 30);
                        if (!data.starterSectorBuilt) FoundationBuilder.perform(player, data, 31);
                        if (!data.starterWorkersHired) FoundationBuilder.perform(player, data, 32);
                        if (!data.starterCameraInstalled) FoundationBuilder.perform(player, data, 33);
                        FoundationBuilder.perform(player, data, 20);
                        FoundationBuilder.perform(player, data, 22);
                        for (int i = 0; i < 5; i++) FoundationBuilder.perform(player, data, 21);
                        for (int i = 0; i < 2; i++) FoundationBuilder.perform(player, data, 23);
                        state.markDirty();
                        Net.sendState(player, data, -1);
                        ctx.getSource().sendFeedback(() -> Text.literal("Тестовый полный объект построен. Баланс пополнен."), false);
                        return 1;
                    }))
                    .then(CommandManager.literal("scp")
                        .then(CommandManager.argument("id", StringArgumentType.word()).executes(ctx -> {
                            ServerPlayerEntity player = ctx.getSource().getPlayer();
                            String id = StringArgumentType.getString(ctx, "id").replace("SCP-", "").toLowerCase();
                            BlockPos base = player.getBlockPos().offset(player.getHorizontalFacing(), 5);
                            int y = player.getServerWorld().getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
                            BlockPos pos = new BlockPos(base.getX(), y, base.getZ());
                            Entity entity = switch (id) {
                                case "173" -> ModEntities.SCP_173.create(player.getServerWorld());
                                case "049" -> ModEntities.SCP_049.create(player.getServerWorld());
                                case "096" -> ModEntities.SCP_096.create(player.getServerWorld());
                                case "106" -> ModEntities.SCP_106.create(player.getServerWorld());
                                case "682" -> ModEntities.SCP_682.create(player.getServerWorld());
                                case "939" -> ModEntities.SCP_939.create(player.getServerWorld());
                                case "999" -> ModEntities.SCP_999.create(player.getServerWorld());
                                case "008" -> ModEntities.SCP_008.create(player.getServerWorld());
                                case "035" -> ModEntities.SCP_035.create(player.getServerWorld());
                                case "131" -> ModEntities.SCP_131.create(player.getServerWorld());
                                case "076" -> ModEntities.SCP_076.create(player.getServerWorld());
                                case "087-1", "087_1" -> ModEntities.SCP_087_1.create(player.getServerWorld());
                                case "1048" -> ModEntities.SCP_1048.create(player.getServerWorld());
                                case "1048-a", "1048_a" -> ModEntities.SCP_1048_A.create(player.getServerWorld());
                                case "457" -> ModEntities.SCP_457.create(player.getServerWorld());
                                case "3199" -> ModEntities.SCP_3199.create(player.getServerWorld());
                                case "966" -> ModEntities.SCP_966.create(player.getServerWorld());
                                case "1507" -> ModEntities.SCP_1507.create(player.getServerWorld());
                                default -> null;
                            };
                            if (entity == null) {
                                ctx.getSource().sendError(Text.literal("Доступны SCP: 173, 049, 096, 106, 682, 939, 999, 008, 035, 131, 076, 087-1, 1048, 1048-A, 457, 3199, 966, 1507."));
                                return 0;
                            }
                            entity.refreshPositionAndAngles(pos, player.getYaw(), 0);
                            player.getServerWorld().spawnEntity(entity);
                            ctx.getSource().sendFeedback(() -> Text.literal("Создан тестовый SCP-" + id + " рядом с игроком."), false);
                            return 1;
                        })))
                    .then(CommandManager.literal("help").executes(ctx -> {
                        ctx.getSource().sendFeedback(() -> Text.literal("/scp test full — построить полный фонд; /scp test scp <номер> — создать SCP для теста (173, 049, 096, 106, 682, 939, 999, 008, 035, 131, 076, 087-1, 1048, 1048-A, 457, 3199, 966, 1507)."), false);
                        return 1;
                    }))
                ))
        );
    }
}
