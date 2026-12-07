package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.StackItemStorage;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.IntFunction;

import javax.annotation.Nullable;

/**
 * A maximal contiguous vertical run of Storage Stacks, treated as one inventory.
 *
 * <p>Every operation on a Storage Stack resolves the pile it belongs to and acts on the whole
 * column: deposits fill from the base upward whatever block or slot they were aimed at, the
 * automation view exposes every block's slots as one flat range, and settling consolidates, sorts
 * and packs the entire height down. The base block's {@code permanent} flag is the pile's, and
 * settling propagates it, so a pile that is split or joined returns to a consistent state.
 *
 * <p>An instance describes the run bounds at resolution time. Block entities cache it for the
 * current tick, and placement or removal invalidates every affected cache immediately.
 */
public final class StoragePile extends StackRun<StorageStackBE> {
    private StoragePile(ServerLevel level, List<StorageStackBE> blocks) {
        super(level, blocks, StorageStackBE.SLOTS, BlockType.STORAGE_STACK);
    }

    /**
     * The sort fields of one item identity that order a settled pile: item id, then damage, then
     * untagged before component-bearing, then the component patch's text. The patch is immutable,
     * so the key stays valid whatever later happens to the stack. The patch's text is computed only
     * when two keys tie on item and damage, and at most once per key, since most piles never
     * compare by components.
     */
    private static final class SortKey implements Comparable<SortKey> {
        private final int damage;
        private final Identifier itemId;
        private final DataComponentPatch patch;
        @Nullable private String componentText;

        private SortKey(ItemStack stack) {
            this.itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            this.damage = stack.getDamageValue();
            this.patch = stack.getComponentsPatch();
        }

        @Override
        public int compareTo(SortKey other) {
            int order = itemId.compareTo(other.itemId);
            if (order != 0) return order;
            order = Integer.compare(damage, other.damage);
            if (order != 0) return order;
            if (patch.isEmpty()) return other.patch.isEmpty() ? 0 : -1;
            if (other.patch.isEmpty()) return 1;
            return componentText().compareTo(other.componentText());
        }

        private String componentText() {
            if (componentText == null) componentText = patch.toString();
            return componentText;
        }
    }

    /**
     * Resolves the pile containing {@code pos}, or {@code null} when that position holds no Storage
     * Stack or the level is not a server level, where no run resolves.
     *
     * @param level the level to look in; only a server level resolves a pile
     * @param pos any block position in the pile
     * @return the pile holding {@code pos}, or {@code null} on the client or when {@code pos} holds
     *     no Storage Stack
     */
    @Nullable
    public static StoragePile at(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof StorageStackBE sbe)) {
            return null;
        }
        return sbe.pile();
    }

    /**
     * Walks the world for the run containing {@code pos}. Every caller reaches this through the
     * cache {@link StorageStackBE#pile()} keeps, because an automation read resolves the run once
     * per slot and a machine reading the whole handler does that hundreds of times a tick.
     */
    static StoragePile resolve(ServerLevel level, BlockPos pos) {
        return new StoragePile(level, resolveBlocks(level, pos, StorageStackBE.class));
    }

    /**
     * Drops the cached run held by every block a change at {@code pos} could have altered: the run
     * {@code pos} belongs to when it still holds a Storage Stack, and the runs above and below it
     * when it no longer does.
     *
     * <p>The cache expires on its own at the end of the tick, which covers anything that edits the
     * world without telling us. This is what covers the same tick, and the block's own place and
     * remove hooks are where every structural change passes, including the growth and trimming this
     * class does itself.
     */
    static void invalidateAround(Level level, BlockPos pos) {
        StackRun.invalidateAround(level, pos, CommonRegistry.storageStackBlock());
    }

    /** Marks the pile at {@code pos} for settling, if one is there. */
    static void markDirtyAt(Level level, BlockPos pos) {
        StackRun.markDirtyAt(level, pos, StoragePile::at);
    }

    /**
     * Notes {@code breaker} as responsible for the cleanup a player's break at {@code removed}
     * causes: on the base of the pile below, and on the block above, which becomes the base of its
     * own pile. It runs while the removed block's entity is still present; the settles the removal
     * schedules on both sides take the note. A removal no player made notes nothing, so it leaves
     * any pending cleanup actor as it was.
     */
    static void noteBreakerAround(Level level, BlockPos removed, ServerPlayer breaker) {
        StorageStackBE base = null;
        for (BlockPos pos = removed.below();
                level.getBlockEntity(pos) instanceof StorageStackBE below;
                pos = pos.below()) {
            base = below;
        }
        if (base != null) {
            base.noteCleanupActor(breaker);
        }
        if (level.getBlockEntity(removed.above()) instanceof StorageStackBE above) {
            above.noteCleanupActor(breaker);
        }
    }

    /**
     * Gives a Storage Stack that has just been placed the mode of the pile it joins, taking it from
     * the block below when there is one and otherwise from the block above. Placing a block beneath
     * a permanent pile makes it the new base, so without this the pile would silently become
     * temporary.
     *
     * @param level the level the block was placed in
     * @param pos the placed block's position
     * @param placed the placed block's entity, which takes the neighbor's permanence
     */
    public static void adoptNeighbourState(Level level, BlockPos pos, StorageStackBE placed) {
        StorageStackBE neighbour = null;
        if (level.getBlockEntity(pos.below()) instanceof StorageStackBE below) {
            neighbour = below;
        } else if (level.getBlockEntity(pos.above()) instanceof StorageStackBE above) {
            neighbour = above;
        }
        if (neighbour != null) {
            placed.adoptPileState(neighbour.isPermanent());
        }
    }

    /**
     * Whether this pile's blocks survive being emptied. The base block's flag is authoritative.
     *
     * @return true if the pile is permanent
     */
    public boolean isPermanent() {
        return blocks.get(0).isPermanent();
    }

    /**
     * Changes permanence and attributes any resulting deferred cleanup to {@code actor}, or to
     * automation when it is null.
     *
     * @param permanent whether the pile's blocks should survive being emptied
     * @param actor the player responsible for any resulting cleanup, or null for automation
     */
    public void setPermanent(boolean permanent, @Nullable ServerPlayer actor) {
        for (StorageStackBE sbe : blocks) {
            sbe.inheritPermanent(permanent);
        }
        markDirtyBy(actor);
    }

    /** Schedules settlement while preserving the actor responsible for possible block cleanup. */
    void markDirtyBy(@Nullable ServerPlayer actor) {
        if (!blocks.isEmpty()) {
            blocks.get(0).noteCleanupActor(actor);
        }
        markDirty();
    }

    /**
     * Extracts up to {@code amount} items from one pile slot and schedules the settle that packs
     * the rest down over it.
     *
     * @param flatSlot the pile slot to extract, numbered from the bottom block upward
     * @param amount the requested maximum
     * @return the extracted items, or an empty stack when the slot is invalid or empty
     */
    @Override
    public ItemStack extract(int flatSlot, int amount, boolean simulate) {
        if (amount < 1) {
            return ItemStack.EMPTY;
        }
        if (simulate) {
            ItemStack inSlot = getSlot(flatSlot);
            if (inSlot.isEmpty()) {
                return ItemStack.EMPTY;
            }
            return inSlot.copyWithCount(Math.min(amount, inSlot.getCount()));
        }
        if (flatSlot < 0 || flatSlot >= totalSlots()) {
            return ItemStack.EMPTY;
        }
        ItemStack extracted =
                handlerOf(flatSlot).extractItem(flatSlot % StorageStackBE.SLOTS, amount);
        if (!extracted.isEmpty()) {
            markDirtyBy(null);
        }
        return extracted;
    }

    // Deposit

    /**
     * Fills the pile from the base upward, ignoring where the deposit was aimed, and grows the
     * column while items remain and the configured height allows it.
     *
     * @param fromHand the stack to deposit from; must be admitted by Storage, or nothing moves
     * @param placer the player responsible for any block this deposit creates, or null for
     *     automation, whose growth is attributed to the automation actor and checked against the
     *     same protections
     * @return how many items were taken from {@code fromHand}, which is shrunk by that amount
     */
    public int deposit(ItemStack fromHand, @Nullable ServerPlayer placer) {
        if (!StorageStackBE.isValidStorageItem(fromHand)) {
            return 0;
        }

        int moved;
        for (StorageStackBE sbe : blocks) {
            sbe.beginBatch();
        }
        try {
            moved = fillExisting(fromHand);
            while (!fromHand.isEmpty()) {
                // Captured before the deposit consumes the stack, as vanilla captures the placing
                // item.
                ItemStack placedWith = fromHand.copy();
                if (!grow(placer)) {
                    break;
                }
                if (placer != null) {
                    CriteriaTriggers.PLACED_BLOCK.trigger(placer, topPos(), placedWith);
                }
                moved += fillExisting(fromHand);
            }
        } finally {
            for (StorageStackBE sbe : blocks) {
                sbe.endBatch();
            }
        }

        if (moved > 0) {
            markDirtyBy(placer);
        }
        return moved;
    }

    /**
     * Puts what it can of {@code stack} into the one slot at {@code flatSlot}, growing the pile
     * when that slot lies in the block above it.
     *
     * <p>Insertion is positional: the slot named takes what a slot takes, and the settle scheduled
     * behind it packs the pile down from the base on the next tick. Growth requires the slot to lie
     * in the block above the pile and is checked against the automation actor, since automated
     * insertion carries no player.
     *
     * @param simulate when true, nothing is stored and the pile does not grow
     * @return how many items were, or would be, taken from {@code stack}
     */
    @Override
    public int insertAt(int flatSlot, ItemStack stack, boolean simulate) {
        int accepted = acceptsAt(flatSlot, stack, this::getSlot);
        if (simulate || accepted == 0) {
            return accepted;
        }

        int moved;
        for (StorageStackBE sbe : blocks) {
            sbe.beginBatch();
        }
        try {
            // Growth hands back a block with a batch already open, which the close below pairs
            // with.
            if (flatSlot >= totalSlots() && !grow(null)) {
                return 0;
            }
            ItemStack rejected =
                    handlerOf(flatSlot)
                            .insertItem(
                                    flatSlot % StorageStackBE.SLOTS, stack.copyWithCount(accepted));
            moved = accepted - rejected.getCount();
        } finally {
            for (StorageStackBE sbe : blocks) {
                sbe.endBatch();
            }
        }

        if (moved > 0) {
            markDirtyBy(null);
        }
        return moved;
    }

    /**
     * How much of {@code stack} the one slot at {@code flatSlot} has room for when it holds what
     * {@code contents} reports. A slot in the block above the pile is offered only where {@link
     * #canGrow} allows growth, which covers everything but a loader place-event veto; see {@link
     * #canGrowBlock}.
     */
    @Override
    public int acceptsAt(int flatSlot, ItemStack stack, IntFunction<ItemStack> contents) {
        if (!StorageStackBE.isValidStorageItem(stack)) {
            return 0;
        }
        if (flatSlot < 0 || flatSlot >= advertisedSlots()) {
            return 0;
        }
        if (flatSlot >= totalSlots() && !canGrow(null)) {
            return 0;
        }

        ItemStack inSlot = contents.apply(flatSlot);
        int room;
        if (inSlot.isEmpty()) {
            room = StackItemStorage.storageSlotLimit(stack);
        } else if (!ItemStack.isSameItemSameComponents(inSlot, stack)) {
            room = 0;
        } else {
            room = Math.max(0, StackItemStorage.storageSlotLimit(inSlot) - inSlot.getCount());
        }
        return Math.min(stack.getCount(), room);
    }

    /** Compatible partials first, then empty slots, both walked from the base upward. */
    private int fillExisting(ItemStack from) {
        int moved = 0;

        for (int i = 0; i < totalSlots() && !from.isEmpty(); i++) {
            ItemStack slot = getSlot(i);
            if (slot.isEmpty() || !ItemStack.isSameItemSameComponents(slot, from)) {
                continue;
            }
            int room = StackItemStorage.storageSlotLimit(slot) - slot.getCount();
            if (room > 0) {
                moved += fillSlot(i, from, Math.min(from.getCount(), room));
            }
        }

        for (int i = 0; i < totalSlots() && !from.isEmpty(); i++) {
            if (getSlot(i).isEmpty()) {
                moved +=
                        fillSlot(
                                i,
                                from,
                                Math.min(from.getCount(), StackItemStorage.storageSlotLimit(from)));
            }
        }

        return moved;
    }

    /**
     * Moves up to {@code amount} from {@code from} into one slot, shrinking {@code from} by what it
     * took.
     */
    private int fillSlot(int flatSlot, ItemStack from, int amount) {
        ItemStack offer = from.copyWithCount(amount);
        ItemStack rejected = handlerOf(flatSlot).insertItem(flatSlot % StorageStackBE.SLOTS, offer);
        int used = amount - rejected.getCount();
        from.shrink(used);
        return used;
    }

    /**
     * Whether the pile could grow a full block on top: {@link #canGrowBlock} and no entity in the
     * way. Planning and committing share this predicate, so a simulated deposit promises a block
     * only where every check but a loader place-event veto allows it.
     *
     * <p>Spawn protection exempts operators, so the result depends on who is growing the pile: a
     * player's own deposit is checked against that player, and automation against the level's
     * automation actor, which is never exempt.
     */
    private boolean canGrow(@Nullable ServerPlayer placer) {
        return canGrowBlock(placer)
                && WorldEdits.isUnobstructed(level, topPos().above(), Shapes.block());
    }

    /**
     * Adds one block on top. The placement hook inherits its mode; growth uses the base rotation.
     */
    private boolean grow(@Nullable ServerPlayer placer) {
        if (!canGrow(placer)) {
            return false;
        }

        StorageStackBE grown = growBlock(placer, Shapes.block());
        if (grown == null) return false;
        grown.beginBatch();
        return true;
    }

    // Settling

    /**
     * Consolidates and sorts the whole pile, writes it back from the base upward, propagates the
     * base's permanent flag, removes empty blocks left at the top, and publishes all deferred
     * changes.
     *
     * <p>Slots that already hold what they should are left alone, so an edit that disturbs a few
     * stacks resyncs a few blocks rather than the whole column. Publishing after the trim means a
     * block that packing emptied away is never sent to clients only to be removed behind it.
     */
    public void settle() {
        ServerPlayer cleanupActor = blocks.get(0).takeCleanupActor();
        List<ItemStack> stored = new ArrayList<>(totalSlots());
        for (int slot = 0; slot < totalSlots(); slot++) {
            stored.add(getSlot(slot));
        }
        // One sort key per identity: the comparator meets each first-seen stack many times.
        IdentityHashMap<ItemStack, SortKey> sortKeys = new IdentityHashMap<>();
        Comparator<ItemStack> order =
                Comparator.comparing(stack -> sortKeys.computeIfAbsent(stack, SortKey::new));
        List<StackKey.Piece> packed =
                StackKey.consolidate(stored, order, StackItemStorage::storageSlotLimit);
        // Preserve live contents when their legal packed form needs additional slots.
        if (packed.size() > totalSlots()) {
            publishPendingBlocks();
            publishComparatorSignal();
            return;
        }
        boolean permanent = isPermanent();

        for (StorageStackBE sbe : blocks) {
            sbe.beginBatch();
        }
        try {
            int index = 0;
            for (StorageStackBE sbe : blocks) {
                for (int slot = 0; slot < StorageStackBE.SLOTS; slot++) {
                    StackKey.Piece desired = index < packed.size() ? packed.get(index) : null;
                    index++;
                    sbe.setSlotIfChanged(slot, desired);
                }
                sbe.inheritPermanent(permanent);
            }
        } finally {
            for (StorageStackBE sbe : blocks) {
                sbe.endBatchWithinSettle();
            }
        }

        trimEmptyTop(cleanupActor);
        publishPendingBlocks();
        publishComparatorSignal();
    }

    /**
     * Removes empty blocks from the top of the pile, stopping at the first block that still holds
     * something or is permanent. Packing has already pushed every item as far down as it goes, so
     * the empty blocks are exactly the run at the top: nothing below can be stranded by this.
     *
     * <p>Protection can refuse a removal, and the walk stops there rather than skipping past it:
     * the pile keeps every block from the refused one down, so what it holds is what stands.
     */
    private void trimEmptyTop(@Nullable ServerPlayer actor) {
        trimEmptyTop(actor, StorageStackBE::isPermanent);
    }
}
