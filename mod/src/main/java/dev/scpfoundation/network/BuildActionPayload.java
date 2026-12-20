package dev.scpfoundation.network;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record BuildActionPayload(int action, int size) implements CustomPayload {
    public static final Id<BuildActionPayload> ID =
        new Id<>(Identifier.of("scp_foundation_tycoon", "build_action"));
    public static final PacketCodec<RegistryByteBuf, BuildActionPayload> CODEC =
        PacketCodec.tuple(PacketCodecs.VAR_INT, BuildActionPayload::action,
                          PacketCodecs.VAR_INT, BuildActionPayload::size,
                          BuildActionPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
