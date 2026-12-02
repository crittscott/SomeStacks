package com.github.crittscott.somestacks.client.interaction;

/**
 * One loader-neutral player gesture. {@link InteractionRuleRegistry} walks an ordered list and runs
 * the first rule that matches, so a rule states only its own conditions and relies on its position
 * in that list to settle overlaps with broader rules behind it.
 *
 * <p>Rules run on the client, which owns gesture recognition. They only decide whether to consume
 * the local click. For a block rule the vanilla block-use packet carries the action and the server
 * decides whether the gesture is allowed; the air rule's mode change reaches the server in the
 * gesture-state sync.
 */
public interface InteractionRule {
    /**
     * Whether this rule claims the gesture. Called on each rule in turn until one returns true, so
     * it reads state and changes none.
     *
     * @param ctx the click being classified
     * @return true when this rule claims the gesture
     */
    boolean matches(InteractionContext ctx);

    /**
     * Acts on the claimed gesture, normally by calling {@link InteractionContext#cancelEvent()} to
     * stop duplicate local block or item use. A matched rule ends the walk whether or not it
     * cancels.
     *
     * @param ctx the click this rule claimed
     */
    void execute(InteractionContext ctx);
}
