package dev.scp.tycoon;

import dev.scp.tycoon.entity.ScpEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

/** Маяк содержания: ПКМ по дикой аномалии вызывает группу захвата и отправляет её в свободную камеру. */
public class BeaconItem extends Item {
    public BeaconItem(Settings s) { super(s); }

    @Override
    public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity entity, Hand hand) {
        if (user.getWorld().isClient) return ActionResult.SUCCESS;
        if (!(entity instanceof ScpEntity scp) || !(user instanceof ServerPlayerEntity sp)) return ActionResult.PASS;
        if (scp.getState() != ScpEntity.WILD) { sp.sendMessage(Text.literal("Эта аномалия уже под контролем."), true); return ActionResult.FAIL; }
        FoundationState st = FoundationState.get(sp.server);
        FoundationData d = st.of(sp.getUuid());
        String err = WorldOps.captureWild(sp, d, scp);
        if (err != null) { sp.sendMessage(Text.literal("§c" + err), true); return ActionResult.FAIL; }
        stack.decrement(1);
        st.markDirty();
        Net.sendState(sp, d, -1);
        return ActionResult.SUCCESS;
    }
}
