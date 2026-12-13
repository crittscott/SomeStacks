package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.server.WorldEdits;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.ItemOps;
import com.github.crittscott.somestacks.util.StackItemStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.ArrayList;
import java.util.List;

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
     * Resolves the pile containing {@code pos}, or {@code null} when that position holds no Storage
     * Stack or no server run resolves; see {@link StackBlockEntity#itemRun()}.
     *
     * @param level the level to look in
     * @param pos any position in the pile
     * @return the cached pile through {@code pos}, or {@code null} when there is none
     */
    @Nullable
    public static StoragePile at(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof StorageStackBE sbe)) {
            return null;
        }
        return sbe.pile();
    }

    /**
     * Resolves the contiguous same-type run containing {@code pos} from the world, without
     * consulting an entity cache. Callers obtain cached run access through {@link
     * StackBlockEntity#itemRun()}.
     */
    static StoragePile resolve(ServerLevel level, BlockPos pos) {
        StoragePile run = new StoragePile(level, resolveBlocks(level, pos, StorageStackBE.class));
        run.cacheOnBlocks();
        return run;
    }

    /**
     * Marks the pile at {@code pos} for settling, if one is there, leaving the actor any settled
     * removal is charged to as it is.
     *
     * @param level the level to look in
     * @param pos any position in the pile
     */
    public static void markDirtyAt(Level level, BlockPos pos) {
        StoragePile pile = at(level, pos);
        if (pile != null) {
            pile.markUnsettled();
        }
    }

    /**
     * Marks the pile at {@code pos} for settling, if one is there, attributing any block the
     * settlement removes to {@code actor}, or to automation when null.
     */
    static void markDirtyAt(Level level, BlockPos pos, @Nullable ServerPlayer actor) {
        StoragePile pile = at(level, pos);
        if (pile != null) {
            pile.markDirtyBy(actor);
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
     * @param placed the placed block's entity, which takes the neighbor's mode
     */
    public static void inheritNeighbourPermanence(
            Level level, BlockPos pos, StorageStackBE placed) {
        StorageStackBE neighbour = null;
        if (level.getBlockEntity(pos.below()) instanceof StorageStackBE below) {
            neighbour = below;
        } else if (level.getBlockEntity(pos.above()) instanceof StorageStackBE above) {
            neighbour = above;
        }
        if (neighbour != null) {
            placed.inheritPermanent(neighbour.isPermanent());
        }
    }

    /**
     * Whether this pile's blocks survive being emptied. The base block's flag is authoritative.
     *
     * @return the base block's permanent flag
     */
    public boolean isPermanent() {
        return blocks.get(0).isPermanent();
    }

    /**
     * Changes permanence and attributes any resulting deferred cleanup to {@code actor}.
     *
     * @param permanent whether every block of the pile should survive being emptied
     * @param actor the player responsible for any block the settle removes, or null for automation
     */
    public void setPermanent(boolean permanent, @Nullable ServerPlayer actor) {
        for (StorageStackBE sbe : blocks) {
            sbe.inheritPermanent(permanent);
        }
        markDirtyBy(actor);
    }

    /** Schedules settlement while preserving the actor responsible for possible block cleanup. */
    void markDirtyBy(@Nullable ServerPlayer actor) {
        if (!blocks.isEmpty() && !blocks.get(0).settling) {
            blocks.get(0).noteCleanupActor(actor);
        }
        markUnsettled();
    }

    /**
     * Records on the base that the pile may be out of its settled layout and schedules the pass
     * that settles it. A settle's own trimming removes blocks, whose removal hooks would ask for
     * another settle of the pile being settled; that request is ignored, since the pile it would
     * settle is already settled.
     */
    private void markUnsettled() {
        if (blocks.isEmpty() || blocks.get(0).settling) {
            return;
        }
        blocks.get(0).settleNeeded = true;
        markDirty();
    }

    /** Extracts from one pile slot and schedules the settle that packs the rest down over it. */
    @Override
    public ItemStack extract(int flatSlot, int amount, boolean simulate) {
        if (flatSlot < 0 || flatSlot >= totalSlots() || amount < 1) {
            return ItemStack.EMPTY;
        }
        ItemStack extracted =
                handlerOf(flatSlot).extractItem(localSlot(flatSlot), amount, simulate);
        if (!simulate && !extracted.isEmpty()) {
            markDirtyBy(null);
        }
        return extracted;
    }

    // Deposit

    /**
     * Fills the pile from the base upward, ignoring where the deposit was aimed, and grows the
     * column while items remain and the configured height allows it.
     *
     * @param fromHand the stack offered; it is shrunk by the number of items taken
     * @param placer the player responsible for any block this deposit creates, or null for
     *     automation, whose growth is attributed to the automation actor and checked against the
     *     same protections.
     * @return how many items were taken from {@code fromHand}, which is shrunk by that amount
     */
    public int deposit(ItemStack fromHand, @Nullable ServerPlayer placer) {
        if (fromHand.isEmpty() || !BlockType.STORAGE_STACK.admits(fromHand, placer)) {
            return 0;
        }

        int moved;
        for (StorageStackBE sbe : blocks) {
            sbe.beginBatch();
        }
        try {
            moved = fillExisting(fromHand);
            while (!fromHand.isEmpty() && grow(placer)) {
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
     * Inserts into only the named flat slot, leaving the caller's stack unchanged. An insertion
     * into an empty slot schedules settlement to pack and sort the pile on the next block tick; one
     * that tops up the stack a slot already holds only schedules publication, since in a settled
     * pile that stack is the last, partial piece of its item and stays in order however full it
     * gets.
     *
     * <p>A slot in advertised headroom can grow the pile only when height, enablement, space,
     * obstruction, and the loader's automation edit authority permit it; see {@link
     * #automationMayGrow()}. A simulation there also asks {@link #automationGrowthTrial()}.
     *
     * @param simulate when true, evaluates current capacity and growth checks without storing or
     *     growing
     * @return the accepted item count, or the count currently acceptable when simulating; zero on
     *     refusal
     */
    @Override
    public int insertAt(int flatSlot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || flatSlot < 0 || flatSlot >= advertisedSlots()) {
            return 0;
        }
        boolean headroom = flatSlot >= totalSlots();
        // Admission does not depend on the slot: it precedes the costlier growth checks of a
        // headroom slot, and follows the cheaper room test of a stored one.
        if (headroom && !BlockType.STORAGE_STACK.admits(stack, null)) {
            return 0;
        }

        if (simulate) {
            int room = roomAt(flatSlot, stack);
            if (room == 0
                    || (headroom
                            ? !automationGrowthTrial()
                            : !BlockType.STORAGE_STACK.admits(stack, null))) {
                return 0;
            }
            return Math.min(stack.getCount(), room);
        }
        if (!headroom && !BlockType.STORAGE_STACK.admits(stack, null)) {
            return 0;
        }

        boolean topUp = !headroom && !getSlot(flatSlot).isEmpty();
        int moved;
        for (StorageStackBE sbe : blocks) {
            sbe.beginBatch();
        }
        try {
            // Growth hands back a block with a batch already open, which the close below pairs
            // with.
            if (headroom && (!automationMayGrow() || !grow(null))) {
                return 0;
            }
            ItemStack offer = stack.copy();
            ItemStack rejected = handlerOf(flatSlot).insertItem(localSlot(flatSlot), offer);
            moved = stack.getCount() - rejected.getCount();
        } finally {
            for (StorageStackBE sbe : blocks) {
                sbe.endBatch();
            }
        }

        if (moved > 0 && !topUp) {
            markDirtyBy(null);
        }
        return moved;
    }

    /**
     * How much of {@code stack} the one slot at {@code flatSlot} has room for. A slot in the block
     * above the pile is empty, so it has room for a whole stack, but only where automation may grow
     * the pile ({@link #automationMayGrow()}), which covers everything but a loader place-event
     * veto; see {@link #canGrowSpace}.
     */
    private int roomAt(int flatSlot, ItemStack stack) {
        if (flatSlot >= totalSlots()) {
            return automationMayGrow() ? StackItemStorage.storageSlotLimit(stack) : 0;
        }

        ItemStack inSlot = getSlot(flatSlot);
        if (inSlot.isEmpty()) {
            return StackItemStorage.storageSlotLimit(stack);
        }
        // Room first: a full slot, which every unstackable item's is, needs no item comparison.
        int room = StackItemStorage.storageSlotLimit(inSlot) - inSlot.getCount();
        return room > 0 && ItemStack.isSameItemSameTags(inSlot, stack) ? room : 0;
    }

    /** Compatible partials first, then empty slots, both walked from the base upward. */
    private int fillExisting(ItemStack from) {
        int moved = 0;

        for (int i = 0; i < totalSlots() && !from.isEmpty(); i++) {
            ItemStack slot = getSlot(i);
            if (slot.isEmpty()) {
                continue;
            }
            int room = StackItemStorage.storageSlotLimit(slot) - slot.getCount();
            if (room > 0 && ItemStack.isSameItemSameTags(slot, from)) {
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
        ItemStack rejected = handlerOf(flatSlot).insertItem(localSlot(flatSlot), offer);
        int used = amount - rejected.getCount();
        from.shrink(used);
        return used;
    }

    /**
     * {@link #canGrowSpace} plus obstruction of the whole block, since a grown Storage block's
     * collision is the full block whatever slot it is grown for.
     */
    @Override
    protected boolean automationGrowthVerdict() {
        return canGrowSpace(null)
                && WorldEdits.isUnobstructed(level, topPos().above(), Shapes.block());
    }

    /** A grown Storage block takes the base's facing; its placement hook inherits its mode. */
    @Override
    protected BlockState growthState(BlockPos above) {
        return block().placementState(level, above)
                .setValue(
                        StackBlock.HORIZONTAL_FACING,
                        blocks.get(0).getBlockState().getValue(StackBlock.HORIZONTAL_FACING));
    }

    /** Adds one block on top, in the state {@link #growthState} gives. */
    private boolean grow(@Nullable ServerPlayer placer) {
        BlockPos above = topPos().above();
        StorageStackBE grown = growOnTop(placer, growthState(above), Shapes.block());
        if (grown == null) {
            return false;
        }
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
        StorageStackBE base = blocks.get(0);
        ServerPlayer cleanupActor = base.takeCleanupActor();
        base.settleNeeded = false;
        List<ItemStack> contents = new ArrayList<>();
        for (int i = 0; i < totalSlots(); i++) {
            ItemStack stack = getSlot(i);
            if (!stack.isEmpty()) {
                contents.add(stack);
            }
        }

        // The pieces refer to the slot stacks read above. Writing a slot replaces its stack rather
        // than changing it, so every model stays intact until the last slot is written.
        List<ItemOps.Piece> packed = packedOrder(contents);
        // Contents whose legal packed form needs more slots than the pile has stay as they are.
        if (packed.size() > totalSlots()) {
            publishPending();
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
                    sbe.setSlotIfChanged(slot, index < packed.size() ? packed.get(index) : null);
                    index++;
                }
                sbe.inheritPermanent(permanent);
            }
        } finally {
            for (StorageStackBE sbe : blocks) {
                sbe.endBatchWithinSettle();
            }
        }

        // Packing has pushed every item as far down as it goes, so the empty blocks are exactly
        // the run at the top: nothing below can be stranded by trimming them.
        base.settling = true;
        try {
            trimEmptyTop(cleanupActor, StorageStackBE::isPermanent);
        } finally {
            base.settling = false;
        }
        for (StorageStackBE sbe : blocks) {
            sbe.publishIfPending(level);
        }
        publishComparatorSignal();
    }

    /**
     * Consolidates the pile's contents by exact identity and sorts the pieces into the order they
     * are laid out from the base upward.
     */
    // The first piece's model always differs from the initial null lastModel, so key is set before
    // any piece uses it.
    @SuppressWarnings("NullAway")
    private static List<ItemOps.Piece> packedOrder(List<ItemStack> stacks) {
        List<SortedPiece> sorted = new ArrayList<>();
        ItemStack lastModel = null;
        SortKey key = null;
        // A group's pieces are adjacent and share one model, so each group computes its key once.
        for (ItemOps.Piece piece :
                ItemOps.consolidate(stacks, StackItemStorage::storageSlotLimit)) {
            if (piece.model() != lastModel) {
                lastModel = piece.model();
                key = sortKey(lastModel);
            }
            sorted.add(new SortedPiece(piece, key));
        }

        sorted.sort((a, b) -> comparePieces(a.key, a.piece.count(), b.key, b.piece.count()));
        List<ItemOps.Piece> out = new ArrayList<>(sorted.size());
        for (SortedPiece entry : sorted) {
            out.add(entry.piece);
        }
        return out;
    }

    /**
     * Orders nonempty pieces by cached item id, damage, tags, and descending count. This gives
     * identical piles the same layout and leaves a group's partial stack at its end.
     */
    private static int comparePieces(SortKey a, int aCount, SortKey b, int bCount) {
        int c = a.compareTo(b);
        if (c != 0) return c;

        // Fullest first leaves a group's partial stack at its end.
        return Integer.compare(bCount, aCount);
    }

    /**
     * The sort key of an exact settlement identity. It reads {@code stack}'s tag when a comparison
     * needs it, so it is valid only while that tag is unchanged.
     */
    private static SortKey sortKey(ItemStack stack) {
        return new SortKey(
                BuiltInRegistries.ITEM.getKey(stack.getItem()),
                stack.getDamageValue(),
                stack.getTag());
    }

    private record SortedPiece(ItemOps.Piece piece, SortKey key) {}

    /**
     * Sort fields of one settlement identity: item id, then damage, then tag text. The tag text is
     * a full SNBT serialization, so it is computed only when two keys tie on item and damage, and
     * at most once per key.
     */
    private static final class SortKey implements Comparable<SortKey> {
        private final int damage;
        private final ResourceLocation itemId;
        @Nullable private final CompoundTag tag;
        @Nullable private String tagText;

        private SortKey(ResourceLocation itemId, int damage, @Nullable CompoundTag tag) {
            this.itemId = itemId;
            this.damage = damage;
            this.tag = tag;
        }

        @Override
        public int compareTo(SortKey other) {
            int order = itemId.compareTo(other.itemId);
            if (order != 0) return order;
            order = Integer.compare(damage, other.damage);
            if (order != 0) return order;
            CompoundTag ownTag = tag;
            CompoundTag otherTag = other.tag;
            if (ownTag == null) return otherTag == null ? 0 : -1;
            if (otherTag == null) return 1;
            return tagText(ownTag).compareTo(other.tagText(otherTag));
        }

        /** The SNBT of {@code ownTag}, which is this key's non-null tag. */
        private String tagText(CompoundTag ownTag) {
            if (tagText == null) {
                tagText = ownTag.toString();
            }
            return tagText;
        }
    }
}
