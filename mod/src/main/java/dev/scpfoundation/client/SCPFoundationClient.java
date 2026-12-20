package dev.scpfoundation.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;

public final class SCPFoundationClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            // Automatically create the starter site only in a local single-player world.
            if (client.getServer() != null) {
                client.execute(() -> {
                    MinecraftClient.getInstance().player.networkHandler.sendChatCommand("scp start");
                });
            }
        });
    }
}
