package dev.scpfoundation.client;

import dev.scpfoundation.SCPFoundationMod;
import net.fabricmc.api.ClientModInitializer;

public final class SCPFoundationClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        SCPFoundationMod.LOGGER.info("Foundation client systems initialized. Use /scp start in a local world to generate the alpha site.");
    }
}
