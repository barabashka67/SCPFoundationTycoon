package dev.scp.tycoon;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

public final class Net {
    public static final Identifier STATE = ScpTycoon.id("state");   // S2C: состояние Фонда (+вкладка для открытия)
    public static final Identifier ACTION = ScpTycoon.id("action"); // C2S: действие из меню
    public static final Identifier CREATE = ScpTycoon.id("create"); // C2S: создание собственной аномалии
    public static final Identifier OPEN = ScpTycoon.id("open");     // C2S: запрос на открытие меню

    private Net() { }

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(ACTION, (server, player, handler, buf, sender) -> {
            int a = buf.readInt();
            int arg = buf.readInt();
            server.execute(() -> {
                FoundationState st = FoundationState.get(server);
                FoundationData d = st.of(player.getUuid());
                d.act(a, arg);
                WorldOps.run(player, d);
                st.markDirty();
                sendState(player, d, -1);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(CREATE, (server, player, handler, buf, sender) -> {
            String name = buf.readString(40);
            int base = buf.readInt(), cls = buf.readInt(), scale = buf.readInt();
            server.execute(() -> {
                FoundationState st = FoundationState.get(server);
                FoundationData d = st.of(player.getUuid());
                d.createCustom(name, base, cls, scale);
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
