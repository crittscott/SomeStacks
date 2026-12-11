package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.client.BarStackBER;
import com.github.crittscott.somestacks.client.ClientGestures;
import com.github.crittscott.somestacks.client.ClientRenderCommands;
import com.github.crittscott.somestacks.client.ClientServerSettings;
import com.github.crittscott.somestacks.client.CubeRenderHelper;
import com.github.crittscott.somestacks.client.ItemCapture;
import com.github.crittscott.somestacks.client.ItemRenderOverrides;
import com.github.crittscott.somestacks.client.RenderProfile;
import com.github.crittscott.somestacks.client.SomeStacksClient;
import com.github.crittscott.somestacks.client.measure.AutoRenderProfiles;
import com.github.crittscott.somestacks.client.measure.ModelMeasurement;
import com.github.crittscott.somestacks.command.SsCommand;
import com.github.crittscott.somestacks.renderconfig.ItemRenderConfig;
import com.github.crittscott.somestacks.renderconfig.OverrideJsonCodec;
import com.github.crittscott.somestacks.renderconfig.RenderMode;
import com.github.crittscott.somestacks.renderconfig.RenderOffset;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.StackItemStorage;
import com.github.crittscott.somestacks.util.StackMode;
import com.github.crittscott.somestacks.util.StorageCubeIdx;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javax.annotation.Nullable;

/**
 * Development-client assertions behind {@code /ssclienttest}: the loader use-block callback's
 * results, air clicks, item capture and prepared rendering, Bar presentation caching, native
 * client-update ingress, render-profile layers, and the client-side {@code /ss item} and {@code /ss
 * write} commands.
 */
public final class ClientCallbackChecks {
    private ClientCallbackChecks() {}

    /**
     * Observable local callback outputs; none of these performs the server's world action. A loader
     * whose callback reports separate block-use and item-use denial sets {@code denialsReported};
     * one that returns a single result reports only {@code consumed}.
     *
     * @param consumed whether the callback consumed the click
     * @param denialsReported whether the loader's callback reports block-use and item-use denial
     *     separately
     * @param blockDenied whether the callback denied block use; meaningful only when {@code
     *     denialsReported} is true
     * @param itemDenied whether the callback denied item use; meaningful only when {@code
     *     denialsReported} is true
     */
    public record Result(
            boolean consumed, boolean denialsReported, boolean blockDenied, boolean itemDenied) {
        /**
         * A callback that reports only whether it consumed the click.
         *
         * @param consumed whether the callback consumed the click
         * @return a result that reports no separate block-use or item-use denial
         */
        public static Result consumedOnly(boolean consumed) {
            return new Result(consumed, false, false, false);
        }

        /**
         * A callback that also reports whether it denied block use and item use.
         *
         * @param consumed whether the callback consumed the click
         * @param blockDenied whether the callback denied block use
         * @param itemDenied whether the callback denied item use
         * @return a result that reports both denials separately
         */
        public static Result withDenials(
                boolean consumed, boolean blockDenied, boolean itemDenied) {
            return new Result(consumed, true, blockDenied, itemDenied);
        }
    }

    /**
     * The loader's hooks for a right-click that is not a block click, driven with constructed
     * events or the callback's own invoker rather than through vanilla's private {@code
     * startUseItem}.
     *
     * @param modifierKey the loader's Stack Modifier key mapping, held down for the gesture clicks
     * @param emptyHand fires the loader's empty-hand air-click hook for a hand; null where no
     *     loader event carries that click (Fabric reaches it through a {@code Minecraft} mixin,
     *     which stays a manual check)
     * @param useItem fires the loader's held-item use hook for a hand and returns whether the hook
     *     claimed the use
     */
    public record AirClicks(
            KeyMapping modifierKey,
            @Nullable Consumer<InteractionHand> emptyHand,
            Predicate<InteractionHand> useItem) {}

    /** One reply a client command sent through its feedback. */
    private record Reply(boolean success, Component message) {}

    /** Loader-native chunk or block update on an actual client-attached registered entity. */
    @FunctionalInterface
    public interface ClientUpdate {
        /**
         * Feeds {@code tag} to {@code blockEntity} through the loader's native client update
         * handling.
         *
         * @param blockEntity the client-side stack block entity receiving the update
         * @param tag the update data, valid or malformed
         * @param initial true for the initial chunk-load data, false for a later block entity
         *     update packet
         */
        void load(StackBlockEntity blockEntity, CompoundTag tag, boolean initial);
    }

    /**
     * The loader's real client use callbacks claim a stack click in the same way for both hands,
     * and the client-only render caches, profile layers, commands, and update ingress behave on a
     * live client. No in-game form for the malformed update data, which no player action can send.
     *
     * <p>To reproduce in-game: launch the loader's runClientGameTests client, join a world, aim at
     * any stack, release Shift and the Stack Modifier, and run /ssclienttest. It invokes the actual
     * loader callback for main/off hand and checks consumption, plus block/item suppression where
     * the loader's callback reports it separately. It does not send a vanilla use packet or extract
     * contents. A translated success/failure message reports the assertions. It then runs the
     * loader's own checks against the same hit, fires the loader's air-click hooks at a temporary
     * miss with the Stack Modifier held, and also checks item capture, model measurement,
     * render-profile layer priority, the profile and dump commands, the drawing work each forced
     * render mode submits, and prepared grid and Bar submission, Bar presentation reuse and reload
     * invalidation; server GameTests cannot exercise these client-only boundaries. With default
     * resources, view Stone, an Apple, and a Chest in 3d/gui/block/2d profiles, rotate Singles
     * items, walk around every face, and reload resources. Models must remain fitted and correctly
     * tinted, with special models staying on the 3-D path unless explicitly overridden. The command
     * also feeds valid and malformed initial/subsequent updates through each loader's native client
     * entry point on scratch entities, checking inventory and inherited components. Ordinary
     * clients cannot reproduce malformed wire data through player actions.
     *
     * @param modifierDown whether the Stack Modifier key is held; the checks refuse to run while it
     *     is
     * @param callback invokes the loader's local use-block callback for a hand and the aimed hit
     * @param update feeds a block entity update through the loader's native client entry point
     * @param loaderChecks the loader's own additional checks, run against the aimed hit
     * @param airClicks the loader's air-click and item-use hooks
     * @return 1 when every check passed, or 0 when a check failed or the client was not set up for
     *     the run; either way a message reports the outcome to the player
     */
    public static int run(
            boolean modifierDown,
            BiFunction<InteractionHand, BlockHitResult, Result> callback,
            ClientUpdate update,
            Consumer<BlockHitResult> loaderChecks,
            AirClicks airClicks) {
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
            checkOutputs(true, callback.apply(InteractionHand.MAIN_HAND, hit), "Main-hand");
            checkOutputs(false, callback.apply(InteractionHand.OFF_HAND, hit), "Off-hand");
            GameTestScaffold.check(
                    ItemStack.matches(main, client.player.getMainHandItem()),
                    "Local callback changed main-hand contents");
            GameTestScaffold.check(
                    ItemStack.matches(off, client.player.getOffhandItem()),
                    "Local callback changed off-hand contents");
            loaderChecks.accept(hit);
            checkAirClicks(client, client.player, airClicks);
            checkRendering(client, hit);
            checkBarPresentationCache(client, hit);
            checkClientUpdateIngress(client, hit, update);
            client.player.displayClientMessage(
                    Component.translatable("somestacks_gametest.message.client_callback_passed"),
                    false);
            return 1;
        } catch (RuntimeException failure) {
            if (client.player != null) {
                // A translatable component shows a null argument as text, so a message-less failure
                // still reports.
                @SuppressWarnings("NullAway")
                Component failed =
                        Component.translatable(
                                "somestacks_gametest.message.client_callback_failed",
                                failure.getMessage());
                client.player.displayClientMessage(failed, false);
            }
            return 0;
        }
    }

    /**
     * Fires the loader's air-click hooks with the crosshair at a miss, Stone in the off hand, and
     * the player's own hands, aim, and placement mode restored afterward. To reproduce in-game:
     * look at the sky with Stone in both hands and right-click; the stone is used as usual and the
     * mode stays. Hold the Stack Modifier and right-click again: the action bar shows the next
     * placement mode and the stone is not used. Empty the main hand, keep the Stone in the off
     * hand, and right-click with the modifier held: the mode advances again, and the off-hand Stone
     * is not used. On Fabric the empty-hand click reaches the mod through a mixin on vanilla's
     * private {@code startUseItem}, which no callback can drive, so that step is only this manual
     * check there.
     */
    private static void checkAirClicks(Minecraft client, LocalPlayer player, AirClicks clicks) {
        StackMode mode = ClientGestures.currentMode();
        HitResult aimed = client.hitResult;
        Screen screen = client.screen;
        ItemStack main = player.getMainHandItem().copy();
        ItemStack off = player.getOffhandItem().copy();
        List<CustomPacketPayload> sent = new ArrayList<>();
        Consumer<CustomPacketPayload> previousSender = ClientGestures.setSender(sent::add);
        try {
            // The hooks read the crosshair from the client, and the command runs aimed at a stack.
            client.hitResult =
                    BlockHitResult.miss(
                            player.getEyePosition(), player.getDirection(), player.blockPosition());
            // On Forge and NeoForge the Stack Modifier's in-game conflict context reports the key
            // up while any screen is open, and the chat screen that ran this command still is.
            client.screen = null;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STONE));

            clicks.modifierKey().setDown(false);
            GameTestScaffold.check(
                    !clicks.useItem().test(InteractionHand.MAIN_HAND),
                    "Item use at the air without the Stack Modifier was claimed");
            GameTestScaffold.checkEquals(
                    mode,
                    ClientGestures.currentMode(),
                    "Item use at the air without the Stack Modifier changed the mode");

            clicks.modifierKey().setDown(true);
            GameTestScaffold.check(
                    clicks.modifierKey().isDown(), "The held Stack Modifier did not read as down");
            GameTestScaffold.check(
                    !clicks.useItem().test(InteractionHand.OFF_HAND),
                    "Off-hand item use at the air was claimed");
            GameTestScaffold.checkEquals(
                    mode, ClientGestures.currentMode(), "Off-hand item use changed the mode");
            GameTestScaffold.check(
                    clicks.useItem().test(InteractionHand.MAIN_HAND),
                    "Main-hand item use at the air with the Stack Modifier was not claimed");
            StackMode cycled = ClientGestures.currentMode();
            GameTestScaffold.check(
                    cycled != mode, "Main-hand item use with the Stack Modifier kept the mode");

            Consumer<InteractionHand> emptyHand = clicks.emptyHand();
            if (emptyHand != null) {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                emptyHand.accept(InteractionHand.MAIN_HAND);
                GameTestScaffold.check(
                        ClientGestures.currentMode() != cycled,
                        "Empty-hand air click with an occupied off hand kept the mode");
                GameTestScaffold.check(
                        !clicks.useItem().test(InteractionHand.OFF_HAND),
                        "Off-hand item use beside an empty main hand was claimed");
            }
            GameTestScaffold.check(!sent.isEmpty(), "No gesture state was sent for a mode change");
        } finally {
            clicks.modifierKey().setDown(false);
            ClientGestures.setSender(previousSender);
            ClientGestures.resetSync();
            player.setItemInHand(InteractionHand.MAIN_HAND, main);
            player.setItemInHand(InteractionHand.OFF_HAND, off);
            client.hitResult = aimed;
            client.screen = screen;
            // There is no mode setter; cycling round returns to the player's selection.
            for (int step = 0;
                    ClientGestures.currentMode() != mode && step < StackMode.values().length;
                    step++) {
                ClientGestures.cycleMode();
            }
        }
    }

    private static CompoundTag namedComponents(Minecraft client, String name) {
        ItemStack named = new ItemStack(Items.STONE);
        named.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        CompoundTag encoded =
                (CompoundTag)
                        ItemStack.CODEC
                                .encodeStart(
                                        RegistryOps.create(
                                                NbtOps.INSTANCE,
                                                Objects.requireNonNull(
                                                                client.level,
                                                                "client level of the loaded world")
                                                        .registryAccess()),
                                        named)
                                .getOrThrow();
        return encoded.getCompound("components").orElseThrow();
    }

    private static void checkClientUpdateIngress(
            Minecraft client, BlockHitResult hit, ClientUpdate update) {
        var level = Objects.requireNonNull(client.level, "client level of the loaded world");
        var registries = level.registryAccess();
        for (BlockType type : BlockType.values()) {
            var state = type.getBlock().defaultBlockState();
            StackBlockEntity be =
                    (StackBlockEntity)
                            Objects.requireNonNull(
                                    ((StackBlock) type.getBlock())
                                            .newBlockEntity(hit.getBlockPos(), state),
                                    "scratch stack block entity");
            be.getItems().setStackInSlot(0, new ItemStack(Items.STONE));
            be.setLevel(level);
            CompoundTag valid = be.getUpdateTag(registries);
            valid.put("components", namedComponents(client, "original"));
            update.load(be, valid, true);
            CompoundTag baseline = be.saveWithoutMetadata(registries);
            GameTestScaffold.check(
                    baseline.contains("components"), "Inherited update components were not loaded");
            GameTestScaffold.checkEquals(
                    Items.STONE,
                    be.getItems().getStackInSlot(0).getItem(),
                    "Initial client update lost its inventory");
            for (boolean initial : new boolean[] {true, false}) {
                for (int malformed = 0; malformed < 4; malformed++) {
                    CompoundTag invalid = valid.copy();
                    invalid.put("components", namedComponents(client, "rejected"));
                    switch (malformed) {
                        case 0 -> invalid.remove(StackBlockEntity.TAG_DATA_VERSION);
                        case 1 -> invalid.putString(StackBlockEntity.TAG_ITEMS, "not an inventory");
                        case 2 -> invalid.putBoolean("Permanent", true);
                        case 3 ->
                                invalid.getCompound(StackBlockEntity.TAG_ITEMS)
                                        .orElseThrow()
                                        .putString(
                                                StackItemStorage.TAG_SET_ASIDE,
                                                "server-only recovery data");
                        default -> throw new IllegalStateException();
                    }
                    Object cached = new Object();
                    be.setRenderCache(cached);
                    update.load(be, invalid, initial);
                    GameTestScaffold.checkEquals(
                            baseline,
                            be.saveWithoutMetadata(registries),
                            "Rejected native update changed state for " + type + " / " + initial);
                    // The prepared presentation is an opaque object; only the very same one proves
                    // it was kept.
                    @SuppressWarnings("ReferenceEquality")
                    boolean kept = be.renderCache() == cached;
                    GameTestScaffold.check(
                            kept, "Rejected native update discarded prepared presentation");
                }
            }
            StackItemStorage replacement = new StackItemStorage(be.getItems().getSlots());
            replacement.setStackInSlot(1, new ItemStack(Items.DIAMOND));
            CompoundTag changed = valid.copy();
            changed.put(StackBlockEntity.TAG_ITEMS, replacement.save(registries));
            changed.put("components", namedComponents(client, "replacement"));
            update.load(be, changed, false);
            GameTestScaffold.check(
                    be.getItems().getStackInSlot(0).isEmpty(),
                    "Native update retained an old slot");
            GameTestScaffold.checkEquals(
                    Items.DIAMOND,
                    be.getItems().getStackInSlot(1).getItem(),
                    "Subsequent client update did not replace inventory");
            GameTestScaffold.checkEquals(
                    changed.getCompound("components").orElseThrow(),
                    be.saveWithoutMetadata(registries).getCompound("components").orElseThrow(),
                    "Subsequent client update did not replace inherited components");
            GameTestScaffold.check(
                    be.renderCache() == null,
                    "Accepted native update retained prepared presentation");
        }
    }

    private static void checkBarPresentationCache(Minecraft client, BlockHitResult hit) {
        var level = Objects.requireNonNull(client.level, "client level of the loaded world");
        var player = Objects.requireNonNull(client.player, "local player in the loaded world");
        BarStackBE bars =
                new BarStackBE(
                        hit.getBlockPos(), CommonRegistry.barStackBlock().defaultBlockState());
        bars.getItems().setStackInSlot(0, new ItemStack(Items.RESIN_BRICK));
        bars.setLevel(level);
        // BarStackBER's constructor ignores its provider context.
        @SuppressWarnings("NullAway")
        var renderer = new BarStackBER(null);
        var state = renderer.createRenderState();
        renderer.extractRenderState(bars, state, 0, player.getEyePosition(), null);
        Object first = bars.renderCache();
        GameTestScaffold.check(first != null, "Bar presentation was not cached");
        renderer.extractRenderState(bars, state, 0, player.getEyePosition(), null);
        // Reuse means the very same cached presentation object, not an equal rebuild.
        @SuppressWarnings("ReferenceEquality")
        boolean reused = first == bars.renderCache();
        GameTestScaffold.check(reused, "Bar presentation rebuilt without changes");
        SomeStacksClient.onResourceReload();
        renderer.extractRenderState(bars, state, 0, player.getEyePosition(), null);
        // A rebuild replaces the cached presentation object; identity tells it from the old one.
        @SuppressWarnings("ReferenceEquality")
        boolean rebuilt = first != bars.renderCache();
        GameTestScaffold.check(rebuilt, "Bar presentation survived resource invalidation");
        var update = bars.getUpdateTag(level.registryAccess());
        GameTestScaffold.check(
                bars.loadClientUpdate(update, level.registryAccess()),
                "Valid Bar update was rejected");
        GameTestScaffold.check(
                bars.renderCache() == null, "Bar presentation survived an inventory update");
        renderer.extractRenderState(bars, state, 0, player.getEyePosition(), null);
        GameTestScaffold.check(
                bars.renderCache() != null, "Bar presentation did not rebuild after update");
    }

    private static void checkRendering(Minecraft client, BlockHitResult hit) {
        var level = Objects.requireNonNull(client.level, "client level of the loaded world");
        var player = Objects.requireNonNull(client.player, "local player in the loaded world");
        ItemStack stone = new ItemStack(Items.STONE);
        ItemCapture captured =
                ItemCapture.capture(stone, ItemDisplayContext.FIXED, level, new PoseStack());
        var quads = captured.quads();
        var bounds = captured.bounds();
        GameTestScaffold.check(
                !quads.isEmpty() && !captured.hasSpecialGeometry(),
                "Stone did not submit ordinary item quads");
        GameTestScaffold.check(
                bounds != null
                        && bounds.getXsize() > 0
                        && bounds.getYsize() > 0
                        && bounds.getZsize() > 0,
                "Stone model extents are empty");
        ItemCapture special =
                ItemCapture.capture(
                        new ItemStack(Items.CHEST),
                        ItemDisplayContext.FIXED,
                        level,
                        new PoseStack());
        GameTestScaffold.check(
                special.hasSpecialGeometry(), "Chest special geometry was treated as flat art");
        GameTestScaffold.checkEquals(
                quads, captured.quads(), "A later capture changed earlier item quads");
        GameTestScaffold.checkEquals(
                bounds, captured.bounds(), "A later capture changed earlier model extents");
        var gui = ModelMeasurement.measureGui(stone);
        GameTestScaffold.check(
                gui.failure() == null && gui.bounds() != null,
                "GUI model extents could not be measured: " + gui.failure());

        StackItemStorage items = new StackItemStorage(1);
        items.setStackInSlot(0, stone);
        var state = new CubeRenderHelper.GridRenderState();
        CubeRenderHelper.extractGridItems(
                null,
                items,
                1,
                StorageCubeIdx.GRID,
                0,
                CubeRenderHelper.STORAGE_CELL_RENDER_SCALE,
                index -> 0,
                level,
                hit.getBlockPos(),
                player.getEyePosition(),
                state);
        items.setStackInSlot(0, ItemStack.EMPTY);
        SubmitNodeStorage submitted = new SubmitNodeStorage();
        CubeRenderHelper.submitGridItems(state, new PoseStack(), submitted);
        GameTestScaffold.check(
                !submitted.getSubmitsPerOrder().isEmpty(),
                "Prepared grid read the emptied inventory during submission");
        CubeRenderHelper.extractGridItems(
                null,
                items,
                1,
                StorageCubeIdx.GRID,
                0,
                CubeRenderHelper.STORAGE_CELL_RENDER_SCALE,
                index -> 0,
                level,
                hit.getBlockPos(),
                player.getEyePosition(),
                state);
        SubmitNodeStorage empty = new SubmitNodeStorage();
        CubeRenderHelper.submitGridItems(state, new PoseStack(), empty);
        GameTestScaffold.check(
                empty.getSubmitsPerOrder().isEmpty(),
                "Empty extraction retained cells from the previous frame");
        submitted.clear();
        empty.clear();

        checkProfileLayers(stone);
        checkProfileCommands();
        checkRenderModes(client, hit, stone);
        checkBarRendering(client, hit);
    }

    /**
     * The user layer beats the resource-pack layer, which beats measurement; resetting a user entry
     * returns to the pack, a partial entry measures only its mode, and a resource reload discards
     * resolved profiles. Both layers are restored afterward; no override file is written.
     */
    private static void checkProfileLayers(ItemStack stone) {
        Identifier id = BuiltInRegistries.ITEM.getKey(stone.getItem());
        ItemRenderConfig priorPack = ItemRenderOverrides.CONFIG_MAP.get(id);
        ItemRenderConfig priorUser = ItemRenderOverrides.userOverride(id);
        ItemRenderConfig pack =
                new ItemRenderConfig(RenderMode.GUI, 0.5f, new RenderOffset(0.1f, 0.0f, 0.0f));
        ItemRenderConfig user = new ItemRenderConfig(RenderMode.BLOCK, 0.75f, RenderOffset.ZERO);
        try {
            ItemRenderOverrides.CONFIG_MAP.remove(id);
            ItemRenderOverrides.removeUser(id);
            RenderProfile measured = AutoRenderProfiles.get(stone);
            GameTestScaffold.checkEquals(
                    measured,
                    ItemRenderOverrides.resolve(stone),
                    "An unconfigured item did not use its measured profile");

            ItemRenderOverrides.CONFIG_MAP.put(id, pack);
            SomeStacksClient.onResourceReload();
            GameTestScaffold.checkEquals(
                    profileOf(pack),
                    ItemRenderOverrides.resolve(stone),
                    "A resource reload did not apply the resource-pack layer");

            ItemRenderOverrides.putUser(id, user);
            GameTestScaffold.checkEquals(
                    profileOf(user),
                    ItemRenderOverrides.resolve(stone),
                    "The user layer did not take priority over the resource-pack layer");

            ItemRenderOverrides.removeUser(id);
            GameTestScaffold.checkEquals(
                    profileOf(pack),
                    ItemRenderOverrides.resolve(stone),
                    "Resetting a user override did not return to the resource-pack layer");

            ItemRenderOverrides.putUser(id, new ItemRenderConfig(null, 2.0f, null));
            GameTestScaffold.checkEquals(
                    new RenderProfile(measured.mode(), 2.0f, RenderOffset.ZERO),
                    ItemRenderOverrides.resolve(stone),
                    "A partial override did not measure only its mode");
        } finally {
            if (priorPack == null) {
                ItemRenderOverrides.CONFIG_MAP.remove(id);
            } else {
                ItemRenderOverrides.CONFIG_MAP.put(id, priorPack);
            }
            // Either user-layer call also discards resolved profiles, covering the pack restore.
            if (priorUser == null) {
                ItemRenderOverrides.removeUser(id);
            } else {
                ItemRenderOverrides.putUser(id, priorUser);
            }
        }
    }

    /**
     * Runs the real {@code /ss item} and {@code /ss write} commands against scratch layers and a
     * temporary directory, so the player's own override files are never read or written. To
     * reproduce in-game: {@code /ss item minecraft:stone 2d 1.5 0.25 0.5} changes how Stone
     * renders; {@code /ss write changed} saves it to {@code item_overrides.json}; {@code /ss item
     * minecraft:stone reset} followed by another write removes the entry and Stone is measured
     * again. {@code /ss write minecraft} writes {@code generated_overrides/minecraft.json} with an
     * entry for every vanilla item, Stone among them; {@code /ss write list} dumps the server's
     * {@code gen_mods} namespaces, or says the list is empty when the server lists none.
     */
    private static void checkProfileCommands() {
        var stoneId = BuiltInRegistries.ITEM.getKey(Items.STONE);
        ItemStack stone = new ItemStack(Items.STONE);
        CommandDispatcher<Object> dispatcher = new CommandDispatcher<>();
        List<Reply> replies = new ArrayList<>();
        ClientRenderCommands.register(
                dispatcher,
                new ClientRenderCommands.Feedback<>() {
                    @Override
                    public void success(Object source, Component message) {
                        replies.add(new Reply(true, message));
                    }

                    @Override
                    public void failure(Object source, Component message) {
                        replies.add(new Reply(false, message));
                    }
                });

        Path directory = null;
        try {
            directory = Files.createTempDirectory("somestacks-overrides");
            try (ItemRenderOverrides.Sandbox sandbox = new ItemRenderOverrides.Sandbox(directory)) {
                RenderProfile measured = ItemRenderOverrides.resolve(stone);

                runReportingOnce(dispatcher, replies, "ss item minecraft:stone 2d 1.5 0.25 0.5");
                RenderProfile edited = ItemRenderOverrides.resolve(stone);
                GameTestScaffold.check(
                        edited.mode() == RenderMode.TWO_D
                                && edited.scale() == 1.5f
                                && edited.offset().equals(new RenderOffset(0.25f, 0.5f, 0.0f)),
                        "The item command did not override the measured profile");

                runReportingOnce(dispatcher, replies, "ss write changed");
                GameTestScaffold.checkEquals(
                        Set.of(stoneId),
                        readUserFile(sandbox.userFile()).keySet(),
                        "The user file held more than the explicit user settings");
                sandbox.reloadUserFile();
                GameTestScaffold.checkEquals(
                        edited,
                        ItemRenderOverrides.resolve(stone),
                        "The saved user override did not survive a reload");

                runReportingOnce(dispatcher, replies, "ss item minecraft:stone reset");
                GameTestScaffold.checkEquals(
                        measured,
                        ItemRenderOverrides.resolve(stone),
                        "Reset left the user override active");
                runReportingOnce(dispatcher, replies, "ss write changed");
                GameTestScaffold.check(
                        readUserFile(sandbox.userFile()).isEmpty(),
                        "Reset left its entry in the user file");
                checkUnreadableUserFileIsKept(sandbox);
                checkDumpCommands(dispatcher, replies, directory, stoneId);
            }
        } catch (IOException | CommandSyntaxException e) {
            throw new IllegalStateException("Profile command check failed: " + e.getMessage(), e);
        } finally {
            if (directory != null) {
                try (var files = Files.walk(directory)) {
                    files.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
                } catch (IOException ignored) {
                    // The scratch directory is in the system temp area.
                }
            }
        }
    }

    /**
     * Runs one client command and returns its replies, failing the check unless it succeeded and
     * every reply reported success.
     */
    private static List<Reply> runSucceeding(
            CommandDispatcher<Object> dispatcher, List<Reply> replies, String command)
            throws CommandSyntaxException {
        replies.clear();
        int result = dispatcher.execute(command, new Object());
        for (Reply reply : replies) {
            GameTestScaffold.check(
                    reply.success(), "/" + command + " failed: " + reply.message().getString());
        }
        GameTestScaffold.checkEquals(1, result, "/" + command + " result");
        return List.copyOf(replies);
    }

    /** Runs one client command that must succeed with exactly one reply. */
    private static void runReportingOnce(
            CommandDispatcher<Object> dispatcher, List<Reply> replies, String command)
            throws CommandSyntaxException {
        GameTestScaffold.checkEquals(
                1,
                runSucceeding(dispatcher, replies, command).size(),
                "/" + command + " should report once");
    }

    /**
     * Runs inside a sandbox whose generated directory is {@code generated_overrides} under {@code
     * directory}. {@code ss write minecraft} must write a complete, parseable dump holding Stone;
     * {@code ss write list} must succeed when the server lists dump namespaces and fail with the
     * empty-list message when it lists none.
     */
    private static void checkDumpCommands(
            CommandDispatcher<Object> dispatcher,
            List<Reply> replies,
            Path directory,
            Identifier stoneId)
            throws IOException, CommandSyntaxException {
        runSucceeding(dispatcher, replies, "ss write minecraft");
        Path dump = directory.resolve("generated_overrides").resolve("minecraft.json");
        GameTestScaffold.check(Files.exists(dump), "/ss write minecraft wrote no " + dump);
        OverrideJsonCodec.Document document =
                OverrideJsonCodec.parse(readJson(dump), dump.toString());
        GameTestScaffold.check(
                document.malformed().isEmpty(),
                "The minecraft dump held entries its own parser skipped: "
                        + document.malformed().keySet());
        GameTestScaffold.check(
                document.entries().containsKey(stoneId), "The minecraft dump left out Stone");

        if (ClientServerSettings.genMods().isEmpty()) {
            replies.clear();
            GameTestScaffold.checkEquals(
                    0,
                    dispatcher.execute("ss write list", new Object()),
                    "/ss write list with no server gen_mods result");
            GameTestScaffold.checkEquals(
                    List.of(new Reply(false, Component.translatable(SsCommand.GEN_MODS_EMPTY))),
                    replies,
                    "/ss write list with no server gen_mods did not report the empty list");
        } else {
            runSucceeding(dispatcher, replies, "ss write list");
        }
    }

    private static Map<?, ItemRenderConfig> readUserFile(Path file) throws IOException {
        JsonObject json = new Gson().fromJson(Files.readString(file), JsonObject.class);
        return OverrideJsonCodec.parse(json, file.toString()).entries();
    }

    /**
     * Runs inside a sandbox; {@link ItemRenderOverrides.Sandbox#reloadUserFile} stands in for a
     * restart. To reproduce in-game: quit, put a syntax error in {@code
     * config/somestacks/item_overrides.json} (delete its last closing brace), start the game, and
     * run {@code /ss item minecraft:apple gui} and then {@code /ss write changed}. The command
     * fails, saying the file could not be read, and the file is unchanged. Restore the brace, add
     * {@code "minecraft:dirt": {"mode": "flat"}}, and run {@code /ss write changed} again: it
     * succeeds, the file gains the apple entry, and it keeps the dirt entry exactly as written
     * along with every other entry. Then run {@code /ss item minecraft:dirt reset} and {@code /ss
     * write changed}: the dirt entry is gone.
     */
    private static void checkUnreadableUserFileIsKept(ItemRenderOverrides.Sandbox sandbox)
            throws IOException {
        Identifier apple = BuiltInRegistries.ITEM.getKey(Items.APPLE);
        Identifier dirt = BuiltInRegistries.ITEM.getKey(Items.DIRT);
        Identifier sand = BuiltInRegistries.ITEM.getKey(Items.SAND);
        ItemRenderConfig gui = new ItemRenderConfig(RenderMode.GUI, 1.0f, RenderOffset.ZERO);
        Path file = sandbox.userFile();
        String broken = "{\"minecraft:stone\": {\"mode\": \"gui\"},";
        Files.writeString(file, broken);
        sandbox.reloadUserFile();
        ItemRenderOverrides.putUser(apple, gui);
        GameTestScaffold.check(
                !ItemRenderOverrides.writeUserFile().written(), "Unreadable user file was written");
        GameTestScaffold.checkEquals(
                broken, Files.readString(file), "Unreadable user file changed");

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
        Files.writeString(file, fixed.toString());
        GameTestScaffold.check(
                ItemRenderOverrides.writeUserFile().written(),
                "Fixed user file was not read again and written");
        JsonObject written = readJson(file);
        GameTestScaffold.checkEquals(
                fixed.get("minecraft:stone"), written.get("minecraft:stone"), "Valid entry");
        GameTestScaffold.check(written.has(apple.toString()), "Session entry was not written");
        for (String key :
                List.of("minecraft:dirt", "minecraft:sand", "Not An Item!", "minecraft:gravel")) {
            GameTestScaffold.checkEquals(
                    fixed.get(key), written.get(key), "Malformed entry " + key);
        }

        ItemRenderOverrides.removeUser(dirt);
        ItemRenderOverrides.putUser(sand, gui);
        GameTestScaffold.check(
                ItemRenderOverrides.writeUserFile().written(), "Second write failed");
        written = readJson(file);
        GameTestScaffold.check(
                !written.has(dirt.toString()), "Reset kept the malformed dirt entry");
        GameTestScaffold.checkEquals(
                "gui",
                written.getAsJsonObject(sand.toString()).get("mode").getAsString(),
                "Session edit did not replace the malformed sand entry");
        GameTestScaffold.checkEquals(
                fixed.get("minecraft:gravel"),
                written.get("minecraft:gravel"),
                "Untouched malformed entry");
        Files.delete(file);
        sandbox.reloadUserFile();
    }

    private static JsonObject readJson(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    /**
     * Checks that a callback consumed the click exactly when {@code expected}, and, where it
     * reports denials, that it denied block use and item use exactly then too.
     */
    private static void checkOutputs(boolean expected, Result result, String hand) {
        GameTestScaffold.checkEquals(expected, result.consumed(), hand + " callback consumption");
        if (result.denialsReported()) {
            GameTestScaffold.checkEquals(
                    expected, result.blockDenied(), hand + " callback block-use denial");
            GameTestScaffold.checkEquals(
                    expected, result.itemDenied(), hand + " callback item-use denial");
        }
    }

    private static RenderProfile profileOf(ItemRenderConfig config) {
        return new RenderProfile(
                Objects.requireNonNull(config.mode(), "fixture config mode"),
                Objects.requireNonNull(config.scale(), "fixture config scale"),
                Objects.requireNonNull(config.offset(), "fixture config offset"));
    }

    /**
     * Each forced mode submits its own kind of drawing work: 2d its own projected geometry, 3d and
     * gui the item model in the FIXED or GUI context, and block the block model.
     */
    private static void checkRenderModes(Minecraft client, BlockHitResult hit, ItemStack stone) {
        var level = Objects.requireNonNull(client.level, "client level of the loaded world");
        var player = Objects.requireNonNull(client.player, "local player in the loaded world");
        Identifier id = BuiltInRegistries.ITEM.getKey(stone.getItem());
        ItemRenderConfig priorUser = ItemRenderOverrides.userOverride(id);
        try {
            for (RenderMode mode : RenderMode.values()) {
                ItemRenderOverrides.putUser(id, new ItemRenderConfig(mode, null, null));
                StackItemStorage items = new StackItemStorage(1);
                items.setStackInSlot(0, stone);
                var state = new CubeRenderHelper.GridRenderState();
                CubeRenderHelper.extractGridItems(
                        null,
                        items,
                        1,
                        StorageCubeIdx.GRID,
                        0,
                        CubeRenderHelper.STORAGE_CELL_RENDER_SCALE,
                        index -> 0,
                        level,
                        hit.getBlockPos(),
                        player.getEyePosition(),
                        state);
                RecordingSubmits submits = new RecordingSubmits();
                CubeRenderHelper.submitGridItems(state, new PoseStack(), submits);
                switch (mode) {
                    case TWO_D ->
                            GameTestScaffold.check(
                                    submits.itemContexts.isEmpty()
                                            && submits.blocks == 0
                                            && submits.otherSubmitted(),
                                    "2d mode did not draw only its projected geometry");
                    case THREE_D ->
                            GameTestScaffold.check(
                                    submits.itemContexts.equals(Set.of(ItemDisplayContext.FIXED))
                                            && submits.blocks == 0,
                                    "3d mode did not submit the FIXED item model alone");
                    case GUI ->
                            GameTestScaffold.check(
                                    submits.itemContexts.equals(Set.of(ItemDisplayContext.GUI))
                                            && submits.blocks == 0,
                                    "gui mode did not submit the GUI item model alone");
                    case BLOCK ->
                            GameTestScaffold.check(
                                    submits.itemContexts.isEmpty() && submits.blocks > 0,
                                    "block mode did not submit the block model alone");
                }
            }
        } finally {
            if (priorUser == null) {
                ItemRenderOverrides.removeUser(id);
            } else {
                ItemRenderOverrides.putUser(id, priorUser);
            }
        }
    }

    /**
     * Bar submission uses only prepared state: emptying the inventory after extraction leaves that
     * frame's bars drawn, and extracting the empty inventory draws nothing. The block entity is
     * detached from the world, so the aimed block is unaffected.
     */
    private static void checkBarRendering(Minecraft client, BlockHitResult hit) {
        var level = Objects.requireNonNull(client.level, "client level of the loaded world");
        var player = Objects.requireNonNull(client.player, "local player in the loaded world");
        BarStackBE bars =
                new BarStackBE(
                        hit.getBlockPos(), CommonRegistry.barStackBlock().defaultBlockState());
        bars.getItems().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        bars.getItems().setStackInSlot(BarCubeIdx.LAYER_SIZE, new ItemStack(Items.IRON_INGOT));
        bars.setLevel(level);
        // BarStackBER's constructor ignores its provider context.
        @SuppressWarnings("NullAway")
        BarStackBER renderer = new BarStackBER(null);
        BarStackBER.BarRenderState state = renderer.createRenderState();
        renderer.extractRenderState(bars, state, 0.0f, player.getEyePosition(), null);
        bars.getItems().setStackInSlot(0, ItemStack.EMPTY);
        bars.getItems().setStackInSlot(BarCubeIdx.LAYER_SIZE, ItemStack.EMPTY);

        RecordingSubmits submitted = new RecordingSubmits();
        renderer.submit(state, new PoseStack(), submitted, new CameraRenderState());
        GameTestScaffold.check(
                submitted.otherSubmitted(),
                "Prepared bars read the emptied inventory during submission");

        renderer.extractRenderState(bars, state, 0.0f, player.getEyePosition(), null);
        RecordingSubmits empty = new RecordingSubmits();
        renderer.submit(state, new PoseStack(), empty, new CameraRenderState());
        GameTestScaffold.check(
                !empty.otherSubmitted(),
                "Empty bar extraction retained bars from the previous frame");
    }

    /**
     * Records the display context of each item-model submission and counts block submissions; every
     * other feature, such as custom geometry, reaches native storage and marks it used. Nothing is
     * drawn.
     */
    private static final class RecordingSubmits extends SubmitNodeStorage {
        private final Map<Integer, SubmitNodeCollection> orders = new TreeMap<>();
        private final Set<ItemDisplayContext> itemContexts =
                EnumSet.noneOf(ItemDisplayContext.class);
        private int blocks;

        @Override
        public SubmitNodeCollection order(int order) {
            return orders.computeIfAbsent(
                    order,
                    ignored ->
                            new SubmitNodeCollection(this) {
                                @Override
                                public void submitItem(
                                        PoseStack pose,
                                        ItemDisplayContext context,
                                        int light,
                                        int overlay,
                                        int outline,
                                        int[] tints,
                                        List<BakedQuad> submitted,
                                        RenderType renderType,
                                        ItemStackRenderState.FoilType foil) {
                                    itemContexts.add(context);
                                }

                                @Override
                                public void submitBlock(
                                        PoseStack pose,
                                        BlockState block,
                                        int light,
                                        int overlay,
                                        int outline) {
                                    blocks++;
                                }
                            });
        }

        boolean otherSubmitted() {
            return orders.values().stream().anyMatch(SubmitNodeCollection::wasUsed);
        }
    }
}
