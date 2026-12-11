# Changelog

## 0.8.3 — Minecraft 1.21.11

Initial release.

### Added and fixed

- Bars dropped by breaking or collapsing a Bar Stack now spill like a broken chest's contents, as several smaller stacks spread across the block instead of one full stack at its center.
- When the server policy file cannot be read, the log names the file once and then reports that the defaults are in use; policy edits by command are logged as changes rather than reloads.
- On Fabric, automation acts as Fabric API's fake player, so claim mods that exempt machines recognize it.
- The network protocol is now 7, for the client's report of a claimed mode-cycle click; clients must run the same Some Stacks version as the server.
- On Forge and NeoForge, cycling the placement mode while holding an item no longer uses the item on the server (for example, throwing a snowball).
- Holding the Stack Modifier and aiming down through an empty column of an upper Singles or Bar Stack at a full block below now deposits into the upper block's bottom cell instead of doing nothing.
- Sneaking with an empty main hand in Toggle Permanent mode toggles a Storage pile even while the off hand holds something.
- On Forge and NeoForge, a stack gesture in a claim that blocks interaction no longer lets the server use the held item instead.
- When a `/ss deny` or `/ss gen` list edit cannot be saved to the config file, the command and the server log say so; the change stays in effect until the server stops.
- Forge and NeoForge tell protection and logging mods the correct block a stack was placed against.
