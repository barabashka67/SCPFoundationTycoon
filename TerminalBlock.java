package dev.scp.tycoon.block;

import dev.scp.tycoon.FoundationState;
import dev.scp.tycoon.Net;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Блок-терминал: ПКМ открывает меню Фонда на нужной вкладке. */
public class TerminalBlock extends Block {
    private final int tab;

    public TerminalBlock(Settings settings, int tab) {
        super(settings);
        this.tab = tab;
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!world.isClient && player instanceof ServerPlayerEntity sp) {
            FoundationState st = FoundationState.get(sp.server);
            Net.sendState(sp, st.of(sp.getUuid()), tab);
        }
        return ActionResult.success(world.isClient);
    }
}
