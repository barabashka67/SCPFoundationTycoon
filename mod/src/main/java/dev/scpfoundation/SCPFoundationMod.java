package dev.scpfoundation;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SCPFoundationMod implements ModInitializer {
    public static final String MOD_ID = "scp_foundation_tycoon";
    public static final Logger LOGGER = LoggerFactory.getLogger("SCP Foundation");

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(CommandManager.literal("scp")
                .then(CommandManager.literal("start").executes(ctx -> start(ctx.getSource())))
                .then(CommandManager.literal("status").executes(ctx -> status(ctx.getSource())))
                .then(CommandManager.literal("room")
                    .then(CommandManager.argument("size", IntegerArgumentType.integer(5, 15))
                        .executes(ctx -> room(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "size")))))
                .then(CommandManager.literal("help").executes(ctx -> help(ctx.getSource())))
            );
        });
        LOGGER.info("SCP Foundation Tycoon alpha systems loaded.");
    }

    private static int start(ServerCommandSource source) {
        ServerPlayerEntity player;
        try { player = source.getPlayer(); } catch (Exception ex) {
            source.sendError(Text.literal("Эту команду должен выполнить игрок.")); return 0;
        }
        ServerWorld world = player.getServerWorld();
        BlockPos origin = world.getSpawnPos().up();
        buildBase(world, origin);
        player.teleport(world, origin.getX() + 5.5, origin.getY() + 1, origin.getZ() + 5.5,
            java.util.Set.of(), 180f, 0f, false);
        player.changeGameMode(GameMode.SURVIVAL);
        source.sendFeedback(() -> Text.literal("§c[ФОНД] §fОбъект создан. Добро пожаловать, Директор."), false);
        source.sendFeedback(() -> Text.literal("§7Построена стартовая зона: КПП, административный блок и камера содержания."), false);
        source.sendFeedback(() -> Text.literal("§eИспользуй §f/scp room 7 §eдля строительства новой комнаты."), false);
        return 1;
    }

    private static void buildBase(ServerWorld world, BlockPos p) {
        // Main 15x11 starter compound, concrete foundation and industrial walls.
        fill(world, p.add(-2, -1, -2), p.add(17, -1, 17), Blocks.GRAY_CONCRETE);
        fill(world, p.add(-2, 0, -2), p.add(17, 5, 17), Blocks.AIR);
        fill(world, p.add(0, 0, 0), p.add(15, 0, 15), Blocks.POLISHED_ANDESITE);
        shell(world, p.add(0, 0, 0), p.add(15, 5, 15), Blocks.IRON_BLOCK);
        fill(world, p.add(1, 0, 1), p.add(14, 0, 14), Blocks.SMOOTH_STONE);
        // Door opening and red warning stripe.
        fill(world, p.add(7, 0, 0), p.add(8, 3, 0), Blocks.AIR);
        fill(world, p.add(1, 1, 1), p.add(14, 1, 1), Blocks.RED_CONCRETE);
        // Internal partitions: office, checkpoint and containment wing.
        fill(world, p.add(5, 1, 2), p.add(5, 4, 14), Blocks.IRON_BLOCK);
        fill(world, p.add(10, 1, 2), p.add(10, 4, 14), Blocks.IRON_BLOCK);
        fill(world, p.add(5, 1, 7), p.add(10, 4, 7), Blocks.IRON_BLOCK);
        fill(world, p.add(5, 1, 6), p.add(5, 3, 6), Blocks.AIR);
        fill(world, p.add(10, 1, 11), p.add(10, 3, 11), Blocks.AIR);
        // SCP-173 containment cell marker.
        fill(world, p.add(11, 0, 8), p.add(14, 0, 14), Blocks.POLISHED_DEEPSLATE);
        fill(world, p.add(11, 1, 8), p.add(14, 1, 8), Blocks.RED_CONCRETE);
        fill(world, p.add(12, 1, 10), p.add(13, 1, 12), Blocks.IRON_BARS);
        world.setBlockState(p.add(12, 1, 10), Blocks.IRON_BARS.getDefaultState(), 3);
        world.setBlockState(p.add(13, 1, 10), Blocks.IRON_BARS.getDefaultState(), 3);
        // Lighting and signs via luminous blocks.
        for (int x : new int[]{2, 7, 12}) for (int z : new int[]{3, 12})
            world.setBlockState(p.add(x, 4, z), Blocks.SEA_LANTERN.getDefaultState(), 3);
        fill(world, p.add(1, 1, 14), p.add(4, 1, 14), Blocks.YELLOW_CONCRETE);
    }

    private static int room(ServerCommandSource source, int size) {
        ServerPlayerEntity player;
        try { player = source.getPlayer(); } catch (Exception ex) { return 0; }
        ServerWorld world = player.getServerWorld();
        BlockPos p = player.getBlockPos().add(2, 0, 2);
        int half = size / 2;
        fill(world, p.add(0, -1, 0), p.add(size, -1, size), Blocks.GRAY_CONCRETE);
        fill(world, p.add(0, 0, 0), p.add(size, 4, size), Blocks.AIR);
        shell(world, p.add(0, 0, 0), p.add(size, 4, size), Blocks.IRON_BLOCK);
        fill(world, p.add(1, 0, 1), p.add(size - 1, 0, size - 1), Blocks.SMOOTH_STONE);
        fill(world, p.add(half, 0, 0), p.add(half, 2, 0), Blocks.AIR);
        for (int x = 2; x < size; x += 4)
            world.setBlockState(p.add(x, 3, 2), Blocks.SEA_LANTERN.getDefaultState(), 3);
        source.sendFeedback(() -> Text.literal("§c[ФОНД] §fКомната " + size + "×" + size + " построена рядом с тобой."), false);
        return 1;
    }

    private static int status(ServerCommandSource source) {
        source.sendFeedback(() -> Text.literal("§cSCP FOUNDATION TYCOON §7— ALPHA 0.1.0"), false);
        source.sendFeedback(() -> Text.literal("§fРежим: §aодиночная игра §7| §fОбъект: §eстартовый комплекс"), false);
        source.sendFeedback(() -> Text.literal("§fДоступно: §e/scp start§7, §e/scp room 7§7, §e/scp help"), false);
        return 1;
    }

    private static int help(ServerCommandSource source) {
        source.sendFeedback(() -> Text.literal("§cSCP FOUNDATION — КОМАНДЫ"), false);
        source.sendFeedback(() -> Text.literal("§e/scp start §7— создать стартовый объект и перейти в режим выживания"), false);
        source.sendFeedback(() -> Text.literal("§e/scp room 5..15 §7— построить новую комнату рядом с игроком"), false);
        source.sendFeedback(() -> Text.literal("§e/scp status §7— состояние альфа-версии"), false);
        return 1;
    }

    private static void shell(ServerWorld world, BlockPos a, BlockPos b, net.minecraft.block.Block block) {
        for (int x = a.getX(); x <= b.getX(); x++)
            for (int y = a.getY(); y <= b.getY(); y++)
                for (int z = a.getZ(); z <= b.getZ(); z++)
                    if (x == a.getX() || x == b.getX() || y == a.getY() || y == b.getY() || z == a.getZ() || z == b.getZ())
                        world.setBlockState(new BlockPos(x, y, z), block.getDefaultState(), 3);
    }

    private static void fill(ServerWorld world, BlockPos a, BlockPos b, net.minecraft.block.Block block) {
        BlockPos min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        BlockPos max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
        for (BlockPos pos : BlockPos.iterate(min, max))
            world.setBlockState(pos, block.getDefaultState(), 3);
    }
}
