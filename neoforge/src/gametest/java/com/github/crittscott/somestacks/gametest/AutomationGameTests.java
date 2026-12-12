package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;

import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;

import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;

/** NeoForge's own automation GameTest: the item-resource capability each stack type exposes. */
public final class AutomationGameTests {
    private AutomationGameTests() {}

    /**
     * Every face of every stack type, and the sideless query, finds a whole-run item handler
     * capability.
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
            check(
                    NeoForgeGameTestSupport.capabilityPresent(storage, side),
                    "Storage capability missing on " + side);
            check(
                    NeoForgeGameTestSupport.capabilityPresent(singles, side),
                    "Singles capability missing on " + side);
            check(
                    NeoForgeGameTestSupport.capabilityPresent(bar, side),
                    "Bar capability missing on " + side);
        }
        check(
                NeoForgeGameTestSupport.capabilityPresent(storage, null),
                "Storage capability missing on null side");
        check(
                NeoForgeGameTestSupport.capabilityPresent(singles, null),
                "Singles capability missing on null side");
        check(
                NeoForgeGameTestSupport.capabilityPresent(bar, null),
                "Bar capability missing on null side");
        helper.succeed();
    }
}
