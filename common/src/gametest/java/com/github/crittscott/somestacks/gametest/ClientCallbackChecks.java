package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;

import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.client.BarTextureStore;
import com.github.crittscott.somestacks.client.BarTextureStore.BarTextureData;
import com.github.crittscott.somestacks.client.ClientRenderPlatform;
import com.github.crittscott.somestacks.client.ItemRenderOverrides;
import com.github.crittscott.somestacks.client.renderconfig.ItemRenderConfig;
import com.github.crittscott.somestacks.client.renderconfig.RenderMode;
import com.github.crittscott.somestacks.client.renderconfig.RenderOffset;
import com.github.crittscott.somestacks.util.BlockType;
import com.google.gson.JsonElement;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiFunction;

/**
 * Development-client assertions: the loader callback's cancellation result, and the render checks
 * that need the client's renderers. These checks implement and pass client-only render types, so
 * they live here, in a class only the development client's command loads, rather than in a class
 * the dedicated test server also loads.
 */
public final class ClientCallbackChecks {
    /** Alpha above which a texture pixel counts toward a bar's auto tint. */
    private static final int OPAQUE_ALPHA = 127;

    private ClientCallbackChecks() {}

    /** Accepts and drops every vertex, so a renderer can be run without drawing. */
    private enum DiscardingConsumer implements VertexConsumer {
        INSTANCE;

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void endVertex() {}

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {}

        @Override
        public void unsetDefaultColor() {}
    }

    /**
     * Observable local callback outputs; none of these performs the server's world action. A loader
     * whose callback returns a single result, with no separate block-use and item-use denial,
     * reports only {@code consumed}; {@code reportsDenials} is then false and the denial fields are
     * not asserted.
     */
    public record Result(
            boolean consumed, boolean reportsDenials, boolean blockDenied, boolean itemDenied) {
        /**
         * A callback that reports only whether it consumed the click.
         *
         * @param consumed whether the callback consumed the click
         * @return a result whose {@code reportsDenials} and denial fields are false
         */
        public static Result consumedOnly(boolean consumed) {
            return new Result(consumed, false, false, false);
        }

        /**
         * A callback that also reports separate block-use and item-use denial.
         *
         * @param consumed whether the callback consumed the click
         * @param blockDenied whether the callback denied block use
         * @param itemDenied whether the callback denied item use
         * @return a result whose {@code reportsDenials} is true
         */
        public static Result withDenials(
                boolean consumed, boolean blockDenied, boolean itemDenied) {
            return new Result(consumed, true, blockDenied, itemDenied);
        }
    }

    /**
     * To reproduce in-game: launch the loader's runClientGameTests client, join a world, aim at a
     * Storage or Singles Stack holding at least two items that all draw in 2d (apples, for
     * example), release Shift and the Stack Modifier, and run /ssclienttest. It invokes the actual
     * loader callback for main/off hand and checks that it consumes the click and, where the loader
     * reports them separately, that it denies both block use and item use. It does not send a
     * vanilla use packet or extract contents. It also runs {@link
     * RenderOverrideChecks#measurementDrawsThroughTheItemRenderer}, {@link
     * #barAutoTintAveragesTheItemsTexture} and, on the aimed stack, {@link
     * #gridRenderFollowsProfileEditsWithTwoBatchSwitches}, which need the client's renderers. A
     * translated success/failure message reports the assertions; server GameTests cannot exercise
     * this client-only boundary.
     *
     * @param modifierDown whether the client's Stack Modifier is held; the check refuses to run
     *     while it is
     * @param callback invokes the loader's local block-use callback for a hand and the aimed hit
     *     and returns what it reported
     * @return 1 when every assertion passed, 0 when one failed or the check could not run; the
     *     outcome is also shown to the player
     */
    public static int run(
            boolean modifierDown, BiFunction<InteractionHand, BlockHitResult, Result> callback) {
        Minecraft client = Minecraft.getInstance();
        try {
            if (client.player == null
                    || client.level == null
                    || !(client.hitResult instanceof BlockHitResult hit)
                    || BlockType.of(client.level.getBlockState(hit.getBlockPos()).getBlock())
                            == null) {
                throw new IllegalStateException("Aim at a Some Stacks block in a loaded world");
            }
            if (modifierDown || client.player.isShiftKeyDown()) {
                throw new IllegalStateException("Release Shift and the Stack Modifier");
            }
            var main = client.player.getMainHandItem().copy();
            var off = client.player.getOffhandItem().copy();
            checkConsumedAndDenied(callback.apply(InteractionHand.MAIN_HAND, hit), "Main-hand");
            checkConsumedAndDenied(callback.apply(InteractionHand.OFF_HAND, hit), "Off-hand");
            GameTestScaffold.check(
                    ItemStack.matches(main, client.player.getMainHandItem()),
                    "Local callback changed main-hand contents");
            GameTestScaffold.check(
                    ItemStack.matches(off, client.player.getOffhandItem()),
                    "Local callback changed off-hand contents");
            RenderOverrideChecks.measurementDrawsThroughTheItemRenderer();
            barAutoTintAveragesTheItemsTexture();
            if (!(client.level.getBlockEntity(hit.getBlockPos()) instanceof StackBlockEntity be)) {
                throw new IllegalStateException("The aimed stack has no block entity");
            }
            gridRenderFollowsProfileEditsWithTwoBatchSwitches(be);
            client.player.displayClientMessage(
                    Component.translatable("somestacks_gametest.message.client_callback_passed"),
                    false);
            return 1;
        } catch (RuntimeException failure) {
            if (client.player != null) {
                client.player.displayClientMessage(
                        Component.translatable(
                                "somestacks_gametest.message.client_callback_failed",
                                failure.getMessage()),
                        false);
            }
            return 0;
        }
    }

    private static void checkConsumedAndDenied(Result result, String hand) {
        GameTestScaffold.check(result.consumed(), hand + " callback did not consume the click");
        if (result.reportsDenials()) {
            GameTestScaffold.check(result.blockDenied(), hand + " callback allowed block use");
            GameTestScaffold.check(result.itemDenied(), hand + " callback allowed item use");
        }
    }

    /**
     * Needs a running client, so it is not a server GameTest; {@link #run} runs it. To reproduce
     * in-game: put an apple in a Bar Stack with no resource pack that maps it; the bar takes the
     * apple texture's average color, lightened slightly. The check reads the apple's texture file
     * itself and averages its opaque pixels, and expects the tint Bar auto-tinting derives from the
     * sprite the atlas already decoded, so it fails if that image ever differs from the file.
     */
    public static void barAutoTintAveragesTheItemsTexture() {
        ItemStack apple = new ItemStack(Items.APPLE);
        BarTextureData data = BarTextureStore.getTexture(apple);
        checkEquals(
                RenderOverrideChecks.BASE_INGOT,
                data.texture(),
                "Apple's bar texture (a pack maps the apple)");

        BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(apple, null, null, 0);
        BakedQuad first = null;
        for (BakedModel pass :
                ClientRenderPlatform.renderPasses(model, apple, ItemDisplayContext.GUI)) {
            for (List<BakedQuad> group :
                    ClientRenderPlatform.quadGroups(pass, RandomSource.create())) {
                if (first == null && !group.isEmpty()) {
                    first = group.get(0);
                }
            }
        }
        BakedQuad quad = Objects.requireNonNull(first, "The apple draws no model quad");
        check(!quad.isTinted(), "The apple's first quad is tinted (a pack changed its model)");

        ResourceLocation file =
                SpriteSource.TEXTURE_ID_CONVERTER.idToFile(quad.getSprite().contents().name());
        long sumR = 0, sumG = 0, sumB = 0;
        int count = 0;
        try (InputStream in =
                        Minecraft.getInstance()
                                .getResourceManager()
                                .getResourceOrThrow(file)
                                .open();
                NativeImage image = NativeImage.read(in)) {
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int abgr = image.getPixelRGBA(x, y);
                    if (FastColor.ABGR32.alpha(abgr) > OPAQUE_ALPHA) {
                        sumR += FastColor.ABGR32.red(abgr);
                        sumG += FastColor.ABGR32.green(abgr);
                        sumB += FastColor.ABGR32.blue(abgr);
                        count++;
                    }
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + file, e);
        }
        check(count > 0, file + " has no opaque pixel");
        int expected =
                FastColor.ARGB32.color(
                        255,
                        lightened((int) (sumR / count)),
                        lightened((int) (sumG / count)),
                        lightened((int) (sumB / count)));
        checkEquals(expected, data.color(), "Apple's bar tint");
    }

    /**
     * Needs a running client, so it is not a server GameTest; {@link #run} runs it on the aimed
     * stack. It calls the block entity's renderer directly, outside a frame, with buffers that
     * record which render types are asked for and draw nothing. To reproduce in-game: fill a
     * Singles Stack with apples and look at it; every apple draws as a flat picture on a small
     * cube. Run {@code /ss item minecraft:apple 3d}: they draw at once as 3d apples, though the
     * stack itself did not change. Run {@code /ss item minecraft:apple reset}: they are flat again.
     *
     * <p>The check needs a Storage or Singles Stack holding at least two items, all drawn in 2d. It
     * expects the block's flat items to ask for the solid and then the cutout render type once
     * each, rather than alternating item by item; after every item is set to 3d through the {@code
     * /ss item} handler, neither type; and after the reset, both again. The user layer is restored
     * afterward.
     *
     * @param be the aimed Storage or Singles block entity
     */
    public static void gridRenderFollowsProfileEditsWithTwoBatchSwitches(StackBlockEntity be) {
        check(
                be instanceof StorageStackBE || be instanceof SinglesStackBE,
                "Aim at a Storage or Singles Stack");
        Set<ResourceLocation> items = new TreeSet<>();
        int occupied = 0;
        for (int slot = 0; slot < be.getItems().getSlots(); slot++) {
            ItemStack stack = be.getItems().getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            occupied++;
            check(
                    ItemRenderOverrides.resolve(stack).mode() == RenderMode.TWO_D,
                    "Aim at a stack whose items all draw in 2d; " + stack.getItem() + " does not");
            items.add(itemId(stack));
        }
        check(occupied >= 2, "Aim at a stack holding at least two items");

        List<RenderType> flat = List.of(RenderType.solid(), RenderType.cutout());
        checkEquals(flat, renderTypesAskedFor(be), "Render types of 2d items");
        try {
            Map<ResourceLocation, ItemRenderConfig> overrides =
                    RenderOverrideChecks.userLayer("USER_OVERRIDES");
            Map<String, JsonElement> setAside = RenderOverrideChecks.userLayer("USER_SET_ASIDE");
            Map<ResourceLocation, ItemRenderConfig> savedOverrides = new HashMap<>(overrides);
            Map<String, JsonElement> savedSetAside = new HashMap<>(setAside);
            try {
                for (ResourceLocation item : items) {
                    ItemRenderOverrides.putUser(
                            item,
                            new ItemRenderConfig(RenderMode.THREE_D, 1.0f, RenderOffset.ZERO));
                }
                List<RenderType> asked = renderTypesAskedFor(be);
                check(
                        !asked.contains(RenderType.solid()) && !asked.contains(RenderType.cutout()),
                        "Items set to 3d still asked for " + asked);
                for (ResourceLocation item : items) {
                    ItemRenderOverrides.removeUser(item);
                }
                overrides.putAll(savedOverrides);
                ItemRenderOverrides.clearResolvedProfiles();
                checkEquals(flat, renderTypesAskedFor(be), "Render types after the reset");
            } finally {
                overrides.clear();
                overrides.putAll(savedOverrides);
                setAside.clear();
                setAside.putAll(savedSetAside);
                ItemRenderOverrides.clearResolvedProfiles();
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not reach the user render layer", e);
        }
    }

    /** The registry id of the stack's item. */
    // Common GameTests run on both loaders; Fabric has no ForgeRegistries, so they read the
    // vanilla registry Forge 1.20.1 deprecates.
    @SuppressWarnings("deprecation")
    private static ResourceLocation itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    /** The bar tint's lightening of one averaged channel, toward white by a tenth. */
    private static int lightened(int channel) {
        return (int) Math.min(255, channel + (255 - channel) * 0.1f);
    }

    /**
     * The render types the block entity's renderer asks for in one call, consecutive repeats
     * collapsed, drawn from a pose that puts the block three blocks in front of the camera.
     */
    private static List<RenderType> renderTypesAskedFor(StackBlockEntity be) {
        BlockEntityRenderer<StackBlockEntity> renderer =
                Objects.requireNonNull(
                        Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(be),
                        "The stack has no renderer");
        List<RenderType> asked = new ArrayList<>();
        MultiBufferSource buffers =
                type -> {
                    if (asked.isEmpty() || !asked.get(asked.size() - 1).equals(type)) {
                        asked.add(type);
                    }
                    return DiscardingConsumer.INSTANCE;
                };
        PoseStack pose = new PoseStack();
        pose.translate(-0.5f, -0.5f, -3.0f);
        renderer.render(
                be, 0.0f, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        return asked;
    }
}
