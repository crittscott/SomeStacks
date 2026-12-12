package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.ForgeServerConfig;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * The world policy that Forge's own config system persists and reloads: command edits reaching the
 * native config and its TOML file, and an edit to that file published as the active policy. Fabric
 * reads and writes its policy file itself, which its own GameTests check.
 */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
public final class ConfigurationGameTests {
    private static final long CONFIG_RELOAD_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(5);
    private static final int CONFIG_RELOAD_TIMEOUT_TICKS = 10000;

    private ConfigurationGameTests() {}

    /**
     * To reproduce: as an operator, run /ss deny mod add examplemod, then open the world's
     * serverconfig/somestacks-server.toml; compatibility.disable_mods lists examplemod. Run /ss
     * deny mod remove examplemod and the entry is gone from the file. Forge's own config value
     * holds the edit as well, which no player can see.
     *
     * @param helper the GameTest helper running this test
     * @throws IOException if the world's somestacks-server.toml cannot be read
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void commandPolicyEditsPersistToNativeForgeConfig(GameTestHelper helper)
            throws IOException {
        String marker = "somestacks_gametest_native_save";
        var server = helper.getLevel().getServer();
        var spec = ForgeServerConfig.SPEC;
        check(spec.isLoaded(), "Forge server config is not loaded");
        checkEquals(
                1,
                ServiceAndConfigChecks.operatorCommand(server, "ss deny mod add " + marker),
                "Could not add marker by command");
        try {
            ForgeConfigSpec.ConfigValue<?> nativeValue =
                    spec.getValues().get("compatibility.disable_mods");
            check(
                    ((List<?>) nativeValue.get()).contains(marker),
                    "Native config omitted command edit");
            var file =
                    server.getWorldPath(LevelResource.ROOT)
                            .resolve("serverconfig/somestacks-server.toml");
            check(Files.readString(file).contains(marker), "TOML omitted command edit");
        } finally {
            ServerConfig.removeListEntry(ServerConfig.Setting.DISABLE_MODS, marker);
        }
        helper.succeed();
    }

    /**
     * To reproduce: edit render_gallery.gen_mods in the world's somestacks-server.toml while the
     * server runs; /ss gen mod list reflects Forge's reload without restart. The fixture edits the
     * file directly in its own batch and waits for native publication using a wall-clock deadline,
     * since accelerated GameTest ticks do not measure file-watcher latency. File, native value, and
     * common policy are restored on completion or failure. The edit overwrites without truncation
     * to avoid coalescing truncate/write notifications, which NightConfig's watcher skips when
     * their event count exceeds one.
     *
     * @param helper the GameTest helper running this test
     * @throws IOException if the world's somestacks-server.toml cannot be read or the edited file
     *     cannot be written
     */
    @GameTest(
            template = ForgeGameTestSupport.TEMPLATE,
            batch = "somestacks_native_reload",
            timeoutTicks = CONFIG_RELOAD_TIMEOUT_TICKS)
    public static void nativeForgeReloadPublishesPolicy(GameTestHelper helper) throws IOException {
        String marker =
                "somestacks_gametest_native_reload_"
                        + UUID.randomUUID().toString().replace("-", "");
        var spec = ForgeServerConfig.SPEC;
        check(spec.isLoaded(), "Forge server config is not loaded");
        ForgeConfigSpec.ConfigValue<List<? extends String>> nativeValue =
                spec.getValues().get("render_gallery.gen_mods");
        List<String> before = List.copyOf(nativeValue.get());
        ServerConfig.Settings policyBefore = ServerConfig.settings();
        check(!policyBefore.genMods().contains(marker), "Reload marker already present");
        var file =
                helper.getLevel()
                        .getServer()
                        .getWorldPath(LevelResource.ROOT)
                        .resolve("serverconfig/somestacks-server.toml");
        String original = Files.readString(file);
        var entry =
                Pattern.compile("(?m)^([ \\t]*gen_mods[ \\t]*=[ \\t]*)\\[[^\\r\\n]*\\]([ \\t]*)$")
                        .matcher(original);
        check(entry.find(), "Native TOML has no single-line gen_mods entry");
        String edited =
                original.substring(0, entry.start())
                        + entry.group(1)
                        + "[\""
                        + marker
                        + "\"]"
                        + entry.group(2)
                        + original.substring(entry.end());
        int padding =
                original.getBytes(StandardCharsets.UTF_8).length
                        - edited.getBytes(StandardCharsets.UTF_8).length;
        if (padding > 0) edited += " ".repeat(padding);
        long startedAt = System.nanoTime();
        long deadline = startedAt + CONFIG_RELOAD_TIMEOUT_NANOS;
        Files.writeString(file, edited, StandardOpenOption.WRITE);
        helper.onEachTick(
                new Runnable() {
                    private boolean finished;

                    @Override
                    public void run() {
                        if (finished) return;
                        boolean published =
                                ServerConfig.settings().genMods().equals(List.of(marker));
                        if (!published
                                && System.nanoTime() - deadline < 0
                                && helper.getTick() < CONFIG_RELOAD_TIMEOUT_TICKS - 2) {
                            return;
                        }
                        finished = true;
                        boolean nativeLoaded = nativeValue.get().equals(List.of(marker));
                        String timeoutDetail =
                                " (native value loaded edit: "
                                        + nativeLoaded
                                        + ", elapsed milliseconds: "
                                        + TimeUnit.NANOSECONDS.toMillis(
                                                System.nanoTime() - startedAt)
                                        + ", test tick: "
                                        + helper.getTick()
                                        + ")";
                        try {
                            nativeValue.set(before);
                            Files.writeString(file, original);
                        } catch (IOException exception) {
                            helper.fail("Could not restore native TOML: " + exception.getMessage());
                            return;
                        } finally {
                            ServerConfig.publish(policyBefore);
                        }
                        if (published) {
                            helper.succeed();
                        } else {
                            helper.fail(
                                    "Native Forge file reload did not publish policy before its wall-clock or tick limit"
                                            + timeoutDetail);
                        }
                    }
                });
    }
}
