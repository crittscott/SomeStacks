package com.github.crittscott.somestacks.gametest;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Fabric delegates for loader-neutral JSON, server-policy, and command-help checks. */
public final class ConfigurationGameTests implements FabricGameTest {
    private static final String TEMPLATE = FabricGameTestSupport.TEMPLATE;

    /** Creates the test holder; Fabric instantiates it from its fabric-gametest entrypoint. */
    public ConfigurationGameTests() {}

    /**
     * See {@link PolicyParityChecks#commandHelpAndNamespaceLimits}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = TEMPLATE)
    public void commandHelpAndNamespaceLimits(GameTestHelper helper) {
        PolicyParityChecks.commandHelpAndNamespaceLimits(helper);
    }

    /**
     * See {@link ConfigurationChecks#overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = TEMPLATE)
    public void overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(GameTestHelper helper) {
        ConfigurationChecks.overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(helper);
    }

    /**
     * See {@link ConfigurationChecks#overrideJsonUsesInclusiveBounds}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = TEMPLATE)
    public void overrideJsonUsesInclusiveBounds(GameTestHelper helper) {
        ConfigurationChecks.overrideJsonUsesInclusiveBounds(helper);
    }

    /**
     * See {@link ConfigurationChecks#serverConfigLoadsBoundsAndLists}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = TEMPLATE)
    public void serverConfigLoadsBoundsAndLists(GameTestHelper helper) {
        ConfigurationChecks.serverConfigLoadsBoundsAndLists(helper);
    }

    /**
     * See {@link ConfigurationChecks#denyPoliciesRespectPlayerAutomationAndExistingContents}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = TEMPLATE)
    public void denyPoliciesRespectPlayerAutomationAndExistingContents(GameTestHelper helper) {
        ConfigurationChecks.denyPoliciesRespectPlayerAutomationAndExistingContents(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link
     * ConfigurationChecks#disabledTypesAndHeightLimitsRefusePlacementAndGrowthAtomically}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = TEMPLATE)
    public void disabledTypesAndHeightLimitsRefusePlacementAndGrowthAtomically(
            GameTestHelper helper) {
        ConfigurationChecks.disabledTypesAndHeightLimitsRefusePlacementAndGrowthAtomically(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ConfigurationChecks#serverCommandsEnforcePermissionsAndPersistEdits}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = TEMPLATE)
    public void serverCommandsEnforcePermissionsAndPersistEdits(GameTestHelper helper) {
        ConfigurationChecks.serverCommandsEnforcePermissionsAndPersistEdits(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ConfigurationChecks#ingotTagControlsBarAndSinglesAdmission}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void ingotTagControlsBarAndSinglesAdmission(GameTestHelper helper) {
        ConfigurationChecks.ingotTagControlsBarAndSinglesAdmission(helper);
    }

    /**
     * See {@link TomlPolicyChecks#tomlPolicyParsesRoundTripsAndMigrates}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = TEMPLATE)
    public void tomlPolicyParsesRoundTripsAndMigrates(GameTestHelper helper) {
        TomlPolicyChecks.tomlPolicyParsesRoundTripsAndMigrates(helper);
    }
}
