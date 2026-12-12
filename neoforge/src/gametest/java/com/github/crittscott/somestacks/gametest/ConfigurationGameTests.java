package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.NeoForgeServerConfig;
import com.github.crittscott.somestacks.ServerConfig;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

/**
 * The configuration tests that reach NeoForge's own SERVER config: a config file reload reaching
 * the running server, and a command list edit persisting to the config file.
 */
public final class ConfigurationGameTests {
    private ConfigurationGameTests() {}

    /**
     * The tests here, which reach NeoForge's own config. Each runs alone in its own environment:
     * NeoForge reloads the mod's config values as soon as they are saved, and its file watcher
     * rereads the file on its own thread after a save, so a report of one check's save arriving
     * while another check saves in the same tick can put stale file values in place of those just
     * set.
     *
     * @return the tests
     */
    static List<GameTestCatalog.Test> tests() {
        return List.of(
                GameTestCatalog.Test.of(
                                "configFileReloadReachesTheRunningServer",
                                ConfigurationGameTests::configFileReloadReachesTheRunningServer)
                        .inEnvironment(GameTestCatalog.Environment.CONFIG_FILE_RELOAD),
                GameTestCatalog.Test.of(
                                "serverPolicyFilePersistsCommandLists",
                                ConfigurationGameTests::serverPolicyFilePersistsCommandLists)
                        .inEnvironment(GameTestCatalog.Environment.CONFIG_NATIVE_SAVE));
    }

    /**
     * See {@link ConfigurationChecks#configFileReloadReachesTheRunningServer}.
     *
     * @param helper the GameTest helper running this test
     */
    public static void configFileReloadReachesTheRunningServer(GameTestHelper helper) {
        NeoForgeServerConfig config = NeoForgeServerConfig.INSTANCE;
        ConfigurationChecks.configFileReloadReachesTheRunningServer(
                helper,
                config,
                () -> config.onReloading(new ModConfigEvent.Reloading(trackedConfig(helper, true))),
                () ->
                        config.onReloading(
                                new ModConfigEvent.Reloading(trackedConfig(helper, false))));
    }

    /**
     * Runs {@code check} once a save an earlier batch made has been reported by the file watcher.
     *
     * @param helper the GameTest helper running the check
     * @param check the check, which saves the native config
     */
    static void afterFileWatcherSettles(GameTestHelper helper, Runnable check) {
        helper.runAfterDelay(ConfigurationChecks.FILE_WATCHER_SETTLE_TICKS, check);
    }

    /**
     * A config NeoForge tracks whose spec is the mod's server spec, or with {@code own} false, one
     * whose spec is not: NeoForge registers its own configs beside the mod's.
     */
    private static ModConfig trackedConfig(GameTestHelper helper, boolean own) {
        for (ModConfig.Type type : ModConfig.Type.values()) {
            for (ModConfig candidate : ModConfigs.getConfigSet(type)) {
                // Identity is what the backend's own filter compares.
                @SuppressWarnings("ReferenceEquality")
                boolean ownSpec = candidate.getSpec() == NeoForgeServerConfig.INSTANCE.spec;
                if (ownSpec == own) return candidate;
            }
        }
        throw helper.assertionException(
                Component.literal(
                        "NeoForge tracks no config "
                                + (own ? "with" : "without")
                                + " the mod's server spec"));
    }

    /**
     * A deny or gen list edit by command is saved through NeoForge's native SERVER config and read
     * back as common policy.
     *
     * <p>To reproduce in-game: use /ss deny item add minecraft:diamond as an operator, inspect the
     * loader-managed TOML {@code config/somestacks-server.toml}, and reopen the world. The saved
     * denial is exposed through common policy.
     *
     * <p>Runs once the file watcher settles, because it saves the native config.
     *
     * @param helper the GameTest helper running this test
     */
    public static void serverPolicyFilePersistsCommandLists(GameTestHelper helper) {
        afterFileWatcherSettles(helper, () -> checkServerPolicyFilePersistsCommandLists(helper));
    }

    private static void checkServerPolicyFilePersistsCommandLists(GameTestHelper helper) {
        NeoForgeServerConfig config = NeoForgeServerConfig.INSTANCE;
        ServerConfig.Settings original = config.reload().orElseThrow();
        ServerConfig.Backend previous = ServerConfig.backend();
        MinecraftServer server = helper.getLevel().getServer();
        try {
            ServerConfig.install(config);
            ServerConfig.apply(original);
            GameTestScaffold.checkEquals(
                    1,
                    server.getCommands()
                            .getDispatcher()
                            .execute(
                                    "ss deny item add minecraft:diamond",
                                    server.createCommandSourceStack()
                                            .withPermission(LevelBasedPermissionSet.OWNER)
                                            .withSuppressedOutput()),
                    "Operator deny command failed");
            GameTestScaffold.check(
                    config.reload().orElseThrow().disableItems().contains("minecraft:diamond"),
                    "Command edit did not reach native config values");
            GameTestScaffold.check(
                    Files.readString(FMLPaths.CONFIGDIR.get().resolve("somestacks-server.toml"))
                            .contains("minecraft:diamond"),
                    "Command edit did not reach the loader-managed TOML");
        } catch (IOException | CommandSyntaxException e) {
            throw helper.assertionException(
                    Component.literal("Could not run the command or read native config: " + e));
        } finally {
            config.save(original);
            ServerConfig.install(previous);
            ServerConfig.reload();
        }
        helper.succeed();
    }
}
