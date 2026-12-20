package dev.scpfoundation;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SCPFoundationMod implements ModInitializer {
    public static final String MOD_ID = "scp_foundation_tycoon";
    public static final Logger LOGGER = LoggerFactory.getLogger("SCP Foundation");

    @Override
    public void onInitialize() {
        LOGGER.info("SCP Foundation Tycoon core initialized.");
    }
}
