package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;

import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Objects;

import javax.annotation.Nullable;

/** Fabric's own automation GameTest: the Transfer API storage each stack type exposes. */
public final class AutomationGameTests {
    private AutomationGameTests() {}

    /**
     * Every face of every stack type, and the sideless query, finds a whole-run Transfer API
     * storage.
     *
     * <p>To reproduce in-game: point hoppers into the top and each side face of every stack type,
     * and place a hopper below each to pull from its bottom face; every hopper moves items.
     *
     * @param helper the GameTest helper running this check
     */
    public static void itemAutomationIsAvailableFromEverySide(GameTestHelper helper) {
        StorageStackBE storage = placeStorage(helper, ORIGIN);
        SinglesStackBE singles = placeSingles(helper, ORIGIN.east(3));
        BarStackBE bar = placeBar(helper, ORIGIN.east(6));

        for (Direction side : Direction.values()) {
            check(sidedStorage(storage, side) != null, "Storage storage missing on " + side);
            check(sidedStorage(singles, side) != null, "Singles storage missing on " + side);
            check(sidedStorage(bar, side) != null, "Bar storage missing on " + side);
        }
        check(sidedStorage(storage, null) != null, "Storage storage missing on null side");
        check(sidedStorage(singles, null) != null, "Singles storage missing on null side");
        check(sidedStorage(bar, null) != null, "Bar storage missing on null side");
        helper.succeed();
    }

    @Nullable
    private static Storage<ItemVariant> sidedStorage(
            BlockEntity blockEntity, @Nullable Direction side) {
        ServerLevel level =
                (ServerLevel)
                        Objects.requireNonNull(
                                blockEntity.getLevel(), "Placed block entity has no level");
        // ItemStorage.SIDED declares its Direction context nullable; null is the sideless query.
        @SuppressWarnings("NullAway")
        Storage<ItemVariant> found =
                ItemStorage.SIDED.find(
                        level,
                        blockEntity.getBlockPos(),
                        blockEntity.getBlockState(),
                        blockEntity,
                        side);
        return found;
    }
}
