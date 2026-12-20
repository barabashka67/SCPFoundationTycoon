package dev.scp.tycoon.mixin;

import com.mojang.authlib.GameProfile;
import dev.scp.tycoon.client.SkinHelper;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Подмена скина локального игрока на файл scp_skin.png из папки игры (его выбирает лаунчер). */
@Mixin(PlayerListEntry.class)
public abstract class PlayerListEntryMixin {
    @Shadow public abstract GameProfile getProfile();

    @Inject(method = "getSkinTexture", at = @At("HEAD"), cancellable = true)
    private void scp$skin(CallbackInfoReturnable<Identifier> cir) {
        Identifier id = SkinHelper.get(getProfile().getId());
        if (id != null) cir.setReturnValue(id);
    }

    @Inject(method = "getModel", at = @At("HEAD"), cancellable = true)
    private void scp$model(CallbackInfoReturnable<String> cir) {
        if (SkinHelper.get(getProfile().getId()) != null) cir.setReturnValue(SkinHelper.isSlim() ? "slim" : "default");
    }
}
