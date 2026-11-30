# Some Stacks conventions

- `SomeStacksCommon` starts with `MODID`, then `LOGGER`; other constants follow the shared ordering rules.
- Keep `/ss` as the only command root, with the client/server routing it needs.
- SomeStacks uses `javax.annotation.Nullable` for supported absent values. The mod's build supplies JSR 305 where the platform's shared annotation dependency is JSpecify.
