package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.client.BarTextureStore;
import com.github.crittscott.somestacks.client.BarTextureStore.BarTextureData;
import com.github.crittscott.somestacks.client.ItemRenderOverrides;
import com.github.crittscott.somestacks.client.RenderProfile;
import com.github.crittscott.somestacks.renderconfig.ItemRenderConfig;
import com.github.crittscott.somestacks.renderconfig.RenderMode;
import com.github.crittscott.somestacks.renderconfig.RenderOffset;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/**
 * Client resource-pack data rules that need no client: how Bar texture mapping files are parsed,
 * and how the resource-pack render-override layer ranks against the player's own overrides. Both
 * are driven through the production code the client's resource reload runs, without a client
 * resource manager.
 */
public final class RenderDataChecks {
    private static final Identifier APPLE = minecraft("apple");

    /** The Bar texture a mapping without a texture uses, written out independently. */
    private static final Identifier BASE_INGOT =
            Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, "block/minecraft/base_ingot");

    private static final Identifier COPPER = minecraft("copper_ingot");
    private static final Identifier GOLD = minecraft("gold_ingot");
    private static final Identifier IRON = minecraft("iron_ingot");
    private static final Identifier NETHERITE = minecraft("netherite_ingot");

    private RenderDataChecks() {}

    /**
     * Bar mapping files parse textures and tints, skip and warn about bad entries and files while
     * keeping the good ones, and let a later file's entry replace an earlier one.
     *
     * <p>To reproduce in-game: in a resource pack, add {@code
     * assets/somestacks/textures/bars/a.json} mapping {@code minecraft:iron_ingot} to {@code
     * "minecraft:block/iron_block"}, {@code minecraft:gold_ingot} to {@code {"tint": "#FF0000"}},
     * {@code minecraft:copper_ingot} to {@code {"tint": "80FF0000"}}, {@code
     * minecraft:netherite_ingot} to {@code {"tint": "FFFFFF"}}, {@code minecraft:brick} to {@code
     * {"tint": "nope"}}, and {@code Not An Item!} to {@code "minecraft:block/stone"}; and {@code
     * b.json} mapping {@code minecraft:iron_ingot} to {@code {"texture":
     * "minecraft:block/gold_block"}}. Reload resources and fill a Bar Stack with each ingot. The
     * log warns about the brick and {@code Not An Item!} entries; the iron bars show the gold block
     * texture tinted from the iron ingot, the gold bars are red, the copper bars translucent red,
     * and the netherite bars untinted. A file {@code c.json} whose content is a list is skipped
     * with a warning.
     *
     * @param helper the GameTest helper running this check
     */
    public static void barMappingFilesParseTintsAndKeepGoodEntries(GameTestHelper helper) {
        Map<Identifier, JsonElement> files = new HashMap<>();
        files.put(
                file("b"),
                JsonParser.parseString(
                        """
                        {"minecraft:iron_ingot": {"texture": "minecraft:block/gold_block"}}
                        """));
        files.put(
                file("a"),
                JsonParser.parseString(
                        """
                        {
                          "_comment": "not a mapping",
                          "minecraft:iron_ingot": "minecraft:block/iron_block",
                          "minecraft:gold_ingot": {"tint": "#FF0000"},
                          "minecraft:copper_ingot": {"tint": "80FF0000"},
                          "minecraft:netherite_ingot": {"tint": "FFFFFF"},
                          "minecraft:brick": {"tint": "nope"},
                          "Not An Item!": "minecraft:block/stone"
                        }
                        """));
        files.put(file("c"), JsonParser.parseString("[1, 2]"));

        // The later file's iron mapping, without a tint, asks for one derived from the item.
        Identifier goldBlock = minecraft("block/gold_block");
        Map<Identifier, BarTextureData> expected =
                Map.of(
                        IRON, new BarTextureData(goldBlock, 0xFFFFFFFF, true),
                        GOLD, new BarTextureData(BASE_INGOT, 0xFFFF0000, false),
                        COPPER, new BarTextureData(BASE_INGOT, 0x80FF0000, false),
                        NETHERITE, new BarTextureData(BASE_INGOT, 0xFFFFFFFF, false));
        checkEquals(expected, BarTextureStore.parseMappings(files), "Bar texture mappings");
        helper.succeed();
    }

    /**
     * A user render override from {@code /ss item} takes precedence over a resource pack's until it
     * is reset.
     *
     * <p>To reproduce in-game: in a resource pack's {@code
     * assets/minecraft/item_render_overrides/minecraft.json}, give {@code minecraft:apple} {@code
     * {"mode": "gui", "scale": 1.5}} and reload resources: a stored apple draws in gui mode at one
     * and a half times its size. Run {@code /ss item minecraft:apple 3d 0.5}: it draws in 3d at
     * half size. Run {@code /ss item minecraft:apple reset}: it is back to gui at 1.5.
     *
     * @param helper the GameTest helper running this check
     */
    // The sandbox redirects the override store and restores it on close; the body never reads it.
    @SuppressWarnings("try")
    public static void userOverrideBeatsPackOverrideUntilReset(GameTestHelper helper) {
        Path directory = null;
        try {
            directory = Files.createTempDirectory("somestacks-overrides");
            try (ItemRenderOverrides.Sandbox ignored = new ItemRenderOverrides.Sandbox(directory)) {
                ItemStack apple = new ItemStack(Items.APPLE);
                RenderProfile pack = new RenderProfile(RenderMode.GUI, 1.5f, RenderOffset.ZERO);
                RenderProfile user = new RenderProfile(RenderMode.THREE_D, 0.5f, RenderOffset.ZERO);

                PackLayer.install(
                        helper,
                        Map.of(
                                APPLE,
                                new ItemRenderConfig(RenderMode.GUI, 1.5f, RenderOffset.ZERO)));
                checkEquals(pack, ItemRenderOverrides.resolve(apple), "Pack entry");
                ItemRenderOverrides.putUser(
                        APPLE, new ItemRenderConfig(RenderMode.THREE_D, 0.5f, RenderOffset.ZERO));
                checkEquals(user, ItemRenderOverrides.resolve(apple), "User entry over the pack's");
                ItemRenderOverrides.removeUser(APPLE);
                checkEquals(pack, ItemRenderOverrides.resolve(apple), "Pack entry after reset");
            }
        } catch (IOException e) {
            throw new IllegalStateException("Override precedence check failed: " + e, e);
        } finally {
            if (directory != null) {
                try (var paths = Files.walk(directory)) {
                    paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
                } catch (IOException ignored) {
                    // The scratch directory is in the system temp area.
                }
            }
        }
        helper.succeed();
    }

    private static Identifier minecraft(String path) {
        return Identifier.fromNamespaceAndPath("minecraft", path);
    }

    private static Identifier file(String name) {
        return Identifier.fromNamespaceAndPath(SomeStacksCommon.MODID, name);
    }

    /**
     * Installs a resource-pack layer through the override listener's own reload step. That step
     * reads neither the resource manager nor the profiler, so the server's resource manager and an
     * inactive profiler stand in for the client's.
     */
    private static final class PackLayer extends ItemRenderOverrides {
        static void install(GameTestHelper helper, Map<Identifier, ItemRenderConfig> entries) {
            new PackLayer()
                    .apply(
                            entries,
                            helper.getLevel().getServer().getResourceManager(),
                            InactiveProfiler.INSTANCE);
        }
    }
}
