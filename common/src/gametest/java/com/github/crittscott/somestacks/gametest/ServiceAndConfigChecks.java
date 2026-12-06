package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.policy;

import com.github.crittscott.somestacks.PlatformServices;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.server.ServerGestureState;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.Commands;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Shared lifecycle and policy checks using the installed loader services. */
public final class ServiceAndConfigChecks {
    private ServiceAndConfigChecks() {}

    /**
     * To reproduce in-game: without operator permission, run /ss help followed by each of item,
     * write, gallery, ingotgallery, reload, gen, deny, and help. Every topic prints its usage and
     * audience, including the operator-only topics.
     *
     * @param helper the GameTest helper running this check
     */
    public static void commandHelpAnswersEveryTopic(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        var source = server.createCommandSourceStack().withPermission(0).withSuppressedOutput();
        try {
            for (String topic :
                    List.of(
                            "item",
                            "write",
                            "gallery",
                            "ingotgallery",
                            "reload",
                            "gen",
                            "deny",
                            "help")) {
                checkEquals(
                        1,
                        server.getCommands().getDispatcher().execute("ss help " + topic, source),
                        "Help failed for " + topic);
            }
        } catch (CommandSyntaxException failure) {
            throw new AssertionError("Registered command help failed", failure);
        }
        helper.succeed();
    }

    /**
     * No in-game form: rotation sounds are paced only a few ticks apart, and any reconnect takes
     * far longer, so a player cannot see whether logout cleared the pacing. It guards that a
     * repeated rotation sound within the pacing window is refused and that logout clears the
     * player's pacing. It also asserts that the loader installed {@code PlatformServices}: a config
     * folder, the mod's version (not {@link PlatformServices#UNKNOWN_VERSION}), and an edit
     * authority. {@code logout} fires the loader's own player-logout event.
     *
     * @param helper the GameTest helper running this check
     * @param player a loader fake player whose rotation-sound pacing is checked
     * @param logout fires the loader's own player-logout event for a player
     */
    public static void installedServicesAndLogoutResetPacing(
            GameTestHelper helper, ServerPlayer player, Consumer<ServerPlayer> logout) {
        check(PlatformServices.configFolder() != null, "Missing loader config path");
        check(
                !PlatformServices.modVersion(SomeStacksCommon.MODID)
                        .equals(PlatformServices.UNKNOWN_VERSION),
                "Missing loader mod version");
        check(PlatformServices.editAuthority() != null, "Missing edit authority");
        logout.accept(player);
        try {
            check(ServerGestureState.claimRotationSound(player), "Initial rotation sound refused");
            check(!ServerGestureState.claimRotationSound(player), "Repeated sound accepted");
            logout.accept(player);
            check(ServerGestureState.claimRotationSound(player), "Logout retained sound pacing");
        } finally {
            logout.accept(player);
        }
        helper.succeed();
    }

    /**
     * Synthetic raw policy inputs obey the same numeric ranges before either loader publishes them.
     * To check valid boundaries in-game, set pile height to 1 or 64, gallery permission to 0 or 4,
     * and gallery speed to 1 in the world config, then reload and use the affected features.
     * Invalid file values also pass through loader-specific parsing/correction; this fixture
     * isolates the shared policy constructor and does not change the running world's policy.
     *
     * @param helper the GameTest helper running this check
     */
    public static void numericPolicyRangesAreShared(GameTestHelper helper) {
        ServerConfig.Settings defaults = ServerConfig.Settings.defaults();
        // Input height/speed/permission, followed by their expected normalized values.
        int[][] cases = {
            {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, 1, 1, 0},
            {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, 64, Integer.MAX_VALUE, 4},
            {5, 17, 2, 5, 17, 2}
        };
        for (int[] values : cases) {
            ServerConfig.Settings normalized =
                    policy(
                            defaults,
                            Map.of(
                                    ServerConfig.Setting.MAX_PILE_HEIGHT, values[0],
                                    ServerConfig.Setting.PLACEMENTS_PER_TICK, values[1],
                                    ServerConfig.Setting.REQUIRED_PERMISSION_LEVEL, values[2]));
            checkEquals(values[3], normalized.maxPileHeight(), "Pile height range");
            checkEquals(
                    values[4], normalized.renderGalleryPlacementsPerTick(), "Gallery speed range");
            checkEquals(values[5], normalized.galleryPermissionLevel(), "Gallery permission range");
        }
        helper.succeed();
    }

    /**
     * To reproduce in-game: as an operator, run /ss deny mod add examplemod for a mod you have
     * installed. Chat confirms that it was added to the disabled mod list, and depositing one of
     * that mod's items into a stack is refused with "Items from mod 'examplemod' are disabled in
     * server config". Running the same add again reports that the list already contains it. Run /ss
     * deny mod remove examplemod; chat confirms the removal and the deposit is accepted again.
     *
     * <p>Beyond what a player sees, it asserts that each edit publishes a new immutable policy
     * snapshot, that admission ignores case, and that adding then removing leaves every other
     * setting unchanged.
     *
     * @param helper the GameTest helper running this check
     */
    public static void listEditsPublishImmutablePolicy(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerConfig.Settings before = ServerConfig.settings();
        String marker = "somestacks_gametest_policy";
        check(!ServerConfig.isModDisabled(marker), "Test marker already disabled");
        int added = operatorCommand(server, "ss deny mod add " + marker);
        try {
            checkEquals(1, added, "Deny add did not return command success");
            ServerConfig.Settings after = ServerConfig.settings();
            // An edit must publish a new snapshot object even where its values could compare equal.
            @SuppressWarnings("ReferenceEquality")
            boolean republished = after != before;
            check(republished, "Policy list edit reused mutable settings");
            check(!before.disableMods().contains(marker), "Previous policy snapshot changed");
            check(after.disableMods().contains(marker), "New policy omitted edit");
            check(
                    ServerConfig.isModDisabled(marker.toUpperCase(Locale.ROOT)),
                    "Admission cache did not follow edit");
            checkEquals(
                    0,
                    operatorCommand(server, "ss deny mod add " + marker),
                    "Repeated deny add did not fail");
            try {
                ServerConfig.Setting.DISABLE_MODS.strings(after).add("unexpected");
                check(false, "Policy list is mutable");
            } catch (UnsupportedOperationException expected) {
                // Readers cannot edit published policy.
            }
            checkEquals(
                    1,
                    operatorCommand(server, "ss deny mod remove " + marker),
                    "Deny remove did not return command success");
        } finally {
            ServerConfig.removeListEntry(ServerConfig.Setting.DISABLE_MODS, marker);
        }
        check(!ServerConfig.isModDisabled(marker), "Deny remove left the mod disabled");
        checkEquals(before, ServerConfig.settings(), "List edit/remove changed other policy");
        helper.succeed();
    }

    /**
     * Runs {@code command} through the server dispatcher as an operator at vanilla's gamerule
     * level, the one the list editors require, and returns its result.
     *
     * @param server the server whose command dispatcher runs the command
     * @param command the command line, without a leading slash
     * @return the result value the command returned
     */
    public static int operatorCommand(MinecraftServer server, String command) {
        try {
            return server.getCommands()
                    .getDispatcher()
                    .execute(
                            command,
                            server.createCommandSourceStack()
                                    .withPermission(Commands.LEVEL_GAMEMASTERS)
                                    .withSuppressedOutput());
        } catch (CommandSyntaxException exception) {
            throw new AssertionError("Command failed to parse: " + command, exception);
        }
    }

    /**
     * To reproduce in-game: while the server runs, add a mod id to render_gallery.gen_mods in the
     * active somestacks-server.toml, then run /ss reload. The reply counts online players, and /ss
     * gen mod list shows the new entry. The fixture writes the stored policy through the loader's
     * saver without publishing it, and restores both the file and the published policy afterward.
     *
     * @param helper the GameTest helper running this check
     */
    public static void reloadCommandPublishesStoredPolicy(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerConfig.Settings before = ServerConfig.settings();
        String marker =
                "somestacks_gametest_reload_" + UUID.randomUUID().toString().replace("-", "");
        ServerConfig.Settings stored =
                policy(before, Map.of(ServerConfig.Setting.GEN_MODS, List.of(marker)));
        try {
            ServerConfig.publish(stored);
            ServerConfig.save();
            ServerConfig.publish(before);
            check(
                    !ServerConfig.settings().genMods().contains(marker),
                    "Fixture published the stored policy");

            int result =
                    server.getCommands()
                            .getDispatcher()
                            .execute(
                                    "ss reload",
                                    server.createCommandSourceStack().withSuppressedOutput());

            checkEquals(
                    List.of(marker),
                    ServerConfig.settings().genMods(),
                    "Reload did not publish stored policy");
            checkEquals(1, result, "Successful reload did not return command success");
        } catch (CommandSyntaxException exception) {
            throw new AssertionError("Reload command failed", exception);
        } finally {
            ServerConfig.publish(before);
            ServerConfig.save();
        }
        helper.succeed();
    }
}
