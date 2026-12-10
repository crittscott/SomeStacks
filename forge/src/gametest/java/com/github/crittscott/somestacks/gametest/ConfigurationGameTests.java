package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.ForgeServerConfig;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.gametest.GameTestHolder;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Set;

/** Forge delegates for loader-neutral JSON and server-policy checks. */
@GameTestHolder(SomeStacksCommon.MODID)
public final class ConfigurationGameTests {
    /** The batch of the config-file reload check, which no other test shares. */
    private static final String CONFIG_FILE_BATCH = "somestacks_config_file_reload";

    private ConfigurationGameTests() {}

    /**
     * See {@link PolicyParityChecks#commandHelpAndNamespaceLimits}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void commandHelpAndNamespaceLimits(GameTestHelper helper) {
        PolicyParityChecks.commandHelpAndNamespaceLimits(helper);
    }

    /**
     * See {@link PolicyParityChecks#unreadablePolicyReloadKeepsActivePolicy}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void unreadablePolicyReloadKeepsActivePolicy(GameTestHelper helper) {
        PolicyParityChecks.unreadablePolicyReloadKeepsActivePolicy(helper);
    }

    /**
     * See {@link ConfigurationChecks#overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(
            GameTestHelper helper) {
        ConfigurationChecks.overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(helper);
    }

    /**
     * See {@link ConfigurationChecks#overrideJsonUsesInclusiveBounds}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void overrideJsonUsesInclusiveBounds(GameTestHelper helper) {
        ConfigurationChecks.overrideJsonUsesInclusiveBounds(helper);
    }

    /**
     * See {@link ConfigurationChecks#serverCommandsEnforcePermissionsAndPersistEdits}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void serverCommandsEnforcePermissionsAndPersistEdits(GameTestHelper helper) {
        ConfigurationChecks.serverCommandsEnforcePermissionsAndPersistEdits(
                helper, ForgeGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ConfigurationChecks#policyReachesConnectedPlayersOnlyWhenItChanges}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void policyReachesConnectedPlayersOnlyWhenItChanges(GameTestHelper helper) {
        ConfigurationChecks.policyReachesConnectedPlayersOnlyWhenItChanges(
                helper, ForgeGameTestSupport::join);
    }

    /**
     * See {@link ConfigurationChecks#listCommandRepliesExistInLanguageFile}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void listCommandRepliesExistInLanguageFile(GameTestHelper helper) {
        ConfigurationChecks.listCommandRepliesExistInLanguageFile(helper);
    }

    /**
     * See {@link RenderGalleryChecks#galleryMessagesExistInLanguageFile}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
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

    /**
     * See {@link ConfigurationChecks#ingotTagControlsBarAndSinglesAdmission}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void ingotTagControlsBarAndSinglesAdmission(GameTestHelper helper) {
        ConfigurationChecks.ingotTagControlsBarAndSinglesAdmission(helper);
    }

    /**
     * See {@link TomlPolicyChecks#tomlPolicyParsesRoundTripsAndMigrates}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void tomlPolicyParsesRoundTripsAndMigrates(GameTestHelper helper) {
        TomlPolicyChecks.tomlPolicyParsesRoundTripsAndMigrates(helper);
    }

    /**
     * A deny or gen list edit by command is saved through Forge's native SERVER config and read
     * back as common policy.
     *
     * <p>To reproduce in-game: use /ss deny item add minecraft:diamond as an operator, inspect the
     * loader-managed TOML {@code <world>/serverconfig/somestacks-server.toml}, and reopen the
     * world. The saved denial is exposed through common policy.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void nativeServerPolicyPersistsCommandLists(GameTestHelper helper) {
        ForgeServerConfig config = ForgeServerConfig.INSTANCE;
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
                    Files.readString(
                                    server.getWorldPath(LevelResource.ROOT)
                                            .resolve("serverconfig")
                                            .resolve("somestacks-server.toml"))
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
