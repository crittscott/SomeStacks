package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.util.ItemOps;
import com.github.crittscott.somestacks.util.QuarterTurns;
import com.github.crittscott.somestacks.util.StorageCubeIdx;
import com.github.crittscott.somestacks.util.ViewRay;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;

/**
 * One Storage Stack: 27 item stacks drawn as a 3 x 3 x 3 grid.
 *
 * <p>The block owns its own slots, but it is not the unit of storage. A vertical run of these is a
 * {@link StoragePile}, and deposits, automation access, sorting and packing all act on the whole
 * run. Everything here that reaches past this block's own slots resolves the pile first.
 *
 * <p>Automation exposure is loader-specific and lives outside this class: NeoForge uses a
 * transactional resource capability and Fabric the Transfer API. Those whole-pile views adapt this
 * block through {@link #itemRun()}; {@link #getItems()} is only this block's local storage.
 */
public class StorageStackBE extends StackBlockEntity {
    /** Slots in one block. The pile's flat slot range is this times its height. */
    public static final int SLOTS = StorageCubeIdx.CELLS;

    /**
     * Saved-data key for this block's permanent mode. It is server-only: client update packets
     * strip it, and client-bound stack data that carries it is rejected.
     */
    public static final String TAG_PERMANENT = "Permanent";

    private boolean permanent = false;
    @Nullable private ServerPlayer pendingCleanupActor;
    private boolean pendingCleanupUsesAutomation;

    /**
     * Creates an empty, non-permanent Storage block entity of the registered Storage type.
     *
     * @param pos the block's position
     * @param state the block state it belongs to
     */
    public StorageStackBE(BlockPos pos, BlockState state) {
        super(CommonRegistry.storageStackBe(), pos, state, SLOTS);
    }

    /**
     * Whether Storage accepts this item: anything nonempty from a namespace the server has not
     * disabled. The per-item deny list applies to player deposits only.
     *
     * @param stack the stack offered
     * @return true if the stack is nonempty and its namespace is not disabled
     */
    public static boolean isValidStorageItem(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (ItemOps.isItemFromDisabledMod(stack)) {
            return false;
        }
        return true;
    }

    @Override
    public boolean admits(ItemStack stack) {
        return isValidStorageItem(stack);
    }

    /**
     * Drops this block's contents. When a player broke the block, the settles the gap schedules on
     * the piles above and below are noted as that player's cleanup; see {@link
     * StoragePile#noteBreakerAround}.
     */
    @Override
    protected void dropContentsOnRemoval(ServerLevel serverLevel, BlockPos pos) {
        super.dropContentsOnRemoval(serverLevel, pos);
        ServerPlayer breaker = takeBreakingPlayer();
        if (breaker != null) {
            StoragePile.noteBreakerAround(serverLevel, pos, breaker);
        }
    }

    /**
     * The pile this block belongs to, or null on the client.
     *
     * <p>Resolved once a tick and held. A machine reading this block's automation view resolves the
     * pile once per slot it walks, which is hundreds of times a tick for one attached storage
     * network, and the run cannot change between two of those reads without passing through the
     * block's own place or remove hook. Those hooks drop the cache; the tick it was taken on is
     * what drops it for anything that edits the world without them.
     *
     * @return this block's pile, or null on the client or when no level is set
     */
    @Nullable
    public StoragePile pile() {
        return (StoragePile) itemRun();
    }

    @Override
    protected StackRunItemAccess resolveRun(ServerLevel serverLevel) {
        return StoragePile.resolve(serverLevel, getBlockPos());
    }

    @Override
    protected AABB cellBox(int slot) {
        return StorageCubeIdx.GRID.localBox(slot, getRotation());
    }

    /**
     * The outer block's layout rotation, which orients this block's 3 x 3 x 3 grid.
     *
     * @return the quarter-turn rotation of the block's horizontal facing, or 0 when it has none
     */
    public int getRotation() {
        return blockRotation();
    }

    /**
     * Sets the outer block's rendered layout rotation modulo four. Does nothing off the server.
     *
     * @param rotation the quarter-turn rotation to apply; values outside 0 to 3 wrap
     */
    public void setRotation(int rotation) {
        if (level instanceof ServerLevel) {
            level.setBlock(
                    getBlockPos(),
                    getBlockState()
                            .setValue(
                                    StackBlock.HORIZONTAL_FACING,
                                    QuarterTurns.toDirection(rotation)),
                    Block.UPDATE_ALL);
        }
    }

    /**
     * Whether this block survives being emptied. The pile's base block is authoritative.
     *
     * @return true if this block is permanent
     */
    public boolean isPermanent() {
        return permanent;
    }

    /** Takes the pile's mode, which {@link StoragePile#settle()} propagates from the base. */
    void inheritPermanent(boolean value) {
        if (permanent != value) {
            permanent = value;
            setChanged();
        }
    }

    /** Gives a block that has just joined a pile the pile's presentation and mode. */
    void adoptPileState(boolean permanent) {
        this.permanent = permanent;
        setChanged();
    }

    /**
     * Remembers who caused the next deferred settle. Multiple edits by one player retain that
     * player; automation, an unknown cause, or mixed actors conservatively use the automation
     * identity.
     */
    void noteCleanupActor(@Nullable ServerPlayer actor) {
        if (pendingCleanupUsesAutomation) {
            return;
        }
        if (actor == null) {
            pendingCleanupActor = null;
            pendingCleanupUsesAutomation = true;
        } else if (pendingCleanupActor == null) {
            pendingCleanupActor = actor;
        } else if (!pendingCleanupActor.getUUID().equals(actor.getUUID())) {
            pendingCleanupActor = null;
            pendingCleanupUsesAutomation = true;
        }
    }

    /** Takes and clears the actor attached to the next deferred settle. Null means automation. */
    @Nullable
    ServerPlayer takeCleanupActor() {
        ServerPlayer actor = pendingCleanupUsesAutomation ? null : pendingCleanupActor;
        pendingCleanupActor = null;
        pendingCleanupUsesAutomation = false;
        return actor;
    }

    /** A Storage top-face click always deposits: the pile, not the cell, takes the items. */
    @Override
    public boolean acceptsDepositAlong(ViewRay ray) {
        return true;
    }

    /** Deposits into the whole pile wherever the ray points; see {@link #deposit}. */
    @Override
    public int depositFromHand(ViewRay ray, ItemStack hand, ServerPlayer player) {
        return deposit(hand, player);
    }

    /** Takes as much of the targeted cell as the hand has room for; see {@link #extractAt}. */
    @Override
    public ItemStack extractIntoHand(int index, ItemStack hand, ServerPlayer player) {
        int room = hand.isEmpty() ? Integer.MAX_VALUE : hand.getMaxStackSize() - hand.getCount();
        return extractAt(index, room, hand, player);
    }

    /**
     * Deposits into the pile this block belongs to, filling from its base upward and growing the
     * column if it must. Which block of the pile the items were offered to makes no difference.
     *
     * @param fromHand the stack to take items from; it is shrunk by the amount taken
     * @param placer the player responsible for any block this deposit creates, or null for
     *     automation. See {@link StoragePile#deposit}.
     * @return how many items were taken from {@code fromHand}; 0 on the client
     */
    public int deposit(ItemStack fromHand, @Nullable ServerPlayer placer) {
        StoragePile pile = pile();
        return pile == null ? 0 : pile.deposit(fromHand, placer);
    }

    /**
     * Takes from one of this block's own slots, the cell the player targeted, and schedules the
     * settle that packs the rest of the pile down over the gap. The settle is attributed to {@code
     * actor}, or to automation when it is null.
     *
     * @param index the slot in this block to take from
     * @param maxCount the most items to take
     * @param playerHand the stack the items would join; extraction is refused unless it is empty or
     *     holds the same item and components with room to spare. It is not modified.
     * @param actor the player the resulting settle is attributed to, or null for automation
     * @return the items taken, or an empty stack when the slot is empty or the hand cannot take
     *     them
     */
    public ItemStack extractAt(
            int index, int maxCount, ItemStack playerHand, @Nullable ServerPlayer actor) {
        ItemStack inSlot = items.getStackInSlot(index);
        if (inSlot.isEmpty()) {
            return ItemStack.EMPTY;
        }

        if (!ItemOps.canTakeIntoHand(playerHand, inSlot)) {
            return ItemStack.EMPTY;
        }

        int toTake = Math.min(maxCount, inSlot.getCount());
        ItemStack taken = inSlot.copyWithCount(toTake);
        items.extractItem(index, toTake);

        StoragePile pile = pile();
        if (pile != null) {
            pile.markDirtyBy(actor);
        }

        return taken;
    }

    /**
     * Writes a slot only when it does not already hold exactly that piece, so a pile-wide rewrite
     * leaves untouched blocks clean and unsynced; a null piece empties the slot. A written piece is
     * a fresh copy, so no two slots share a stack.
     */
    void setSlotIfChanged(int slot, @Nullable StackKey.Piece desired) {
        ItemStack current = items.getStackInSlot(slot);
        if (desired == null) {
            if (!current.isEmpty()) {
                items.setStackInSlot(slot, ItemStack.EMPTY);
            }
            return;
        }
        if (current.getCount() == desired.count()
                && ItemStack.isSameItemSameComponents(current, desired.model())) {
            return;
        }
        items.setStackInSlot(slot, desired.toStack());
    }

    @Override
    protected void loadStackData(ValueInput input) {
        permanent = input.getBooleanOr(TAG_PERMANENT, false);
    }

    @Override
    protected void saveStackData(ValueOutput output) {
        output.putBoolean(TAG_PERMANENT, permanent);
    }

    @Override
    protected void stripServerOnlyUpdateData(CompoundTag tag) {
        tag.remove(TAG_PERMANENT);
    }
}
