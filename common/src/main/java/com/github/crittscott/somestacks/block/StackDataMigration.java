package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.util.QuarterTurns;
import com.github.crittscott.somestacks.util.StackItemStorage;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import javax.annotation.Nullable;

/**
 * Brings a stack block entity's saved tag up to the running game's data version before the block
 * entity reads any of it. Vanilla's chunk upgrade does not reach into block entity types it does
 * not know, so the item stacks these block entities hold are run through the DataFixerUpper here.
 *
 * <p>Every save carries a {@code DataVersion}. Unversioned saves use either Data Components or the
 * preceding release's 1.20.1 item NBT; each item identifies that format by its count field. The
 * immediately preceding release also stored an outer block's {@code Rotation} in block-entity data;
 * that field is consumed into block state on load and is never written again.
 */
public final class StackDataMigration {
    /** Data version of Minecraft 1.21.1, assumed for tags saved without one. */
    private static final int UNVERSIONED_DATA_VERSION = 3955;

    private static final int LEGACY_ITEM_DATA_VERSION = 3465;
    private static final String LEGACY_TAG_ROTATION = "Rotation";

    private static final String ITEM_COUNT_FIELD = "count";

    /** The byte count field of the preceding release's 1.20.1 item NBT. */
    private static final String LEGACY_ITEM_COUNT_FIELD = "Count";

    /**
     * Splits the preceding release's over-cap Storage entries before normal inventory loading.
     * Occupied slots keep priority. Overflow uses free local slots, then the existing SetAside
     * envelope with its original slot for retry; no world edits or item admission are involved.
     */
    static boolean normalizeStorageInventory(
            CompoundTag inventory, HolderLookup.Provider registries) {
        ListTag original = inventory.getList(StackItemStorage.TAG_ITEMS, Tag.TAG_COMPOUND);
        ListTag retries = inventory.getList(StackItemStorage.TAG_SET_ASIDE, Tag.TAG_COMPOUND);
        boolean overCap = false;
        for (ListTag list : List.of(original, retries)) {
            for (int i = 0; i < list.size(); i++) {
                if (list.getCompound(i).getInt(ITEM_COUNT_FIELD)
                        > StackItemStorage.STORAGE_SLOT_LIMIT) {
                    overCap = true;
                    break;
                }
            }
        }
        if (!overCap) return false;
        boolean[] occupied = new boolean[StorageStackBE.SLOTS];
        for (int i = 0; i < original.size(); i++) {
            CompoundTag item = original.getCompound(i);
            if (item.contains(StackItemStorage.TAG_SLOT, Tag.TAG_INT)) {
                int slot = item.getInt(StackItemStorage.TAG_SLOT);
                if (slot >= 0 && slot < occupied.length) occupied[slot] = true;
            }
        }
        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
        ListTag items = new ListTag();
        ListTag retained = new ListTag();
        List<Tag> extraItems = new ArrayList<>();
        boolean changed = false;
        for (int source = 0; source < 2; source++) {
            ListTag list = source == 0 ? original : retries;
            ListTag destination = source == 0 ? items : retained;
            for (int i = 0; i < list.size(); i++) {
                CompoundTag item = list.getCompound(i);
                if (!item.contains(StackItemStorage.TAG_SLOT, Tag.TAG_INT)
                        || item.getInt(StackItemStorage.TAG_SLOT) < 0
                        || item.getInt(StackItemStorage.TAG_SLOT) >= occupied.length) {
                    destination.add(item.copy());
                    continue;
                }
                int slot = item.getInt(StackItemStorage.TAG_SLOT);
                var parsed = ItemStack.CODEC.parse(ops, item).result();
                if (parsed.isEmpty()
                        || parsed.get().isEmpty()
                        || parsed.get().getCount()
                                <= StackItemStorage.storageSlotLimit(parsed.get())) {
                    destination.add(item.copy());
                    continue;
                }
                ItemStack stack = parsed.get();
                int limit = StackItemStorage.storageSlotLimit(stack);
                int remaining = stack.getCount();
                occupied[slot] = true;
                boolean first = true;
                while (remaining > 0) {
                    int count = Math.min(remaining, limit);
                    // The same codec just parsed this stack, and count stays within its storage
                    // limit, so the encode cannot fail; the record codec's NBT form is a compound.
                    CompoundTag piece =
                            (CompoundTag)
                                    ItemStack.CODEC
                                            .encodeStart(ops, stack.copyWithCount(count))
                                            .getOrThrow();
                    if (first) {
                        piece.putInt(StackItemStorage.TAG_SLOT, slot);
                        destination.add(piece);
                        first = false;
                    } else {
                        int free = 0;
                        while (free < occupied.length && occupied[free]) free++;
                        if (free < occupied.length) {
                            occupied[free] = true;
                            piece.putInt(StackItemStorage.TAG_SLOT, free);
                            extraItems.add(piece);
                        } else {
                            piece.putInt(StackItemStorage.TAG_SLOT, slot);
                            retained.add(piece);
                        }
                    }
                    remaining -= count;
                }
                changed = true;
            }
        }
        if (changed) {
            extraItems.forEach(items::add);
            inventory.put(StackItemStorage.TAG_ITEMS, items);
            if (retained.isEmpty()) inventory.remove(StackItemStorage.TAG_SET_ASIDE);
            else inventory.put(StackItemStorage.TAG_SET_ASIDE, retained);
        }
        return changed;
    }

    /**
     * Disk recovery counts; failed persisted retries are reported once per location and session.
     *
     * @param newlySetAside how many saved entries this load could not read into a slot and set
     *     aside for the first time
     * @param failedRetries how many previously set-aside entries still could not be read
     * @param setAsideIds the distinct item ids of every entry set aside after this load, in saved
     *     order, with {@code "(no id)"} for an entry that names none
     * @param upgradeFailures how many saved items the data fixer could not upgrade, which keep
     *     their saved data
     * @param upgradeFailure the first of those failures, or {@code null} when there was none
     */
    public record LoadResult(
            int newlySetAside,
            int failedRetries,
            List<String> setAsideIds,
            int upgradeFailures,
            @Nullable RuntimeException upgradeFailure) {}

    /** How the set-aside warning names an entry without a readable item id. */
    static final String NO_ITEM_ID = "(no id)";

    record LoadOutcome(boolean changed, LoadResult result) {}

    private record SavedItemLocation(ResourceLocation dimension, BlockPos pos) {}

    private static final Set<SavedItemLocation> reportedSavedItems = new HashSet<>();

    /**
     * Retained raw entries belong to disk recovery and never enter the client inventory decoder.
     */
    public static final class SavedItems {
        private final ListTag retained = new ListTag();

        /** Creates an empty holder with no retained entries. */
        public SavedItems() {}

        /**
         * Writes a copy of the retained entries under the set-aside key, writing nothing when none
         * are retained.
         *
         * @param tag the inventory tag being saved, edited in place
         */
        public void saveTo(CompoundTag tag) {
            if (!retained.isEmpty()) tag.put(StackItemStorage.TAG_SET_ASIDE, retained.copy());
        }

        /** Discards every retained entry. */
        public void clear() {
            retained.clear();
        }

        /**
         * Whether no entry is retained.
         *
         * @return true when nothing is set aside
         */
        public boolean isEmpty() {
            return retained.isEmpty();
        }

        /**
         * Replaces {@code slots} and the retained entries with what {@code tag} holds. Each saved
         * and previously set-aside entry fills its named slot when it parses to a nonempty stack
         * and that slot is in range and still empty; every other entry is retained unchanged.
         *
         * @param <T> the data format {@code ops} reads
         * @param ops the operations used to parse item stacks, carrying the registry context
         * @param tag the inventory tag being loaded
         * @param slots the local slots, all emptied and then filled in place
         * @return how many entries were newly set aside, how many set-aside entries still failed,
         *     and the item ids of everything now set aside
         */
        public <T> LoadResult load(DynamicOps<T> ops, CompoundTag tag, ItemStack[] slots) {
            Arrays.fill(slots, ItemStack.EMPTY);
            retained.clear();
            read(ops, tag.getList(StackItemStorage.TAG_ITEMS, Tag.TAG_COMPOUND), slots);
            int newlySetAside = retained.size();
            read(ops, tag.getList(StackItemStorage.TAG_SET_ASIDE, Tag.TAG_COMPOUND), slots);
            Set<String> ids = new LinkedHashSet<>();
            for (int i = 0; i < retained.size(); i++) {
                CompoundTag itemTag = retained.getCompound(i);
                ids.add(
                        itemTag.contains("id", Tag.TAG_STRING)
                                ? itemTag.getString("id")
                                : NO_ITEM_ID);
            }
            return new LoadResult(
                    newlySetAside, retained.size() - newlySetAside, List.copyOf(ids), 0, null);
        }

        private <T> void read(DynamicOps<T> ops, ListTag entries, ItemStack[] slots) {
            for (int i = 0; i < entries.size(); i++) {
                CompoundTag itemTag = entries.getCompound(i);
                if (!itemTag.contains(StackItemStorage.TAG_SLOT, Tag.TAG_INT)) {
                    retained.add(itemTag.copy());
                    continue;
                }
                int slot = itemTag.getInt(StackItemStorage.TAG_SLOT);
                Optional<ItemStack> parsed =
                        slot >= 0 && slot < slots.length && slots[slot].isEmpty()
                                ? ItemStack.CODEC
                                        .parse(ops, NbtOps.INSTANCE.convertTo(ops, itemTag))
                                        .result()
                                : Optional.empty();
                if (parsed.isPresent() && !parsed.get().isEmpty()) {
                    slots[slot] = parsed.get();
                } else {
                    retained.add(itemTag.copy());
                }
            }
        }
    }

    /**
     * Upgrades disk data, normalizes Storage limits, then recovers local slots and retained
     * entries. Items the data fixer could not upgrade are counted into the result for {@link
     * #reportSavedItems}, which knows the block's location.
     */
    static LoadOutcome load(
            CompoundTag tag,
            StackItemStorage items,
            HolderLookup.Provider registries,
            boolean storage) {
        List<RuntimeException> upgradeFailures = new ArrayList<>();
        boolean changed = upgrade(tag, registries, upgradeFailures);
        CompoundTag inventory = tag.getCompound(StackBlockEntity.TAG_ITEMS);
        // Scanned on every load, not only for an old data version: an over-cap entry set aside
        // while its item's mod was missing stays raw in a current-stamped tag until the mod
        // returns, and must be split then rather than load with a count above the cap.
        if (storage) changed |= normalizeStorageInventory(inventory, registries);
        LoadResult recovered = items.load(registries, inventory);
        return new LoadOutcome(
                changed,
                new LoadResult(
                        recovered.newlySetAside(),
                        recovered.failedRetries(),
                        recovered.setAsideIds(),
                        upgradeFailures.size(),
                        upgradeFailures.isEmpty() ? null : upgradeFailures.getFirst()));
    }

    /**
     * Warns about saved items a block's load set aside or could not upgrade. Newly set-aside
     * entries are always reported; failed retries and upgrade failures alone are reported once per
     * location until the session's report record is cleared. The first upgrade failure's exception
     * is logged with the report.
     *
     * @param level the server level the block belongs to
     * @param pos the block's position
     * @param result the counts from the block's load; nothing is logged when all three are zero
     */
    public static synchronized void reportSavedItems(
            ServerLevel level, BlockPos pos, LoadResult result) {
        if (result.newlySetAside() == 0
                && result.failedRetries() == 0
                && result.upgradeFailures() == 0) {
            return;
        }
        SavedItemLocation location =
                new SavedItemLocation(level.dimension().location(), pos.immutable());
        boolean firstReport = reportedSavedItems.add(location);
        if (result.newlySetAside() > 0 || firstReport) {
            // A null upgradeFailure is an unused extra argument, so no exception is logged then.
            SomeStacksCommon.LOGGER.warn(
                    "Kept saved item stack(s) aside in {} at {}: {} newly retained, {} failed"
                            + " retries, {} could not be upgraded and keep their saved data;"
                            + " item ids: {}",
                    location.dimension(),
                    pos.toShortString(),
                    result.newlySetAside(),
                    result.failedRetries(),
                    result.upgradeFailures(),
                    String.join(", ", result.setAsideIds()),
                    result.upgradeFailure());
        }
    }

    private static long sessionUpgradeCount;
    private static int sessionTargetVersion;

    private StackDataMigration() {}

    /** Starts migration accounting for a server session. */
    public static synchronized void beginSession() {
        reportedSavedItems.clear();
        sessionUpgradeCount = 0;
        sessionTargetVersion = 0;
    }

    /** Logs the completed migration count, if this server session upgraded any block data. */
    public static synchronized void endSession() {
        reportedSavedItems.clear();
        if (sessionUpgradeCount > 0) {
            SomeStacksCommon.LOGGER.info(
                    "Normalized {} saved Some Stacks block(s) for data version {}",
                    sessionUpgradeCount,
                    sessionTargetVersion);
        }
        sessionUpgradeCount = 0;
        sessionTargetVersion = 0;
    }

    /**
     * The running game's data version, which every save and client update carries.
     *
     * @return the current data version
     */
    static int currentDataVersion() {
        return SharedConstants.getCurrentVersion().getDataVersion().getVersion();
    }

    /**
     * Upgrades {@code tag} in place to the running game's data version. Returns whether anything
     * changed, so the caller can mark its block entity dirty and persist the upgraded form; a
     * versioned tag whose legacy items all fail again is unchanged.
     *
     * @param failures receives each item upgrade failure; the failed item keeps its saved data
     */
    static boolean upgrade(
            CompoundTag tag, HolderLookup.Provider registries, List<RuntimeException> failures) {
        int saved = NbtUtils.getDataVersion(tag, UNVERSIONED_DATA_VERSION);
        int current = currentDataVersion();
        boolean unversioned = !tag.contains(StackBlockEntity.TAG_DATA_VERSION, Tag.TAG_INT);
        // A current version alone does not skip the scan: an entry set aside while its item's mod
        // was missing stays in its saved form, possibly 1.20.1 item NBT, in a current-stamped tag,
        // and is upgraded here once the mod returns.
        if (!unversioned && saved >= current && !hasLegacyItems(tag)) {
            return false;
        }
        boolean changed = unversioned || saved < current;
        if (tag.get(StackBlockEntity.TAG_ITEMS) instanceof CompoundTag storage) {
            changed |=
                    upgradeItemList(
                            storage.getList(StackItemStorage.TAG_ITEMS, Tag.TAG_COMPOUND),
                            registries,
                            saved,
                            current,
                            failures);
            changed |=
                    upgradeItemList(
                            storage.getList(StackItemStorage.TAG_SET_ASIDE, Tag.TAG_COMPOUND),
                            registries,
                            saved,
                            current,
                            failures);
        }
        if (!changed) return false;
        NbtUtils.addCurrentDataVersion(tag);
        recordUpgrade(current);
        return true;
    }

    /** Removes and returns the previous release's block-entity layout rotation, if present. */
    @Nullable
    static Integer takeLegacyBlockRotation(CompoundTag tag) {
        if (!tag.contains(LEGACY_TAG_ROTATION, Tag.TAG_INT)) {
            return null;
        }
        int rotation = QuarterTurns.normalize(tag.getInt(LEGACY_TAG_ROTATION));
        tag.remove(LEGACY_TAG_ROTATION);
        return rotation;
    }

    private static synchronized void recordUpgrade(int to) {
        if (sessionUpgradeCount == 0) {
            SomeStacksCommon.LOGGER.info(
                    "Normalizing saved Some Stacks block data for data version {}", to);
        }
        sessionUpgradeCount++;
        sessionTargetVersion = to;
    }

    /** Upgrades each item entry older than {@code to}; returns whether any entry was replaced. */
    private static boolean upgradeItemList(
            ListTag list,
            HolderLookup.Provider registries,
            int from,
            int to,
            List<RuntimeException> failures) {
        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            CompoundTag itemTag = list.getCompound(i);
            int itemVersion = isLegacyItem(itemTag) ? LEGACY_ITEM_DATA_VERSION : from;
            if (itemVersion >= to) continue;
            Tag slot = itemTag.get(StackItemStorage.TAG_SLOT);
            try {
                Dynamic<Tag> fixed =
                        DataFixers.getDataFixer()
                                .update(
                                        References.ITEM_STACK,
                                        new Dynamic<>(ops, itemTag.copy()),
                                        itemVersion,
                                        to);
                CompoundTag fixedTag = (CompoundTag) fixed.getValue();
                if (slot != null) fixedTag.put(StackItemStorage.TAG_SLOT, slot.copy());
                if (ItemStack.CODEC.parse(ops, fixedTag).result().isPresent()) {
                    list.set(i, fixedTag);
                    replaced = true;
                }
            } catch (RuntimeException exception) {
                // Keep the original input so storage can retain it in SetAside for repair; the
                // block's location report names it.
                failures.add(exception);
            }
        }
        return replaced;
    }

    private static boolean hasLegacyItems(CompoundTag tag) {
        CompoundTag storage = tag.getCompound(StackBlockEntity.TAG_ITEMS);
        for (String key :
                new String[] {StackItemStorage.TAG_ITEMS, StackItemStorage.TAG_SET_ASIDE}) {
            ListTag list = storage.getList(key, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                if (isLegacyItem(list.getCompound(i))) return true;
            }
        }
        return false;
    }

    /** Whether an item entry is in the preceding release's 1.20.1 item NBT, by its count field. */
    private static boolean isLegacyItem(CompoundTag item) {
        return item.contains(LEGACY_ITEM_COUNT_FIELD, Tag.TAG_BYTE)
                && !item.contains(ITEM_COUNT_FIELD);
    }
}
