package com.github.crittscott.somestacks.gametest;

import com.github.crittscott.somestacks.CommonRegistry;
import com.github.crittscott.somestacks.ServerConfig;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StackBlock;
import com.github.crittscott.somestacks.block.StackBlockEntity;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.AABB;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Function;

import javax.annotation.Nullable;

/**
 * Scaffolding shared by every loader's GameTests: placing each stack type on the empty template
 * through {@link CommonRegistry}, seeding handlers directly, test players, and the assertion
 * helpers every test reads through. Loader-native automation access reaches the shared checks
 * through {@link GameTestCatalog.LoaderHooks#automation}.
 *
 * <p>Seeding writes to a handler rather than going through a deposit, so a test can build a state
 * the ordinary rules would not produce and check what happens next.
 */
public final class GameTestScaffold {
    /** The profile of every level's {@link #advancementPlayerFactory} player. */
    private static final GameProfile ADVANCEMENT_PLAYER_PROFILE =
            new GameProfile(
                    UUID.nameUUIDFromBytes(
                            "somestacks:gametest_advancements".getBytes(StandardCharsets.UTF_8)),
                    "[SSAdvancements]");

    /** Each level's {@link #advancementPlayerFactory} player, created on first use. */
    private static final Map<ServerLevel, ServerPlayer> ADVANCEMENT_PLAYERS = new WeakHashMap<>();

    /** The default position, relative to the test structure, where a check places its stack. */
    public static final BlockPos ORIGIN = new BlockPos(2, 1, 2);

    private GameTestScaffold() {}

    /**
     * A player factory for checks that observe advancement progress, the same on every loader.
     * Fabric's and NeoForge's fake players do not record advancement progress, so the player is an
     * ordinary unconnected {@link ServerPlayer}, one per level for the run. It is given Survival
     * abilities directly, because changing its game mode would broadcast through the connection it
     * lacks.
     *
     * @param helper the GameTest helper whose level the player belongs to
     * @return a factory that takes the main-hand stack and returns the level's advancement player,
     *     with Survival abilities and holding that stack
     */
    public static Function<ItemStack, ServerPlayer> advancementPlayerFactory(
            GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        return mainHand -> {
            ServerPlayer player =
                    ADVANCEMENT_PLAYERS.computeIfAbsent(
                            level,
                            key ->
                                    new ServerPlayer(
                                            key.getServer(),
                                            key,
                                            ADVANCEMENT_PLAYER_PROFILE,
                                            ClientInformation.createDefault()) {
                                        @Override
                                        public void displayClientMessage(
                                                Component message, boolean actionBar) {
                                            // The player has no connection to send a message on.
                                        }
                                    });
            GameType.SURVIVAL.updatePlayerAbilities(player.getAbilities());
            player.setItemInHand(InteractionHand.MAIN_HAND, mainHand);
            return player;
        };
    }

    /**
     * A stack block's inventory as a hopper or pipe reaches it through the loader: Forge's and
     * NeoForge's item capability or Fabric's Transfer API storage. Each loader's {@link
     * GameTestCatalog.LoaderHooks#automation} supplies one, so a shared scenario drives the same
     * automation surface on every loader. Insertion returns what was left over, and neither call
     * changes the stack it is given.
     */
    public interface Automation {
        /**
         * Takes up to {@code amount} items out of one slot, as a hopper pulling from it does.
         *
         * @param slot the slot to extract from
         * @param amount the most items to take
         * @param simulate true to report what would come out without changing the inventory
         * @return the items taken, or an empty stack when the slot gave none
         */
        ItemStack extract(int slot, int amount, boolean simulate);

        /**
         * Offers {@code stack} to one slot, as a hopper pushing into it does.
         *
         * @param slot the slot to insert into
         * @param stack the stack to insert; it is not changed
         * @param simulate true to report what would be left over without changing the inventory
         * @return what the slot did not take, or an empty stack when it took everything
         */
        ItemStack insert(int slot, ItemStack stack, boolean simulate);

        /**
         * Commits {@code stack} into the whole inventory as the loader's own hopper inserts, and
         * returns what was not taken. By default it is offered slot by slot from slot 0 upward, as
         * a Forge or NeoForge hopper fills the first slot with room; a loader whose hopper inserts
         * into the whole storage at once overrides this.
         *
         * @param stack the stack to insert; it is not changed
         * @return what was not taken, or an empty stack when every item went in
         */
        default ItemStack insertStacked(ItemStack stack) {
            ItemStack remaining = stack.copy();
            for (int slot = 0; slot < slots() && !remaining.isEmpty(); slot++) {
                remaining = insert(slot, remaining, false);
            }
            return remaining;
        }

        /**
         * The number of slots automation sees.
         *
         * @return the slot count
         */
        int slots();

        /**
         * What one slot holds, as automation reads it.
         *
         * @param slot the slot to read
         * @return the slot's contents, or an empty stack when it holds nothing
         */
        ItemStack stackAt(int slot);
    }

    /**
     * Places an empty Storage Stack.
     *
     * @param helper the GameTest helper running this check
     * @param relative the position, relative to the test structure, to place it at
     * @return the placed block's entity
     */
    public static StorageStackBE placeStorage(GameTestHelper helper, BlockPos relative) {
        return place(helper, relative, CommonRegistry.storageStackBlock(), StorageStackBE.class);
    }

    /**
     * Places an empty Singles Stack.
     *
     * @param helper the GameTest helper running this check
     * @param relative the position, relative to the test structure, to place it at
     * @return the placed block's entity
     */
    public static SinglesStackBE placeSingles(GameTestHelper helper, BlockPos relative) {
        return place(helper, relative, CommonRegistry.singlesStackBlock(), SinglesStackBE.class);
    }

    /**
     * Places an empty Bar Stack.
     *
     * @param helper the GameTest helper running this check
     * @param relative the position, relative to the test structure, to place it at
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
     * @param entity the placed stack block entity, holding contents, whose state is changed and
     *     then restored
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
        // A state-only change keeps the very live block entity instance at the position.
        @SuppressWarnings("ReferenceEquality")
        boolean keptEntity = level.getBlockEntity(pos) == entity;
        check(keptEntity, "State update replaced the block entity");
        checkEquals(
                contents,
                entity.saveWithoutMetadata(level.registryAccess()),
                "State update changed saved contents");
        level.setBlock(pos, original, Block.UPDATE_ALL);
        // Restoring the state keeps the very live block entity instance at the position.
        @SuppressWarnings("ReferenceEquality")
        boolean restoredEntity = level.getBlockEntity(pos) == entity;
        check(restoredEntity, "Restoring state replaced the block entity");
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
     * Places {@code block} in its default state and returns its block entity, failing the test if
     * the placement is refused or leaves a block entity of another class.
     *
     * @param <T> the expected block entity class
     * @param helper the GameTest helper running this check
     * @param relative the position, relative to the test structure, to place it at
     * @param block the block to place
     * @param type the class the placed block entity must have
     * @return the placed block's entity
     */
    public static <T extends BlockEntity> T place(
            GameTestHelper helper, BlockPos relative, Block block, Class<T> type) {
        ServerLevel level = helper.getLevel();
        BlockPos absolute = helper.absolutePos(relative);
        check(
                level.setBlock(absolute, block.defaultBlockState(), Block.UPDATE_ALL),
                "Could not place " + block + " at " + relative);
        BlockEntity blockEntity = level.getBlockEntity(absolute);
        if (blockEntity == null || !type.isInstance(blockEntity)) {
            throw new GameTestAssertException(
                    Component.literal(
                            "Expected "
                                    + type.getSimpleName()
                                    + " at "
                                    + relative
                                    + ", found "
                                    + blockEntity),
                    0);
        }
        return type.cast(blockEntity);
    }

    /**
     * The unrotated block-local box of cell {@code slot} of {@code type}, where a fresh block lays
     * it out.
     *
     * @param type the stack type whose layout holds the cell
     * @param slot the cell's slot index within that type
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
     * @param item the item each slot receives, as many as the block's slot limit
     */
    public static void fill(StackBlockEntity block, Item item) {
        for (int slot = 0; slot < block.getItems().getSlots(); slot++) {
            seedSlot(block.getItems(), slot, new ItemStack(item, block.slotLimit()));
        }
    }

    /**
     * The first registered item a Bar Stack currently accepts, failing the test if none is.
     *
     * @return the first valid bar item in registry order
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
     * The total number of {@code item} across every slot of {@code handler}.
     *
     * @param handler the stack block's slots
     * @param item the item to count
     * @return the summed count, or 0 when no slot holds the item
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
     * The number of non-empty slots in {@code handler}.
     *
     * @param handler the stack block's slots
     * @return how many slots hold something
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
     * @param base the settings the result starts from; they are not changed
     * @param changes the settings to replace, each mapped to its new value
     * @return a new settings value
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
     * @param changes the settings to change, each mapped to its new value
     * @param body the scenario to run under the changed policy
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
     * without passing the packet on, so each packet is kept once whichever one the sender calls:
     * Forge's {@code PacketDistributor.PLAYER} writes to the {@link Connection} directly, bypassing
     * the listener.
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
     * the server's player list. Forge and NeoForge make {@link PlayerList#getPlayers()} return an
     * unmodifiable view, and the only public way onto the list is the full login path, which needs
     * a real network channel; this finds the one modifiable {@code List} field instead.
     *
     * @param playerList the server's player list
     * @return the list {@code playerList} broadcasts to, which the caller must restore
     */
    // Reflection yields a raw list; the one that holds exactly the server's players is that
    // list of players.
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
     * @param handler the stack block's item storage
     * @param slot the slot to overwrite
     * @param stack the stack the slot holds afterward, stored as given
     */
    public static void seedSlot(StackItemStorage handler, int slot, ItemStack stack) {
        handler.setStackInSlot(slot, stack);
    }

    /**
     * An item {@code type} admits, for a scenario that needs only some valid content.
     *
     * @param type the stack type the item must suit
     * @return Stone for Storage, Stick for Singles, or the first valid bar item for Bar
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
     * @param absolutePos the stack block's absolute position
     * @param item the item to count
     * @return the number of items held, or 0 when no stack block is at the position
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
     * @param center the absolute position searched around, to two blocks beyond it
     * @param item the item to count
     * @return the total count of {@code item} in item entities there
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
     * @param bottom one absolute end of the span
     * @param top the other absolute end of the span
     * @return the item entities within two blocks of the span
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
     * @param relative the block's position relative to the test structure
     * @return the comparator signal strength, from 0 to 15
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
     * @param relative the position, relative to the test structure, the cow stands in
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
     * @param relative the position, relative to the test structure, to put outside the border
     * @param action the scenario to run while the position lies outside the border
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
     * Fails the test with {@code message} unless {@code condition} holds.
     *
     * @param condition the asserted condition
     * @param message the failure message
     */
    public static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(Component.literal(message), 0);
        }
    }

    /**
     * Fails the test unless {@code expected} equals {@code actual}; the failure message names both
     * values after {@code message}.
     *
     * @param expected the expected value, possibly null
     * @param actual the observed value, possibly null
     * @param message what was being compared
     */
    public static void checkEquals(
            @Nullable Object expected, @Nullable Object actual, String message) {
        if (!Objects.equals(expected, actual)) {
            throw new GameTestAssertException(
                    Component.literal(message + ": expected " + expected + ", found " + actual), 0);
        }
    }
}
