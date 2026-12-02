package com.github.crittscott.somestacks.client.interaction;

import com.github.crittscott.somestacks.client.ClientGestures;

/**
 * Modifier plus a right-click at open air cycles the placement mode. Disabled stack types are
 * skipped as the cycle passes them. The click is taken only when the hand holds an item, since an
 * empty-hand click at air has nothing to spend.
 */
public final class ModeCycleRule implements InteractionRule {
    /** Creates the rule for {@link InteractionRuleRegistry}'s rule lists. */
    public ModeCycleRule() {}

    @Override
    public boolean matches(InteractionContext ctx) {
        return ctx.isMainHand() && ctx.isModifierDown() && !ctx.isHittingBlock();
    }

    @Override
    public void execute(InteractionContext ctx) {
        ClientGestures.cycleMode();
        ClientGestures.syncState(true);
        ClientGestures.displayModeMessage(ctx.getPlayer());
        if (ctx.hasItemInHand()) {
            ctx.cancelEvent();
        }
    }
}
