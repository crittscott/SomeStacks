package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.client.BarTextureStore;
import com.github.crittscott.somestacks.client.BarTextureStore.BarTextureData;
import com.github.crittscott.somestacks.client.ClientRenderPlatform;
import com.github.crittscott.somestacks.client.ItemRenderOverrides;
import com.github.crittscott.somestacks.client.measure.ModelMeasurement;
import com.github.crittscott.somestacks.client.renderconfig.ItemRenderConfig;
import com.github.crittscott.somestacks.client.renderconfig.OverrideJsonCodec;
import com.github.crittscott.somestacks.client.renderconfig.RenderMode;
import com.github.crittscott.somestacks.client.renderconfig.RenderOffset;
import com.github.crittscott.somestacks.client.renderconfig.RenderProfile;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

import org.joml.Vector3f;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import javax.annotation.Nullable;

/**
 * Client render data rules. The user's render-override file, {@code
 * config/somestacks/item_overrides.json}, is driven through the handlers {@code /ss item} and
 * {@code /ss write changed} call, against the real file, which each check backs up and restores.
 * Override layer precedence and Bar texture mapping files are checked through their resource-reload
 * entry points. None of these needs a client singleton, so they run headlessly. {@link
 * #measurementDrawsThroughTheItemRenderer} is the exception: it needs a running client. Checks that
 * implement or pass client-only render types live in {@link ClientCallbackChecks} instead, because
 * loading this class on the dedicated test server must not load them.
 */
public final class RenderOverrideChecks {
    private static final ResourceLocation APPLE = id("minecraft", "apple");

    /** The Bar texture an object mapping without a texture uses, written out independently. */
    static final ResourceLocation BASE_INGOT = id("somestacks", "block/minecraft/base_ingot");

    /** Tolerance for comparing measured bounds, which pass through float matrices. */
    private static final double BOUNDS_TOLERANCE = 1.0e-4;

    private static final ResourceLocation COPPER = id("minecraft", "copper_ingot");
    private static final ResourceLocation DIRT = id("minecraft", "dirt");
    private static final ResourceLocation GOLD = id("minecraft", "gold_ingot");
    private static final ResourceLocation IRON = id("minecraft", "iron_ingot");
    private static final ResourceLocation NETHERITE = id("minecraft", "netherite_ingot");
    private static final ResourceLocation SAND = id("minecraft", "sand");

    private RenderOverrideChecks() {}

    // Retain 1.20.1 identifier constructors; Forge's warning concerns porting to 1.21.
    @SuppressWarnings("removal")
    private static ResourceLocation id(String namespace, String path) {
        return new ResourceLocation(namespace, path);
    }

    /**
     * To reproduce in-game: quit, put a syntax error in {@code
     * config/somestacks/item_overrides.json} (delete its last closing brace), start the game, and
     * run {@code /ss item minecraft:apple gui} and then {@code /ss write changed}. The command
     * fails, saying the file could not be read, and the file is unchanged. Restore the brace, add
     * {@code "minecraft:dirt": {"mode": "flat"}}, and run {@code /ss write changed} again: it
     * succeeds, the file gains the apple entry, and it keeps the dirt entry exactly as written
     * along with every other entry. Then run {@code /ss item minecraft:dirt reset} and {@code /ss
     * write changed}: the dirt entry is gone.
     *
     * <p>The handlers' one-time read is reset by reflection before each scenario, standing in for a
     * restart.
     *
     * @param helper the GameTest helper running this check
     */
    public static void userFileIsNeverOverwrittenWhenUnreadableAndKeepsMalformedEntries(
            GameTestHelper helper) {
        try (UserFileScope scope = new UserFileScope()) {
            String broken = "{\"minecraft:stone\": {\"mode\": \"gui\"},";
            Files.writeString(scope.file, broken);
            scope.resetUserLayer();
            ItemRenderOverrides.putUser(APPLE, gui());
            ItemRenderOverrides.WriteResult refused = ItemRenderOverrides.writeUserFile();
            check(!refused.written(), "Unreadable user file was written");
            checkEquals(broken, Files.readString(scope.file), "Unreadable user file changed");

            JsonObject fixed =
                    JsonParser.parseString(
                                    """
                                    {
                                      "minecraft:stone": {"mode": "gui"},
                                      "minecraft:dirt": {"mode": "flat"},
                                      "minecraft:sand": {"mode": "3d", "scale": "big"},
                                      "Not An Item!": {"mode": "gui"},
                                      "minecraft:gravel": 5
                                    }
                                    """)
                            .getAsJsonObject();
            Files.writeString(scope.file, fixed.toString());
            check(
                    ItemRenderOverrides.writeUserFile().written(),
                    "Fixed user file was not read again and written");
            JsonObject written = readFile(scope.file);
            checkEquals(
                    fixed.get("minecraft:stone"),
                    written.get("minecraft:stone"),
                    "Valid file entry");
            check(written.has(APPLE.toString()), "Session entry was not written");
            for (String key :
                    new String[] {
                        "minecraft:dirt", "minecraft:sand", "Not An Item!", "minecraft:gravel"
                    }) {
                checkEquals(fixed.get(key), written.get(key), "Malformed entry " + key);
            }

            ItemRenderOverrides.removeUser(DIRT);
            ItemRenderOverrides.putUser(SAND, gui());
            check(ItemRenderOverrides.writeUserFile().written(), "Second write failed");
            written = readFile(scope.file);
            check(!written.has(DIRT.toString()), "Reset kept the malformed dirt entry");
            checkEquals(
                    "gui",
                    written.getAsJsonObject(SAND.toString()).get("mode").getAsString(),
                    "Session edit did not replace the malformed sand entry");
            checkEquals(
                    fixed.get("minecraft:gravel"),
                    written.get("minecraft:gravel"),
                    "Untouched malformed entry");
        } catch (IOException | ReflectiveOperationException exception) {
            throw new AssertionError("User override file scenario failed", exception);
        }
        helper.succeed();
    }

    /**
     * To reproduce in-game: in a resource pack's {@code
     * assets/minecraft/item_render_overrides/minecraft.json}, give {@code minecraft:apple} {@code
     * {"mode": "gui", "scale": "big"}} and {@code minecraft:stick} {@code {"mode": "nope", "scale":
     * 2}}, then reload resources. The log warns about each bad field, the apple renders in gui mode
     * at normal size, and the stick renders at double size with its measured mode.
     *
     * @param helper the GameTest helper running this check
     */
    public static void malformedFieldsKeepTheEntrysValidFields(GameTestHelper helper) {
        JsonObject root =
                JsonParser.parseString(
                                """
                                {
                                  "minecraft:apple": {"mode": "gui", "scale": "big"},
                                  "minecraft:stick": {"mode": "nope", "scale": 2},
                                  "minecraft:stone": {"offset": [0.5, true, 0], "scale": 0.5},
                                  "minecraft:dirt": {"mode": "3d", "offset": [0.25, 0, -0.25]}
                                }
                                """)
                        .getAsJsonObject();
        OverrideJsonCodec.Document document = OverrideJsonCodec.parse(root, "fixture");
        checkEquals(
                new ItemRenderConfig(RenderMode.GUI, null, null),
                document.entries().get(APPLE),
                "Apple keeps its valid mode");
        checkEquals(
                new ItemRenderConfig(null, 2.0f, null),
                document.entries().get(id("minecraft", "stick")),
                "Stick keeps its valid scale");
        checkEquals(
                new ItemRenderConfig(null, 0.5f, null),
                document.entries().get(id("minecraft", "stone")),
                "Stone keeps its valid scale");
        checkEquals(
                new ItemRenderConfig(RenderMode.THREE_D, null, new RenderOffset(0.25f, 0, -0.25f)),
                document.entries().get(DIRT),
                "Dirt entry");
        checkEquals(
                Set.of("minecraft:apple", "minecraft:stick", "minecraft:stone"),
                document.malformed().keySet(),
                "Entries reported malformed");
        helper.succeed();
    }

    /**
     * To reproduce in-game: in a resource pack, add {@code assets/somestacks/textures/bars/a.json}
     * mapping {@code minecraft:iron_ingot} to {@code "minecraft:block/iron_block"}, {@code
     * minecraft:gold_ingot} to {@code {"tint": "#FF0000"}}, {@code minecraft:copper_ingot} to
     * {@code {"tint": "80FF0000"}}, {@code minecraft:netherite_ingot} to {@code {"tint":
     * "FFFFFF"}}, and {@code minecraft:brick} to {@code {"tint": "nope"}}; and {@code b.json}
     * mapping {@code minecraft:iron_ingot} to {@code {"texture": "minecraft:block/gold_block"}}.
     * Reload resources and fill a Bar Stack with each ingot. The log warns about the brick entry
     * and nothing else; the iron bars show the gold block texture tinted from the iron ingot, the
     * gold bars are red, the copper bars translucent red, and the netherite bars untinted. A file
     * {@code c.json} whose content is a list is skipped with a warning.
     *
     * @param helper the GameTest helper running this check
     */
    public static void barMappingFilesParseTintsAndKeepGoodEntries(GameTestHelper helper) {
        Map<ResourceLocation, JsonElement> files = new HashMap<>();
        files.put(
                id("somestacks", "b"),
                JsonParser.parseString(
                        """
                        {"minecraft:iron_ingot": {"texture": "minecraft:block/gold_block"}}
                        """));
        files.put(
                id("somestacks", "a"),
                JsonParser.parseString(
                        """
                        {
                          "_comment": "not a mapping",
                          "minecraft:iron_ingot": "minecraft:block/iron_block",
                          "minecraft:gold_ingot": {"tint": "#FF0000"},
                          "minecraft:copper_ingot": {"tint": "80FF0000"},
                          "minecraft:netherite_ingot": {"tint": "FFFFFF"},
                          "minecraft:brick": {"tint": "nope"}
                        }
                        """));
        files.put(id("somestacks", "c"), JsonParser.parseString("[1, 2]"));

        // The later file's iron mapping, without a tint, asks for one derived from the item.
        ResourceLocation goldBlock = id("minecraft", "block/gold_block");
        Map<ResourceLocation, BarTextureData> expected =
                Map.of(
                        IRON, new BarTextureData(goldBlock, 0xFFFFFFFF, true),
                        GOLD, new BarTextureData(BASE_INGOT, 0xFFFF0000, false),
                        COPPER, new BarTextureData(BASE_INGOT, 0x80FF0000, false),
                        NETHERITE, new BarTextureData(BASE_INGOT, 0xFFFFFFFF, false));
        checkEquals(expected, BarTextureStore.parseMappings(files), "Bar texture mappings");
        helper.succeed();
    }

    /**
     * To reproduce in-game: in a resource pack's {@code
     * assets/minecraft/item_render_overrides/minecraft.json}, give {@code minecraft:apple} {@code
     * {"mode": "gui", "scale": 1.5}} and reload resources: a stored apple draws in gui mode at one
     * and a half times its size. Run {@code /ss item minecraft:apple 3d 0.5}: it draws in 3d at
     * half size. Run {@code /ss item minecraft:apple reset}: it is back to gui at 1.5.
     *
     * @param helper the GameTest helper running this check
     */
    public static void userOverrideBeatsPackOverrideUntilReset(GameTestHelper helper) {
        try (UserFileScope scope = new UserFileScope()) {
            Files.deleteIfExists(scope.file);
            scope.resetUserLayer();
            ItemStack apple = new ItemStack(Items.APPLE);
            RenderProfile pack = new RenderProfile(RenderMode.GUI, 1.5f, RenderOffset.ZERO);
            RenderProfile user = new RenderProfile(RenderMode.THREE_D, 0.5f, RenderOffset.ZERO);

            PackLayer.install(
                    Map.of(APPLE, new ItemRenderConfig(RenderMode.GUI, 1.5f, RenderOffset.ZERO)));
            checkEquals(pack, ItemRenderOverrides.resolve(apple), "Pack entry");
            ItemRenderOverrides.putUser(
                    APPLE, new ItemRenderConfig(RenderMode.THREE_D, 0.5f, RenderOffset.ZERO));
            checkEquals(user, ItemRenderOverrides.resolve(apple), "User entry over the pack's");
            ItemRenderOverrides.removeUser(APPLE);
            checkEquals(pack, ItemRenderOverrides.resolve(apple), "Pack entry after reset");
        } catch (IOException | ReflectiveOperationException exception) {
            throw new AssertionError("Override precedence scenario failed", exception);
        }
        helper.succeed();
    }

    /**
     * Needs a running client, so it is not a server GameTest; a development-client command runs it.
     * No in-game form: it guards that measurement draws each item through the item renderer, so a
     * custom-drawn item is measured from what it draws. A stone block's measured bounds match its
     * model's quads under its FIXED transform, an apple measures as a flat sprite, and a shield and
     * a chest, which draw through a custom renderer and expose no quads, measure real geometry
     * rather than nothing or a placeholder unit cube.
     */
    public static void measurementDrawsThroughTheItemRenderer() {
        ModelMeasurement.Result stone = ModelMeasurement.measure(new ItemStack(Items.STONE));
        check(stone.gui3d() && stone.flatProjectionAvailable(), "Stone is a 3-D quad model");
        checkBounds(fixedQuadBounds(new ItemStack(Items.STONE)), stone.bounds(), "Stone bounds");

        ModelMeasurement.Result apple = ModelMeasurement.measure(new ItemStack(Items.APPLE));
        check(!apple.gui3d() && apple.flatProjectionAvailable(), "Apple is a flat quad model");
        checkBounds(fixedQuadBounds(new ItemStack(Items.APPLE)), apple.bounds(), "Apple bounds");

        AABB placeholder = new AABB(-0.5, -0.5, -0.5, 0.5, 0.5, 0.5);
        for (ItemStack custom : List.of(new ItemStack(Items.SHIELD), new ItemStack(Items.CHEST))) {
            ModelMeasurement.Result result = ModelMeasurement.measure(custom);
            String name = custom.getItem().toString();
            check(!result.flatProjectionAvailable(), name + " exposed quads to the 2d path");
            AABB bounds = Objects.requireNonNull(result.bounds(), name + " measured nothing");
            double extent =
                    Math.max(bounds.getXsize(), Math.max(bounds.getYsize(), bounds.getZsize()));
            check(
                    extent > BOUNDS_TOLERANCE && !sameBounds(placeholder, bounds),
                    name + " measured " + bounds + " instead of its drawn geometry");
        }
    }

    /** One of the item render overrides' user-layer maps, reached by reflection. */
    @SuppressWarnings("unchecked") // The caller names the field's declared type.
    static <K, V> Map<K, V> userLayer(String name) throws ReflectiveOperationException {
        return (Map<K, V>) UserFileScope.field(name).get(null);
    }

    private static void checkBounds(AABB expected, @Nullable AABB actual, String message) {
        check(
                actual != null && sameBounds(expected, actual),
                message + ": expected " + expected + ", measured " + actual);
    }

    /**
     * The bounds of an ordinary single-pass model's quads under vanilla's FIXED display transform
     * and the item renderer's -0.5 shift, read straight from the model.
     */
    // Common code reads the vanilla BakedModel API, which Forge 1.20.1 deprecates in favor of its
    // own overloads that Fabric lacks.
    @SuppressWarnings("deprecation")
    private static AABB fixedQuadBounds(ItemStack stack) {
        BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0);
        PoseStack pose = new PoseStack();
        model.getTransforms().getTransform(ItemDisplayContext.FIXED).apply(false, pose);
        pose.translate(-0.5f, -0.5f, -0.5f);
        List<BakedQuad> quads = new ArrayList<>();
        for (Direction direction : Direction.values()) {
            quads.addAll(model.getQuads(null, direction, RandomSource.create()));
        }
        quads.addAll(model.getQuads(null, null, RandomSource.create()));
        check(!quads.isEmpty(), stack.getItem() + " has no quads to compare");

        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (BakedQuad quad : quads) {
            int[] data = quad.getVertices();
            for (int base = 0; base < data.length; base += ClientRenderPlatform.VERTEX_STRIDE) {
                Vector3f point =
                        pose.last()
                                .pose()
                                .transformPosition(
                                        new Vector3f(
                                                Float.intBitsToFloat(data[base]),
                                                Float.intBitsToFloat(data[base + 1]),
                                                Float.intBitsToFloat(data[base + 2])));
                minX = Math.min(minX, point.x());
                minY = Math.min(minY, point.y());
                minZ = Math.min(minZ, point.z());
                maxX = Math.max(maxX, point.x());
                maxY = Math.max(maxY, point.y());
                maxZ = Math.max(maxZ, point.z());
            }
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static boolean sameBounds(AABB expected, AABB actual) {
        return Math.abs(expected.minX - actual.minX) < BOUNDS_TOLERANCE
                && Math.abs(expected.minY - actual.minY) < BOUNDS_TOLERANCE
                && Math.abs(expected.minZ - actual.minZ) < BOUNDS_TOLERANCE
                && Math.abs(expected.maxX - actual.maxX) < BOUNDS_TOLERANCE
                && Math.abs(expected.maxY - actual.maxY) < BOUNDS_TOLERANCE
                && Math.abs(expected.maxZ - actual.maxZ) < BOUNDS_TOLERANCE;
    }

    private static ItemRenderConfig gui() {
        return new ItemRenderConfig(RenderMode.GUI, 1.0f, RenderOffset.ZERO);
    }

    private static JsonObject readFile(Path file) throws IOException {
        JsonElement root = JsonParser.parseString(Files.readString(file));
        return root.getAsJsonObject();
    }

    /**
     * Installs a resource-pack layer through the override listener's own reload step, which reads
     * neither the resource manager nor the profiler.
     */
    private static final class PackLayer extends ItemRenderOverrides {
        @SuppressWarnings("NullAway") // apply reads neither the resource manager nor the profiler.
        static void install(Map<ResourceLocation, ItemRenderConfig> entries) {
            new PackLayer().apply(entries, null, null);
        }
    }

    /**
     * Backs up the user file and the resource-pack layer and restores them on close, leaving the
     * handlers' user layer unread and empty so a later read sees the restored file.
     */
    private static final class UserFileScope implements AutoCloseable {
        private final Path file;
        @Nullable private final byte[] backup;
        private final Map<ResourceLocation, ItemRenderConfig> packBackup;

        @SuppressWarnings("unchecked") // CONFIG_MAP's declared type.
        private UserFileScope() throws IOException, ReflectiveOperationException {
            file = (Path) field("USER_FILE").get(null);
            backup = Files.exists(file) ? Files.readAllBytes(file) : null;
            packBackup =
                    new HashMap<>(
                            (Map<ResourceLocation, ItemRenderConfig>)
                                    field("CONFIG_MAP").get(null));
            Files.createDirectories(file.getParent());
        }

        private static Field field(String name) throws NoSuchFieldException {
            Field field = ItemRenderOverrides.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private void resetUserLayer() throws ReflectiveOperationException {
            ((Map<?, ?>) field("USER_OVERRIDES").get(null)).clear();
            ((Map<?, ?>) field("USER_SET_ASIDE").get(null)).clear();
            Field state = field("userFileState");
            state.set(null, Enum.valueOf((Class) state.getType(), "UNREAD"));
            ItemRenderOverrides.clearResolvedProfiles();
        }

        @Override
        public void close() throws IOException, ReflectiveOperationException {
            try {
                if (backup == null) {
                    Files.deleteIfExists(file);
                } else {
                    Files.write(file, backup);
                }
            } finally {
                PackLayer.install(packBackup);
                resetUserLayer();
            }
        }
    }
}
