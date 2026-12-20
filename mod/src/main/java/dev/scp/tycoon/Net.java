package dev.scp.tycoon;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public final class Net {
    public static final Identifier STATE = ScpTycoon.id("state");   // S2C: состояние Фонда (+вкладка для открытия)
    public static final Identifier ACTION = ScpTycoon.id("action"); // C2S: действие из меню
    public static final Identifier OPEN = ScpTycoon.id("open");     // C2S: запрос на открытие меню

    private Net() { }

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(ACTION, (server, player, handler, buf, sender) -> {
            int a = buf.readInt();
            server.execute(() -> {
                FoundationState st = FoundationState.get(server);
                FoundationData d = st.of(player.getUuid());
                if ((a >= 20 && a <= 24) || (a >= 30 && a <= 34)) {
                    FoundationBuilder.perform(player, d, a);
                } else {
                    int oldStaff = d.staff;
                    int oldDClass = d.dclass;
                    int oldMtf = d.mtf;
                    d.act(a);
                    if (a == 0 || a == 1) {
                        int hired = d.dclass - oldDClass;
                        if (hired > 0) FoundationBuilder.spawnRecruits(player, d, 2, hired);
                    } else if (a == 2 && d.staff > oldStaff) {
                        FoundationBuilder.spawnRecruits(player, d, 0, d.staff - oldStaff);
                    } else if (a == 3 && d.mtf > oldMtf) {
                        FoundationBuilder.spawnRecruits(player, d, 1, 4);
                    }
                    if (d.dclass < oldDClass) FoundationBuilder.removeRecruits(player.getServer().getOverworld(), d, 2, oldDClass - d.dclass);
                    if (d.staff < oldStaff) {
                        int losses = oldStaff - d.staff;
                        int removed = FoundationBuilder.removeRecruits(player.getServer().getOverworld(), d, 0, losses);
                        if (removed < losses) FoundationBuilder.removeRecruits(player.getServer().getOverworld(), d, 1, losses - removed);
                    }
                }
                st.markDirty();
                sendState(player, d, -1);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(OPEN, (server, player, handler, buf, sender) -> {
            int tab = buf.readInt();
            server.execute(() -> sendState(player, FoundationState.get(server).of(player.getUuid()), tab));
        });
    }

    public static void sendState(ServerPlayerEntity p, FoundationData d, int tab) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeNbt(d.toNbt());
        buf.writeInt(tab);
        ServerPlayNetworking.send(p, STATE, buf);
    }
}
