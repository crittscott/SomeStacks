# Some Stacks review decisions

## Commands and player experience

- There is one command root: /ss. Keep the client/server routing needed to support it, including the client-side `/ss item` and `/ss write`. Do not propose a second root to simplify the code.
- Code complexity may support a simpler player interface.
- The current click handling is accepted as it is. A right-click on a stack that matches no gesture is consumed rather than passed to the held item; do not propose returning `PASS` or otherwise changing which clicks the mod claims. Refactors of the gesture code must keep every click's current outcome on both client and server.
- Rotating a Singles block may leave items unsupported across the seam with its neighbors. Floating items are accepted, as they are after a block is broken; do not propose refusing the rotation or settling the affected columns.

## Tests

- No test of the measured-render-cache invalidation at load time (resource-pack change, mod-version change, cache format bump) is wanted; do not propose a client-restart harness or a test-only reset for it.
- A test fixture that would need production fields widened (for example moving `ItemRenderOverrides.Sandbox` into test source in the same package) is not wanted; test helpers work through existing production entry points.
- `ItemRenderOverrides.Sandbox` stays in production source as the accepted way the client checks run the override layers, `/ss item` and `/ss write` against a scratch directory; do not propose replacing it with a backup-and-restore of the player's real `config/somestacks` files or deleting it to make `userFile` and `generatedDir` final.
