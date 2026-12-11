package com.github.crittscott.somestacks.util;

import com.github.crittscott.somestacks.block.StackDataMigration;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A fixed-size, NBT-persisted {@link SlotAccess} implementation: the common local storage every
 * loader's stack block entities use, with its insert/extract semantics and saved shape ({@code
 * {Items:[{Slot, ...stack}], SetAside:[...]}}).
 *
 * <p>A saved item tag that cannot be read, or whose slot is out of range or already taken, is set
 * aside rather than dropped: it is kept verbatim under {@code SetAside}, saved back with the block,
 * and retried on every load, so contents from a temporarily missing mod return when it does.
 *
 * <p>Subclasses override {@link #onContentsChanged(int)}, {@link #isItemValid(ItemStack)}, and
 * {@link #getSlotLimit()} to specialize notification, admission, and capacity.
 */
public class StackItemStorage implements SlotAccess {
    /** Key of the slot index inside each saved item tag. */
    public static final String TAG_SLOT = "Slot";

    /** Key of the list of saved item tags, one per nonempty slot. */
    public static final String TAG_ITEMS = "Items";

    /** Key of the list of item tags kept verbatim because they could not be placed on load. */
    public static final String TAG_SET_ASIDE = "SetAside";

    /** The most items one Storage slot holds, before the item's own maximum. */
    public static final int STORAGE_SLOT_LIMIT = 64;

    /**
     * Item data no renderer draws that can be large: the contents of container items and book
     * pages. Client updates leave it out, as a chest sends nearby players none of its contents.
     */
    private static final List<DataComponentType<?>> UNDRAWN_COMPONENTS =
            List.of(
                    DataComponents.CONTAINER,
                    DataComponents.WRITABLE_BOOK_CONTENT,
                    DataComponents.WRITTEN_BOOK_CONTENT);

    /**
     * How many of {@code stack}'s item one slot with per-slot limit {@code limit} holds: the limit,
     * capped by the item's own maximum stack size.
     *
     * @param limit the slot's limit before the item's own maximum
     * @param stack the stack whose item sets the maximum
     * @return the smaller of {@code limit} and the item's max stack size
     */
    public static int slotCapacity(int limit, ItemStack stack) {
        return Math.min(limit, stack.getMaxStackSize());
    }

    /**
     * Storage capacity after applying the item's own maximum.
     *
     * @param stack the item whose maximum stack size caps the slot; only its item and components
     *     matter, not its count
     * @return the smaller of {@link #STORAGE_SLOT_LIMIT} and the item's maximum stack size
     */
    public static int storageSlotLimit(ItemStack stack) {
        return slotCapacity(STORAGE_SLOT_LIMIT, stack);
    }

    private final ItemStack[] stacks;
    private final StackDataMigration.SavedItems savedItems = new StackDataMigration.SavedItems();

    /**
     * Creates a storage with every slot empty.
     *
     * @param size the fixed number of slots
     */
    public StackItemStorage(int size) {
        stacks = new ItemStack[size];
        Arrays.fill(stacks, ItemStack.EMPTY);
    }

    @Override
    public int getSlots() {
        return stacks.length;
    }

    @Nonnull
    @Override
    public ItemStack getStackInSlot(int slot) {
        return stacks[slot];
    }

    /**
     * Replaces a slot directly and reports the change, bypassing admission and capacity checks.
     * Internal relocation and settlement use this only for already-stored contents. The slot keeps
     * {@code stack} itself, so the caller must give up the object or pass a copy.
     *
     * @param slot the slot index, in {@code [0, getSlots())}
     * @param stack the new contents, or {@link ItemStack#EMPTY} to clear the slot
     */
    public void setStackInSlot(int slot, @Nonnull ItemStack stack) {
        stacks[slot] = stack;
        onContentsChanged(slot);
    }

    /**
     * Inserts up to the legal capacity, returning the remainder; an accepted stack may be retained.
     *
     * @param slot the slot index, in {@code [0, getSlots())}
     * @param stack the offered items; when the slot is empty and all of them fit, the slot keeps
     *     this object
     * @return the items not inserted: {@link ItemStack#EMPTY} when all were accepted, {@code stack}
     *     itself when none were, otherwise a new stack holding the excess
     */
    @Nonnull
    public ItemStack insertItem(int slot, @Nonnull ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (!isItemValid(stack)) {
            return stack;
        }

        ItemStack existing = stacks[slot];
        int limit = Math.min(getSlotLimit(), stack.getMaxStackSize());

        if (!existing.isEmpty()) {
            if (!ItemStack.isSameItemSameComponents(existing, stack) || !existing.isStackable()) {
                return stack;
            }
            limit -= existing.getCount();
        }

        if (limit <= 0) {
            return stack;
        }

        boolean reachedLimit = stack.getCount() > limit;

        if (existing.isEmpty()) {
            stacks[slot] = reachedLimit ? stack.copyWithCount(limit) : stack;
        } else {
            existing.grow(reachedLimit ? limit : stack.getCount());
        }
        onContentsChanged(slot);

        return reachedLimit ? stack.copyWithCount(stack.getCount() - limit) : ItemStack.EMPTY;
    }

    /**
     * Removes up to the requested amount and returns an owned stack, notifying on mutation.
     *
     * @param slot the slot index, in {@code [0, getSlots())}
     * @param amount the most items to remove; at most the stored item's maximum stack size is
     *     removed at once
     * @return the removed items, or {@link ItemStack#EMPTY} when the slot is empty or {@code
     *     amount} is zero
     */
    @Nonnull
    public ItemStack extractItem(int slot, int amount) {
        if (amount == 0) {
            return ItemStack.EMPTY;
        }

        ItemStack existing = stacks[slot];
        if (existing.isEmpty()) {
            return ItemStack.EMPTY;
        }

        int toExtract = Math.min(amount, existing.getMaxStackSize());

        if (existing.getCount() <= toExtract) {
            stacks[slot] = ItemStack.EMPTY;
            onContentsChanged(slot);
            return existing;
        }
        stacks[slot] = existing.copyWithCount(existing.getCount() - toExtract);
        onContentsChanged(slot);
        return existing.copyWithCount(toExtract);
    }

    /**
     * Per-position admission capacity, before the item's own maximum; every slot has the same one.
     *
     * @return the most items a slot admits; {@link #STORAGE_SLOT_LIMIT} unless overridden
     */
    protected int getSlotLimit() {
        return STORAGE_SLOT_LIMIT;
    }

    /**
     * Admission for a newly offered item, the same for every slot; internal relocation bypasses it.
     *
     * @param stack the offered stack
     * @return true when the storage accepts the item; always true unless overridden
     */
    protected boolean isItemValid(@Nonnull ItemStack stack) {
        return true;
    }

    /**
     * Called after a slot's contents change, including a direct {@link #setStackInSlot}.
     *
     * @param slot the index of the slot that changed
     */
    protected void onContentsChanged(int slot) {}

    /**
     * Uses the value output's registry context for item components, retaining the disk envelope.
     *
     * @param slots the slot count of each decoded storage
     * @return a codec that encodes a storage in its saved form and decodes into a new {@code
     *     StackItemStorage}, setting aside item tags that cannot be placed
     */
    public static Codec<StackItemStorage> codec(int slots) {
        return new Codec<>() {
            @Override
            public <T> DataResult<T> encode(StackItemStorage storage, DynamicOps<T> ops, T prefix) {
                return CompoundTag.CODEC.encode(storage.save(ops), ops, prefix);
            }

            @Override
            public <T> DataResult<Pair<StackItemStorage, T>> decode(DynamicOps<T> ops, T input) {
                return CompoundTag.CODEC
                        .decode(ops, input)
                        .map(pair ->
                                pair.mapFirst(tag -> {
                                    StackItemStorage storage = new StackItemStorage(slots);
                                    storage.load(ops, tag);
                                    return storage;
                                }));
            }
        };
    }

    /**
     * Saves the storage in its disk form: every nonempty slot under {@link #TAG_ITEMS}, plus any
     * retained set-aside entries under {@link #TAG_SET_ASIDE}.
     *
     * @param registries the registry access used to encode item components
     * @return a new tag holding the saved contents
     * @throws IllegalStateException if a stored item cannot be encoded
     */
    public CompoundTag save(HolderLookup.Provider registries) {
        return save(RegistryOps.create(NbtOps.INSTANCE, registries));
    }

    /** The saved form: every nonempty slot, plus the retained set-aside entries. */
    private <T> CompoundTag save(DynamicOps<T> ops) {
        CompoundTag nbt = saveSlots(ops, UnaryOperator.identity());
        savedItems.saveTo(nbt);
        return nbt;
    }

    /**
     * The client update form: every nonempty slot without its {@code UNDRAWN_COMPONENTS}, and no
     * set-aside data, which clients have no use for. Stored stacks are not changed.
     *
     * @param registries the registry access used to encode item components
     * @return a new tag holding the client view of the contents
     * @throws IllegalStateException if a stored item cannot be encoded
     */
    public CompoundTag saveClientUpdate(HolderLookup.Provider registries) {
        return saveSlots(
                RegistryOps.create(NbtOps.INSTANCE, registries),
                StackItemStorage::withoutUndrawnData);
    }

    private <T> CompoundTag saveSlots(DynamicOps<T> ops, UnaryOperator<ItemStack> view) {
        ListTag list = new ListTag();
        for (int i = 0; i < stacks.length; i++) {
            if (!stacks[i].isEmpty()) {
                // Never publish a partial inventory when a component cannot be encoded.
                T encoded;
                try {
                    encoded = ItemStack.CODEC.encodeStart(ops, view.apply(stacks[i])).getOrThrow();
                } catch (RuntimeException failure) {
                    throw new IllegalStateException(
                            "Cannot encode stored item in slot " + i, failure);
                }
                // The item codec is a record codec, so its NBT form is always a compound.
                CompoundTag itemTag = (CompoundTag) ops.convertTo(NbtOps.INSTANCE, encoded);
                itemTag.putInt(TAG_SLOT, i);
                list.add(itemTag);
            }
        }
        CompoundTag nbt = new CompoundTag();
        nbt.put(TAG_ITEMS, list);
        return nbt;
    }

    private static ItemStack withoutUndrawnData(ItemStack stack) {
        ItemStack view = stack;
        for (DataComponentType<?> type : UNDRAWN_COMPONENTS) {
            if (view.has(type)) {
                if (view == stack) {
                    view = stack.copy();
                }
                view.remove(type);
            }
        }
        return view;
    }

    /**
     * Loads slot contents from NBT, setting aside every item tag that cannot be placed. The tag
     * must already be in the running game's format. Ordinary entries take precedence over retries;
     * loading bypasses admission and does not call contents-change hooks. The caller reports the
     * returned retention once it knows the world location.
     *
     * @param registries the registry access used to decode item components
     * @param nbt the saved storage tag, in the running game's format
     * @return the counts of entries newly set aside and of set-aside entries whose retry failed,
     *     and the item IDs of everything set aside
     */
    public StackDataMigration.LoadResult load(HolderLookup.Provider registries, CompoundTag nbt) {
        return load(RegistryOps.create(NbtOps.INSTANCE, registries), nbt);
    }

    private <T> StackDataMigration.LoadResult load(DynamicOps<T> ops, CompoundTag nbt) {
        return savedItems.load(ops, nbt, stacks);
    }

    /**
     * Replaces every slot with a client snapshot {@link #decodeClientUpdate} produced for this
     * storage, and clears the retained set-aside entries.
     *
     * @param decoded the decoded slots, one per slot of this storage; the slots keep its stacks
     */
    public void applyClientUpdate(ItemStack[] decoded) {
        System.arraycopy(decoded, 0, stacks, 0, stacks.length);
        savedItems.clear();
    }

    /**
     * Whether disk recovery data still needs this block entity to remain in the world.
     *
     * @return true when any item entry is set aside
     */
    public boolean hasRetainedItems() {
        return !savedItems.isEmpty();
    }

    /**
     * Decodes a current-format client snapshot without changing live slots or retained disk
     * entries.
     *
     * @param registries the registry context for decoding item components
     * @param nbt the client update form
     * @return a new array with one stack per slot when every entry decodes to a nonempty stack in a
     *     distinct in-range slot and there is no set-aside data; otherwise null
     */
    @Nullable
    public ItemStack[] decodeClientUpdate(HolderLookup.Provider registries, CompoundTag nbt) {
        if (nbt.contains(TAG_SET_ASIDE)
                || !(nbt.get(TAG_ITEMS) instanceof ListTag list)
                || list.size() > stacks.length) {
            return null;
        }
        ItemStack[] decoded = new ItemStack[stacks.length];
        Arrays.fill(decoded, ItemStack.EMPTY);
        boolean[] used = new boolean[stacks.length];
        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
        for (int i = 0; i < list.size(); i++) {
            if (!(list.get(i) instanceof CompoundTag entry)
                    || !(entry.get(TAG_SLOT) instanceof IntTag slotTag)) return null;
            int slot = slotTag.intValue();
            if (slot < 0 || slot >= stacks.length || used[slot]) return null;
            Optional<ItemStack> parsed = ItemStack.CODEC.parse(ops, entry).result();
            if (parsed.isEmpty() || parsed.get().isEmpty()) return null;
            used[slot] = true;
            decoded[slot] = parsed.get();
        }
        return decoded;
    }
}
