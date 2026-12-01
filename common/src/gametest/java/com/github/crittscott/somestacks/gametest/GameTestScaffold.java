package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.StackItemStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.annotation.Nullable;

/**
 * Scaffolding shared by both loaders' GameTests: placing each stack type on the empty template
 * through {@link CommonRegistry}, seeding handlers directly, and the assertion helpers every test
 * reads through. Loader-native automation access (Forge's {@code IItemHandler}, Fabric's Transfer
 * API storage) stays in {@code ForgeGameTestSupport} and {@code FabricGameTestSupport}.
 *
 * <p>Seeding writes to a handler rather than going through a deposit, so a test can build a state
 * the ordinary rules would not produce and check what happens next.
 */
public final class GameTestScaffold {
    public static final BlockPos ORIGIN = new BlockPos(2, 1, 2);

    private GameTestScaffold() {}

    /**
     * One loader's automation view of a stack block, reached the way a hopper or pipe reaches it:
     * Forge's {@code IItemHandler} capability or Fabric's Transfer API storage. Each call is its
     * own operation, a simulation commits nothing, and no call mutates the stack it is given. Each
     * loader supplies one implementation in its own test support class.
     */
    public interface Automation {
        /** Takes up to {@code amount} from {@code slot}, returning what was taken. */
        ItemStack extract(int slot, int amount, boolean simulate);

        /** Offers {@code stack} to {@code slot}, returning the remainder left over. */
        ItemStack insert(int slot, ItemStack stack, boolean simulate);

        /**
         * Offers {@code stack} to the whole storage as the loader's own hopper inserts, returning
         * the remainder left over.
         */
        ItemStack insertStacked(ItemStack stack, boolean simulate);

        int slotLimit(int slot);

        /** Advertised slot count, including any headroom the run offers above itself. */
        int slots();

        ItemStack stackAt(int slot);
    }

    public static StorageStackBE placeStorage(GameTestHelper helper, BlockPos relative) {
        return place(
                helper, relative, CommonRegistry.STORAGE_STACK_BLOCK.get(), StorageStackBE.class);
    }

    public static SinglesStackBE placeSingles(GameTestHelper helper, BlockPos relative) {
        return place(
                helper, relative, CommonRegistry.SINGLES_STACK_BLOCK.get(), SinglesStackBE.class);
    }

    public static BarStackBE placeBar(GameTestHelper helper, BlockPos relative) {
        return place(helper, relative, CommonRegistry.BAR_STACK_BLOCK.get(), BarStackBE.class);
    }

    public static <T extends BlockEntity> T place(
            GameTestHelper helper, BlockPos relative, Block block, Class<T> type) {
        ServerLevel level = helper.getLevel();
        BlockPos absolute = helper.absolutePos(relative);
        check(
                level.setBlock(absolute, block.defaultBlockState(), Block.UPDATE_ALL),
                "Could not place " + block + " at " + relative);
        BlockEntity blockEntity = level.getBlockEntity(absolute);
        check(
                type.isInstance(blockEntity),
                "Expected " + type.getSimpleName() + " at " + relative + ", found " + blockEntity);
        return Objects.requireNonNull(
                type.cast(blockEntity), type.getSimpleName() + " at " + relative);
    }

    // Common GameTests run on both loaders; Fabric has no ForgeRegistries, so they read
    // the vanilla registry Forge 1.20.1 deprecates.
    @SuppressWarnings("deprecation")
    public static Item firstBarItem() {
        for (Item item : BuiltInRegistries.ITEM) {
            if (BlockType.BAR_STACK.admits(new ItemStack(item), null)) {
                return item;
            }
        }
        throw new GameTestAssertException("No item is currently valid for Bar Stack tests");
    }

    public static int count(StackItemStorage handler, Item item) {
        int total = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    public static int occupied(StackItemStorage handler) {
        int total = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            if (!handler.getStackInSlot(slot).isEmpty()) {
                total++;
            }
        }
        return total;
    }

    /**
     * {@code base} with only the named settings replaced. Each value has its setting's {@link
     * ServerConfig.Setting.Kind} type ({@code Integer}, {@code Boolean}, or {@code List<String>});
     * naming settings rather than listing every record component keeps a swapped pair of same-typed
     * values from compiling into the wrong policy.
     */
    public static ServerConfig.Settings policy(
            ServerConfig.Settings base, Map<ServerConfig.Setting, ?> changes) {
        return ServerConfig.Settings.from(
                setting -> changes.containsKey(setting) ? changes.get(setting) : setting.get(base));
    }

    /**
     * Runs {@code body} with the published policy changed only by {@code changes}, then publishes
     * the previous policy again, including when {@code body} fails. The body runs synchronously on
     * the server thread, so tests sharing the batch never observe the pinned policy.
     */
    public static void withPolicy(Map<ServerConfig.Setting, ?> changes, Runnable body) {
        ServerConfig.Settings before = ServerConfig.settings();
        check(ServerConfig.publish(policy(before, changes)), "Pinned policy was refused");
        try {
            body.run();
        } finally {
            ServerConfig.publish(before);
        }
    }

    /**
     * Puts {@code stack} straight into a slot, bypassing the validity test an insertion runs.
     *
     * <p>This is how a test reaches the state an {@code ss deny mod} edit or a data pack reload
     * that changes the ingot tag leaves behind: contents a block holds and must keep handing back,
     * which that same block would refuse from a deposit today. Validity gates insertion only, so
     * the stored side of that rule has to be set up without going through insertion.
     */
    public static void seedSlot(StackItemStorage handler, int slot, ItemStack stack) {
        handler.setStackInSlot(slot, stack);
    }

    /**
     * Items of {@code item} still held by the stack block at {@code absolutePos}. A position the
     * block has removed itself from holds none, which is what a caller counting whether an
     * operation conserved its contents wants to see.
     */
    public static int heldAt(GameTestHelper helper, BlockPos absolutePos, Item item) {
        BlockEntity blockEntity = helper.getLevel().getBlockEntity(absolutePos);
        if (blockEntity instanceof StorageStackBE storage) {
            return count(storage.getItems(), item);
        }
        if (blockEntity instanceof SinglesStackBE singles) {
            return count(singles.getItems(), item);
        }
        if (blockEntity instanceof BarStackBE bars) {
            return count(bars.getItems(), item);
        }
        return 0;
    }

    /** Marks fixture contents so nearby drops from other tests or runs cannot affect assertions. */
    public static ItemStack markedStack(Item item, int count, String marker) {
        ItemStack stack = new ItemStack(item, count);
        stack.getOrCreateTag().putString("somestacks_test_run", marker);
        return stack;
    }

    /** Whether this stack belongs to the marked fixture, including after movement or dropping. */
    public static boolean hasMarker(ItemStack stack, String marker) {
        CompoundTag tag = stack.getTag();
        return tag != null && marker.equals(tag.getString("somestacks_test_run"));
    }

    /** Items of {@code item} lying on the ground around {@code center}. */
    public static int droppedNear(GameTestHelper helper, BlockPos center, Item item) {
        return helper
                .getLevel()
                .getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(2.0))
                .stream()
                .filter(entity -> entity.getItem().is(item))
                .mapToInt(entity -> entity.getItem().getCount())
                .sum();
    }

    /** Item entities around the vertical span from {@code bottom} through {@code top}. */
    public static List<ItemEntity> droppedInColumn(
            GameTestHelper helper, BlockPos bottom, BlockPos top) {
        AABB bounds =
                new AABB(
                                Math.min(bottom.getX(), top.getX()),
                                Math.min(bottom.getY(), top.getY()),
                                Math.min(bottom.getZ(), top.getZ()),
                                Math.max(bottom.getX(), top.getX()) + 1.0,
                                Math.max(bottom.getY(), top.getY()) + 1.0,
                                Math.max(bottom.getZ(), top.getZ()) + 1.0)
                        .inflate(2.0);
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, bounds);
    }

    /** The comparator output at {@code relative}, read the way a comparator against it reads. */
    // Block.getAnalogOutputSignal is the 1.20.1 override point a comparator reads; it stays
    // deprecated-for-callers in this version.
    @SuppressWarnings("deprecation")
    public static int signalAt(GameTestHelper helper, BlockPos relative) {
        BlockPos absolute = helper.absolutePos(relative);
        BlockState state = helper.getLevel().getBlockState(absolute);
        return state.getBlock().getAnalogOutputSignal(state, helper.getLevel(), absolute);
    }

    /** Places a supported comparator east of a stack, facing away from its west-side input. */
    public static BlockPos placeComparator(GameTestHelper helper, BlockPos stackRelative) {
        BlockPos pos = helper.absolutePos(stackRelative.east());
        check(
                helper.getLevel()
                        .setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL),
                "Could not place comparator support");
        check(
                helper.getLevel()
                        .setBlock(
                                pos,
                                Blocks.COMPARATOR
                                        .defaultBlockState()
                                        .setValue(
                                                HorizontalDirectionalBlock.FACING, Direction.WEST),
                                Block.UPDATE_ALL),
                "Could not place comparator");
        return pos;
    }

    /** Reads the actual comparator's published output, rather than querying its input block. */
    public static int comparatorOutput(GameTestHelper helper, BlockPos absolutePos) {
        BlockEntity blockEntity = helper.getLevel().getBlockEntity(absolutePos);
        if (!(blockEntity instanceof ComparatorBlockEntity comparator)) {
            throw new GameTestAssertException("Missing comparator at " + absolutePos);
        }
        return comparator.getOutputSignal();
    }

    public static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }

    public static void checkEquals(
            @Nullable Object expected, @Nullable Object actual, String message) {
        if (!Objects.equals(expected, actual)) {
            throw new GameTestAssertException(
                    message + ": expected " + expected + ", found " + actual);
        }
    }
}
