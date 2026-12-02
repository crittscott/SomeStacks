package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.NeoForgeServerConfig;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksNeoForge;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;

/** NeoForge delegates for loader-neutral JSON and server-policy checks. */
@GameTestHolder(SomeStacksNeoForge.MODID)
@PrefixGameTestTemplate(false)
public final class ConfigurationGameTests {
    private ConfigurationGameTests() {}

    /**
     * See {@link PolicyParityChecks#commandHelpAndNamespaceLimits}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void commandHelpAndNamespaceLimits(GameTestHelper helper) {
        PolicyParityChecks.commandHelpAndNamespaceLimits(helper);
    }

    /**
     * See {@link ConfigurationChecks#overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(
            GameTestHelper helper) {
        ConfigurationChecks.overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(helper);
    }

    /**
     * See {@link ConfigurationChecks#overrideJsonUsesInclusiveBounds}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void overrideJsonUsesInclusiveBounds(GameTestHelper helper) {
        ConfigurationChecks.overrideJsonUsesInclusiveBounds(helper);
    }

    /**
     * See {@link ConfigurationChecks#serverConfigLoadsBoundsAndLists}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void serverConfigLoadsBoundsAndLists(GameTestHelper helper) {
        ConfigurationChecks.serverConfigLoadsBoundsAndLists(helper);
    }

    /**
     * See {@link ConfigurationChecks#denyPoliciesRespectPlayerAutomationAndExistingContents}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void denyPoliciesRespectPlayerAutomationAndExistingContents(
            GameTestHelper helper) {
        ConfigurationChecks.denyPoliciesRespectPlayerAutomationAndExistingContents(
                helper, GameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link
     * ConfigurationChecks#disabledTypesAndHeightLimitsRefusePlacementAndGrowthAtomically}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void disabledTypesAndHeightLimitsRefusePlacementAndGrowthAtomically(
            GameTestHelper helper) {
        ConfigurationChecks.disabledTypesAndHeightLimitsRefusePlacementAndGrowthAtomically(
                helper, GameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ConfigurationChecks#serverCommandsEnforcePermissionsAndPersistEdits}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void serverCommandsEnforcePermissionsAndPersistEdits(GameTestHelper helper) {
        ConfigurationChecks.serverCommandsEnforcePermissionsAndPersistEdits(
                helper, GameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ConfigurationChecks#ingotTagControlsBarAndSinglesAdmission}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void ingotTagControlsBarAndSinglesAdmission(GameTestHelper helper) {
        ConfigurationChecks.ingotTagControlsBarAndSinglesAdmission(helper);
    }

    /**
     * See {@link TomlPolicyChecks#tomlPolicyParsesRoundTripsAndMigrates}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void tomlPolicyParsesRoundTripsAndMigrates(GameTestHelper helper) {
        TomlPolicyChecks.tomlPolicyParsesRoundTripsAndMigrates(helper);
    }

    /**
     * To reproduce in-game: use /ss deny item add minecraft:diamond as an operator, inspect the
     * loader-managed TOML, and reopen the world. The saved denial is exposed through common policy.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(template = GameTestSupport.TEMPLATE)
    public static void nativeServerPolicyPersistsCommandLists(GameTestHelper helper) {
        NeoForgeServerConfig config = NeoForgeServerConfig.INSTANCE;
        ServerConfig.Settings original = config.reload();
        ServerConfig.Backend previous = ServerConfig.backend();
        try {
            ServerConfig.install(config);
            ServerConfig.apply(original);
            ServerConfig.addListEntry(ServerConfig.DISABLE_ITEMS, "minecraft:diamond");
            GameTestScaffold.check(
                    config.reload().disableItems().contains("minecraft:diamond"),
                    "Command edit did not reach native config values");
            GameTestScaffold.check(
                    Files.readString(config.path()).contains("minecraft:diamond"),
                    "Command edit did not reach the loader-managed TOML");
        } catch (IOException e) {
            throw new GameTestAssertException("Could not read native config: " + e);
        } finally {
            config.save(original);
            ServerConfig.install(previous);
            ServerConfig.reload();
        }
        helper.succeed();
    }
}
