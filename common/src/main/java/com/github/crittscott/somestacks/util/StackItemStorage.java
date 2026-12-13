package com.github.crittscott.somestacks.util;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.WrittenBookItem;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Fixed-size block-local storage with insertion, simulated extraction, and NBT persistence.
 * Automation addresses complete runs through the loader adapters, rather than exposing this
 * inventory.
 *
 * <p>Unreadable, out-of-range, or duplicate-slot item tags are retained verbatim under {@code
 * SetAside}, saved with the block, and retried on each load. Loading and direct assignment bypass
 * admission so stored items remain recoverable after policy changes.
 *
 * <p>Subclasses supply slot limits, admission, and content-change notifications.
 */
public class StackItemStorage {
    /** Key of the local slot index in each serialized item entry. */
    public static final String TAG_SLOT = "Slot";

    /** Key of the list of stored item entries in serialized storage. */
    public static final String TAG_ITEMS = "Items";

    /** Key of the list of retained item entries that could not be loaded. */
    public static final String TAG_SET_ASIDE = "SetAside";

    private static final String TAG_ID = "id";

    /** Where {@link ItemStack#save} writes a stack's count, as a byte. */
    private static final String TAG_COUNT = "Count";

    /** Where vanilla container block entities save their contents. */
    private static final String TAG_CONTAINER_ITEMS = "Items";

    /** Where {@link ItemStack#save} writes a stack's data. */
    private static final String TAG_ITEM_DATA = "tag";

    /**
     * Per-slot capacity of a Storage Stack before the item's own maximum applies: a vanilla
     * container's. Every other limit on what a Storage slot holds comes from {@link
     * #storageSlotLimit}.
     */
    public static final int STORAGE_SLOT_LIMIT = Container.LARGE_MAX_STACK_SIZE;

    private final ItemStack[] stacks;
    private final ListTag setAside = new ListTag();

    /** Counts of newly retained entries and persisted entries that still could not be restored. */
    public record LoadResult(int newlySetAside, int failedRetries) {}

    /**
     * The most of {@code stack}'s item one Storage slot holds: {@link #STORAGE_SLOT_LIMIT}, or the
     * item's own maximum stack size when that is smaller. Insertion, settlement, room prediction,
     * comparator fullness, and the load-time split of saved over-cap entries all use it.
     *
     * @param stack a stack of the item; its count does not matter
     * @return the Storage slot capacity for that item
     */
    public static int storageSlotLimit(ItemStack stack) {
        return Math.min(STORAGE_SLOT_LIMIT, stack.getMaxStackSize());
    }

    /**
     * Creates an empty inventory with this fixed slot count. Loading NBT never resizes it.
     *
     * @param size nonnegative number of slots
     */
    public StackItemStorage(int size) {
        stacks = new ItemStack[size];
        Arrays.fill(stacks, ItemStack.EMPTY);
    }

    /**
     * Number of local slots, indexed from zero.
     *
     * @return the fixed slot count
     */
    public int getSlots() {
        return stacks.length;
    }

    /**
     * Returns the stored stack itself, without copying it. Callers must not mutate this reference
     * to bypass notifications; use storage mutations or {@link #setStackInSlot(int, ItemStack)}.
     *
     * @param slot the local slot index
     * @return the stored stack, {@link ItemStack#EMPTY} when the slot is empty; never null
     */
    @Nonnull
    public ItemStack getStackInSlot(int slot) {
        return stacks[slot];
    }

    /**
     * Stores the supplied stack reference without copying or checking admission or stack limits,
     * then calls {@link #onContentsChanged(int)}. The caller transfers ownership and must not
     * mutate the stack afterward. Slot indices must be within this inventory's fixed capacity.
     *
     * @param slot the local slot index
     * @param stack the stack to store, possibly empty
     */
    public void setStackInSlot(int slot, @Nonnull ItemStack stack) {
        stacks[slot] = stack;
        onContentsChanged(slot);
    }

    /**
     * Inserts into one slot and returns the unaccepted remainder without mutating the offer.
     *
     * <p>A full insertion into an empty slot can retain the supplied stack reference. Callers must
     * relinquish an accepted offer or supply a copy before further mutation. A successful insertion
     * notifies {@link #onContentsChanged(int)}.
     *
     * @param slot the local slot index
     * @param stack the offered stack
     * @return the unaccepted remainder: empty when everything was accepted or the offer was empty,
     *     the offer itself when nothing was accepted, or a new stack otherwise
     */
    @Nonnull
    public ItemStack insertItem(int slot, @Nonnull ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (!isItemValid(slot, stack)) {
            return stack;
        }

        ItemStack existing = stacks[slot];
        int limit = Math.min(getSlotLimit(slot), stack.getMaxStackSize());

        if (!existing.isEmpty()) {
            limit -= existing.getCount();
            // The cheap tests first: a full or unstackable slot refuses before tags are compared.
            if (limit <= 0
                    || !existing.isStackable()
                    || !ItemStack.isSameItemSameTags(existing, stack)) {
                return stack;
            }
        } else if (limit <= 0) {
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
     * Removes up to the requested amount from one slot; simulation leaves contents unchanged.
     *
     * @param slot the local slot index
     * @param amount the most items to take; the item's maximum stack size also limits it
     * @param simulate true to report what would be taken without changing the slot
     * @return the taken stack, or {@link ItemStack#EMPTY} when the slot is empty or {@code amount}
     *     is zero
     */
    @Nonnull
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount == 0) {
            return ItemStack.EMPTY;
        }

        ItemStack existing = stacks[slot];
        if (existing.isEmpty()) {
            return ItemStack.EMPTY;
        }

        int toExtract = Math.min(amount, existing.getMaxStackSize());

        if (existing.getCount() <= toExtract) {
            if (!simulate) {
                stacks[slot] = ItemStack.EMPTY;
                onContentsChanged(slot);
                return existing;
            }
            return existing.copy();
        }

        if (!simulate) {
            stacks[slot] = existing.copyWithCount(existing.getCount() - toExtract);
            onContentsChanged(slot);
        }
        return existing.copyWithCount(toExtract);
    }

    /**
     * Capacity of one local slot before the item's own maximum applies.
     *
     * @param slot the local slot index
     * @return the slot's capacity; {@link #STORAGE_SLOT_LIMIT} unless a subclass overrides it
     */
    public int getSlotLimit(int slot) {
        return STORAGE_SLOT_LIMIT;
    }

    /**
     * New-item admission for one local slot, independent of capacity.
     *
     * @param slot the local slot index
     * @param stack the stack offered for insertion
     * @return true when the slot admits the stack; always true unless a subclass overrides it
     */
    public boolean isItemValid(int slot, @Nonnull ItemStack stack) {
        return true;
    }

    /**
     * Called after a slot's contents change, including a direct {@link #setStackInSlot}.
     *
     * @param slot the local slot index that changed
     */
    protected void onContentsChanged(int slot) {}

    /**
     * Creates an NBT snapshot containing nonempty {@code Items} entries with local slot indices and
     * any set-aside tags. Does not mutate the inventory or call change notifications.
     *
     * @return a new tag holding {@code Items} and, when any are retained, {@code SetAside}
     */
    public CompoundTag serializeNBT() {
        ListTag list = new ListTag();
        for (int i = 0; i < stacks.length; i++) {
            if (!stacks[i].isEmpty()) {
                CompoundTag itemTag = new CompoundTag();
                itemTag.putInt(TAG_SLOT, i);
                stacks[i].save(itemTag);
                list.add(itemTag);
            }
        }
        CompoundTag nbt = new CompoundTag();
        nbt.put(TAG_ITEMS, list);
        if (!setAside.isEmpty()) {
            nbt.put(TAG_SET_ASIDE, setAside.copy());
        }
        return nbt;
    }

    /**
     * Loads slot contents from NBT, setting aside every item tag that cannot be placed. Ordinary
     * entries take precedence over retries; loading bypasses admission and does not call {@link
     * #onContentsChanged(int)}. The caller reports returned retention counts once it knows the
     * world location, and refreshes derived fill, shapes, and run caches.
     *
     * <p>For a Storage Stack ({@code splitOverCap}), this is also where saved data from the
     * preceding release is brought within {@link #storageSlotLimit}: an entry holding more than
     * that keeps one full piece in its own slot, and the rest goes, in full pieces and a remainder,
     * into slots still free once every saved entry has been read, then into {@code SetAside} with
     * the original slot for a later retry. Nothing is dropped and no item is admitted or refused.
     *
     * @param nbt the serialized storage to load
     * @param splitOverCap whether entries above {@link #storageSlotLimit} are split, as Storage
     *     Stacks require
     * @return how many entries this load newly set aside and how many retried entries still failed
     */
    public LoadResult deserializeNBT(CompoundTag nbt, boolean splitOverCap) {
        Arrays.fill(stacks, ItemStack.EMPTY);
        setAside.clear();
        List<SavedPiece> overflow = new ArrayList<>();
        readItems(nbt.getList(TAG_ITEMS, Tag.TAG_COMPOUND), splitOverCap, overflow);
        int newlySetAside = setAside.size();
        readItems(nbt.getList(TAG_SET_ASIDE, Tag.TAG_COMPOUND), splitOverCap, overflow);
        int failedRetries = setAside.size() - newlySetAside;
        int free = 0;
        for (SavedPiece piece : overflow) {
            while (free < stacks.length && !stacks[free].isEmpty()) free++;
            if (free < stacks.length) {
                stacks[free] = piece.stack();
            } else {
                CompoundTag retained = piece.stack().save(new CompoundTag());
                retained.putInt(TAG_SLOT, piece.slot());
                setAside.add(retained);
                newlySetAside++;
            }
        }
        return new LoadResult(newlySetAside, failedRetries);
    }

    /** Part of a saved over-cap entry waiting for a free slot, with the slot it was saved in. */
    private record SavedPiece(int slot, ItemStack stack) {}

    private void readItems(ListTag list, boolean splitOverCap, List<SavedPiece> overflow) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag itemTag = list.getCompound(i);
            int slot = itemTag.getInt(TAG_SLOT);
            ItemStack parsed =
                    slot >= 0 && slot < stacks.length && stacks[slot].isEmpty()
                            ? parse(itemTag)
                            : null;
            if (parsed == null) {
                setAside.add(itemTag.copy());
                continue;
            }
            int limit = splitOverCap ? storageSlotLimit(parsed) : parsed.getCount();
            if (parsed.getCount() <= limit) {
                // ItemStack.of already made a fresh stack, as vanilla's ContainerHelper stores it.
                stacks[slot] = parsed;
                continue;
            }
            stacks[slot] = parsed.copyWithCount(limit);
            for (int rest = parsed.getCount() - limit; rest > 0; rest -= limit) {
                overflow.add(new SavedPiece(slot, parsed.copyWithCount(Math.min(rest, limit))));
            }
        }
    }

    /**
     * Reads one saved stack, or returns null when its id is malformed or names no registered item.
     * {@link ItemStack#of} reads both cases as an empty stack, which would lose the entry.
     */
    @Nullable
    private static ItemStack parse(CompoundTag itemTag) {
        ResourceLocation id = ResourceLocation.tryParse(itemTag.getString(TAG_ID));
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
            return null;
        }
        ItemStack stack = ItemStack.of(itemTag);
        return stack.isEmpty() ? null : stack;
    }

    /**
     * Validates a client snapshot completely before replacing any local contents.
     *
     * @param nbt the serialized storage the server sent
     * @return true when the snapshot was valid and replaced the contents; false when it was
     *     rejected and the contents are unchanged
     */
    public boolean deserializeClientUpdate(CompoundTag nbt) {
        if (nbt.contains(TAG_SET_ASIDE)
                || !(nbt.get(TAG_ITEMS) instanceof ListTag list)
                || list.size() > stacks.length
                || (!list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND)) {
            return false;
        }
        ItemStack[] decoded = new ItemStack[stacks.length];
        Arrays.fill(decoded, ItemStack.EMPTY);
        boolean[] used = new boolean[stacks.length];
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            if (!entry.contains(TAG_SLOT, Tag.TAG_INT)) return false;
            int slot = entry.getInt(TAG_SLOT);
            if (slot < 0 || slot >= stacks.length || used[slot]) return false;
            ItemStack parsed = parse(entry);
            if (parsed == null) return false;
            used[slot] = true;
            decoded[slot] = parsed;
        }
        System.arraycopy(decoded, 0, stacks, 0, stacks.length);
        setAside.clear();
        return true;
    }

    /**
     * The distinct item ids the retained entries name, in the order they are kept, so a report can
     * say which items, and so which missing mod, they belong to. An entry without an id reads as an
     * empty string.
     *
     * @return a new set of the retained entries' item ids; empty when nothing is set aside
     */
    public Set<String> setAsideIds() {
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < setAside.size(); i++) {
            ids.add(setAside.getCompound(i).getString(TAG_ID));
        }
        return ids;
    }

    /**
     * Writes the contents for clients, in the form {@link #deserializeClientUpdate} reads: each
     * nonempty slot's index, item id, count, and only the item data a renderer may draw. Left out
     * are the set-aside entries, the container contents a block item carries in its {@code
     * BlockEntityTag} (a filled shulker box), and a book's pages. Every player near a stack block
     * receives its stored items, unlike a chest's, so this keeps a block of filled containers or
     * books from sending all of their contents to each of them. Data that affects appearance stays,
     * including the rest of {@code BlockEntityTag}, where banner patterns live. Only kept data is
     * copied, and every kept value is a copy, since an integrated server hands the result to its
     * client unserialized.
     *
     * @return a new tag holding {@code Items}
     */
    public CompoundTag serializeClientUpdate() {
        ListTag list = new ListTag();
        for (int i = 0; i < stacks.length; i++) {
            ItemStack stack = stacks[i];
            if (stack.isEmpty()) {
                continue;
            }
            CompoundTag itemTag = new CompoundTag();
            itemTag.putInt(TAG_SLOT, i);
            itemTag.putString(TAG_ID, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            itemTag.putByte(TAG_COUNT, (byte) stack.getCount());
            CompoundTag data = stack.getTag();
            if (data != null) {
                itemTag.put(TAG_ITEM_DATA, copyDrawnData(data));
            }
            list.add(itemTag);
        }
        CompoundTag nbt = new CompoundTag();
        nbt.put(TAG_ITEMS, list);
        return nbt;
    }

    /** A copy of an item's data without its book pages or block-item container contents. */
    // Every key read comes from the same compound's own key set, so each get finds a value.
    @SuppressWarnings("NullAway")
    private static CompoundTag copyDrawnData(CompoundTag data) {
        CompoundTag drawn = new CompoundTag();
        for (String key : data.getAllKeys()) {
            if (key.equals(WrittenBookItem.TAG_PAGES)) {
                continue;
            }
            Tag value = data.get(key);
            if (key.equals(BlockItem.BLOCK_ENTITY_TAG) && value instanceof CompoundTag blockData) {
                CompoundTag kept = new CompoundTag();
                for (String blockKey : blockData.getAllKeys()) {
                    if (!blockKey.equals(TAG_CONTAINER_ITEMS)) {
                        kept.put(blockKey, blockData.get(blockKey).copy());
                    }
                }
                drawn.put(key, kept);
            } else {
                drawn.put(key, value.copy());
            }
        }
        return drawn;
    }
}
