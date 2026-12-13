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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * Generates galleries of stacks filled with given groups of items, for reviewing render settings in
 * the world. One column of stacks per group — a namespace, or a row of hand-picked items — with
 * rows running north, over a floor that follows each column with a one-block border.
 *
 * <p>A gallery spanning every loaded mod runs to tens of thousands of placements, so a request is
 * queued and drained a bounded number of placements per server tick rather than built inside the
 * command call.
 */
public final class RenderGalleryGenerator {
    /** How far the floor reaches past each stack, horizontally and diagonally. */
    private static final int FLOOR_BORDER = 1;

    /**
     * Keeps the chunk a gallery is working in loaded while its work spans ticks, so far chunks are
     * not loaded and saved again for every few placements.
     */
    private static final TicketType<ChunkPos> GALLERY_TICKET =
            TicketType.create(
                    SomeStacksCommon.MODID + "_gallery",
                    Comparator.comparingLong(ChunkPos::toLong));

    /**
     * The gallery ticket's reach in chunks. A placement at a chunk's edge updates its neighbors,
     * which reads the adjacent chunk; at radius 0 that chunk would be loaded and saved again for
     * each such read.
     */
    private static final int GALLERY_TICKET_RADIUS = 1;

    /** Empty columns between adjacent item groups. */
    private static final int MOD_SPACING = 2;

    private RenderGalleryGenerator() {}

    /**
     * What a gallery is built from. A kind decides which items belong in it, how many of them one
     * stack shows, and how that stack is filled.
     *
     * <p>Each message about a kind is a whole sentence of its own, so a translation never has to
     * fit a kind's noun into another sentence. The keys follow one scheme: {@code
     * somestacks.command.gallery.<kind>.<phase>.<subject>} for gallery progress, and a suffix
     * naming what the kind shows ({@code items} or {@code ingots}) for the messages about
     * namespaces that cannot be shown.
     */
    public enum Kind {
        /** Storage Stacks showing nine items each. */
        STORAGE("storage", "items", StorageCubeIdx.LAYER_SIZE),

        /**
         * Bar Stacks showing eight ingots each, one bar per ingot. Only items a Bar Stack accepts
         * qualify, tested by {@link BlockType#admits BlockType.BAR_STACK.admits} so that a gallery
         * shows what a player could actually deposit rather than a second opinion about it.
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
         * Gallery progress sentence for one phase ({@code building}, {@code created}, or {@code
         * created_partial}) and subject ({@code mod}, {@code mods}, or {@code list}).
         *
         * @param phase the gallery phase the message reports
         * @param subject what the gallery was built from
         * @return the translation key for this kind, phase, and subject
         */
        public String messageKey(String phase, String subject) {
            return "somestacks.command.gallery." + id + "." + phase + "." + subject;
        }

        /**
         * "No namespace of the gen mod list can be shown", taking the two skip counts.
         *
         * @return the translation key for this kind
         */
        public String genModsUnusableKey() {
            return "somestacks.command.gen_mods_unusable." + contents;
        }

        /**
         * "Skipped namespaces not loaded or with nothing to show", taking count and list.
         *
         * @return the translation key for this kind
         */
        public String skippedUnusableModsKey() {
            return "somestacks.command.skipped.mods_without_" + contents;
        }

        /**
         * "A namespace is not loaded or has nothing to show", taking the namespace.
         *
         * @return the translation key for this kind
         */
        public String unusableModKey() {
            return "somestacks.command.mod_unusable." + contents;
        }

        /**
         * Namespaces holding at least one item this kind can show.
         *
         * @return the namespaces in sorted order, unmodifiable; items disabled by id still count
         */
        public List<String> modIds() {
            return List.copyOf(index().keySet());
        }

        /**
         * Every namespace's items this kind can show, in id order, holding only namespaces left
         * with at least one. Items the server disabled by id are left out, so a gallery never hands
         * players an item barred from stacks. A command builds this once and reads both its
         * selection and its gallery's columns from it, since a Bar index is rebuilt from the ingot
         * tag on each call.
         *
         * @return a new map from namespace to its showable items, sorted by namespace
         */
        public Map<String, List<Item>> showableItems() {
            Map<String, List<Item>> showable = new TreeMap<>();
            index().forEach((modId, items) -> {
                List<Item> shown = items.stream().filter(Kind::isShown).toList();
                if (!shown.isEmpty()) showable.put(modId, shown);
            });
            return showable;
        }

        private Map<String, List<Item>> index() {
            return this == BAR ? barItemsByNamespace() : itemsByNamespace();
        }

        /** Whether the server leaves an item in galleries, which skip items disabled by id. */
        private static boolean isShown(Item item) {
            return !ServerConfig.isItemDisabled(BuiltInRegistries.ITEM.getKey(item));
        }

        private boolean fill(Level level, BlockPos pos, List<Item> batch) {
            return this == BAR
                    ? fillBarStack(level, pos, batch)
                    : fillStorageStack(level, pos, batch);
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
                                    .add(BuiltInRegistries.ITEM.get(id)));
            itemsByNamespace = map;
        }
        return itemsByNamespace;
    }

    /**
     * The items a Bar Stack accepts, grouped like {@link #itemsByNamespace()} and holding only
     * namespaces that have one. Read from the ingot tag on each call, so a data pack reload or a
     * policy change shows at once; the tag is small next to the registry.
     */
    private static Map<String, List<Item>> barItemsByNamespace() {
        Map<String, List<Item>> map = new TreeMap<>();
        BuiltInRegistries.ITEM
                .getTagOrEmpty(BarStackBE.INGOTS)
                .forEach(holder -> {
                    Item item = holder.value();
                    if (BlockType.BAR_STACK.admits(new ItemStack(item), null)) {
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

    /** Planned gallery size, known before placement begins. */
    public record Plan(int expectedStacks, int totalItems) {}

    /** Actual placement totals for a completed gallery. */
    public record Result(int totalStacks, int expectedStacks, int totalItems) {}

    /**
     * Queues a gallery for the given groups of items and returns what it will contain. Each group
     * is one column, filled a stack at a time along a row running north; a namespace gallery passes
     * one group per mod, and a gallery of hand-picked items passes a single group. The gallery is
     * built over the following ticks; {@code onComplete} runs on the server thread once the last
     * stack is placed, and not at all if the player disconnects first.
     *
     * @param player the player whose position anchors the gallery, one block east of them
     * @param kind what kind of stack the gallery builds
     * @param groups the item groups, one column each, in column order from west to east
     * @param onComplete receives the placement totals when the gallery is finished
     * @return the planned stack and item counts
     */
    public static Plan enqueue(
            ServerPlayer player, Kind kind, List<List<Item>> groups, Consumer<Result> onComplete) {
        BlockPos basePos = player.blockPosition().east();

        int totalItems = 0;
        for (List<Item> group : groups) {
            totalItems += group.size();
        }

        List<PendingStack> stacks = new ArrayList<>();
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

        jobs.add(new Job(player, kind, basePos.getY() - 1, stacks, totalItems, onComplete));
        return new Plan(stacks.size(), totalItems);
    }

    /**
     * Releases jobs and world-derived indexes at server-session boundaries. A job's chunk ticket is
     * not released here: this runs when no level exists, and tickets go with their level.
     */
    public static void clear() {
        jobs.clear();
        itemsByNamespace = null;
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
                job.releaseTicket();
                jobs.poll();
                continue;
            }

            budget = job.advance(budget);

            if (job.isDone()) {
                jobs.poll();
                job.onComplete.accept(
                        new Result(job.placedStacks, job.expectedStacks, job.totalItems));
            }
        }
    }

    /** The work of one gallery phase that falls in one chunk, in placement order. */
    private record ChunkBatch<T>(ChunkPos chunk, Deque<T> work) {}

    private record PendingStack(BlockPos pos, List<Item> batch) {}

    /**
     * Groups work by the chunk each piece falls in, keeping the order in which the chunks first
     * appear and, within a chunk, the order of the work.
     */
    private static <T> Deque<ChunkBatch<T>> byChunk(List<T> work, Function<T, BlockPos> posOf) {
        Map<Long, ChunkBatch<T>> batches = new LinkedHashMap<>();
        for (T piece : work) {
            ChunkPos chunk = new ChunkPos(posOf.apply(piece));
            batches.computeIfAbsent(
                            chunk.toLong(), key -> new ChunkBatch<>(chunk, new ArrayDeque<>()))
                    .work()
                    .add(piece);
        }
        return new ArrayDeque<>(batches.values());
    }

    /**
     * One queued gallery: its floor, then its stacks. Both phases work chunk by chunk, holding a
     * ticket on the chunk being worked, so each chunk is worked once per phase and loaded only a
     * few times per phase (as the worked chunk or a neighbor of it), however many columns cross it.
     * Both draw from the same per-tick budget, since a floor spanning every loaded mod is itself
     * larger than the gallery standing on it.
     */
    private static final class Job {
        private final ServerPlayer player;
        private final ServerLevel level;
        private final Kind kind;
        private final Deque<ChunkBatch<BlockPos>> floor;
        private final Deque<ChunkBatch<PendingStack>> stacks;
        private final int expectedStacks;
        private final int totalItems;
        private final Consumer<Result> onComplete;

        /** The chunk this job holds {@link #GALLERY_TICKET} on, or null when it holds none. */
        @Nullable private ChunkPos ticketed;

        private int placedStacks;

        private Job(
                ServerPlayer player,
                Kind kind,
                int floorY,
                List<PendingStack> stacks,
                int totalItems,
                Consumer<Result> onComplete) {
            this.player = player;
            this.level = player.serverLevel();
            this.kind = kind;
            this.expectedStacks = stacks.size();
            this.totalItems = totalItems;
            this.onComplete = onComplete;

            // The floor reaches one block past every stack, diagonals included, so each column can
            // be walked around and viewed against a uniform background; columns of different
            // depths leave a ragged outline. Rows advance north, which is decreasing Z.
            Set<BlockPos> floorPositions = new LinkedHashSet<>();
            for (PendingStack stack : stacks) {
                for (int dx = -FLOOR_BORDER; dx <= FLOOR_BORDER; dx++) {
                    for (int dz = -FLOOR_BORDER; dz <= FLOOR_BORDER; dz++) {
                        floorPositions.add(
                                new BlockPos(
                                        stack.pos().getX() + dx, floorY, stack.pos().getZ() + dz));
                    }
                }
            }
            this.floor = byChunk(List.copyOf(floorPositions), Function.identity());
            this.stacks = byChunk(stacks, PendingStack::pos);
        }

        /** Places at most {@code budget} blocks and returns the unspent remainder. */
        private int advance(int budget) {
            BlockState floorState = Blocks.SMOOTH_SANDSTONE.defaultBlockState();
            int left =
                    drain(
                            floor,
                            budget,
                            pos -> {
                                if (!level.isOutsideBuildHeight(pos)) {
                                    level.setBlock(pos, floorState, Block.UPDATE_ALL);
                                }
                            });
            if (floor.isEmpty()) {
                left =
                        drain(
                                stacks,
                                left,
                                next -> {
                                    if (kind.fill(level, next.pos(), next.batch())) {
                                        placedStacks++;
                                    }
                                });
            }
            if (isDone()) {
                releaseTicket();
            }
            return left;
        }

        /**
         * Works through {@code batches} one chunk at a time, one budget unit per piece, holding the
         * ticket on the chunk being worked.
         */
        private <T> int drain(Deque<ChunkBatch<T>> batches, int budget, Consumer<T> place) {
            int left = budget;
            while (left > 0 && !batches.isEmpty()) {
                ChunkBatch<T> batch = batches.peek();
                holdTicket(batch.chunk());
                while (left > 0 && !batch.work().isEmpty()) {
                    place.accept(batch.work().poll());
                    left--;
                }
                if (batch.work().isEmpty()) {
                    batches.poll();
                }
            }
            return left;
        }

        /** Moves this job's ticket to {@code chunk}, releasing the chunk it held before. */
        private void holdTicket(ChunkPos chunk) {
            if (chunk.equals(ticketed)) {
                return;
            }
            releaseTicket();
            level.getChunkSource()
                    .addRegionTicket(GALLERY_TICKET, chunk, GALLERY_TICKET_RADIUS, chunk);
            ticketed = chunk;
        }

        /** Releases this job's ticket, if it holds one. */
        private void releaseTicket() {
            ChunkPos held = ticketed;
            if (held != null) {
                level.getChunkSource()
                        .removeRegionTicket(GALLERY_TICKET, held, GALLERY_TICKET_RADIUS, held);
                ticketed = null;
            }
        }

        private boolean isDone() {
            return floor.isEmpty() && stacks.isEmpty();
        }
    }

    // placeStack has just set the Storage Stack block at pos, which created its block entity.
    @SuppressWarnings("NullAway")
    private static boolean fillStorageStack(Level level, BlockPos pos, List<Item> batch) {
        if (!placeStack(level, pos, CommonRegistry.STORAGE_STACK_BLOCK.get())) {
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
    // placeStack has just set the Bar Stack block at pos, which created its block entity.
    @SuppressWarnings("NullAway")
    private static boolean fillBarStack(Level level, BlockPos pos, List<Item> batch) {
        if (!placeStack(level, pos, CommonRegistry.BAR_STACK_BLOCK.get())) {
            return false;
        }
        BarStackBE bbe = (BarStackBE) level.getBlockEntity(pos);

        for (int i = 0; i < batch.size(); i++) {
            bbe.depositAt(i, new ItemStack(batch.get(i), 1));
        }
        return true;
    }

    /** Places a stack block at {@code pos}; the job reports skipped placements in one summary. */
    private static boolean placeStack(Level level, BlockPos pos, Block block) {
        return !level.isOutsideBuildHeight(pos)
                && level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
    }
}
