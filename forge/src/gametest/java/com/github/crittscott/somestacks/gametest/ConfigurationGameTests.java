package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.ForgeServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.gametest.GameTestHolder;

import java.util.Set;

/** Forge's native-config check: a config-file reload reaching connected players. */
@GameTestHolder(SomeStacksCommon.MODID)
public final class ConfigurationGameTests {
    /** The batch of the config-file reload check, which no other test shares. */
    private static final String CONFIG_FILE_BATCH = "somestacks_config_file_reload";

    private ConfigurationGameTests() {}

    /**
     * See {@link ConfigurationChecks#configFileReloadReachesConnectedPlayers}. Runs in its own
     * batch because it first waits for the loader's file watcher to settle, so no save from another
     * check is reported while it hands over the config file's reload.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(batch = CONFIG_FILE_BATCH, template = ForgeGameTestSupport.TEMPLATE)
    public static void configFileReloadReachesConnectedPlayers(GameTestHelper helper) {
        ForgeServerConfig config = ForgeServerConfig.INSTANCE;
        ConfigurationChecks.configFileReloadReachesConnectedPlayers(
                helper,
                config,
                () -> config.onReloading(new ModConfigEvent.Reloading(trackedConfig(true))),
                () -> config.onReloading(new ModConfigEvent.Reloading(trackedConfig(false))));
    }

    /**
     * A config Forge tracks whose spec is the mod's server spec, or with {@code own} false, one
     * whose spec is not: Forge registers its own configs beside the mod's.
     */
    private static ModConfig trackedConfig(boolean own) {
        for (Set<ModConfig> configs : ConfigTracker.INSTANCE.configSets().values()) {
            for (ModConfig candidate : configs) {
                // Identity is what the backend's own filter compares.
                @SuppressWarnings("ReferenceEquality")
                boolean ownSpec = candidate.getSpec() == ForgeServerConfig.INSTANCE.spec;
                if (ownSpec == own) return candidate;
            }
        }
        throw new GameTestAssertException(
                "Forge tracks no config " + (own ? "with" : "without") + " the mod's server spec");
    }
}
