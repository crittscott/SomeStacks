package com.github.crittscott.somestacks.command;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.StorageCubeIdx;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import javax.annotation.Nullable;

/**
 * Generates galleries of stacks filled with given groups of items, for reviewing render settings in
 * the world. One column of stacks per group — a namespace, or a row of hand-picked items — with
 * rows running north, over a uniform floor.
 *
 * <p>A gallery spanning every loaded mod runs to tens of thousands of placements, so a request is
 * queued and drained a bounded number of placements per server tick rather than built inside the
 * command call.
 */
public final class RenderGalleryGenerator {
    /** Empty columns between adjacent item groups. */
    private static final int MOD_SPACING = 2;

    private RenderGalleryGenerator() {}

    /**
     * What a gallery is built from. A kind decides which items belong in it, how many of them one
     * stack shows, and how that stack is filled.
     */
    public enum Kind {
        /** Storage Stacks showing nine items each. */
        STORAGE("storage", "items", StorageCubeIdx.LAYER_SIZE),

        /**
         * Bar Stacks showing eight ingots each, one bar per ingot. Only items a Bar Stack accepts
         * qualify, tested by the block entity itself so that a gallery shows what a player could
         * actually deposit rather than a second opinion about it.
         */
        BAR("bar", "ingots", BarCubeIdx.LAYER_SIZE);

        private final String id;
        private final String contents;
        private final int itemsPerStack;

        Kind(String id, String contents, int itemsPerStack) {
            this.id = id;
            this.contents = contents;
            this.itemsPerStack = itemsPerStack;
        }

        /**
         * "No namespace of the gen mod list can be shown", taking the two skip counts.
         *
         * @return the translation key of that message for this kind
         */
        public String genModsUnusableKey() {
            return "somestacks.command.gen_mods_unusable." + contents;
        }

        /**
         * Items one stack of this kind shows.
         *
         * @return how many items fill one stack
         */
        public int itemsPerStack() {
            return itemsPerStack;
        }

        /**
         * Gallery progress sentence for one phase and subject ({@code mod}, {@code mods}, or {@code
         * list}).
         *
         * @param phase the gallery phase segment of the key
         * @param subject what the gallery was built from: one mod, several mods, or an item list
         * @return the translation key of that sentence for this kind
         */
        public String messageKey(Phase phase, String subject) {
            return "somestacks.command.gallery." + id + "." + phase.id + "." + subject;
        }

        /**
         * "Skipped namespaces not loaded or with nothing to show", taking count and list.
         *
         * @return the translation key of that message for this kind
         */
        public String skippedUnusableModsKey() {
            return "somestacks.command.skipped.mods_without_" + contents;
        }

        /**
         * "A namespace is not loaded or has nothing to show", taking the namespace.
         *
         * @return the translation key of that message for this kind
         */
        public String unusableModKey() {
            return "somestacks.command.mod_unusable." + contents;
        }

        /**
         * Namespaces holding at least one item this kind can show.
         *
         * @return those namespaces in id order, as an unmodifiable list
         */
        public List<String> modIds() {
            return List.copyOf(index().keySet());
        }

        /**
         * Every namespace's items this kind can show, in id order, holding only namespaces left
         * with at least one. Items the server disabled by id are left out, so a gallery never hands
         * players an item barred from stacks. A command builds this once and reads both its
         * selection and its gallery's columns from it, since each call rechecks every item against
         * the server's lists and, for Bar, regroups the reloadable ingot tag.
         *
         * @return a new map from namespace to its showable items, sorted by namespace
         */
        public Map<String, List<Item>> showableItems() {
            Map<String, List<Item>> showable = new TreeMap<>();
            index().forEach((modId, items) -> {
                List<Item> shown =
                        items.stream()
                                .filter(item ->
                                        !ServerConfig.isItemDisabled(
                                                BuiltInRegistries.ITEM.getKey(item)))
                                .toList();
                if (!shown.isEmpty()) showable.put(modId, shown);
            });
            return showable;
        }

        private Map<String, List<Item>> index() {
            return this == BAR ? barItemsByNamespace() : itemsByNamespace();
        }

        /** Rows this kind's items occupy, one stack per row running north. */
        private int rowsFor(int itemCount) {
            return (itemCount + itemsPerStack - 1) / itemsPerStack;
        }

        private boolean fill(Level level, BlockPos pos, List<Item> batch) {
            return this == BAR
                    ? fillBarStack(level, pos, batch)
                    : fillStorageStack(level, pos, batch);
        }
    }

    /** The stage of a gallery a progress message reports. */
    public enum Phase {
        /** The gallery is queued and about to be built. */
        BUILDING("building"),

        /** Every planned stack was placed. */
        CREATED("created"),

        /** The gallery finished with some placements failed. */
        CREATED_PARTIAL("created_partial");

        private final String id;

        Phase(String id) {
            this.id = id;
        }
    }

    /**
     * Item registry contents grouped by namespace. The registry is frozen before any command or
     * suggestion request can arrive, so one pass serves every later query; without this cache,
     * every suggestion keystroke rescans the full registry on the server thread.
     */
    @Nullable private static Map<String, List<Item>> itemsByNamespace;

    /**
     * Queued galleries. Server thread only: appended by the command, drained by the tick handler.
     */
    private static final Deque<Job> jobs = new ArrayDeque<>();

    /**
     * Every item grouped by namespace, with namespaces and each namespace's items in id order, so a
     * gallery reads alphabetically and an item's place in it can be guessed from its name.
     */
    private static Map<String, List<Item>> itemsByNamespace() {
        if (itemsByNamespace == null) {
            Map<String, List<Item>> map = new TreeMap<>();
            BuiltInRegistries.ITEM.keySet().stream()
                    .sorted()
                    .forEach(id ->
                            map.computeIfAbsent(id.getNamespace(), ns -> new ArrayList<>())
                                    .add(BuiltInRegistries.ITEM.getValue(id)));
            itemsByNamespace = map;
        }
        return itemsByNamespace;
    }

    /**
     * Items a Bar Stack accepts, grouped by namespace with namespaces and items in id order,
     * holding only namespaces that have one. Candidates are the members of {@link
     * BarStackBE#INGOTS}, each passed through the Bar Stack's own validity test. The tag follows
     * reloadable data, so the index is grouped afresh on each call rather than cached.
     */
    private static Map<String, List<Item>> barItemsByNamespace() {
        Map<String, List<Item>> map = new TreeMap<>();
        BuiltInRegistries.ITEM
                .getTagOrEmpty(BarStackBE.INGOTS)
                .forEach(holder -> {
                    Item item = holder.value();
                    if (BlockType.BAR_STACK.admits(new ItemStack(item))) {
                        map.computeIfAbsent(
                                        BuiltInRegistries.ITEM.getKey(item).getNamespace(),
                                        ns -> new ArrayList<>())
                                .add(item);
                    }
                });
        map.values()
                .forEach(items -> items.sort(Comparator.comparing(BuiltInRegistries.ITEM::getKey)));
        return map;
    }

    /**
     * Planned gallery size, known before placement begins.
     *
     * @param expectedStacks the number of stacks the gallery will try to place
     * @param totalItems the number of items across all of those stacks
     */
    public record Plan(int expectedStacks, int totalItems) {}

    /**
     * Actual placement totals for a completed gallery.
     *
     * @param totalStacks the number of stacks actually placed; fewer than {@code expectedStacks}
     *     when a position was outside the build height or the block could not be set
     * @param expectedStacks the number of stacks the gallery planned to place
     * @param totalItems the number of items the plan held across all of its stacks
     */
    public record Result(int totalStacks, int expectedStacks, int totalItems) {}

    /**
     * Queues a gallery for the given groups of items and returns what it will contain. Each group
     * is one column, filled a stack at a time along a row running north; a namespace gallery passes
     * one group per mod, and a gallery of hand-picked items passes a single group. The gallery is
     * built over the following ticks; {@code onComplete} runs on the server thread once the last
     * stack is placed, and not at all if the player disconnects first.
     *
     * @param player the player the gallery is built beside, starting one block east of them, in
     *     their level
     * @param kind what kind of stacks the gallery is built from
     * @param groups the item groups, one column each, in west-to-east order
     * @param onComplete receives the placement totals once the gallery is finished
     * @return the planned stack and item counts
     */
    public static Plan enqueue(
            ServerPlayer player, Kind kind, List<List<Item>> groups, Consumer<Result> onComplete) {
        Level level = player.level();
        BlockPos basePos = player.blockPosition().east();

        int maxRows = 0;
        int totalItems = 0;
        for (List<Item> group : groups) {
            maxRows = Math.max(maxRows, kind.rowsFor(group.size()));
            totalItems += group.size();
        }

        Deque<PendingStack> stacks = new ArrayDeque<>();
        int groupIndex = 0;
        for (List<Item> group : groups) {
            BlockPos currentPos = basePos.offset(groupIndex * MOD_SPACING, 0, 0);
            for (int i = 0; i < group.size(); i += kind.itemsPerStack) {
                stacks.add(
                        new PendingStack(
                                currentPos,
                                group.subList(i, Math.min(i + kind.itemsPerStack, group.size()))));
                currentPos = currentPos.north();
            }
            groupIndex++;
        }

        jobs.add(
                new Job(
                        player,
                        level,
                        kind,
                        basePos,
                        groups.size(),
                        maxRows,
                        stacks,
                        totalItems,
                        onComplete));
        return new Plan(stacks.size(), totalItems);
    }

    /** Drains the queued galleries, bounded by {@code render_gallery.placements_per_tick}. */
    public static void onServerTick() {
        if (jobs.isEmpty()) {
            return;
        }

        int budget = ServerConfig.settings().renderGalleryPlacementsPerTick();
        while (budget > 0 && !jobs.isEmpty()) {
            Job job = jobs.peek();

            if (job.player.hasDisconnected()) {
                jobs.poll();
                continue;
            }

            budget = job.advance(budget);

            if (job.isDone()) {
                jobs.poll();
                int skipped = job.expectedStacks - job.placedStacks;
                if (skipped > 0) {
                    SomeStacksCommon.LOGGER.warn(
                            "Gallery for {} skipped {} of {} stack placement(s)",
                            job.player.getScoreboardName(),
                            skipped,
                            job.expectedStacks);
                }
                job.onComplete.accept(
                        new Result(job.placedStacks, job.expectedStacks, job.totalItems));
            }
        }
    }

    /**
     * Drops every queued gallery when its server stops, so an unfinished job does not keep the
     * stopped server's player and level reachable.
     */
    public static void onServerStopped() {
        jobs.clear();
    }

    private record PendingStack(BlockPos pos, List<Item> batch) {}

    /**
     * One queued gallery: a floor laid out by a cursor over its extent, then the stacks. Both draw
     * from the same per-tick budget, since a floor spanning every loaded mod is itself far larger
     * than the gallery standing on it.
     */
    private static final class Job {
        private final ServerPlayer player;
        private final Level level;
        private final Kind kind;
        private final Deque<PendingStack> stacks;
        private final int expectedStacks;
        private final int totalItems;
        private final Consumer<Result> onComplete;

        private final int floorMinX;
        private final int floorMaxX;
        private final int floorMinZ;
        private final int floorMaxZ;
        private final int floorY;
        private int floorX;
        private int floorZ;

        private int placedStacks;

        private Job(
                ServerPlayer player,
                Level level,
                Kind kind,
                BlockPos basePos,
                int groupCount,
                int maxRows,
                Deque<PendingStack> stacks,
                int totalItems,
                Consumer<Result> onComplete) {
            this.player = player;
            this.level = level;
            this.kind = kind;
            this.stacks = stacks;
            this.expectedStacks = stacks.size();
            this.totalItems = totalItems;
            this.onComplete = onComplete;

            // The floor extends one block past the stacks on every side, so the whole gallery can
            // be walked around and viewed against a uniform background. Rows advance north, which
            // is decreasing Z.
            this.floorMinX = basePos.getX() - 1;
            this.floorMaxX = basePos.getX() + (groupCount - 1) * MOD_SPACING + 1;
            this.floorMinZ = basePos.getZ() - maxRows;
            this.floorMaxZ = basePos.getZ() + 1;
            this.floorY = basePos.getY() - 1;
            this.floorX = floorMinX;
            this.floorZ = floorMinZ;
        }

        /** Places at most {@code budget} blocks and returns the unspent remainder. */
        private int advance(int budget) {
            BlockState floor = Blocks.SMOOTH_SANDSTONE.defaultBlockState();

            while (budget > 0 && floorX <= floorMaxX) {
                BlockPos pos = new BlockPos(floorX, floorY, floorZ);
                level.setBlock(pos, floor, Block.UPDATE_ALL);
                budget--;

                if (++floorZ > floorMaxZ) {
                    floorZ = floorMinZ;
                    floorX++;
                }
            }

            while (budget > 0 && !stacks.isEmpty()) {
                PendingStack next = stacks.poll();
                if (kind.fill(level, next.pos(), next.batch())) {
                    placedStacks++;
                }
                budget--;
            }

            return budget;
        }

        private boolean isDone() {
            return floorX > floorMaxX && stacks.isEmpty();
        }
    }

    // setBlock has just set the Storage Stack block at pos, which created its block entity.
    @SuppressWarnings("NullAway")
    private static boolean fillStorageStack(Level level, BlockPos pos, List<Item> batch) {
        if (!level.setBlock(
                pos, CommonRegistry.storageStackBlock().defaultBlockState(), Block.UPDATE_ALL)) {
            return false;
        }
        StorageStackBE sbe = (StorageStackBE) level.getBlockEntity(pos);

        for (Item item : batch) {
            sbe.deposit(new ItemStack(item, 1), null);
        }
        return true;
    }

    /**
     * A Bar Stack showing one bar per item. Slot index is layer-major and a batch runs to at most
     * one layer's worth, so the bars land in the bottom layer, which the world beneath the block
     * grounds outright.
     */
    // setBlock has just set the Bar Stack block at pos, which created its block entity.
    @SuppressWarnings("NullAway")
    private static boolean fillBarStack(Level level, BlockPos pos, List<Item> batch) {
        if (!level.setBlock(
                pos, CommonRegistry.barStackBlock().defaultBlockState(), Block.UPDATE_ALL)) {
            return false;
        }
        BarStackBE bbe = (BarStackBE) level.getBlockEntity(pos);

        for (int i = 0; i < batch.size(); i++) {
            bbe.depositAt(i, new ItemStack(batch.get(i), 1));
        }
        return true;
    }
}
