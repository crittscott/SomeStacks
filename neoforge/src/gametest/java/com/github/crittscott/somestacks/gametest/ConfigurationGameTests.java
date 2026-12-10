package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.NeoForgeServerConfig;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;

/** NeoForge delegates for loader-neutral JSON and server-policy checks. */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
public final class ConfigurationGameTests {
    /** The batch of the config-file reload check, which no other test shares. */
    private static final String CONFIG_FILE_BATCH = "somestacks_config_file_reload";

    /*
     * Each check that saves the native config runs alone in its own batch, after the file watcher
     * settles, rather than in the default batch. NeoForge reloads the mod's config values as soon as
     * they are saved, and its file watcher rereads the file on its own thread after a save; a
     * report of one check's save arriving while another check saves in the same tick can put stale
     * file values in place of those just set.
     */

    /** The batch of the command permission and persistence check, which no other test shares. */
    private static final String COMMAND_EDIT_BATCH = "somestacks_config_command_edits";

    /** The batch of the list command reply check, which no other test shares. */
    private static final String LIST_REPLY_BATCH = "somestacks_config_list_replies";

    /** The batch of the connected-player policy check, which no other test shares. */
    private static final String POLICY_SYNC_BATCH = "somestacks_config_policy_sync";

    /** The batch of the native persistence check, which no other test shares. */
    private static final String NATIVE_SAVE_BATCH = "somestacks_config_native_save";

    private ConfigurationGameTests() {}

    /**
     * See {@link PolicyParityChecks#commandHelpAndNamespaceLimits}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void commandHelpAndNamespaceLimits(GameTestHelper helper) {
        PolicyParityChecks.commandHelpAndNamespaceLimits(helper);
    }

    /**
     * See {@link PolicyParityChecks#unreadablePolicyReloadKeepsActivePolicy}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void unreadablePolicyReloadKeepsActivePolicy(GameTestHelper helper) {
        PolicyParityChecks.unreadablePolicyReloadKeepsActivePolicy(helper);
    }

    /**
     * See {@link ConfigurationChecks#overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(
            GameTestHelper helper) {
        ConfigurationChecks.overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(helper);
    }

    /**
     * See {@link ConfigurationChecks#overrideJsonUsesInclusiveBounds}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void overrideJsonUsesInclusiveBounds(GameTestHelper helper) {
        ConfigurationChecks.overrideJsonUsesInclusiveBounds(helper);
    }

    /**
     * See {@link ConfigurationChecks#serverCommandsEnforcePermissionsAndPersistEdits}. Runs alone,
     * once the file watcher settles, because it saves the native config.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(batch = COMMAND_EDIT_BATCH, template = NeoForgeGameTestSupport.TEMPLATE)
    public static void serverCommandsEnforcePermissionsAndPersistEdits(GameTestHelper helper) {
        afterFileWatcherSettles(
                helper,
                () ->
                        ConfigurationChecks.serverCommandsEnforcePermissionsAndPersistEdits(
                                helper, NeoForgeGameTestSupport.playerFactory(helper)));
    }

    /**
     * See {@link ConfigurationChecks#policyReachesConnectedPlayersOnlyWhenItChanges}. Runs alone,
     * once the file watcher settles, because it saves the native config.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(batch = POLICY_SYNC_BATCH, template = NeoForgeGameTestSupport.TEMPLATE)
    public static void policyReachesConnectedPlayersOnlyWhenItChanges(GameTestHelper helper) {
        afterFileWatcherSettles(
                helper,
                () ->
                        ConfigurationChecks.policyReachesConnectedPlayersOnlyWhenItChanges(
                                helper, NeoForgeGameTestSupport::join));
    }

    /**
     * See {@link ConfigurationChecks#listCommandRepliesExistInLanguageFile}. Runs alone, once the
     * file watcher settles, because it saves the native config.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(batch = LIST_REPLY_BATCH, template = NeoForgeGameTestSupport.TEMPLATE)
    public static void listCommandRepliesExistInLanguageFile(GameTestHelper helper) {
        afterFileWatcherSettles(
                helper, () -> ConfigurationChecks.listCommandRepliesExistInLanguageFile(helper));
    }

    /**
     * See {@link RenderGalleryChecks#galleryMessagesExistInLanguageFile}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void galleryMessagesExistInLanguageFile(GameTestHelper helper) {
        RenderGalleryChecks.galleryMessagesExistInLanguageFile(helper);
    }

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
     */
    private static void afterFileWatcherSettles(GameTestHelper helper, Runnable check) {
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

    /**
     * See {@link ConfigurationChecks#ingotTagControlsBarAndSinglesAdmission}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void ingotTagControlsBarAndSinglesAdmission(GameTestHelper helper) {
        ConfigurationChecks.ingotTagControlsBarAndSinglesAdmission(helper);
    }

    /**
     * See {@link TomlPolicyChecks#tomlPolicyParsesRoundTripsAndMigrates}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void tomlPolicyParsesRoundTripsAndMigrates(GameTestHelper helper) {
        TomlPolicyChecks.tomlPolicyParsesRoundTripsAndMigrates(helper);
    }

    /**
     * A deny or gen list edit by command is saved through NeoForge's native SERVER config and read
     * back as common policy.
     *
     * <p>To reproduce in-game: use /ss deny item add minecraft:diamond as an operator, inspect the
     * loader-managed TOML {@code config/somestacks-server.toml}, and reopen the world. The saved
     * denial is exposed through common policy.
     *
     * <p>Runs alone, once the file watcher settles, because it saves the native config.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(batch = NATIVE_SAVE_BATCH, template = NeoForgeGameTestSupport.TEMPLATE)
    public static void nativeServerPolicyPersistsCommandLists(GameTestHelper helper) {
        afterFileWatcherSettles(helper, () -> checkNativeServerPolicyPersistsCommandLists(helper));
    }

    private static void checkNativeServerPolicyPersistsCommandLists(GameTestHelper helper) {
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
                                            .withPermission(4)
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
            throw new GameTestAssertException(
                    "Could not run the command or read native config: " + e);
        } finally {
            config.save(original);
            ServerConfig.install(previous);
            ServerConfig.reload();
        }
        helper.succeed();
    }
}
