package com.github.crittscott.somestacks.gametest;

import static com.github.crittscott.somestacks.gametest.GameTestScaffold.ORIGIN;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.check;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeBar;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeSingles;
import static com.github.crittscott.somestacks.gametest.GameTestScaffold.placeStorage;

import com.github.crittscott.somestacks.SomeStacksCommon;
import com.github.crittscott.somestacks.block.BarStackBE;
import com.github.crittscott.somestacks.block.SinglesStackBE;
import com.github.crittscott.somestacks.block.StorageStackBE;

import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The item handler each stack type exposes on every side and with no side. */
@GameTestHolder(SomeStacksCommon.MODID)
@PrefixGameTestTemplate(false)
public final class AutomationAndPersistenceGameTests {
    private AutomationAndPersistenceGameTests() {}

    /**
     * Every face of every stack type exposes the same whole-run item handler capability.
     *
     * <p>To reproduce in-game: connect sided item automation to each face of every stack type and
     * verify every face exposes the same inventory.
     *
     * @param helper the GameTest helper running this test
     */
    @GameTest(template = NeoForgeGameTestSupport.TEMPLATE)
    public static void itemCapabilityIsAvailableFromEverySide(GameTestHelper helper) {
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
