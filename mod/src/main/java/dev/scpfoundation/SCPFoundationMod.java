package dev.scpfoundation;

import dev.scpfoundation.network.BuildActionPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SCPFoundationMod implements ModInitializer {
    public static final String MOD_ID = "scp_foundation_tycoon";
    public static final Logger LOGGER = LoggerFactory.getLogger("SCP Foundation");

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(BuildActionPayload.ID, BuildActionPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BuildActionPayload.ID, (payload, context) ->
            context.server().execute(() -> handleBuildAction(context.player(), payload)));
        LOGGER.info("SCP Foundation Tycoon menu and building systems loaded.");
    }

    private static void handleBuildAction(ServerPlayerEntity player, BuildActionPayload payload) {
        ServerWorld world = player.getServerWorld();
        BlockPos origin = player.getBlockPos().add(4, 0, 4);
        if (payload.action() == 0) {
            buildBase(world, origin);
            player.sendMessage(net.minecraft.text.Text.literal("§c[ФОНД] §fСтартовый комплекс построен."), false);
        } else if (payload.action() == 1 && payload.size() >= 5 && payload.size() <= 15) {
            buildRoom(world, origin, payload.size());
            player.sendMessage(net.minecraft.text.Text.literal("§c[ФОНД] §fКомната " + payload.size() + " × " + payload.size() + " построена."), false);
        }
    }

    private static void buildBase(ServerWorld world, BlockPos p) {
        fill(world, p.add(-2, -1, -2), p.add(17, -1, 17), Blocks.GRAY_CONCRETE);
        fill(world, p.add(-2, 0, -2), p.add(17, 5, 17), Blocks.AIR);
        fill(world, p, p.add(15, 0, 15), Blocks.POLISHED_ANDESITE);
        shell(world, p, p.add(15, 5, 15), Blocks.IRON_BLOCK);
        fill(world, p.add(1, 0, 1), p.add(14, 0, 14), Blocks.SMOOTH_STONE);
        fill(world, p.add(7, 0, 0), p.add(8, 3, 0), Blocks.AIR);
        fill(world, p.add(1, 1, 1), p.add(14, 1, 1), Blocks.RED_CONCRETE);
        fill(world, p.add(5, 1, 2), p.add(5, 4, 14), Blocks.IRON_BLOCK);
        fill(world, p.add(10, 1, 2), p.add(10, 4, 14), Blocks.IRON_BLOCK);
        fill(world, p.add(5, 1, 7), p.add(10, 4, 7), Blocks.IRON_BLOCK);
        fill(world, p.add(5, 1, 6), p.add(5, 3, 6), Blocks.AIR);
        fill(world, p.add(10, 1, 11), p.add(10, 3, 11), Blocks.AIR);
        fill(world, p.add(11, 0, 8), p.add(14, 0, 14), Blocks.POLISHED_DEEPSLATE);
        fill(world, p.add(11, 1, 8), p.add(14, 1, 8), Blocks.RED_CONCRETE);
        fill(world, p.add(12, 1, 10), p.add(13, 1, 12), Blocks.IRON_BARS);
        for (int x : new int[]{2, 7, 12}) for (int z : new int[]{3, 12})
            world.setBlockState(p.add(x, 4, z), Blocks.SEA_LANTERN.getDefaultState(), 3);
        fill(world, p.add(1, 1, 14), p.add(4, 1, 14), Blocks.YELLOW_CONCRETE);
    }

    private static void buildRoom(ServerWorld world, BlockPos p, int size) {
        fill(world, p.add(0, -1, 0), p.add(size, -1, size), Blocks.GRAY_CONCRETE);
        fill(world, p, p.add(size, 4, size), Blocks.AIR);
        shell(world, p, p.add(size, 4, size), Blocks.IRON_BLOCK);
        fill(world, p.add(1, 0, 1), p.add(size - 1, 0, size - 1), Blocks.SMOOTH_STONE);
        fill(world, p.add(size / 2, 0, 0), p.add(size / 2, 2, 0), Blocks.AIR);
        for (int x = 2; x < size; x += 4)
            world.setBlockState(p.add(x, 3, 2), Blocks.SEA_LANTERN.getDefaultState(), 3);
    }

    private static void shell(ServerWorld world, BlockPos a, BlockPos b, Block block) {
        for (int x = a.getX(); x <= b.getX(); x++)
            for (int y = a.getY(); y <= b.getY(); y++)
                for (int z = a.getZ(); z <= b.getZ(); z++)
                    if (x == a.getX() || x == b.getX() || y == a.getY() || y == b.getY() || z == a.getZ() || z == b.getZ())
                        world.setBlockState(new BlockPos(x, y, z), block.getDefaultState(), 3);
    }

    private static void fill(ServerWorld world, BlockPos a, BlockPos b, Block block) {
        BlockPos min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        BlockPos max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
        for (BlockPos pos : BlockPos.iterate(min, max))
            world.setBlockState(pos, block.getDefaultState(), 3);
    }
}
