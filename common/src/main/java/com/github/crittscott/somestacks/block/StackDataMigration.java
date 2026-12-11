package com.github.crittscott.somestacks.block;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.util.StackItemStorage;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;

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
 * <p>Every save carries a {@code DataVersion}. The preceding release, Some Stacks 0.8.3 for
 * Minecraft 26.1, writes the current field layout and block states, so only its saved items need
 * upgrading. A tag without a {@code DataVersion} is read as current; any entry that then fails to
 * decode is set aside by the inventory loader rather than discarded.
 */
public final class StackDataMigration {
    // Read raw values so malformed inventory entries and wire field types remain observable.
    private static final Codec<Tag> RAW_TAG =
            Codec.PASSTHROUGH.xmap(
                    dynamic -> dynamic.convert(NbtOps.INSTANCE).getValue(),
                    tag -> new Dynamic<>(NbtOps.INSTANCE, tag));
    private static final String ITEM_COUNT_FIELD = "count";
    private static final String[] PERSISTED_FIELDS = {
        StackBlockEntity.TAG_DATA_VERSION,
        StackBlockEntity.TAG_ITEMS,
        StorageStackBE.TAG_PERMANENT,
        SinglesStackBE.TAG_CUBE_ROTATIONS,
        StackItemStorage.TAG_SET_ASIDE
    };

    /** Copies only stack-owned fields at the value-I/O boundary, without typed-list filtering. */
    static CompoundTag readTag(ValueInput input) {
        CompoundTag tag = new CompoundTag();
        for (String field : PERSISTED_FIELDS) {
            input.read(field, RAW_TAG).ifPresent(value -> tag.put(field, value.copy()));
        }
        return tag;
    }

    /**
     * Splits the preceding release's over-cap Storage entries before normal inventory loading.
     * Occupied slots keep priority. Overflow uses free local slots, then the existing SetAside
     * envelope with its original slot for retry; no world edits or item admission are involved.
     */
    static boolean normalizeStorageInventory(
            CompoundTag inventory, HolderLookup.Provider registries) {
        ListTag original = inventory.getListOrEmpty(StackItemStorage.TAG_ITEMS);
        ListTag retries = inventory.getListOrEmpty(StackItemStorage.TAG_SET_ASIDE);
        boolean overCap = false;
        for (ListTag list : List.of(original, retries)) {
            for (Tag entry : list) {
                if (entry instanceof CompoundTag item
                        && item.getInt(ITEM_COUNT_FIELD).orElse(1)
                                > StackItemStorage.STORAGE_SLOT_LIMIT) {
                    overCap = true;
                    break;
                }
            }
        }
        if (!overCap) return false;
        boolean[] occupied = new boolean[StorageStackBE.SLOTS];
        for (Tag entry : original) {
            if (entry instanceof CompoundTag item
                    && item.get(StackItemStorage.TAG_SLOT) instanceof IntTag slot
                    && slot.intValue() >= 0
                    && slot.intValue() < occupied.length) occupied[slot.intValue()] = true;
        }
        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
        ListTag items = new ListTag();
        ListTag retained = new ListTag();
        List<Tag> extraItems = new ArrayList<>();
        boolean changed = false;
        for (int source = 0; source < 2; source++) {
            for (Tag entry : source == 0 ? original : retries) {
                ListTag destination = source == 0 ? items : retained;
                if (!(entry instanceof CompoundTag item)
                        || !(item.get(StackItemStorage.TAG_SLOT) instanceof IntTag slotTag)
                        || slotTag.intValue() < 0
                        || slotTag.intValue() >= occupied.length) {
                    destination.add(entry.copy());
                    continue;
                }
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
                int slot = slotTag.intValue();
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
     * @param newlySetAside how many ordinary inventory entries could not be placed and were set
     *     aside by this load
     * @param failedRetries how many previously set-aside entries still could not be placed
     * @param setAsideIds the distinct item IDs of every entry set aside after this load, in saved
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

    private record SavedItemLocation(Identifier dimension, BlockPos pos) {}

    private static final Set<SavedItemLocation> reportedSavedItems = new HashSet<>();

    /**
     * Retained raw entries belong to disk recovery and never enter the client inventory decoder.
     */
    public static final class SavedItems {
        private final ListTag retained = new ListTag();

        /** Creates an empty holder; each {@link StackItemStorage} owns one. */
        public SavedItems() {}

        /**
         * Writes a copy of the retained entries under the set-aside key when there are any.
         *
         * @param tag the saved inventory tag being written, modified in place
         */
        public void saveTo(CompoundTag tag) {
            if (!retained.isEmpty()) tag.put(StackItemStorage.TAG_SET_ASIDE, retained.copy());
        }

        /**
         * Whether no entry is retained.
         *
         * @return true when nothing is set aside
         */
        public boolean isEmpty() {
            return retained.isEmpty();
        }

        /** Discards every retained entry, as when a client snapshot replaces the contents. */
        public void clear() {
            retained.clear();
        }

        /**
         * Replaces {@code slots} and the retained entries from a saved inventory: ordinary entries
         * are placed first, then set-aside entries are retried, and every entry that is malformed,
         * out of range, unparsable, or aimed at an occupied slot is retained.
         *
         * @param ops the registry-aware ops used to decode item stacks
         * @param tag the saved inventory tag, already in the running game's format
         * @param slots the live slot array, cleared and refilled in place
         * @param <T> the ops' value type
         * @return the counts of entries newly set aside and of retries that failed again, and the
         *     item IDs of everything now set aside
         */
        public <T> LoadResult load(DynamicOps<T> ops, CompoundTag tag, ItemStack[] slots) {
            Arrays.fill(slots, ItemStack.EMPTY);
            retained.clear();
            read(ops, tag.getListOrEmpty(StackItemStorage.TAG_ITEMS), slots);
            int newlySetAside = retained.size();
            read(ops, tag.getListOrEmpty(StackItemStorage.TAG_SET_ASIDE), slots);
            Set<String> ids = new LinkedHashSet<>();
            for (Tag entry : retained) {
                ids.add(
                        entry instanceof CompoundTag itemTag
                                ? itemTag.getString("id").orElse(NO_ITEM_ID)
                                : NO_ITEM_ID);
            }
            return new LoadResult(
                    newlySetAside, retained.size() - newlySetAside, List.copyOf(ids), 0, null);
        }

        private <T> void read(DynamicOps<T> ops, ListTag entries, ItemStack[] slots) {
            for (Tag entry : entries) {
                if (!(entry instanceof CompoundTag itemTag)
                        || !(itemTag.get(StackItemStorage.TAG_SLOT) instanceof IntTag slotTag)) {
                    retained.add(entry.copy());
                    continue;
                }
                int slot = slotTag.intValue();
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
        CompoundTag inventory =
                tag.getCompound(StackBlockEntity.TAG_ITEMS).orElseGet(CompoundTag::new);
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
     * @param level the server level holding the block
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
                new SavedItemLocation(level.dimension().identifier(), pos.immutable());
        boolean firstReport = reportedSavedItems.add(location);
        if (result.newlySetAside() > 0 || firstReport) {
            String message =
                    "Kept saved item stack(s) aside in {} at {}: {} newly retained, {} failed"
                            + " retries, {} could not be upgraded and keep their saved data;"
                            + " item ids: {}";
            List<Object> arguments =
                    new ArrayList<>(
                            List.of(
                                    location.dimension(),
                                    pos.toShortString(),
                                    result.newlySetAside(),
                                    result.failedRetries(),
                                    result.upgradeFailures(),
                                    String.join(", ", result.setAsideIds())));
            // A trailing exception after the placeholders' arguments is logged with its trace.
            RuntimeException failure = result.upgradeFailure();
            if (failure != null) arguments.add(failure);
            SomeStacksCommon.LOGGER.warn(message, arguments.toArray());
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
                    "Upgraded {} Some Stacks block(s) to data version {}",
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
        return SharedConstants.getCurrentVersion().dataVersion().version();
    }

    /**
     * Upgrades {@code tag} in place to the running game's data version. Returns whether anything
     * changed, so the caller can mark its block entity dirty and persist the upgraded form.
     *
     * @param failures receives each item upgrade failure; the failed item keeps its saved data
     */
    static boolean upgrade(
            CompoundTag tag, HolderLookup.Provider registries, List<RuntimeException> failures) {
        int current = currentDataVersion();
        int saved = NbtUtils.getDataVersion(tag, current);
        if (saved >= current) {
            return false;
        }
        if (tag.get(StackBlockEntity.TAG_ITEMS) instanceof CompoundTag storage) {
            upgradeItemList(
                    storage.getListOrEmpty(StackItemStorage.TAG_ITEMS),
                    registries,
                    saved,
                    current,
                    failures);
            upgradeItemList(
                    storage.getListOrEmpty(StackItemStorage.TAG_SET_ASIDE),
                    registries,
                    saved,
                    current,
                    failures);
        }
        NbtUtils.addCurrentDataVersion(tag);
        recordUpgrade(saved, current);
        return true;
    }

    private static synchronized void recordUpgrade(int from, int to) {
        if (sessionUpgradeCount == 0) {
            SomeStacksCommon.LOGGER.info(
                    "Upgrading Some Stacks block data from data version {} to {}", from, to);
        }
        sessionUpgradeCount++;
        sessionTargetVersion = to;
    }

    /** Upgrades each item entry from {@code from} to {@code to} in place. */
    private static void upgradeItemList(
            ListTag list,
            HolderLookup.Provider registries,
            int from,
            int to,
            List<RuntimeException> failures) {
        RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, registries);
        for (int i = 0; i < list.size(); i++) {
            if (!(list.get(i) instanceof CompoundTag itemTag)) continue;
            Tag slot = itemTag.get(StackItemStorage.TAG_SLOT);
            try {
                Dynamic<Tag> fixed =
                        DataFixers.getDataFixer()
                                .update(
                                        References.ITEM_STACK,
                                        new Dynamic<>(ops, itemTag.copy()),
                                        from,
                                        to);
                CompoundTag fixedTag = (CompoundTag) fixed.getValue();
                if (slot != null) fixedTag.put(StackItemStorage.TAG_SLOT, slot.copy());
                list.set(i, fixedTag);
            } catch (RuntimeException exception) {
                // Keep the original input so storage can retain it in SetAside for repair; the
                // block's location report names it.
                failures.add(exception);
            }
        }
    }
}
