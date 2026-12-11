package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StackBlockEntity;
import com.github.crittscott.somestacks.block.StoragePile;
import com.github.crittscott.somestacks.block.StorageStackBE;
import com.github.crittscott.somestacks.util.BarCubeIdx;
import com.github.crittscott.somestacks.util.BlockType;
import com.github.crittscott.somestacks.util.QuarterTurns;
import com.github.crittscott.somestacks.util.SinglesCubeIdx;
import com.github.crittscott.somestacks.util.SlotAccess;
import com.github.crittscott.somestacks.util.StackItemStorage;
import com.github.crittscott.somestacks.util.StorageCubeIdx;
import com.mojang.authlib.GameProfile;

import io.netty.channel.ChannelFutureListener;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.AABB;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import javax.annotation.Nullable;

/**
 * Scaffolding shared by each loader's GameTests: placing each stack type on the empty template
 * through {@link CommonRegistry}, seeding handlers directly, and the assertion helpers every test
 * reads through. Loader-native automation access stays in {@code NeoForgeGameTestSupport} and
 * {@code FabricGameTestSupport}.
 *
 * <p>Seeding writes to a handler rather than going through a deposit, so a test can build a state
 * the ordinary rules would not produce and check what happens next.
 */
public final class GameTestScaffold {
    /** The template-relative position where a test places its first stack block. */
    public static final BlockPos ORIGIN = new BlockPos(2, 1, 2);

    private GameTestScaffold() {}

    /**
     * A stack block's inventory as a hopper or pipe reaches it through the loader: NeoForge's item
     * {@code ResourceHandler} capability or Fabric's Transfer API storage. Each loader's support
     * class supplies one, so a shared scenario drives the same automation surface on every loader.
     * Insertion returns what was left over, and neither call changes the stack it is given.
     */
    public interface Automation {
        /**
         * Takes up to {@code amount} items from {@code slot}.
         *
         * @param slot the automation slot index
         * @param amount the most items to take
         * @param simulate whether to report the result without changing the block
         * @return the items taken, or an empty stack if none could be
         */
        ItemStack extract(int slot, int amount, boolean simulate);

        /**
         * Offers {@code stack} to {@code slot}.
         *
         * @param slot the automation slot index
         * @param stack the items offered; not modified
         * @param simulate whether to report the result without changing the block
         * @return what the slot did not take, empty if it took everything
         */
        ItemStack insert(int slot, ItemStack stack, boolean simulate);

        /**
         * Commits {@code stack} into the whole inventory as the loader's own hopper inserts, and
         * returns what was not taken. By default it is offered slot by slot from slot 0 upward, as
         * a NeoForge hopper fills the first slot with room; a loader whose hopper inserts into the
         * whole storage at once overrides this.
         *
         * @param stack the items to insert; not modified
         * @return what no slot took, empty if everything was inserted
         */
        default ItemStack insertStacked(ItemStack stack) {
            ItemStack remaining = stack.copy();
            for (int slot = 0; slot < slots() && !remaining.isEmpty(); slot++) {
                remaining = insert(slot, remaining, false);
            }
            return remaining;
        }

        /** {@return the number of slots this automation view exposes} */
        int slots();

        /**
         * Reads the stack in {@code slot} as automation sees it.
         *
         * @param slot the automation slot index
         * @return the stack in that slot, empty if the slot holds nothing
         */
        ItemStack stackAt(int slot);
    }

    /**
     * Places a Storage Stack block at {@code relative} and returns its block entity.
     *
     * @param helper the GameTest helper running this check
     * @param relative the template-relative position to place at
     * @return the placed block's entity
     */
    public static StorageStackBE placeStorage(GameTestHelper helper, BlockPos relative) {
        return place(helper, relative, CommonRegistry.storageStackBlock(), StorageStackBE.class);
    }

    /**
     * The pile {@code storage} belongs to, which a placed server-side fixture block resolves.
     *
     * @param storage a placed server-side Storage Stack block entity
     * @return its pile; the check fails if it has none
     */
    public static StoragePile pileOf(StorageStackBE storage) {
        return Objects.requireNonNull(
                storage.pile(), "Storage fixture at " + storage.getBlockPos() + " has no pile");
    }

    /**
     * Places a Singles Stack block at {@code relative} and returns its block entity.
     *
     * @param helper the GameTest helper running this check
     * @param relative the template-relative position to place at
     * @return the placed block's entity
     */
    public static SinglesStackBE placeSingles(GameTestHelper helper, BlockPos relative) {
        return place(helper, relative, CommonRegistry.singlesStackBlock(), SinglesStackBE.class);
    }

    /**
     * Places a Bar Stack block at {@code relative} and returns its block entity.
     *
     * @param helper the GameTest helper running this check
     * @param relative the template-relative position to place at
     * @return the placed block's entity
     */
    public static BarStackBE placeBar(GameTestHelper helper, BlockPos relative) {
        return place(helper, relative, CommonRegistry.barStackBlock(), BarStackBE.class);
    }

    /**
     * Sets a placed rotating stack's block facing to a layout rotation, as a test's starting state.
     *
     * @param entity a placed stack block entity whose type rotates
     * @param rotation the layout rotation in the grid's counterclockwise quarter turns, taken
     *     modulo four
     */
    public static void setLayoutRotation(StackBlockEntity entity, int rotation) {
        Level level = Objects.requireNonNull(entity.getLevel(), "Stack is not placed");
        BlockPos pos = entity.getBlockPos();
        level.setBlock(
                pos,
                level.getBlockState(pos)
                        .setValue(StackBlock.HORIZONTAL_FACING, QuarterTurns.toDirection(rotation)),
                Block.UPDATE_ALL);
    }

    /**
     * State-only changes preserve the entity and contents without drops. To reproduce in-game:
     * rotate a filled Storage/Singles block, waterlog it, or change its stored light source; no
     * contents should fall out and supported Bars above it must remain in place.
     *
     * @param helper the GameTest helper running this check
     * @param entity a placed, filled stack block entity whose state is toggled and restored
     */
    public static void checkStateUpdatesPreserveContents(
            GameTestHelper helper, StackBlockEntity entity) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = entity.getBlockPos();
        BlockState original = level.getBlockState(pos);
        CompoundTag contents = entity.saveWithoutMetadata(level.registryAccess());
        int dropsBefore =
                droppedInColumn(helper, pos, pos).stream()
                        .mapToInt(drop -> drop.getItem().getCount())
                        .sum();
        BlockState changed =
                original.setValue(
                                StackBlock.WATERLOGGED, !original.getValue(StackBlock.WATERLOGGED))
                        .setValue(
                                StackBlock.LIGHT_LEVEL,
                                (original.getValue(StackBlock.LIGHT_LEVEL) + 1) % 16);
        if (changed.hasProperty(StackBlock.HORIZONTAL_FACING)) {
            changed = changed.cycle(StackBlock.HORIZONTAL_FACING);
        }
        level.setBlock(pos, changed, Block.UPDATE_ALL);
        // The same live block entity must remain; an equal replacement would not.
        @SuppressWarnings("ReferenceEquality")
        boolean keptOnUpdate = level.getBlockEntity(pos) == entity;
        check(keptOnUpdate, "State update replaced the block entity");
        checkEquals(
                contents,
                entity.saveWithoutMetadata(level.registryAccess()),
                "State update changed saved contents");
        level.setBlock(pos, original, Block.UPDATE_ALL);
        // The same live block entity must remain; an equal replacement would not.
        @SuppressWarnings("ReferenceEquality")
        boolean keptOnRestore = level.getBlockEntity(pos) == entity;
        check(keptOnRestore, "Restoring state replaced the block entity");
        checkEquals(
                contents,
                entity.saveWithoutMetadata(level.registryAccess()),
                "Restoring state changed saved contents");
        checkEquals(
                dropsBefore,
                droppedInColumn(helper, pos, pos).stream()
                        .mapToInt(drop -> drop.getItem().getCount())
                        .sum(),
                "State update dropped items");
    }

    /**
     * Places the default state of {@code block} at {@code relative} and returns its block entity,
     * failing the check if placement fails or the entity is not a {@code type}.
     *
     * @param <T> the expected block entity class
     * @param helper the GameTest helper running this check
     * @param relative the template-relative position to place at
     * @param block the block to place
     * @param type the block entity class the placed block must have
     * @return the placed block's entity
     */
    // Class.cast returns its argument, which the isInstance check above has shown is non-null.
    @SuppressWarnings("NullAway")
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
        return type.cast(blockEntity);
    }

    /**
     * The unrotated block-local box of cell {@code slot} of {@code type}, where a fresh block lays
     * it out.
     *
     * @param type the stack block type whose layout to use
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
     * @param item the item to fill it with, at the block's slot limit per slot
     */
    public static void fill(StackBlockEntity block, Item item) {
        for (int slot = 0; slot < block.getItems().getSlots(); slot++) {
            seedSlot(block.getItems(), slot, new ItemStack(item, block.slotLimit()));
        }
    }

    /**
     * The first registered item that is currently valid for a Bar Stack, failing the check if none
     * is.
     *
     * @return a valid Bar item
     */
    public static Item firstBarItem() {
        for (Item item : BuiltInRegistries.ITEM) {
            if (BlockType.BAR_STACK.admits(new ItemStack(item))) {
                return item;
            }
        }
        throw new GameTestAssertException(
                Component.literal("No item is currently valid for Bar Stack tests"), 0);
    }

    /**
     * Counts the items of {@code item} across every slot of {@code handler}.
     *
     * @param handler the slots to count
     * @param item the item to count
     * @return the total count, zero if no slot holds it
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
     * Counts the non-empty slots of {@code handler}.
     *
     * @param handler the slots to count
     * @return the number of slots holding anything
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
     * @param base the policy to start from
     * @param changes the settings to replace, each mapped to its new value
     * @return a new policy with those settings replaced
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
     * @param changes the settings to replace, each mapped to its new value
     * @param body the work to run under the changed policy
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
     * A player outside the level whose connection keeps every packet the server sends it in {@code
     * sent} instead of sending it, so a check can add the player to the server's player list and
     * observe what a connected client would receive. Both the listener and the connection record
     * without passing the packet on, so each packet is kept once whichever one the sender calls: a
     * loader's packet distributor may write to the {@link Connection} directly, bypassing the
     * listener.
     *
     * <p>The connection has no network channel, so the player may stay on the player list only
     * within one synchronous step: a periodic broadcast that inspects the channel, such as
     * NeoForge's time synchronization, fails on it.
     *
     * @param level the level the player belongs to
     * @param sent receives each packet sent to the player, in order
     * @return the new player, not yet on the server's player list
     */
    public static ServerPlayer recordingPlayer(ServerLevel level, List<Packet<?>> sent) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "[SSListener]");
        ServerPlayer player =
                new ServerPlayer(
                        level.getServer(), level, profile, ClientInformation.createDefault());
        player.connection =
                new ServerGamePacketListenerImpl(
                        level.getServer(),
                        new Connection(PacketFlow.SERVERBOUND) {
                            @Override
                            public void setListenerForServerboundHandshake(
                                    PacketListener listener) {}

                            @Override
                            public void send(Packet<?> packet) {
                                sent.add(packet);
                            }

                            @Override
                            public void send(
                                    Packet<?> packet, @Nullable ChannelFutureListener listener) {
                                sent.add(packet);
                            }

                            @Override
                            public void send(
                                    Packet<?> packet,
                                    @Nullable ChannelFutureListener listener,
                                    boolean flush) {
                                sent.add(packet);
                            }
                        },
                        player,
                        CommonListenerCookie.createInitial(profile, false)) {
                    @Override
                    public void send(Packet<?> packet) {
                        sent.add(packet);
                    }

                    @Override
                    public void send(Packet<?> packet, @Nullable ChannelFutureListener listener) {
                        sent.add(packet);
                    }
                };
        return player;
    }

    /**
     * The mutable list behind {@code playerList}, so a check can put a {@link #recordingPlayer} on
     * the server's player list. NeoForge makes {@link PlayerList#getPlayers()} return an
     * unmodifiable view, and the only public way onto the list is the full login path, which needs
     * a real network channel; this finds the one modifiable {@code List} field instead.
     *
     * @param playerList the server's player list
     * @return the list {@code playerList} broadcasts to, which the caller must restore
     */
    @SuppressWarnings("unchecked")
    public static List<ServerPlayer> playerListBacking(PlayerList playerList) {
        List<ServerPlayer> view = playerList.getPlayers();
        for (Field field : PlayerList.class.getDeclaredFields()) {
            if (field.getType() != List.class || Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            try {
                field.setAccessible(true);
                if (field.get(playerList) instanceof ArrayList<?> list
                        && list.size() == view.size()
                        && list.containsAll(view)) {
                    return (List<ServerPlayer>) list;
                }
            } catch (IllegalAccessException e) {
                throw new GameTestAssertException(
                        Component.literal("Cannot read the player list: " + e), 0);
            }
        }
        throw new GameTestAssertException(
                Component.literal("No modifiable list backs the server's player list"), 0);
    }

    /**
     * Puts {@code stack} straight into a slot, bypassing the validity test an insertion runs.
     *
     * <p>This is how a test reaches the state an {@code ss deny mod} edit or a data pack reload
     * leaves behind: contents a block holds and must keep handing back, which that same block would
     * refuse from a deposit today. Validity gates insertion only, so the stored side of that rule
     * has to be set up without going through insertion.
     *
     * @param handler the block's item storage
     * @param slot the slot index to write
     * @param stack the stack to store there, replacing what the slot held
     */
    public static void seedSlot(StackItemStorage handler, int slot, ItemStack stack) {
        handler.setStackInSlot(slot, stack);
    }

    /**
     * An item {@code type} admits, for a scenario that needs only some valid content.
     *
     * @param type the stack block type the item must suit
     * @return an item that type accepts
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
     * @param absolutePos the world position to read
     * @param item the item to count
     * @return the count held there, zero if no stack block is there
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
     * @param center the world position to search around, within two blocks
     * @param item the item to count
     * @return the total count of matching dropped items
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
     * @param bottom one world-position corner of the span
     * @param top the opposite world-position corner of the span
     * @return the item entities within two blocks of the span, possibly empty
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
     * The comparator output at {@code relative}, read the way a comparator against it reads. Stack
     * signals do not depend on the side a comparator reads from, so one side stands for all.
     *
     * @param helper the GameTest helper running this check
     * @param relative the template-relative position to read
     * @return the analog signal strength, 0 to 15
     */
    public static int signalAt(GameTestHelper helper, BlockPos relative) {
        BlockPos absolute = helper.absolutePos(relative);
        BlockState state = helper.getLevel().getBlockState(absolute);
        return state.getAnalogOutputSignal(helper.getLevel(), absolute, Direction.NORTH);
    }

    /**
     * Puts a living placement-blocking entity across the center of {@code relative}.
     *
     * @param helper the GameTest helper running this check
     * @param relative the template-relative position to obstruct
     */
    public static void putCowIn(GameTestHelper helper, BlockPos relative) {
        ServerLevel level = helper.getLevel();
        BlockPos target = helper.absolutePos(relative);
        Cow cow =
                Objects.requireNonNull(
                        EntityType.COW.create(level, EntitySpawnReason.COMMAND),
                        "Could not create obstruction cow");
        check(cow.blocksBuilding, "Cow does not block building");
        cow.snapTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0.0F, 0.0F);
        check(level.addFreshEntity(cow), "Could not add obstruction cow");
    }

    /**
     * Runs {@code action} while {@code relative} lies outside the world border, then restores it.
     *
     * @param helper the GameTest helper running this check
     * @param relative the template-relative position to put outside the border
     * @param action the work to run while it is outside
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
     * @param condition the condition that must be true
     * @param message the failure message
     */
    public static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(Component.literal(message), 0);
        }
    }

    /**
     * Fails the GameTest unless {@code expected} and {@code actual} are equal, reporting both.
     *
     * @param expected the expected value, possibly null
     * @param actual the observed value, possibly null
     * @param message the failure message, followed by both values
     */
    public static void checkEquals(
            @Nullable Object expected, @Nullable Object actual, String message) {
        if (!Objects.equals(expected, actual)) {
            throw new GameTestAssertException(
                    Component.literal(message + ": expected " + expected + ", found " + actual), 0);
        }
    }
}
