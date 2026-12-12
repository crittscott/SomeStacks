package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.policy;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.network.FabricHandshakeChecks;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What only Fabric has to check about server policy and the connection: the TOML policy file the
 * mod reads, writes, and migrates itself (Forge's comes from its own config system), a reload of
 * that file when it cannot be read, and the bound on the login handshake payload Fabric's login
 * query carries.
 */
public final class ConfigurationGameTests implements FabricGameTest {
    /**
     * See {@link FabricHandshakeChecks#loginProtocolPayloadIsBounded}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void loginProtocolPayloadIsBounded(GameTestHelper helper) {
        FabricHandshakeChecks.loginProtocolPayloadIsBounded(helper);
    }

    /**
     * Fabric's own TOML policy file: generated explanations and ranges, malformed fields beside
     * valid ones, literal strings and trailing commas, out-of-range values corrected to their
     * bounds, a written file read back, and the preceding release's world JSON migrated once.
     *
     * <p>To reproduce: on a Fabric server, delete config/somestacks-server.toml and start; the file
     * is recreated with explanations and "Range:" lines. Edit it using comments, multiline lists,
     * and quoted item ids, set max_pile_height = 99, and run /ss reload; the log names the file and
     * reports the height corrected to 64. Run /ss deny item add minecraft:diamond and inspect the
     * saved file. A world serverconfig/somestacks-server.json from the preceding release becomes a
     * world TOML override with a .migrated archive at the next start; a JSON file that cannot be
     * parsed is left in place, and the server refuses to start with a message naming it.
     *
     * <p>Beyond what a player sees, it asserts that an unparsable TOML file reads as no policy
     * rather than as defaults.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void tomlPolicyParsesRoundTripsAndMigrates(GameTestHelper helper) {
        TomlPolicyChecks.verify(helper);
    }

    /**
     * To reproduce: on a Fabric server, run /ss gen mod add minecraft, then break the syntax of the
     * active somestacks-server.toml (for example, delete the closing bracket of a table header) and
     * run /ss reload. The reply says the server policy was not reloaded and the previous policy
     * remains active, /ss gen mod list still shows minecraft, and the server log names the file it
     * could not read. Repair the file and reload again.
     *
     * @param helper the GameTest helper running this test
     * @throws IOException if the active policy file cannot be read or overwritten
     */
    @GameTest(template = FabricGameTestSupport.TEMPLATE)
    public void unreadablePolicyReloadKeepsActivePolicy(GameTestHelper helper) throws IOException {
        MinecraftServer server = helper.getLevel().getServer();
        ServerConfig.Settings before = ServerConfig.settings();
        String marker =
                "somestacks_gametest_unreadable_" + UUID.randomUUID().toString().replace("-", "");
        try {
            check(
                    ServerConfig.publish(
                            policy(before, Map.of(ServerConfig.Setting.GEN_MODS, List.of(marker)))),
                    "Fixture policy was refused");
            ServerConfig.Settings active = ServerConfig.settings();
            // The saver writes whichever file is active, so the marker shows which one that is.
            ServerConfig.save();
            Path world =
                    server.getWorldPath(LevelResource.ROOT)
                            .resolve("serverconfig/somestacks-server.toml");
            Path file =
                    Files.exists(world) && Files.readString(world).contains(marker)
                            ? world
                            : FabricLoader.getInstance()
                                    .getConfigDir()
                                    .resolve("somestacks-server.toml");
            check(Files.readString(file).contains(marker), "The saver wrote neither policy file");
            Files.writeString(file, "[piles\nmax_pile_height = ");

            checkEquals(
                    0,
                    ServiceAndConfigChecks.operatorCommand(server, "ss reload"),
                    "Reload of an unreadable policy reported success");
            checkEquals(active, ServerConfig.settings(), "Unreadable reload replaced the policy");
        } finally {
            ServerConfig.publish(before);
            ServerConfig.save();
        }
        helper.succeed();
    }
}
