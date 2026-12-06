package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.checkEquals;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;

import com.github.crittscott.somestacks.ForgeServerConfig;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;

import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayerFactory;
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
 * The automation surface and the saved state behind it: the item handler exposed on every side,
 * each type's update tag round-tripping the contents and presentation state it is responsible for,
 * and the world policy that native Forge config persists and reloads.
 */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
public final class CapabilityAndPersistenceGameTests {
    private static final long CONFIG_RELOAD_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(5);
    private static final int CONFIG_RELOAD_TIMEOUT_TICKS = 10000;

    private CapabilityAndPersistenceGameTests() {}

    /**
     * Internal Forge lookup check: query all six sides and the unsided capability of each stack
     * type; every lookup must expose item storage.
     *
     * <p>To check the sided behavior manually, place each type with one admissible item and attach
     * a compatible transfer machine to each face in turn. Each attachment can access contents. The
     * unsided lookup has no direct player gesture.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void itemCapabilityIsAvailableFromEverySide(GameTestHelper helper) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        SinglesStackBE singles = placeSingles(helper, ORIGIN.east(3));
        BarStackBE bar = placeBar(helper, ORIGIN.east(6));

        for (Direction side : Direction.values()) {
            check(
                    storage.getCapability(ForgeCapabilities.ITEM_HANDLER, side).isPresent(),
                    "Storage capability missing on " + side);
            check(
                    singles.getCapability(ForgeCapabilities.ITEM_HANDLER, side).isPresent(),
                    "Singles capability missing on " + side);
            check(
                    bar.getCapability(ForgeCapabilities.ITEM_HANDLER, side).isPresent(),
                    "Bar capability missing on " + side);
        }
        check(
                storage.getCapability(ForgeCapabilities.ITEM_HANDLER, null).isPresent(),
                "Storage capability missing on null side");
        check(
                singles.getCapability(ForgeCapabilities.ITEM_HANDLER, null).isPresent(),
                "Singles capability missing on null side");
        check(
                bar.getCapability(ForgeCapabilities.ITEM_HANDLER, null).isPresent(),
                "Bar capability missing on null side");
        helper.succeed();
    }

    /**
     * See {@link
     * CapabilityAndPersistenceChecks#storageDiskSaveRoundTripsItemsRotationAndPermanence}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void storageDiskSaveRoundTripsItemsRotationAndPermanence(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.storageDiskSaveRoundTripsItemsRotationAndPermanence(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#singlesDiskSaveRoundTripsItemsAndBothRotations}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void singlesDiskSaveRoundTripsItemsAndBothRotations(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.singlesDiskSaveRoundTripsItemsAndBothRotations(helper);
    }

    /**
     * Loader entry point for {@link
     * CapabilityAndPersistenceChecks#releasedStorageOverCapEntriesSplitOnLoad}; see that method for
     * the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void releasedStorageOverCapEntriesSplitOnLoad(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.releasedStorageOverCapEntriesSplitOnLoad(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#barDiskSaveRoundTripsItems}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void barDiskSaveRoundTripsItems(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.barDiskSaveRoundTripsItems(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#releasedStorageFormatLoads}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void releasedStorageFormatLoads(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.releasedStorageFormatLoads(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#releasedSinglesFormatLoads}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void releasedSinglesFormatLoads(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.releasedSinglesFormatLoads(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#releasedBarFormatLoads}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void releasedBarFormatLoads(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.releasedBarFormatLoads(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#updateTagsCarryRenderStateAndOmitServerOnlyData}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void updateTagsCarryRenderStateAndOmitServerOnlyData(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.updateTagsCarryRenderStateAndOmitServerOnlyData(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#unreadableSavedItemsAreKeptAsideOnDisk}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void unreadableSavedItemsAreKeptAsideOnDisk(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.unreadableSavedItemsAreKeptAsideOnDisk(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#setAsideItemsRecoverIntoFreeSlots}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void setAsideItemsRecoverIntoFreeSlots(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.setAsideItemsRecoverIntoFreeSlots(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#clientUpdatesRejectMalformedDataAtomically}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void clientUpdatesRejectMalformedDataAtomically(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.clientUpdatesRejectMalformedDataAtomically(helper);
    }

    /**
     * See {@link
     * CapabilityAndPersistenceChecks#clientSinglesUpdatesValidateRotationBeforeInventory}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void clientSinglesUpdatesValidateRotationBeforeInventory(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.clientSinglesUpdatesValidateRotationBeforeInventory(helper);
    }

    /**
     * See {@link CapabilityAndPersistenceChecks#structureRotationTransformsRotatableStackFacing}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void structureRotationTransformsRotatableStackFacing(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.structureRotationTransformsRotatableStackFacing(helper);
    }

    /**
     * Loader entry point for {@link
     * CapabilityAndPersistenceChecks#cachedShapesInvalidateWhenContentsChange}; see that method for
     * the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void cachedShapesInvalidateWhenContentsChange(GameTestHelper helper) {
        CapabilityAndPersistenceChecks.cachedShapesInvalidateWhenContentsChange(helper);
    }

    /**
     * Loader entry point for {@link
     * StackFoundationChecks#nestedBatchesPublishOnlyAfterTheOuterBatch}; see that method for the
     * scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void nestedBatchesPublishOnlyAfterTheOuterBatch(GameTestHelper helper) {
        StackFoundationChecks.nestedBatchesPublishOnlyAfterTheOuterBatch(helper);
    }

    /**
     * Loader entry point for {@link
     * StackFoundationChecks#structuralEditsInvalidateRunBoundsWithinTheTick}; see that method for
     * the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void structuralEditsInvalidateRunBoundsWithinTheTick(GameTestHelper helper) {
        StackFoundationChecks.structuralEditsInvalidateRunBoundsWithinTheTick(helper);
    }

    /**
     * Loader entry point for {@link
     * StackFoundationChecks#loadedContentsRefreshComparatorFillAndShapes}; see that method for the
     * scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void loadedContentsRefreshComparatorFillAndShapes(GameTestHelper helper) {
        StackFoundationChecks.loadedContentsRefreshComparatorFillAndShapes(helper);
    }

    /**
     * Loader entry point for {@link
     * StackFoundationChecks#runContractPreservesTypeSpecificMutations}; see that method for the
     * scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void runContractPreservesTypeSpecificMutations(GameTestHelper helper) {
        StackFoundationChecks.runContractPreservesTypeSpecificMutations(helper);
    }

    /**
     * See {@link StackFoundationChecks#cachedGeometryPreservesOccupiedUnions}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void cachedGeometryPreservesOccupiedUnions(GameTestHelper helper) {
        StackFoundationChecks.cachedGeometryPreservesOccupiedUnions(helper);
    }

    /**
     * See {@link StackFoundationChecks#storedLightIsPerOccupiedSlotAndCapped}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void storedLightIsPerOccupiedSlotAndCapped(GameTestHelper helper) {
        StackFoundationChecks.storedLightIsPerOccupiedSlotAndCapped(helper);
    }

    /**
     * See {@link StackFoundationChecks#contentChangeReachesTheComparator}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void contentChangeReachesTheComparator(GameTestHelper helper) {
        StackFoundationChecks.contentChangeReachesTheComparator(helper);
    }

    /**
     * See {@link StackFoundationChecks#stacksRefusePistonsAndPathfinding}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void stacksRefusePistonsAndPathfinding(GameTestHelper helper) {
        StackFoundationChecks.stacksRefusePistonsAndPathfinding(helper);
    }

    /**
     * Loader entry point for {@link ServiceAndConfigChecks#installedServicesAndLogoutResetPacing};
     * see that method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void installedServicesAndLogoutResetPacing(GameTestHelper helper) {
        ServiceAndConfigChecks.installedServicesAndLogoutResetPacing(
                helper,
                FakePlayerFactory.getMinecraft(helper.getLevel()),
                ForgeGameTestSupport::logout);
    }

    /**
     * Loader entry point for {@link ServiceAndConfigChecks#listEditsPublishImmutablePolicy}; see
     * that method for the scenario, manual check, and any internal-only assertions.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void listEditsPublishImmutablePolicy(GameTestHelper helper) {
        ServiceAndConfigChecks.listEditsPublishImmutablePolicy(helper);
    }

    /**
     * See {@link NetworkPolicyChecks#publicationSyncsOnlyChangedClientPolicy}.
     *
     * @param helper the GameTest helper running this test
     * @throws ReflectiveOperationException if the check cannot find, read, or replace the
     *     ServerConfig syncClients callback field by reflection
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void publicationSyncsOnlyChangedClientPolicy(GameTestHelper helper)
            throws ReflectiveOperationException {
        NetworkPolicyChecks.publicationSyncsOnlyChangedClientPolicy(helper);
    }

    /**
     * See {@link NetworkPolicyChecks#admissionSeparatesPlayersAutomationAndTypes}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void admissionSeparatesPlayersAutomationAndTypes(GameTestHelper helper) {
        NetworkPolicyChecks.admissionSeparatesPlayersAutomationAndTypes(
                helper, FakePlayerFactory.getMinecraft(helper.getLevel()));
    }

    /**
     * See {@link NetworkPolicyChecks#namespacePolicyIsPreparedAndBounded}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void namespacePolicyIsPreparedAndBounded(GameTestHelper helper) {
        NetworkPolicyChecks.namespacePolicyIsPreparedAndBounded(helper);
    }

    /**
     * See {@link NetworkPolicyChecks#policyPacketsValidateBeforePublication}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void policyPacketsValidateBeforePublication(GameTestHelper helper) {
        NetworkPolicyChecks.policyPacketsValidateBeforePublication(helper);
    }

    /**
     * See {@link ServiceAndConfigChecks#numericPolicyRangesAreShared}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void numericPolicyRangesAreShared(GameTestHelper helper) {
        ServiceAndConfigChecks.numericPolicyRangesAreShared(helper);
    }

    /**
     * See {@link ServiceAndConfigChecks#reloadCommandPublishesStoredPolicy}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void reloadCommandPublishesStoredPolicy(GameTestHelper helper) {
        ServiceAndConfigChecks.reloadCommandPublishesStoredPolicy(helper);
    }

    /**
     * See {@link ServiceAndConfigChecks#commandHelpAnswersEveryTopic}.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = ForgeGameTestSupport.TEMPLATE)
    public static void commandHelpAnswersEveryTopic(GameTestHelper helper) {
        ServiceAndConfigChecks.commandHelpAnswersEveryTopic(helper);
    }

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
