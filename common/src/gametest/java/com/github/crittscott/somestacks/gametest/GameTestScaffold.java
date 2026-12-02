package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.SlotAccess;
import com.github.crittscott.somestacks.util.StackItemStorage;
import com.github.crittscott.somestacks.util.StorageCubeIdx;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.annotation.Nullable;

/**
 * Scaffolding shared by each loader's GameTests: placing each stack type on the empty template
 * through {@link CommonRegistry}, seeding handlers directly, and the assertion helpers every test
 * reads through. Loader-native automation access stays in Forge's and NeoForge's {@code
 * GameTestSupport} and Fabric's {@code FabricGameTestSupport}.
 *
 * <p>Seeding writes to a handler rather than going through a deposit, so a test can build a state
 * the ordinary rules would not produce and check what happens next.
 */
public final class GameTestScaffold {
    /** The position, relative to the test structure, where a check places its first stack block. */
    public static final BlockPos ORIGIN = new BlockPos(2, 1, 2);

    private GameTestScaffold() {}

    /**
     * A stack block's inventory as a hopper or pipe reaches it through the loader: Forge's and
     * NeoForge's {@code IItemHandler} capability or Fabric's Transfer API storage. Each loader's
     * support class supplies one, so a shared scenario drives the same automation surface on every
     * loader. Insertion returns what was left over, and neither call changes the stack it is given.
     */
    public interface Automation {
        /**
         * Takes items out of {@code slot} as automation would.
         *
         * @param slot the automation slot to take from
         * @param amount the most items to take
         * @param simulate whether to only report what would be taken, changing nothing
         * @return the items taken, or that would be taken; empty when none
         */
        ItemStack extract(int slot, int amount, boolean simulate);

        /**
         * Puts {@code stack} into {@code slot} as automation would.
         *
         * @param slot the automation slot to insert into
         * @param stack what to insert; it is not changed
         * @param simulate whether to only report what would be left over, changing nothing
         * @return what was not inserted, empty when all of it fit
         */
        ItemStack insert(int slot, ItemStack stack, boolean simulate);

        /**
         * Commits {@code stack} slot by slot from slot 0 upward, as a hopper filling the first slot
         * with room does, and returns what no slot took.
         *
         * @param stack what to insert; it is copied, not changed
         * @return what no slot took, empty when all of it went in
         */
        default ItemStack insertWalking(ItemStack stack) {
            ItemStack remaining = stack.copy();
            for (int slot = 0; slot < slots() && !remaining.isEmpty(); slot++) {
                remaining = insert(slot, remaining, false);
            }
            return remaining;
        }

        /**
         * The number of slots this automation view exposes.
         *
         * @return the slot count
         */
        int slots();

        /**
         * The stack automation sees in {@code slot}.
         *
         * @param slot the automation slot to read
         * @return the stack in that slot, empty when the slot is empty
         */
        ItemStack stackAt(int slot);
    }

    /**
     * Places a fresh Storage Stack block and returns its block entity.
     *
     * @param helper the GameTest helper whose level gets the block
     * @param relative the position relative to the test structure
     * @return the new block's block entity
     */
    public static StorageStackBE placeStorage(GameTestHelper helper, BlockPos relative) {
        return place(helper, relative, CommonRegistry.storageStackBlock(), StorageStackBE.class);
    }

    /**
     * Places a fresh Singles Stack block and returns its block entity.
     *
     * @param helper the GameTest helper whose level gets the block
     * @param relative the position relative to the test structure
     * @return the new block's block entity
     */
    public static SinglesStackBE placeSingles(GameTestHelper helper, BlockPos relative) {
        return place(helper, relative, CommonRegistry.singlesStackBlock(), SinglesStackBE.class);
    }

    /**
     * Places a fresh Bar Stack block and returns its block entity.
     *
     * @param helper the GameTest helper whose level gets the block
     * @param relative the position relative to the test structure
     * @return the new block's block entity
     */
    public static BarStackBE placeBar(GameTestHelper helper, BlockPos relative) {
        return place(helper, relative, CommonRegistry.barStackBlock(), BarStackBE.class);
    }

    /**
     * Places {@code block} in its default state and returns its block entity, failing the check
     * when the block could not be placed or its block entity is not a {@code type}.
     *
     * @param <T> the expected block entity class
     * @param helper the GameTest helper whose level gets the block
     * @param relative the position relative to the test structure
     * @param block the block to place
     * @param type the block entity class the placed block must have
     * @return the placed block's block entity
     */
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

    /**
     * The unrotated block-local box of cell {@code slot} of {@code type}, where a fresh block lays
     * it out.
     *
     * @param type the stack type whose cell layout to read
     * @param slot the cell index within that layout
     * @return the cell's box in block-local coordinates
     */
    public static AABB cellBox(BlockType type, int slot) {
        return switch (type) {
            case STORAGE_STACK -> StorageCubeIdx.GRID.localBox(slot, 0);
            case SINGLES_STACK -> SinglesCubeIdx.GRID.localBox(slot, 0);
            case BAR_STACK -> BarCubeIdx.localBox(slot);
        };
    }

    /**
     * Puts a full stack of {@code item} in every slot of {@code block}, bypassing admission.
     *
     * @param block the stack block entity to fill
     * @param item the item to fill every slot with, at the block's slot limit
     */
    public static void fill(StackBlockEntity block, Item item) {
        for (int slot = 0; slot < block.getItems().getSlots(); slot++) {
            seedSlot(block.getItems(), slot, new ItemStack(item, block.slotLimit()));
        }
    }

    /**
     * The first registered item a Bar Stack currently accepts, failing the check when none is.
     *
     * @return the first item in registry order that is a valid Bar item
     */
    public static Item firstBarItem() {
        for (Item item : BuiltInRegistries.ITEM) {
            if (BarStackBE.isValidBarItem(new ItemStack(item))) {
                return item;
            }
        }
        throw new GameTestAssertException("No item is currently valid for Bar Stack tests");
    }

    /**
     * Counts the items of {@code item} across every slot of {@code handler}.
     *
     * @param handler the slots to count
     * @param item the item to count
     * @return the total count, 0 when none
     */
    public static int count(SlotAccess handler, Item item) {
        int total = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /**
     * Counts the slots of {@code handler} that hold anything.
     *
     * @param handler the slots to count
     * @return the number of non-empty slots
     */
    public static int occupied(SlotAccess handler) {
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
     *
     * @param base the policy every unnamed setting is taken from
     * @param changes the settings to replace, each mapped to its new value
     * @return a new policy; {@code base} is not changed
     */
    public static ServerConfig.Settings policy(
            ServerConfig.Settings base, Map<ServerConfig.Setting, ?> changes) {
        return ServerConfig.Settings.from(
                setting -> changes.containsKey(setting) ? changes.get(setting) : setting.get(base));
    }

    /**
     * Runs {@code body} with the applied policy changed only by {@code changes}, then applies the
     * previous policy again, including when {@code body} fails. The body runs synchronously on the
     * server thread, so tests sharing the batch never observe the pinned policy.
     *
     * @param changes the settings to replace in the current policy, each mapped to its new value
     * @param body the check to run while the changed policy is applied
     */
    public static void withPolicy(Map<ServerConfig.Setting, ?> changes, Runnable body) {
        ServerConfig.Settings before = ServerConfig.settings();
        ServerConfig.apply(policy(before, changes));
        try {
            body.run();
        } finally {
            ServerConfig.apply(before);
        }
    }

    /**
     * Puts {@code stack} straight into a slot, bypassing the validity test an insertion runs.
     *
     * <p>This is how a test reaches the state an {@code ss deny mod} edit or a data pack reload
     * leaves behind: contents a block holds and must keep handing back, which that same block would
     * refuse from a deposit today. Validity gates insertion only, so the stored side of that rule
     * has to be set up without going through insertion. {@link
     * com.github.crittscott.somestacks.block.StorageStackBE#setSlotIfChanged} takes the same route
     * for the same reason.
     *
     * @param handler the block's item storage to write to
     * @param slot the slot to overwrite
     * @param stack the stack to store there, replacing whatever the slot held
     */
    public static void seedSlot(StackItemStorage handler, int slot, ItemStack stack) {
        handler.setStackInSlot(slot, stack);
    }

    /**
     * An item {@code type} admits, for a scenario that needs only some valid content.
     *
     * @param type the stack type to find content for
     * @return stone for Storage, a stick for Singles, and the first valid Bar item for Bar
     */
    public static Item sampleItem(BlockType type) {
        return switch (type) {
            case STORAGE_STACK -> Items.STONE;
            case SINGLES_STACK -> Items.STICK;
            case BAR_STACK -> firstBarItem();
        };
    }

    /**
     * Items of {@code item} still held by the stack block at {@code absolutePos}. A position the
     * block has removed itself from holds none, which is what a caller counting whether an
     * operation conserved its contents wants to see.
     *
     * @param helper the GameTest helper running this check
     * @param absolutePos the block position in absolute world coordinates
     * @param item the item to count
     * @return the total count of {@code item} in the block, 0 when no stack block is there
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

    /**
     * Items of {@code item} lying on the ground around {@code center}.
     *
     * @param helper the GameTest helper running this check
     * @param center the absolute position searched around, within two blocks of its block
     * @param item the item to count
     * @return the total count of {@code item} in item entities found
     */
    public static int droppedNear(GameTestHelper helper, BlockPos center, Item item) {
        return helper
                .getLevel()
                .getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(2.0))
                .stream()
                .filter(entity -> entity.getItem().is(item))
                .mapToInt(entity -> entity.getItem().getCount())
                .sum();
    }

    /**
     * Item entities around the vertical span from {@code bottom} through {@code top}.
     *
     * @param helper the GameTest helper running this check
     * @param bottom one end of the column, in absolute coordinates
     * @param top the other end of the column, in absolute coordinates
     * @return every item entity within two blocks of the column's blocks
     */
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

    /**
     * The comparator output at {@code relative}, read the way a comparator against it reads.
     *
     * @param helper the GameTest helper running this check
     * @param relative the block position relative to the test structure
     * @return the analog output signal, 0 to 15
     */
    public static int signalAt(GameTestHelper helper, BlockPos relative) {
        BlockPos absolute = helper.absolutePos(relative);
        BlockState state = helper.getLevel().getBlockState(absolute);
        return state.getAnalogOutputSignal(helper.getLevel(), absolute);
    }

    /**
     * Puts a living placement-blocking entity across the center of {@code relative}.
     *
     * @param helper the GameTest helper running this check
     * @param relative the block position relative to the test structure
     */
    public static void putCowIn(GameTestHelper helper, BlockPos relative) {
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(relative);
        Cow cow =
                Objects.requireNonNull(
                        EntityType.COW.create(level, EntitySpawnReason.COMMAND),
                        "Could not create obstruction cow");
        check(cow.blocksBuilding, "Cow does not block building");
        cow.moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0.0F, 0.0F);
        check(level.addFreshEntity(cow), "Could not add obstruction cow");
    }

    /**
     * Runs {@code action} while {@code relative} lies outside the world border, then restores it.
     *
     * @param helper the GameTest helper running this check
     * @param relative the block position relative to the test structure to leave outside the border
     * @param action the check to run while the position is outside the border
     */
    public static void outsideWorldBorder(
            GameTestHelper helper, BlockPos relative, Runnable action) {
        WorldBorder border = helper.getLevel().getWorldBorder();
        BlockPos target = helper.absolutePos(relative);
        double centerX = border.getCenterX();
        double centerZ = border.getCenterZ();
        double size = border.getSize();
        try {
            border.setCenter(target.getX() + 1000.0, target.getZ());
            border.setSize(16.0);
            check(
                    !border.isWithinBounds(target),
                    "Test setup left the position inside the world border");
            action.run();
        } finally {
            border.setCenter(centerX, centerZ);
            border.setSize(size);
        }
    }

    /**
     * Fails the GameTest with {@code message} unless {@code condition} holds.
     *
     * @param condition what must be true
     * @param message the failure message
     */
    public static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }

    /**
     * Fails the GameTest unless {@code expected} equals {@code actual}, reporting both values.
     *
     * @param expected the value the check requires, possibly null
     * @param actual the value observed, possibly null
     * @param message what was compared, prefixed to the failure message
     */
    public static void checkEquals(
            @Nullable Object expected, @Nullable Object actual, String message) {
        if (!Objects.equals(expected, actual)) {
            throw new GameTestAssertException(
                    message + ": expected " + expected + ", found " + actual);
        }
    }
}
