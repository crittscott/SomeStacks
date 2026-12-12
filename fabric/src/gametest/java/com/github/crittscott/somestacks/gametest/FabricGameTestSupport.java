package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;

import com.github.crittscott.somestacks.server.WorldEdits;

import eu.pb4.common.protection.api.CommonProtection;
import eu.pb4.common.protection.api.ProtectionProvider;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javax.annotation.Nullable;

/**
 * Fabric-native scaffolding for the GameTests: the {@link GameTestCatalog.LoaderHooks} the
 * catalog's tests reach Fabric through, Transfer API storage access and the shared scenarios'
 * automation view of it, and the test mod's Common Protection API provider and event callbacks,
 * which refuse placement, use, or removal at the positions a test arms and allow everything else.
 * Everything loader-neutral lives in {@link GameTestScaffold}.
 */
public final class FabricGameTestSupport {
    private static final Set<TestTarget> ADJACENT_USE_DENIALS = ConcurrentHashMap.newKeySet();
    private static final Map<TestTarget, Runnable> ADJACENT_USE_OBSERVERS =
            new ConcurrentHashMap<>();
    private static final Set<TestTarget> BLOCK_USE_DENIALS = ConcurrentHashMap.newKeySet();
    private static final Set<TestTarget> GROWTH_REFUSALS = ConcurrentHashMap.newKeySet();
    private static final Set<TestTarget> PLACEMENT_REFUSALS = ConcurrentHashMap.newKeySet();
    private static final Map<TestTarget, RemovalProbe> REMOVAL_PROBES = new ConcurrentHashMap<>();

    static {
        CommonProtection.register(
                Identifier.fromNamespaceAndPath("somestacks_gametest", "protection"),
                new ProtectionProvider() {
                    @Override
                    public boolean isProtected(Level level, BlockPos pos) {
                        return false;
                    }

                    @Override
                    public boolean isAreaProtected(Level level, AABB area) {
                        return false;
                    }

                    @Override
                    public boolean canPlaceBlock(
                            Level level,
                            BlockPos pos,
                            NameAndId identity,
                            @Nullable Player player) {
                        TestTarget target = new TestTarget(level, pos);
                        if (PLACEMENT_REFUSALS.contains(target)) return false;
                        if (!GROWTH_REFUSALS.contains(target)) return true;
                        // The provider must be asked with the very live automation actor of this
                        // level.
                        @SuppressWarnings("ReferenceEquality")
                        boolean askedByActor =
                                player == WorldEdits.automationActor((ServerLevel) level);
                        check(
                                askedByActor,
                                "Growth query used someone other than the automation actor");
                        return false;
                    }

                    @Override
                    public boolean canInteractBlock(
                            Level level,
                            BlockPos pos,
                            NameAndId identity,
                            @Nullable Player player) {
                        TestTarget target = new TestTarget(level, pos);
                        Runnable observer = ADJACENT_USE_OBSERVERS.get(target);
                        if (observer != null) observer.run();
                        return !ADJACENT_USE_DENIALS.contains(target);
                    }
                });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            TestTarget target = new TestTarget(level, hit.getBlockPos());
            if (BLOCK_USE_DENIALS.contains(target)) {
                return InteractionResult.FAIL;
            }
            check(
                    !GROWTH_REFUSALS.contains(target)
                            && !ADJACENT_USE_DENIALS.contains(target)
                            && !ADJACENT_USE_OBSERVERS.containsKey(target),
                    "A protection query invoked a gameplay block-use callback");
            return InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            RemovalProbe probe = REMOVAL_PROBES.get(new TestTarget(level, pos));
            if (probe != null) {
                probe.actor().accept(player);
                return probe.allowed().test(player);
            }
            return true;
        });
    }

    private FabricGameTestSupport() {}

    /**
     * What the provider's callbacks remember about one armed removal.
     *
     * @param allowed decides, given the breaking player, whether the removal may proceed
     * @param actor receives the breaking player
     */
    private record RemovalProbe(Predicate<Player> allowed, Consumer<Player> actor) {}

    /**
     * One block position in one level: the key by which a test arms a placement, growth, use or
     * removal refusal that the provider and event callbacks consult.
     *
     * @param level the level the position belongs to
     * @param pos the absolute block position
     */
    private record TestTarget(Level level, BlockPos pos) {
        TestTarget {
            pos = pos.immutable();
        }
    }

    /**
     * The {@link GameTestScaffold.Automation} view of {@code blockEntity}'s registered Transfer API
     * storage, as a hopper or pipe reaches it; each call runs in its own outer transaction. A
     * slot-addressed call goes to that slot's view; a stacked insertion is offered to the whole
     * storage.
     *
     * @param blockEntity the stack block entity whose registered storage the view wraps
     * @return an automation view that inserts, extracts and reads through the storage's slots
     */
    public static GameTestScaffold.Automation automation(BlockEntity blockEntity) {
        SlottedStorage<ItemVariant> storage = storage(blockEntity);
        return new GameTestScaffold.Automation() {
            @Override
            public ItemStack extract(int slot, int amount, boolean simulate) {
                SingleSlotStorage<ItemVariant> slotStorage = storage.getSlot(slot);
                ItemVariant resource = slotStorage.getResource();
                long extracted;
                try (Transaction transaction = Transaction.openOuter()) {
                    extracted = slotStorage.extract(resource, amount, transaction);
                    if (!simulate) {
                        transaction.commit();
                    }
                }
                return resource.toStack((int) extracted);
            }

            @Override
            public ItemStack insert(int slot, ItemStack stack, boolean simulate) {
                return insertAt(storage, slot, stack, simulate);
            }

            // Offers the whole stack to the whole storage in one committed outer transaction, as a
            // Fabric hopper inserts.
            @Override
            public ItemStack insertStacked(ItemStack stack) {
                long inserted;
                try (Transaction transaction = Transaction.openOuter()) {
                    inserted = storage.insert(ItemVariant.of(stack), stack.getCount(), transaction);
                    transaction.commit();
                }
                return stack.copyWithCount(stack.getCount() - (int) inserted);
            }

            @Override
            public int slots() {
                return storage.getSlotCount();
            }

            @Override
            public ItemStack stackAt(int slot) {
                return FabricGameTestSupport.stackAt(storage, slot);
            }
        };
    }

    /**
     * Totals how many of {@code item} the storage holds across all its slots, whatever their
     * components.
     *
     * @param storage the storage to count
     * @param item the item to count
     * @return the total count of {@code item}; zero when none is stored
     */
    public static int count(SlottedStorage<ItemVariant> storage, Item item) {
        int total = 0;
        for (int slot = 0; slot < storage.getSlotCount(); slot++) {
            ItemStack stack = stackAt(storage, slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /**
     * The hooks through which the catalog's tests reach Fabric. The fake player is Fabric API's,
     * and the protection hooks arm this class's provider and callbacks.
     *
     * @return Fabric's hooks, including the ones only Fabric has
     */
    public static GameTestCatalog.LoaderHooks hooks() {
        return new GameTestCatalog.LoaderHooks(
                GameTestCatalog.Loader.FABRIC,
                FabricGameTestSupport::automation,
                (blockEntity, side) -> sided(blockEntity, side) != null,
                FakePlayer::get,
                new GameTestCatalog.FabricHooks(player ->
                        ServerPlayConnectionEvents.JOIN
                                .invoker()
                                .onPlayReady(
                                        player.connection,
                                        ServerPlayNetworking.getSender(player),
                                        player.level().getServer())),
                player ->
                        ServerPlayConnectionEvents.DISCONNECT
                                .invoker()
                                .onPlayDisconnect(player.connection, player.level().getServer()),
                null,
                new GameTestCatalog.ProtectionHooks(
                        List.of((level, pos) -> arm(ADJACENT_USE_DENIALS, level, pos)),
                        (level, pos) -> arm(BLOCK_USE_DENIALS, level, pos),
                        FabricGameTestSupport::observeAdjacentUse,
                        FabricGameTestSupport::observeRemoval,
                        (level, pos) -> arm(PLACEMENT_REFUSALS, level, pos)),
                null);
    }

    /**
     * Inserts {@code stack} into {@code slot} in one outer transaction: returns the remainder left
     * over, and a {@code simulate} transaction is opened and never committed.
     *
     * @param storage the storage to insert into
     * @param slot the slot index within {@code storage}
     * @param stack the items to insert; it is not modified
     * @param simulate whether to roll the insertion back instead of committing it
     * @return a copy of {@code stack} reduced by the amount inserted, empty when all of it fit
     */
    public static ItemStack insertAt(
            SlottedStorage<ItemVariant> storage, int slot, ItemStack stack, boolean simulate) {
        long inserted;
        try (Transaction transaction = Transaction.openOuter()) {
            inserted =
                    storage.getSlot(slot)
                            .insert(ItemVariant.of(stack), stack.getCount(), transaction);
            if (!simulate) {
                transaction.commit();
            }
        }
        return stack.copyWithCount(stack.getCount() - (int) inserted);
    }

    /**
     * Refuses Common Protection API placement queries at {@code pos} through this class's provider,
     * as a claim mod denying the automation actor does; the provider also checks that the
     * automation actor is the one asking.
     *
     * @param level the level the refusal applies in
     * @param pos the refused position, in world coordinates
     * @return an action that lifts the refusal
     */
    public static Runnable refuseAutomationGrowth(ServerLevel level, BlockPos pos) {
        return arm(GROWTH_REFUSALS, level, pos);
    }

    /**
     * The registered whole-run storage for {@code blockEntity}, queried the way an external
     * automation caller would: through {@link ItemStorage#SIDED}, not the block entity directly.
     *
     * @param blockEntity the stack block entity to look up; it must be placed in a server level
     * @return the slotted storage found by the sideless lookup; the check fails the test when the
     *     lookup finds no storage or a storage without slots
     */
    @SuppressWarnings("unchecked")
    public static SlottedStorage<ItemVariant> storage(BlockEntity blockEntity) {
        Storage<ItemVariant> storage = sided(blockEntity, null);
        check(
                storage instanceof SlottedStorage,
                "Missing slotted item storage at " + blockEntity.getBlockPos());
        return (SlottedStorage<ItemVariant>)
                Objects.requireNonNull(
                        storage, "Missing item storage at " + blockEntity.getBlockPos());
    }

    /** Adds {@code pos} in {@code level} to {@code refusals} until the returned action runs. */
    private static Runnable arm(Set<TestTarget> refusals, ServerLevel level, BlockPos pos) {
        TestTarget target = new TestTarget(level, pos);
        refusals.add(target);
        return () -> refusals.remove(target);
    }

    /**
     * Runs {@code onConsult} each time this class's provider is asked whether block use at {@code
     * pos} is allowed, which it still allows.
     */
    private static Runnable observeAdjacentUse(
            ServerLevel level, BlockPos pos, Runnable onConsult) {
        TestTarget target = new TestTarget(level, pos);
        ADJACENT_USE_OBSERVERS.put(target, onConsult);
        return () -> ADJACENT_USE_OBSERVERS.remove(target);
    }

    /**
     * Hands the break at {@code pos} to {@code observed} through this class's {@code
     * PlayerBlockBreakEvents.BEFORE} callback, and refuses it unless {@code allowed} accepts the
     * breaking player, as a claim mod deciding removal does.
     */
    private static Runnable observeRemoval(
            ServerLevel level, BlockPos pos, Consumer<Player> observed, Predicate<Player> allowed) {
        TestTarget target = new TestTarget(level, pos);
        REMOVAL_PROBES.put(target, new RemovalProbe(allowed, observed));
        return () -> REMOVAL_PROBES.remove(target);
    }

    // ItemStorage.SIDED declares its Direction context @Nullable, null being the sideless query;
    // NullAway does not read nullability from the lookup's type argument.
    @Nullable
    @SuppressWarnings("NullAway")
    private static Storage<ItemVariant> sided(BlockEntity blockEntity, @Nullable Direction side) {
        return ItemStorage.SIDED.find(
                (ServerLevel)
                        Objects.requireNonNull(
                                blockEntity.getLevel(), "Storage block entity has no level"),
                blockEntity.getBlockPos(),
                blockEntity.getBlockState(),
                blockEntity,
                side);
    }

    /** Reads one slot's contents without a transaction. */
    private static ItemStack stackAt(SlottedStorage<ItemVariant> storage, int slot) {
        SingleSlotStorage<ItemVariant> slotStorage = storage.getSlot(slot);
        return slotStorage.getResource().toStack((int) slotStorage.getAmount());
    }
}
