package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.NeoForgeServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * NeoForge's native-config check, a config-file reload reaching connected players, and the
 * file-watcher wait that every check saving the native config runs behind.
 */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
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
    @GameTest(batch = CONFIG_FILE_BATCH, template = NeoForgeGameTestSupport.TEMPLATE)
    public static void configFileReloadReachesConnectedPlayers(GameTestHelper helper) {
        NeoForgeServerConfig config = NeoForgeServerConfig.INSTANCE;
        ConfigurationChecks.configFileReloadReachesConnectedPlayers(
                helper,
                config,
                () -> config.onReloading(new ModConfigEvent.Reloading(trackedConfig(true))),
                () -> config.onReloading(new ModConfigEvent.Reloading(trackedConfig(false))));
    }

    /**
     * Runs {@code check} once a save an earlier batch made has been reported by the file watcher.
     * NeoForge reloads the mod's config values as soon as they are saved, and its file watcher
     * rereads the file on its own thread after a save; a report of an earlier save arriving while a
     * check saves can put stale file values in place of those just set. Each check that saves the
     * native config therefore also runs alone in its own batch.
     *
     * @param helper the GameTest helper running the check
     * @param check the check to run
     */
    static void afterFileWatcherSettles(GameTestHelper helper, Runnable check) {
        helper.runAfterDelay(ConfigurationChecks.FILE_WATCHER_SETTLE_TICKS, check);
    }

    /**
     * A config NeoForge tracks whose spec is the mod's server spec, or with {@code own} false, one
     * whose spec is not: NeoForge registers its own configs beside the mod's.
     */
    private static ModConfig trackedConfig(boolean own) {
        for (ModConfig.Type type : ModConfig.Type.values()) {
            for (ModConfig candidate : ModConfigs.getConfigSet(type)) {
                // Identity is what the backend's own filter compares.
                @SuppressWarnings("ReferenceEquality")
                boolean ownSpec = candidate.getSpec() == NeoForgeServerConfig.INSTANCE.spec;
                if (ownSpec == own) return candidate;
            }
        }
        throw new GameTestAssertException(
                "NeoForge tracks no config "
                        + (own ? "with" : "without")
                        + " the mod's server spec");
    }
}
