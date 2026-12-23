package dev.scp.tycoon.block;

import dev.scp.tycoon.FoundationData;
import dev.scp.tycoon.FoundationState;
import dev.scp.tycoon.Structures;
import dev.scp.tycoon.WorldOps;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Лифт между поверхностью и подземным уровнем: ПКМ по площадке. */
public class LiftBlock extends Block {
    public LiftBlock(Settings s) { super(s); }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!world.isClient && player instanceof ServerPlayerEntity sp) {
            FoundationData d = FoundationState.get(sp.server).of(sp.getUuid());
            if (!d.baseBuilt) return ActionResult.PASS;
            BlockPos o = WorldOps.baseOrigin(d);
            boolean down = sp.getY() > o.getY() - 6;
            if (down && d.outage > 0) { sp.sendMessage(Text.literal("§eЛифт обесточен (блэкаут). Используйте лестницу."), true); return ActionResult.FAIL; }
            Vec3d t = Structures.liftPos(o, down);
            sp.teleport(sp.getServerWorld(), t.x, t.y, t.z, sp.getYaw(), sp.getPitch());
            sp.sendMessage(Text.literal(down ? "§7Лифт спускается на подземный уровень…" : "§7Лифт поднимается на поверхность…"), true);
        }
        return ActionResult.success(world.isClient);
    }
}
