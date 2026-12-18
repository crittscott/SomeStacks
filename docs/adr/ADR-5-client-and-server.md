# ADR-5: Client and server

## 1. The question

The mod runs in two places: in each player's game and on the server. This decision says what they tell each other, how they find out that they don't fit together, and how the code of the two sides is kept apart.

It must satisfy PRD NW-1, NW-2, CF-6 and CT-4, the principles DS-9, AR-10, AR-11, AR-13, AR-15 and AR-19, and ADR-4 §7, which needs one message sent ahead of clicks.

## 2. Decision in brief

1. **Only four things cross** between the player's game and the server: what is in each stack block, a small part of the server's settings, what the player is about to click (ADR-4), and the protocol version.
2. **The contents of a block travel in Minecraft's own block data message**, in a short form made for drawing. It leaves out how many items a stack holds, and, from 1.21.1, data that no picture shows, such as what is inside a shulker box.
3. **One protocol version for all Minecraft versions and loaders**, a single whole number.
4. **The server compares it, and tells the player which version of the mod to install.** The player's game checks only that the server has the mod. Forge 1.20.1 is the exception: there the loader's own screen does this well enough.
5. **Each message is written once**, in the core.
6. **Shared code reaches client code in one place only**, through an interface that the client registers when it starts.

**Example: a hopper adds one cobblestone to a stack of 12.** The contents change, the comparator may change, and the block is saved. But the picture doesn't change, so nothing is sent to any player. When the hopper starts a new stack in the next slot, the block's new look is sent once, at the end of the tick.

### Glossary

Earlier ADRs' terms keep their meaning.

- **Message** — one piece of data sent between the player's game and the server. Loaders call a mod's own message a *payload*.
- **Protocol version** — a number that says which messages the mod sends and what they contain. Two copies of the mod understand each other only if it is the same. It is not the mod's version: most new versions of the mod keep the same protocol.
- **Look** — what a player can see of a block's contents: for each slot, which item it holds, with the data that can change its appearance, and how far it is turned.
- **Plain item** — an item without any extra data: no name, enchantment, color or pattern of its own.
- **Channel** — the name under which a loader sends one kind of message. While connecting, the two sides tell each other their channel names.
- **Registry comparison** — the loader's check that the player's game knows every block and item that the server has.
- **Configuration phase** — from 1.21.1, the part of connecting in which the two sides compare what they have. It comes before the play phase, in which the player is in the world.
- **Proxy** — a program between players and several servers, which can move a player from one server to another.
- **Login query** — in 1.20.1, a question that the server asks the player's game while it connects.
- **Update message, chunk message** — Minecraft's two ways to send a block's extra data: alone, after a change, or together with the piece of the world it is in.
- **Network thread** — the part of the program that reads messages as they arrive, beside the game itself.

## 3. Evidence

| Fact | What it requires |
| --- | --- |
| Minecraft sends a block entity's data with each chunk and after a change, at most once per tick, to the players who can see it (PF-28, PF-29, PF-186, PF-187). | No message of our own for contents. |
| Over a size limit, the player is disconnected. A chunk that is too large does it again at every join nearby. All blocks of a chunk share the limit of about 2 MB after compression and 8 MB before (PF-186). | The form is short. |
| 0.8.x sends every visible slot with the item's whole data, from 1.21.1 without container contents and book pages. It has no size limit, and works with hundreds of other mods (`StackItemStorage.saveClientUpdate`). | Do not limit the size of a look. |
| The block entity has a world, with the right registries, when the data is written and when the client reads it (PF-203). | An item's message form can be used. |
| The client loads the data on the game thread (PF-187). Up to 1.21.4 it ignores empty data (PF-30). | Empty contents must not be sent as empty data. |
| One class and one method for writing and reading serve all loaders from 1.21.1. In 1.20.1 a plain pair of `write` and `read` methods on `FriendlyByteBuf` works on both loaders, and the later versions accept it (PF-184). | Write each message once. |
| Messages are read on the network thread. From 1.21.1 they are also written there, from the object that was sent (PF-185). | Messages hold only data that never changes. |
| An error while reading disconnects (PF-185). | A wrong message from a client ends only that client's connection. |
| Forge from 1.21.1 refuses with "Connection closed - mismatched mod channel list" and names no mod, version or side. NeoForge names the mod, but may call it missing when it is only older, shows only the protocol number, and from 1.21.1 to 1.21.11 exchanges the two sides' numbers. Forge 1.20.1 shows both versions of the mod (PF-179, PF-180). | NW-1 needs the mod's own check, except on Forge 1.20.1. |
| On every loader except Forge 1.20.1, the server can learn before the registry comparison whether the client has a channel of a given name, and can disconnect with its own text (PF-183, PF-199, PF-200). | Put the number in a channel's name. The server judges. |
| Only NeoForge and Fabric from 1.21.1 tell the client before play that the server lacks the mod; a vanilla server tells a Forge client nothing (PF-183, PF-200, PF-205). | The client checks this when it joins. |
| No loader notices that a block has different properties on the two sides. The client then shows other blocks, or is disconnected (PF-202). | Such a change raises the protocol version. |
| A text can carry an English version for a player whose game doesn't have the mod's translations (PF-182). | Every refusal sent by the server does. |
| Item tags may arrive before or after a mod's first message (PF-188). | Nothing on the client may depend on that order. |

## 4. What crosses

| Content | Direction | Carried by | When |
| --- | --- | --- | --- |
| the look of a stack block | to the client | Minecraft's update and chunk messages | the block's look has changed; the chunk is sent |
| `SharedPolicy`: which of the three types are enabled (CF-6), and the list `gen_mods` for `/ss write list` (CO-6) | to the client | a message of the mod | the player joins; a value changes |
| `ClickState` (ADR-4 §7) | to the server | a message of the mod | before a block click, if changed |
| the protocol version | both | a channel's name, or the loader's check on Forge 1.20.1 | while connecting |

Everything else uses what Minecraft already sends: block states (rotation, light, water), sounds, the texts above the hotbar, command trees and tags.
- No decision on the client depends on a tag. Whether an item is admitted to a Bar stack is the server's decision (AR-10). Whether drawing a bar needs one is ADR-7's question.
- **`gen_mods`** is sent because `/ss write list` runs in the player's game and needs it (CO-6).
- **Every text the server sends carries its English version,** made from the mod's own English file, read once at the start, by one routine in package `platform`. A player whose mod is a little older than the server's then sees a sentence and not an internal name.
- The client-local commands and files stay on the client. No message can start them (CO-16).

## 5. The look of a block

A block's look travels in Minecraft's own messages, in a short form.

- **Do not send the saved form.** It is long, it changes whenever a count changes, and it carries everything that is inside a shulker box or a book, which nobody can see.
- **Do not add a message of the mod's own for contents,** even to send only the slot that changed. Minecraft sends chunks without asking the mod, so the chunk message would still need the whole contents, and two routes would have to agree.

### The form

`Look` is one array of bytes under one name in the block entity's update data. It holds a form number, whether the pile is permanent (for the outline of an empty block, BR-7), and the slots.
- **Each different item is written once**, with a count of one, as three parts: its number in Minecraft's list of items, the length of its data, and its data in Minecraft's own message form. After it comes the list of slots it is in. An item without data takes a few bytes.
- **Left out:** from 1.21.1, the data named `container`, `writable_book_content` and `written_book_content`. In 1.20.1, nothing. Bundles and loaded crossbows keep their contents, because their pictures can depend on them. The item data shim holds this list.
- For Singles, each slot also has the item's rotation.
- It is never empty, because the form number is always there. So removing the last item is also seen by versions that ignore empty data.

The count can be left out because the picture doesn't depend on it (SG-1). From 1.21.4, an item's model may choose its picture by count; stacks then always show the picture for one.

**Reading it.** The client builds a `Contents` value from it, as ADR-2 §9 says. Each stack in it has a count of one. Nothing on the client may use a count.
- If the data of one item can't be read, for example because another mod differs, that item is drawn as a plain item and the rest is read normally, since the length says where the next one begins.
- If the form itself can't be read, the block is shown empty, and the client log names the position once. The player stays connected (AR-15).

**The load method gets three kinds of data:**

| Data | The block entity is in | What happens |
| --- | --- | --- |
| a look | a client's world | read as above |
| saved data | a server's world | ADR-6's route |
| saved data | a client's world, as when a mod shows a building plan | read for display only: nothing is set aside, and no position is listed |
| saved data | no world yet | read, and nothing else. The rest of ADR-6's route follows when the block entity enters a server's world |

The last row is a requirement on ADR-6. Minecraft loads a block entity from disk before it has a world, and a client mod may do the same, so at that moment nothing can tell the two apart.

**The client's copy saves nothing.** If it is in a client's world, its save method writes no contents. Otherwise Minecraft's own debug copy (F3 + I) or a building-plan mod would save stacks of one with data missing (PF-206), and pasting them would look like a loss of items.

**Do not limit the size of a look.** Everything a player can see of an item is sent, however much it is (§3).

**If an item's data can't be written,** that item is sent without its data, and the server log names the item once. The block's other items are sent normally.

### When a look is sent

ADR-2 §7, step 9, sends each block whose look differs from the one last sent.
- Two looks are the same if permanence is the same and each slot is empty in both, or holds the same item with the same data and the same rotation. Counts are not compared.
- The comparison is made only for a block whose `Contents` object has changed, so an idle block costs nothing.
- If a look was written for any message while the block was marked "not yet published", the block is sent in any case. Otherwise a look that changes and changes back could leave that player with the wrong picture.
- Minecraft reads the data when it sends the message, so several changes in one tick are sent once (PF-29).

## 6. The mod's own messages

**Each is a record in the core** that implements a small interface, `Message`, with the method `write(FriendlyByteBuf)`, and has a `read(FriendlyByteBuf)` beside it. It is in the package of the concept it serves: `SharedPolicy` in `policy`, `ClickState` in `gesture`.

`Network`, the governing class of the core's package `network`, lists them: a name, the direction, how to read it, and what to do with it. Loader code goes through that list and registers each one. The payload shim (ADR-1 §6) turns an entry into what the version needs: in 1.20.1 a pair of functions, later a `CustomPacketPayload` with its type and codec.

- **Adding a message** means one record and one line in the list. No loader code changes.
- **A message holds only values that never change,** because it may be written later, on the network thread (PF-185).
- **Reading checks every value.** A number that isn't a known mode or gesture is an error, and the sender is disconnected (PF-185). Only a faulty or changed game sends one.
- **What to do with it** always runs on the game thread, in the order of arrival. On Forge 1.21.11, messages to the server go into the queue for clicks (PF-176, ADR-4 §7).
- **A message to the server** is sent through `ServerSender`, a small interface in the core's client tree. Each loader's client code implements it, because on Fabric the call is in a client class.
- **A message to a player goes through `Platform`, which first asks the loader whether the receiver knows the message** (PF-205). If not, nothing is sent. Some mods put stand-in players into the server's list of players. Without this test, sending to one could throw an error, and `/ss reload` would stop halfway. For a connection that isn't a network connection, the loader's question itself fails, so loader code looks at that first.

**`SharedPolicy`** is sent when a player has joined and, after a change of the policy, to every player. Until the first one arrives, the client takes all three types as enabled and the list as empty. If the selected mode has been disabled, the client moves to the next one (CT-4).

**On the client, `ClientPolicy` holds it**, in the client tree of package `policy`. It lasts as long as the connection. It returns to the starting values when the client leaves a server and when a new connection begins, not on joining, because on Forge 1.21.11 the message could arrive just before that (PF-79). What was last sent in `ClickState` is forgotten at the same moments, and also on joining, as ADR-4 §7 says. A proxy can move a player to another server on the same connection, and the new server knows nothing yet (PF-174). On Fabric the event for leaving may come on the network thread (PF-113), so loader code hands it to the game thread.

## 7. The protocol version

**It is one whole number, in one place in the core**, the same for every Minecraft version and loader. It starts at **10**, above the 6, 7 and 8 that 0.8.x uses.

**It goes up when anything changes that both sides must have in common:**
- what a message contains, and the form of the look;
- any block, sound or other object that the mod registers, and any property of its blocks, including Bar's `facing` (ADR-6 §4), which is part of version 10. A changed property shifts the numbers of all later blocks, and the player would see wrong blocks everywhere (PF-202);
- the gesture table, the modes, and which place in a block each slot number means;
- the check itself.

A change that only the server carries out doesn't raise it.

**A script guards this.** The repository holds a small file with the protocol version and a fingerprint of the source files that define these things. A fingerprint is a number calculated from a file's text, here without comments and spaces. If the files change and the version doesn't, the check fails. The writer then either raises the version, or adds a line to that file saying why the change doesn't matter.

### The check

| Who | Question | If not |
| --- | --- | --- |
| server | Does the client have the channel `protocol_<number>_<loader>`, with the server's own number and loader, such as `protocol_10_fabric`? | refuse: wrong version if the client has the mod for this loader, else missing |
| client | Does the server have the mod? | leave, with a text |

**The loader is in the name** because a Fabric client's channel names also reach a NeoForge server, and the other way round. Without it, a player with the mod for another loader could get in, although the numbers of blocks may differ.

The server judges because the remedy is the same whether the player's version is older or newer: install the version the server has. And the server knows that version. So the two sides never need to work out which is older, and only one of them speaks.

| | The server's question | The client's question |
| --- | --- | --- |
| Fabric 1.20.1 | login query with the number | on joining |
| Fabric from 1.21.1 | at the start of the configuration phase, before the registry comparison (PF-183) | at the same time |
| Forge 1.20.1 | the loader's comparison and screen | the same, and on joining for a vanilla server |
| Forge from 1.21.1 | in the event that tells it the client's channels (PF-199) | on joining |
| NeoForge | when the configuration tasks are collected (PF-200) | on joining |

- **On Forge from 1.21.1, the mod's channel accepts every answer except "vanilla" on the server, and every answer on the client** (PF-208 gives the calls; their names mislead). Forge then still refuses players without Forge, with its own text, before they log in. A player who has Forge reaches our check.
- **On NeoForge, the mod's messages are optional,** so that the loader doesn't refuse first with its own text. Their version there is a fixed text, because NeoForge refuses even optional ones with different versions (PF-83). Players without NeoForge then reach our check too, unless another mod needs NeoForge (PF-209). On NeoForge, a second channel with a fixed name, `present_neoforge`, tells whether the client has the mod at all.
- **NeoForge keeps channels separately for each phase.** These two are registered for the configuration phase, where the server asks. The client asks on joining, in the play phase, so it asks about a message of that phase, `ClickState`.
- **On Forge the event comes once for each list of channels.** The server judges the first list of the configuration phase, by the names in the event itself.
- **On a local connection nothing is asked** (`isMemoryConnection`, PF-211). In single-player, and for the player who opens their world to the local network, both sides are the same program. A wrong answer would throw players out of their own world. Guests on the local network are checked normally.
- **On Forge 1.20.1 the loader's check stays.** Its screen names Some Stacks and shows the two versions of the mod side by side, or says which side lacks it.
- **On Fabric 1.20.1** the form of 0.8.x is kept: a login query named `handshake`, with the number as text.
- **With 0.8.x on one side,** the player gets the text below, 0.8.x's text or the loader's, depending on which side speaks first. All of them refuse the connection.

**The texts:**

| Case | Text |
| --- | --- |
| client lacks the mod, or has it for another loader | This server needs the mod Some Stacks %s for %s. Install it to join. |
| client has another version | This server uses Some Stacks %s, and your version doesn't work with it. Install the server's version to join. |
| server lacks the mod | This server doesn't have the mod Some Stacks. Remove it from your game to join. |

- The blanks are the mod's version on the server and the loader's name.
- One class in the core, `ProtocolCheck`, makes them. Their internal names differ from those of 0.8.x, so that 0.8.x doesn't show its own sentence for them.
- *Example.* The server has 1.2, the player has 1.3 with a higher protocol version. The text says that the server uses 1.2. The player installs 1.2, or asks the server's owner to update.

## 8. Keeping the two sides apart

- **Client code** is everything that names a class found only in the player's game: drawing, keys, screens, client commands. It is in `client` source directories, in the core, in shims and in loader code (DS-9, ADR-1 §8).
- **A script checks this:** outside those directories, nothing imports Minecraft's client packages, a loader's client package, or the mod's own client tree. The compiler doesn't find such a mistake, because ADR-1's build compiles both together. Each version's development server is started once before a release (ADR-1 §8), which finds what the script can't.
- **The client starts from the loader's own client entry point** (PF-92). It registers keys, renderers, client commands and the client's listeners.
- **`ClientSide` is the one way from shared code to client code.** It is an interface in package `network` with one method for each message to the client. The client registers it when it starts. On a dedicated server nothing is registered, and nothing calls it.
  - Only `Network` calls it. It has one method, for `SharedPolicy`.
  - **The implementation is `ClientNetwork`,** the governing class of the client tree's `network` package. It passes each message from the server to the governing class of the client package it is for (`SharedPolicy` to `ClientPolicy`). It holds the `ServerSender` that loader client code gives it at client start, and registers itself with `Network` as the `ClientSide`.
  - `client/network` may use `network`, `platform`, `policy` and `client/policy` (ADR-9 §5). `ClientNetwork` names `SharedPolicy`, a class of `policy`, because a method of `ClientSide` takes it. In the cycle check `policy` and `client/policy` come before `client/network`, which comes before `client/gesture` and `client/appearance`. A message for `client/gesture` or `client/appearance` can't pass this way, since both use `client/network`; it needs an amendment.
- **Nothing tells the drawing code that a block's look has changed.** A `Contents` value is never modified, so the drawing code compares the object it last used with the present one. ADR-7 builds on that.
- **In single-player both sides run in one program.** They share no object that can change (AR-11). What the client knows comes from messages there too. No client code reads the server's policy directly.
- **Code that is called on both sides**, such as the block's own use, asks the level which side it is on (PF-116).
- **Network thread:** reading messages, and the server's and the client's check on Fabric and Forge from 1.21.1. These touch no game state. They go on the architecture document's list (AR-11).

### Loader client code

Each loader piece that names a client class is in the loader's client tree (ADR-1 §8), mirrored by concept:

| Concept | The loader's client package holds | Source |
| --- | --- | --- |
| `client/gesture` | the client click listeners; reading `V`; the Fabric mixin in `Minecraft.startUseItem` (in `client.mixin.gesture`); key-mapping registration | ADR-4 §6, this section |
| `client/scope` | the client's join and leave; registering the client level with `Scope` at the join and at each level change | ADR-9 §6.1 |
| `client/network` | the `ServerSender` implementation; the client's payload receivers; giving `ClientNetwork` its sender at client start | §6, this section |
| `client/appearance` | registering the renderers, the reload listener and the client command tree; the frame-start event; the Bar sprite image (on Fabric an accessor mixin, in `client.mixin.appearance`) | ADR-7 §5, ADR-9 §8 |

The server listeners of `gesture`, `scope`, `network` and the other concepts stay in the loader's concept packages.

### Reading the bound key on Fabric

The client gets the bound key from Fabric's helper, and then:

| Bound to | Asked |
| --- | --- |
| a key on the keyboard | Minecraft, whether that key is down (PF-191) |
| the left, right or middle mouse button | Minecraft's `MouseHandler` (PF-191) |
| another mouse button, or a key without a name | the mapping's own state, as on the other loaders |
| nothing | the answer is no |

For a side button of the mouse that two mods share, on Fabric up to 1.21.8, the fault described in PF-173 remains. Do not ask for such a button directly: that needs two different outside libraries.

## 9. Where the code lives

| Part | Where |
| --- | --- |
| `Network`, `ProtocolCheck`, the protocol version, `ClientSide` | core, package `network` |
| `Platform`, `Message`, `Texts`, the English texts | core, package `platform` |
| `SharedPolicy` | core, package `policy` |
| `ClientPolicy` | core's client tree, package `policy` |
| `ClientNetwork`, the governing class, implementing `ClientSide`; `ServerSender` | core's client tree, package `network` |
| `ClickState` | core, package `gesture` |
| `Look`: writing, reading, comparing | core, package `pile`, beside `StackBlockEntity` |
| an item in a message, and the data no picture shows | item data shim (ADR-1 §6) |
| a message in the version's form | payload shim |
| registering, sending, the events for joining and leaving, the events of the check | loader code |

- `platform` uses no package of the mod except `actor`. Every other package may use it.
- `network` may use `platform`, `policy` and `gesture`. Nothing but loader code, client code and `command` uses `network`.

**State added to ADR-2 §4's table:**

| State | Held by | Saved? | When it ends |
| --- | --- | --- | --- |
| "a look was written while not yet published" | each block entity | no | the publish step |
| `SharedPolicy` as received | `ClientPolicy`, on the client | no | the connection ends |
| the registered `ClientSide` | `network` | no | never; set once at start (AR-13's list) |

## 10. Consequences

**Better**
- A hopper that fills a stack sends nothing while the picture stays the same.
- A player who can't join is told which version to install, on nine of the ten Minecraft versions in the same words on every loader.
- One list of messages, one number, one place from shared code to client code.

**Worse, or needing care**
- **Counts aren't on the client.** Another mod that shows what a block contains, by reading the client's copy, would show one of each. Such a mod must ask the server.
- **An item from another mod that shows what is inside it** may look empty while stacked, from 1.21.1, if it keeps its contents where Minecraft's containers do. From 1.21.4 a resource pack can also give a filled box its own picture (PF-212), which stacks don't show.
- **A changed look is sent as a whole block**, not as one slot.
- **The numbers of items in the look are those of the connection.** That is safe in a message, since both sides have the same numbers while connected. The form must never be saved.
- **On NeoForge and on Forge from 1.21.1 the loader's own check is turned off for this mod.** If ours failed to run, a wrong client could join. It must be tried on each version.
- **A client that finds no mod on the server notices it only on joining,** except on Fabric from 1.21.1. The world may appear for a moment.
- **Servers behind a proxy** may treat the login query of Fabric 1.20.1 in their own way. That isn't known.

## 11. What writers may add under tier (b)

Each is recorded in the architecture document in the same change (GV-5): a new message to the client that carries a value the server already holds, and a new value in the look that something on the screen needs. Both raise the protocol version. A new message to the server needs an amendment, since it is a new way for a player to act.

## 12. How it is checked

- **Scripts:** the fingerprint (§7); client imports (§8); only `Network` calls `ClientSide`; loader code names no single message.
- **In the game, by the owner.** The check on joining is tried on 1.20.1, 1.21.1, 1.21.11 and 26.3, for each loader:
  - joining without the mod, and with another protocol version;
  - joining a server without the mod.
- **Once for each loader:**
  - a hopper filling a stack: the picture stays right;
  - `/ss write list` on a server.

| PRD | Decided in |
| --- | --- |
| NW-1 | §7 |
| NW-2 | §4; ADR-4 |
| CF-6, CT-4, CO-6 | §4, §6 |
| CO-16 | §4 |

**Known from source only, and to be tried in the first build:** that the mod's text reaches the player on Forge from 1.21.1 and on NeoForge, and what a player with another loader or none sees there (PF-199, PF-200, PF-208, PF-209).

## Appendix. History

- **Accepted** by the owner, 2026-12-16, after two reviews (`ADR-5-review-round-1.md`, `ADR-5-review-round-2.md`). Drafts 2 and 3 set size limits on the look; the owner's answer removed them, and that change was not reviewed again.
- **The owner's answers, 2026-12-16:** the refusal text names the server's version and says to install it, with Forge 1.20.1's own screen and Forge's message for a player without Forge as exceptions, and a player whose server lacks the mod is told to remove it (§7; NW-1); no limit on the size of an item's visible data, since no such items exist in practice and 0.8.x works with hundreds of mods (§3, §5); `/ss write list` stays, and `gen_mods` is sent to players (§4; CF-6).
- **2026-12-16:** the changes this decision needed were made in ADR-2 §4, §5, §7 step 9 and §9, ADR-4 §6 (reading `V` on Fabric, §8), ADR-1 §11 (the client-import script), and PRD NW-1 and CF-6.
- **2026-12-18, ADR-9:** `Messages` renamed `Network`, `Texts` named, and `command` may use `network`.
- **2026-12-18, wording** corrected from `architecture-review-round-1.md`; no decision changed.
- **2026-12-18, structure amendments** (recorded in ADR-1's history appendix): §8 (`ClientNetwork` and loader client code) and §9.
- **2026-12-18:** made ahistorical. The options narrative became §5's "Do not" rules, comparisons with 0.8.x were kept only where they are the requirement, and the owner's answers were written into the sections they govern.
