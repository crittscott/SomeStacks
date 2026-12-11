package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.policy;

import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.TomlPolicyFile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

/** Shared command help and atomic namespace-policy validation. */
public final class PolicyParityChecks {
    private PolicyParityChecks() {}

    /**
     * {@code /ss help} shows every subcommand to anyone, and the namespace lists normalize their
     * entries and enforce their count and length limits without losing the current policy.
     *
     * <p>To reproduce in-game: run /ss help for each listed command without operator permission;
     * usages and audience remain visible. As an operator add a mixed-case mod namespace, try an
     * invalid namespace and a 257-character name, and fill the list to 256 unique entries. Rejected
     * additions leave it intact. Reload an over-limit policy: the current policy remains active.
     *
     * @param helper the GameTest helper running this check
     */
    public static void commandHelpAndNamespaceLimits(GameTestHelper helper) {
        ServerConfig.Settings original = ServerConfig.settings();
        try {
            apply(withMods(original, List.of(" MineCraft ", "minecraft", "ExampleMod")));
            checkEquals(
                    List.of("minecraft", "examplemod"),
                    ServerConfig.settings().genMods(),
                    "Namespaces were not normalized and deduplicated in order");
            refuses(() ->
                    ServerConfig.addListEntry(ServerConfig.Setting.GEN_MODS, "bad namespace"));
            refuses(() ->
                    ServerConfig.addListEntry(ServerConfig.Setting.GEN_MODS, "x".repeat(257)));
            List<String> full =
                    IntStream.range(0, ServerConfig.MAX_NAMESPACE_ENTRIES)
                            .mapToObj(i -> "example_" + i)
                            .toList();
            apply(withMods(original, full));
            ServerConfig.Settings accepted = ServerConfig.settings();
            refuses(() -> ServerConfig.addListEntry(ServerConfig.Setting.GEN_MODS, "one_more"));
            checkEquals(
                    accepted, ServerConfig.settings(), "Rejected addition changed active policy");
            List<String> excessive =
                    IntStream.range(0, ServerConfig.MAX_NAMESPACE_ENTRIES + 1)
                            .mapToObj(i -> "example_" + i)
                            .toList();
            refuses(() -> apply(withMods(original, excessive)));
            checkEquals(
                    accepted,
                    ServerConfig.settings(),
                    "Rejected publication changed active policy");
            ServerConfig.Backend backend = ServerConfig.backend();
            try {
                ServerConfig.install(
                        new ServerConfig.Backend() {
                            @Override
                            public Optional<ServerConfig.Settings> loadFor(MinecraftServer server) {
                                return Optional.of(withMods(original, excessive));
                            }

                            @Override
                            public Optional<ServerConfig.Settings> reload() {
                                return Optional.of(withMods(original, excessive));
                            }

                            @Override
                            public boolean save(ServerConfig.Settings policy) {
                                return true;
                            }
                        });
                check(!ServerConfig.reload(), "Over-limit reload reported success");
                checkEquals(
                        accepted, ServerConfig.settings(), "Rejected reload changed active policy");
            } finally {
                ServerConfig.install(backend);
            }
            var server = helper.getLevel().getServer();
            // LevelBasedPermissionSet.ALL is the permission-zero set 1.21.11 still offers for a
            // command source, so every help topic is checked as an ordinary player reaches it.
            @SuppressWarnings("deprecation")
            var source =
                    server.createCommandSourceStack()
                            .withPermission(LevelBasedPermissionSet.ALL)
                            .withSuppressedOutput();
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
            throw new GameTestAssertException(
                    Component.literal("Registered command help failed: " + failure.getMessage()),
                    0);
        } finally {
            apply(original);
        }
        helper.succeed();
    }

    /**
     * An unreadable policy file keeps the active policy on reload and fails {@code /ss reload},
     * while a server starting with that file runs on the default policy. To reproduce in-game: on
     * Fabric, add {@code examplemod} with {@code /ss deny mod add examplemod}, then break the
     * syntax of the active {@code somestacks-server.toml} (for example delete a closing bracket)
     * and run {@code /ss reload}. The command reports that the previous policy remains active and
     * {@code /ss deny mod list} still names {@code examplemod}; the server log names the file.
     * Restart the server with the file still broken: the log says the default policy is kept and
     * {@code /ss deny mod list} is empty.
     *
     * @param helper the GameTest helper running this check
     */
    public static void unreadablePolicyReloadKeepsActivePolicy(GameTestHelper helper) {
        ServerConfig.Settings original = ServerConfig.settings();
        ServerConfig.Backend backend = ServerConfig.backend();
        MinecraftServer server = helper.getLevel().getServer();
        Path file =
                server.getWorldPath(LevelResource.ROOT)
                        .resolve("serverconfig")
                        .resolve("somestacks-unreadable-policy-gametest.toml");
        TomlPolicyFile policyFile = new TomlPolicyFile(file);
        try {
            Files.createDirectories(file.getParent());
            // An unclosed table header and an unterminated array: TOML syntax errors.
            Files.writeString(file, "[compatibility\ndisable_mods = [\"examplemod\"\n");
            ServerConfig.install(
                    new ServerConfig.Backend() {
                        @Override
                        public Optional<ServerConfig.Settings> loadFor(MinecraftServer starting) {
                            return reload();
                        }

                        @Override
                        public Optional<ServerConfig.Settings> reload() {
                            return policyFile.read(ServerConfig.defaults());
                        }

                        @Override
                        public boolean save(ServerConfig.Settings policy) {
                            return policyFile.write(policy);
                        }
                    });
            apply(
                    policy(
                            original,
                            Map.of(ServerConfig.Setting.DISABLE_MODS, List.of("examplemod"))));
            ServerConfig.Settings applied = ServerConfig.settings();
            checkEquals(
                    0,
                    server.getCommands()
                            .getDispatcher()
                            .execute(
                                    "ss reload",
                                    server.createCommandSourceStack()
                                            .withPermission(LevelBasedPermissionSet.OWNER)
                                            .withSuppressedOutput()),
                    "Reload of an unreadable policy file reported success");
            checkEquals(applied, ServerConfig.settings(), "Unreadable reload changed the policy");
            check(ServerConfig.isModDisabled("examplemod"), "Unreadable reload lost a denial");

            check(
                    !ServerConfig.loadFor(server),
                    "Start-up load of an unreadable policy file reported success");
            checkEquals(
                    ServerConfig.defaults(),
                    ServerConfig.settings(),
                    "Starting on an unreadable policy file did not use the defaults");
        } catch (IOException | CommandSyntaxException failure) {
            throw new GameTestAssertException(
                    Component.literal("Unreadable policy scenario failed: " + failure.getMessage()),
                    0);
        } finally {
            ServerConfig.install(backend);
            apply(original);
        }
        // A failed run leaves the fixture in the disposable GameTest world; the next run rewrites
        // it.
        try {
            Files.deleteIfExists(file);
        } catch (IOException cleanup) {
            throw new GameTestAssertException(
                    Component.literal("Could not remove the unreadable policy fixture: " + cleanup),
                    0);
        }
        helper.succeed();
    }

    private static void apply(ServerConfig.Settings policy) {
        ServerConfig.apply(policy);
    }

    private static ServerConfig.Settings withMods(ServerConfig.Settings base, List<String> mods) {
        return policy(base, Map.of(ServerConfig.Setting.GEN_MODS, mods));
    }

    private static void refuses(Runnable action) {
        boolean refused = false;
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            refused = true;
        }
        check(refused, "Invalid namespace policy was accepted");
    }
}
