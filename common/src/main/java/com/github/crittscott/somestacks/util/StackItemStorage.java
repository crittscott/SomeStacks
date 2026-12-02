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

import java.util.Arrays;
import java.util.LinkedHashSet;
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

    /** Where vanilla container block entities save their contents. */
    private static final String TAG_CONTAINER_ITEMS = "Items";

    /** Where {@link ItemStack#save} writes a stack's data. */
    private static final String TAG_ITEM_DATA = "tag";

    /** Default per-slot capacity before the item's own maximum applies: a vanilla container's. */
    public static final int DEFAULT_SLOT_LIMIT = Container.LARGE_MAX_STACK_SIZE;

    private final ItemStack[] stacks;
    private final ListTag setAside = new ListTag();

    /** Counts of newly retained entries and persisted entries that still could not be restored. */
    public record LoadResult(int newlySetAside, int failedRetries) {}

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
            if (!ItemStack.isSameItemSameTags(existing, stack) || !existing.isStackable()) {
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
     * @return the slot's capacity; {@link #DEFAULT_SLOT_LIMIT} unless a subclass overrides it
     */
    public int getSlotLimit(int slot) {
        return DEFAULT_SLOT_LIMIT;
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
     * @param nbt the serialized storage to load
     * @return how many entries this load newly set aside and how many retried entries still failed
     */
    public LoadResult deserializeNBT(CompoundTag nbt) {
        Arrays.fill(stacks, ItemStack.EMPTY);
        setAside.clear();
        readItems(nbt.getList(TAG_ITEMS, Tag.TAG_COMPOUND));
        int newlySetAside = setAside.size();
        readItems(nbt.getList(TAG_SET_ASIDE, Tag.TAG_COMPOUND));
        return new LoadResult(newlySetAside, setAside.size() - newlySetAside);
    }

    private void readItems(ListTag list) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag itemTag = list.getCompound(i);
            int slot = itemTag.getInt(TAG_SLOT);
            ItemStack parsed =
                    slot >= 0 && slot < stacks.length && stacks[slot].isEmpty()
                            ? parse(itemTag)
                            : null;
            if (parsed != null) {
                stacks[slot] = parsed;
            } else {
                setAside.add(itemTag.copy());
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
     * Removes the set-aside tags from serialized storage, which clients have no use for.
     *
     * @param nbt the serialized storage to edit in place
     */
    public static void stripSetAside(CompoundTag nbt) {
        nbt.remove(TAG_SET_ASIDE);
    }

    /**
     * Removes item data no renderer draws from serialized storage: the container contents a block
     * item carries in its {@code BlockEntityTag} (a filled shulker box) and a book's pages. Every
     * player near a stack block receives its stored items, unlike a chest's, so this keeps a block
     * of filled containers or books from sending all of their contents to each of them. Data that
     * affects appearance stays, including the rest of {@code BlockEntityTag}, where banner patterns
     * live. Edits only the serialized entries, never the stored stacks.
     *
     * @param nbt the serialized storage to edit in place
     */
    public static void stripUndrawnItemData(CompoundTag nbt) {
        ListTag list = nbt.getList(TAG_ITEMS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag data = list.getCompound(i).getCompound(TAG_ITEM_DATA);
            data.remove(WrittenBookItem.TAG_PAGES);
            data.getCompound(BlockItem.BLOCK_ENTITY_TAG).remove(TAG_CONTAINER_ITEMS);
        }
    }
}
