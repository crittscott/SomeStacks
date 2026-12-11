package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.network.ProtocolPkt;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Fabric delegates for loader-neutral checks, plus checks of Fabric's TOML server config and of the
 * protocol refusal message.
 */
public final class ConfigurationGameTests {
    private static final String TEMPLATE = FabricGameTestSupport.TEMPLATE;

    /**
     * Creates the GameTest holder; Fabric instantiates it from the test mod's {@code
     * fabric-gametest} entrypoint in fabric.mod.json.
     */
    public ConfigurationGameTests() {}

    /**
     * See {@link PolicyParityChecks#commandHelpAndNamespaceLimits}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = TEMPLATE, maxTicks = 100)
    public void commandHelpAndNamespaceLimits(GameTestHelper helper) {
        PolicyParityChecks.commandHelpAndNamespaceLimits(helper);
    }

    /**
     * See {@link PolicyParityChecks#unreadablePolicyReloadKeepsActivePolicy}.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = TEMPLATE, maxTicks = 100)
    public void unreadablePolicyReloadKeepsActivePolicy(GameTestHelper helper) {
        PolicyParityChecks.unreadablePolicyReloadKeepsActivePolicy(helper);
    }

    /**
     * See {@link ConfigurationChecks#overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = TEMPLATE, maxTicks = 100)
    public void overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(GameTestHelper helper) {
        ConfigurationChecks.overrideJsonRoundTripsValidFieldsAndSkipsMalformedOnes(helper);
    }

    /**
     * See {@link ConfigurationChecks#overrideJsonUsesInclusiveBounds}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = TEMPLATE, maxTicks = 100)
    public void overrideJsonUsesInclusiveBounds(GameTestHelper helper) {
        ConfigurationChecks.overrideJsonUsesInclusiveBounds(helper);
    }

    /**
     * A deny or gen list edit by command is saved to the Fabric TOML policy file at once.
     *
     * <p>To reproduce in-game: use /ss deny item add minecraft:diamond as an operator and inspect
     * the active {@code somestacks-server.toml}. The denial is already saved there.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = TEMPLATE, maxTicks = 100)
    public void tomlServerPolicyPersistsCommandLists(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerConfig.Backend backend = ServerConfig.backend();
        ServerConfig.Settings original = ServerConfig.settings();
        try {
            check(
                    server.getCommands()
                                    .getDispatcher()
                                    .execute(
                                            "ss deny item add minecraft:diamond",
                                            server.createCommandSourceStack()
                                                    .withPermission(LevelBasedPermissionSet.OWNER))
                            > 0,
                    "Operator deny command failed");
            check(
                    backend.reload().orElseThrow().disableItems().contains("minecraft:diamond"),
                    "Deny command was not saved to the active TOML");
        } catch (CommandSyntaxException e) {
            throw helper.assertionException(
                    Component.literal("Could not run or read the deny command: " + e));
        } finally {
            ServerConfig.apply(original);
            ServerConfig.save();
        }
        helper.succeed();
    }

    /**
     * See {@link ConfigurationChecks#serverCommandsEnforcePermissionsAndPersistEdits}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = TEMPLATE, maxTicks = 100)
    public void serverCommandsEnforcePermissionsAndPersistEdits(GameTestHelper helper) {
        ConfigurationChecks.serverCommandsEnforcePermissionsAndPersistEdits(
                helper, FabricGameTestSupport.playerFactory(helper));
    }

    /**
     * See {@link ConfigurationChecks#policyReachesConnectedPlayersOnlyWhenItChanges}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = TEMPLATE, maxTicks = 100)
    public void policyReachesConnectedPlayersOnlyWhenItChanges(GameTestHelper helper) {
        ConfigurationChecks.policyReachesConnectedPlayersOnlyWhenItChanges(
                helper, FabricGameTestSupport::join);
    }

    /**
     * See {@link ConfigurationChecks#listCommandRepliesExistInLanguageFile}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = TEMPLATE, maxTicks = 100)
    public void listCommandRepliesExistInLanguageFile(GameTestHelper helper) {
        ConfigurationChecks.listCommandRepliesExistInLanguageFile(helper);
    }

    /**
     * See {@link RenderGalleryChecks#galleryMessagesExistInLanguageFile}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = TEMPLATE, maxTicks = 100)
    public void galleryMessagesExistInLanguageFile(GameTestHelper helper) {
        RenderGalleryChecks.galleryMessagesExistInLanguageFile(helper);
    }

    /**
     * See {@link ConfigurationChecks#ingotTagControlsBarAndSinglesAdmission}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = TEMPLATE, maxTicks = 100)
    public void ingotTagControlsBarAndSinglesAdmission(GameTestHelper helper) {
        ConfigurationChecks.ingotTagControlsBarAndSinglesAdmission(helper);
    }

    /**
     * See {@link TomlPolicyChecks#tomlPolicyParsesRoundTripsAndMigrates}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(structure = TEMPLATE, maxTicks = 100)
    public void tomlPolicyParsesRoundTripsAndMigrates(GameTestHelper helper) {
        TomlPolicyChecks.tomlPolicyParsesRoundTripsAndMigrates(helper);
    }

    /**
     * A Fabric peer missing Some Stacks or speaking another network protocol is turned away with a
     * message naming the problem. No in-game form for the configuration-phase exchange itself in
     * this fixture.
     *
     * <p>To reproduce in-game: on a Fabric server running this build, join from a Fabric client
     * without Some Stacks, then from one whose Some Stacks uses another network protocol. The first
     * is told the mod is required on both sides; the second is told the server's protocol and to
     * update Some Stacks. From a client of this build, join a Fabric server whose Some Stacks uses
     * another protocol; the message names that server's protocol. The fixture checks the message
     * each side builds from the channels its peer declared; the configuration-phase exchange itself
     * needs the two-process manual check.
     *
     * @param helper the GameTest helper running this check
     */
    @GameTest(structure = TEMPLATE, maxTicks = 100)
    public void protocolRefusalTellsMissingModFromVersionMismatch(GameTestHelper helper) {
        Identifier unrelated = Identifier.fromNamespaceAndPath("examplemod", "protocol_1");
        Identifier otherMarker =
                Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, "protocol_999");
        checkRefusal(
                ProtocolPkt.refusal(Set.of(unrelated), false),
                ProtocolPkt.MISSING_MOD_KEY,
                List.of());
        checkRefusal(
                ProtocolPkt.refusal(Set.of(unrelated), true),
                ProtocolPkt.MISSING_MOD_KEY,
                List.of());
        checkRefusal(
                ProtocolPkt.refusal(Set.of(unrelated, otherMarker), false),
                ProtocolPkt.VERSION_MISMATCH_KEY,
                List.of(String.valueOf(SomeStacksCommon.PROTOCOL_VERSION)));
        checkRefusal(
                ProtocolPkt.refusal(Set.of(otherMarker), true),
                ProtocolPkt.VERSION_MISMATCH_KEY,
                List.of("999"));
        helper.succeed();
    }

    /**
     * Fails unless {@code message} is the translatable text {@code key} with exactly {@code args}.
     *
     * @param message the refusal message under test
     * @param key the expected lang key
     * @param args the expected translation arguments, in order
     */
    private static void checkRefusal(Component message, String key, List<Object> args) {
        check(
                message.getContents() instanceof TranslatableContents contents
                        && contents.getKey().equals(key)
                        && Arrays.asList(contents.getArgs()).equals(args),
                "Protocol refusal should use " + key + " with " + args + ", got " + message);
    }
}
