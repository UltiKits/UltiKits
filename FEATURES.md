# UltiKits — Feature Inventory

This document catalogues every operator- or player-visible function, command, content item and
configuration key in this repository, as read directly from source. It is an internal reference
for UAT execution and issue reconciliation — the public description of these features lives on
<https://doc.ultikits.com/>. Update this file in the same pull request as any feature change.

## Conventions

- **ID grammar:** `<repo-slug>.<area>.<action>`, dot-separated, every segment lowercase ASCII
  drawn from `[a-z0-9-]`. `<repo-slug>` is the repository name lowercased with no separators —
  `ultikits` here, `ultichat`, `ultitools`, `ultitools-example` for
  `UltiTools-External-Example`. `<area>` is the feature section's slug. `<action>` is the verb.
  A `config` row is the one shape that exceeds three segments and is exempt from the
  lowercase-ASCII rule for its key-path suffix:
  `<repo-slug>.config.<file-stem>.<yml key path>`, the key path keeping its own dots and its own
  casing verbatim from the yml file. An ID changes only when the feature's identity changes,
  never on rewording. IDs are unique within a repository.
- **Kind**, exactly these eight values: `command`, `config`, `event`, `gui`, `scheduled`,
  `placeholder`, `persistence`, `gate`. Each maps one-to-one onto a reconciliation-table line.
  This module has no `event` rows (0 `@EventListener` classes) and no `scheduled` rows (0
  `@Scheduled` methods) — both counts are the deliberate 0-against-0 reconciliation lines this
  document states below, not omissions. It also has no `placeholder` rows (`plugin.yml` declares
  `softdepend: [PlaceholderAPI, Vault]`, but PlaceholderAPI is never referenced anywhere in
  `src/main/java` — only `EconomyUtils` for Vault). Two `gate` rows describe the startup
  compatibility checks in the descriptor and `UltiKits#registerSelf`; `@ConditionalOnConfig` count remains 0 because
  these are load-time gates, not conditional bean registration. The `enabled` key reads like a
  gate and, since `UltiKits/UltiKits#13` was fixed, really is one — but it is enforced by a
  runtime check at each command entry point (`KitCommands#refusedAsDisabled`), so it stays a
  `config` row. The reason that choice was made rather than
  `@ConditionalOnConfig` is recorded in `## Configuration` below.
- **Tier**, exactly three: `player`, `admin`, `internal`. Judged from what the feature is for.
  This module's five non-`list`/`help` commands split cleanly: `open`/`claim` act on the sender's
  own access to kits (`player`), while `edit`/`create`/`delete`/`reload` change the shared kit
  catalogue every player draws from (`admin`).
- **Manual**, exactly three: `detailed`, `brief`, `none`.
- **Target**, exactly four: `player`, `console`, `both`, or `n/a`. `KitCommands` carries NO
  class-level `@CmdTarget` at all — `SenderTypeValidator`'s own no-arg constructor defaults the
  class-level expectation to `BOTH` in that case, then `CmdTargetComposition.resolve` narrows per
  method only where a method-level `@CmdTarget` is actually present. Four of the seven
  `@CmdMapping` methods (`onOpenGui`, `onClaim`, `onEdit`, `onCreate`) carry an explicit
  `@CmdTarget(PLAYER)`; the other three (`onList`, `onDelete`, `onReload`) carry none at all and
  therefore stay at the class's own `BOTH` default — this is a real, sourced fact about the
  composition rule, not an oversight to flag.
- **Permission:** the literal node string, `none`, or `n/a`. `KitCommands` declares one
  class-level permission (`ultikits.kits.use`) with no `requireOp` and no per-`@CmdMapping`
  override (grep confirms zero uses of `@CmdMapping(permission=)` in this class), so every
  command row below reads `ultikits.kits.use`. Four commands (`edit`, `create`, `delete`,
  `reload`) additionally run a hand-coded `CommandSender#hasPermission("ultikits.kits.admin")`
  check inside the method body — a second, finer-grained node the framework's own permission
  system does not enforce structurally, named in each affected row's Feature text.
- **Source:** `ClassName#member` — the class and member that actually reads or applies the
  feature — for every Kind, `config` included: all 3 `config` rows below cite the member that
  reads the key and the member that applies it, both of which exist since `UltiKits/UltiKits#13`
  was fixed (see `## Configuration`).
- **Row order:** by section, then by ID ascending within the section.
- **No manual prose:** no troubleshooting column, no explanatory paragraphs, no draft page text.
  A hazard noticed while reading becomes a negative checklist row, not a note here.

### Language

Module replies and stock UI text use the framework's Messages catalogue: `messages/en.yml`
under `language: en`, `messages/zh.yml` under `language: zh`, or each player's client locale
under `language: auto`. Console and logs use the configured fallback when no locale is forced.
The two JUnit guards check catalogue coverage, named arguments and Chinese literal scope. A stock
starter kit title or description follows the recipient's locale at render time; customized kit
values still use legacy `&` colors and no existing kit file is rewritten.

### Reconciliation command family

The canonical form for counting an annotation site across this repository's real sources:

```bash
find <repo-root> -path '*/src/main/java/*' -name '*.java' -not -path '*/target/*' \
  -not -path '*/.worktrees/*' -print0 | xargs -0 grep -nE '^[[:space:]]*@AnnotationName\b' | wc -l
```

This form defeats three measured traps, each of which produces a wrong-but-plausible number
rather than an error: multi-root repositories (UltiBot), git worktrees/build output
(UltiEconomy's `.worktrees/economy-v2/`), and javadoc/string-literal mentions of an annotation
name (defeated by the `^[[:space:]]*@` line-start anchor). None of the three traps applies to
this single-root, worktree-free module, but the robust `find` form is used regardless — the same
command must work unmodified across all 18 repositories.

**GUI page classes** are found structurally, not by grepping for an annotation — neither
`KitBrowserGui` nor `KitEditorGui` carries a page-marking annotation; both extend the
framework's `DeclarativeGui` under the module's own `gui` package:

```bash
rg -l 'extends DeclarativeGui' src/main/java/com/ultikits/plugins/kits/gui | wc -l
```

**Positive control:** the line-start form returns `@CmdExecutor` = 1, `@CmdMapping` = 7,
`@EventListener` = 1, `@EventHandler` = 5, `@Scheduled` = 0, `@ConditionalOnConfig` = 0,
`@ConfigEntity` = 1, `@ConfigEntry` = 3, `@Table` = 1. `EditorInventoryGuard` listens for clicks,
drops, close, quit and death to protect editor settlement. Kit definitions load synchronously at
startup and via `/kits reload`; only reward commands and GUI work are deferred.

**Every line number in this document is measured against the commit that last changed the file it
cites, and a later commit in the same branch can move it — that has already happened once here.** If
a cited line does not hold what this document says it holds, the citation is stale and the claim is
not: re-derive it with the grep the claim implies (`grep -nE '^[[:space:]]*@CmdMapping'`,
`grep -n 'config.getClickCooldownMs()'`, `grep -n 'config.getKitsPerPage()'`) before concluding
anything about the behaviour.

There are two GUI pages. The coverage gate excludes their package, including the editor's custody
and input guard, so the UAT checklist names those classes on their corresponding rows.

**This document's command-row count (8) exceeds the `@CmdMapping` annotation-site count (7) by
one:** the framework registers `help` and dispatches it to `KitCommands#handleHelp`. An unknown first
argument such as `/kits something` runs no `@CmdMapping` method, but it gets two replies: the
framework's `Unknown command, please enter /kits help for help` (red), then `KitCommands#handleHelp`,
which prints the same help list as `/kits help`.

## Startup Compatibility

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultikits.startup.allow | Requires Paper 26.3, Java 25 and UltiTools-API 7.8.0 or later. The module declares `api-version: 780`, loads on a supported framework, and registers `/kits` and `/kit`. | gate | Module startup | n/a | n/a | admin | brief | UltiKits#registerSelf, StartupCompatibility#check; plugin.yml:api-version |
| ultikits.startup.refuse | A framework below the declared API level 780 refuses this build before module command/listener/task registration, regardless of Minecraft version. Its framework warning names `UltiTools-Kits` and reports the incompatible API level; the module is absent from `/ul list`, while the UltiTools core remains enabled. Upgrade the framework first. The earlier compatibility check is retained only for direct lifecycle callers. | gate | Module startup | n/a | n/a | admin | brief | UltiKits#registerSelf; plugin.yml:api-version |

## Kit Commands

`KitCommands` — class-level `@CmdExecutor(permission = "ultikits.kits.use", description =
<Simplified Chinese "kit management commands">, alias = {"kits", "kit"})`. No class-level
`@CmdTarget` (see Conventions' own note on this).

**Every row in this section is gated on the `enabled` master switch — all eight, including
`ultikits.kits.help`.** While `config/config.yml: enabled` is `false`, each of the seven
`@CmdMapping` methods returns immediately with `The kit system is currently disabled on this
server` — before its own `ultikits.kits.admin` check where it has one, and before the browser is
constructed for the bare `/kits`. The eighth row has no `@CmdMapping` site of its own, so it needed
its own call to the same guard in `KitCommands#handleHelp`. An unknown subcommand reaches that guard
too: the framework first replies `Unknown command, please enter /kits help for help`, whatever the
switch says, and then calls `handleHelp`. The second reply is therefore the help list while `enabled`
is `true`, and `The kit system is currently disabled on this server` while it is `false`.
The switch is `true` by default; see `## Configuration` for where it is read and why it is a runtime
check rather than a registration-time gate.

If a cooldown expires between the claim check and the reply, both the command and the kit browser
report `0s` remaining in English. The claim stays refused. Players can retry the command immediately.
The browser ignores repeat clicks until `click_cooldown_ms` has elapsed since the first click.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultikits.kits.claim | Claim a named kit for the sender, subject to permission/level/economy/cooldown/one-time checks and inventory space — worked out the way the inventory fills (matching partial stacks topped up first, then empty slots, each holding at most the stack's own maximum stack size, so a larger stack takes several — except that on a server whose `addItem` fills an empty slot to the inventory's maximum, as Paper 1.21.1 and earlier do, an empty slot counts up to that maximum; which behaviour the server has is probed once at start (UltiKits/UltiKits#38)), and refused with `Inventory full` before any charge when they are not free; anything the inventory still cannot take is dropped at the player's feet with `Part of the kit did not fit in your inventory and was dropped at your feet.`, never discarded, and only the claiming player can pick it up (`OwnedDrops#drop`; a hopper can still collect it, see README's Known limitations); on success delivers the kit's items and runs its configured player/console commands. For repeatable kits, even very large cooldowns block repeat claims. The remaining time is capped at `Long.MAX_VALUE` milliseconds after subtracting elapsed time (UltiKits/UltiKits#83). A reward command that does not run — a player command that is unknown, refused by its executor or throws, or a console command that does, each checked when its deferred task runs it, one tick after the claim reply (before UltiKits/UltiKits#41 a player command ran inside the claim, so a click on the kit browser ran it inside the inventory click; a player command that opens or closes an inventory now runs after the click has finished, in list order, before the console commands) — does not undo the claim and is not refunded (maintainer decision 2026-09-27): a player command's failure (or its being impossible to schedule) is reported to the player as `One of this kit's rewards did not run: /<command>. An administrator can see the details in the server console.`, and every failure logs a WARNING naming the kit, the command and the player (before UltiKits/UltiKits#25 both results were discarded and the claim reported plain success). A command that runs only proves an executor accepted it, not that the reward was granted. For a PAID kit the price is withdrawn first and the withdrawal's own result is checked before anything is handed over, so a withdrawal that does not go through (the balance moved after the earlier affordability check, or the economy rejected the transaction) delivers no items, runs no commands, writes no claim row and replies `Payment failed - the kit was not claimed` — a distinct reply from the affordability check's own `Insufficient balance, requires N`, where `N` is the price in the economy's own format (UltiKits/UltiKits#34). A PAID kit on a server with no economy provider (no Vault, or Vault with no economy plugin) is refused before any balance is read with `This kit has a price, but the server has no economy plugin to pay it with`; nothing is charged, recorded or given (before UltiKits/UltiKits#32 it said `Insufficient balance, requires N`, which no balance could satisfy). The server console gets a `WARNING` naming the kit, the player and the amount, throttled to the FIRST refusal for each kit in each server session (further refusals for that kit are silent, and the line says so; `/kits reload` re-arms it). On success the price is taken first, then the claim row is written, then the items are handed over, then the kit's player and console commands run. If the claim row cannot be written (a storage error), the claim is refused: a paid kit's price is refunded, nothing is given, no command runs, and the reply is `Your claim could not be recorded, so nothing was charged or given. Please try again.`; if the refund fails as well, the reply is `Your claim could not be recorded, so nothing was given, but returning your payment failed. An administrator can see the details in the server console.` and the console logs an ERROR naming the player, the kit and the amount. On the JSON storage backend a write reaches only an in-memory cache flushed to disk on a timer, so a disk failure there is not seen at claim time. A kit whose `items` value is empty or cannot be read is refused with `Kit is empty` before any charge; for unreadable items the console logs `Failed to deserialize the items of kit <name> (file <file>): <reason>`. Tab completion for `<name>` suggests the kits `/kits list` shows that player; completion for `/kits edit` and `/kits delete` suggests every loaded kit | command | `/kits claim <name>` | ultikits.kits.use | player | player | brief | KitCommands#onClaim, KitService#claimKit, KitServiceImpl#deliverKit |
| ultikits.kits.create | Create a new kit definition from the sender's own current inventory contents (air slots filtered out), using the first item's material as the icon and a plain `&f<name>` display name; a name holding `/`, `\` or `..` anywhere (so `a..b` too) is refused with `Invalid kit name <name>: a kit name cannot contain /, \ or ..` (red) before anything is written, and the file a new kit is written to must lie directly in the kits folder; a name that a file in the kits folder already loads as but that is not loaded (placed by hand without a reload, or unreadable, including a case variant such as `VIP.yml` for `vip`) is refused with `Kit <name> was not created: a file for it already exists in the kits folder (<file>). Load it with /kits reload, or remove it first.` (red) and the file is not touched, also when the file appears while the command runs (on supported filesystems the complete YAML map is published exclusively by `CrashSafeYamlFiles.create`, at mode `0600`, without first claiming an empty final file; on a parent with a Java-exposed ACL view or no POSIX attribute view, creation uses the legacy exclusive-claim-then-YAML-save path without crash-safe protection and logs one WARN after success; both paths leave existing entries alone; publication failure reports `Error creating kit` and can be retried, with no kit added to the catalogue); a name the platform cannot turn into a path (a NUL, or `*`, `?` and the like on Windows) fails with `Error creating kit`; a name that more than one file in the kits folder already loads as (even when none of them parsed) is refused without writing, with the `Kit <name> was not changed: …` line naming the files; additionally requires the sender hold `ultikits.kits.admin` (a hand-coded body check, not a declared `@CmdMapping` permission) | command | `/kits create <name>` | ultikits.kits.use | player | admin | brief | KitCommands#onCreate, KitService#createKit |
| ultikits.kits.delete | Delete a kit definition's on-disk YAML file and remove it from the in-memory catalogue — the catalogue entry only once the file is gone: when the file cannot be deleted (or the kits folder cannot be read), the kit stays loaded, the sender is told `Kit <name> was not deleted: its file could not be removed. The console names the file.` (red) and a console warning names the file's path; when more than one file in the kits folder loads as the kit (for example `VIP.yml` and `vip.yml` on a case-sensitive file system), no file is deleted, the kit stays loaded and the sender is told `Kit <name> was not changed: more than one file in the kits folder defines it (<files>). Keep one of these files, rename or remove the others, then run /kits reload.` (red), `<files>` the file names sorted and comma-separated; additionally requires the sender hold `ultikits.kits.admin` (hand-coded body check); reachable from console (no method-level `@CmdTarget`, stays at the class's `BOTH` default) | command | `/kits delete <name>` | ultikits.kits.use | both | admin | brief | KitCommands#onDelete, KitService#deleteKit |
| ultikits.kits.edit | Open the kit editor GUI (`ultikits.gui.kit-editor`) for a named kit, pre-filled with its current items; a kit that more than one file defines is not opened, and the sender gets the same `Kit <name> was not changed: …` line as `ultikits.kits.delete`; a kit whose `items` value is not empty but cannot be read (damaged text, or items this server cannot load) is not opened either, its file is left as it is, and the sender is told `Kit <name> was not opened: its stored items could not be read, and saving would replace them. The kit file is unchanged; the server log names the reason. Restore the file from a backup, or set items to "" to start with an empty kit, then run /kits reload.` (red) while the console logs `Failed to deserialize the items of kit <name> (file <file>): <reason>`; a kit that stores more item stacks than the editor shows (45) is not opened either, its file is left as it is, and the sender is told `Kit <name> was not opened: it stores <count> item stacks, but the editor shows at most 45, and saving would delete the rest. The kit file is unchanged and the kit works as before. To change its contents, back up the kit file outside the kits folder, set items to "" in the original, run /kits reload, then run /kits edit <name>.` (red); additionally requires the sender hold `ultikits.kits.admin` (hand-coded body check) | command | `/kits edit <name>` | ultikits.kits.use | player | admin | brief | KitCommands#onEdit |
| ultikits.kits.help | Print the `/kits` command usage summary: a header and seven lines, every description in the server's language (the `claim` line reads "Claim a kit"; it used to reuse the GUI status label "Available") | command | `/kits help` (no `@CmdMapping` site of its own — see the reconciliation note above) | ultikits.kits.use | both | player | none | KitCommands#handleHelp |
| ultikits.kits.list | List every kit the sender may see: for a player, only kits whose permission (if any) the player holds; for console, every kit unconditionally. Each line shows the kit's name, display name, and price (if not free) in the server economy's own format — the same text the kit browser's price lore shows — or the plain number when there is no economy (before UltiKits/UltiKits#34 it printed a hard-coded `$` and the raw number, `($100.0)`); reachable from console (no method-level `@CmdTarget`, stays at the class's `BOTH` default) | command | `/kits list` | ultikits.kits.use | both | player | brief | KitCommands#onList, KitService#getAvailableKits |
| ultikits.kits.open | Open the paginated kit browser GUI (`ultikits.gui.kit-browser`) showing every kit available to the sender; this is the module's default (bare-argument) command | command | `/kits` (bare, no arguments) | ultikits.kits.use | player | player | brief | KitCommands#onOpenGui |
| ultikits.kits.reload | Reload every kit definition from disk (`kits/*.yml`), replacing the in-memory catalogue entirely; when more than one file loads as one kit, the last one listed that parses is loaded (as before, so it can still be claimed) and the console warns once, naming the kits folder, every such file and the one loaded, and that the kit cannot be edited or deleted until only one remains; additionally requires the sender hold `ultikits.kits.admin` (hand-coded body check); reports the reloaded kit count; reachable from console (no method-level `@CmdTarget`, stays at the class's `BOTH` default) | command | `/kits reload` | ultikits.kits.use | both | admin | brief | KitCommands#onReload, KitService#reload |

## GUI

Both chest pages use UltiTools `UiService` and `DeclarativeGui`. The browser displays catalog items without moving them; the editor binds a storage container for real item transfers and settles unsaved changes on close. The gesture table below identifies exactly which inputs have changed.

If the kit browser stays open across `/kits reload` and the price stays the same, a level refusal shows the current level requirement and a cooldown refusal shows the time remaining under the new cooldown.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultikits.gui.kit-browser | Paginated chest GUI listing every kit available to the viewer, showing up to `config/config.yml: kits_per_page` kits per page (default 28) and a `Page x/y` indicator whose page count is derived from that same value; the page size is read from the configuration on every open, so a reloaded value applies to the next open without a restart, each showing display name, description lore, price-or-free, level requirement (if any), and a live status line (available / on cooldown with remaining time / already claimed / insufficient level / insufficient funds / `No economy on this server` for a paid kit when the server has no economy provider — before UltiKits/UltiKits#32 that case showed insufficient funds; clicking such a kit answers `This kit has a price, but the server has no economy plugin to pay it with` and leaves the browser open); if the price has changed since the icon was rendered, clicking it closes the window and asks the player to reopen `/kits` without charging or delivering anything. Otherwise, clicking a kit attempts to claim it on the next UI tick if the browser is still open (no confirmation step) via the same logic as `ultikits.kits.claim`; on success for a paid kit it additionally says the price was deducted, which is now emitted only when the withdrawal actually succeeded, and a refused withdrawal instead says `Payment failed - the kit was not claimed` and leaves the browser open. Click debounce (`KitBrowserGui#claim` compares the elapsed time against `config/config.yml: click_cooldown_ms`, default 200ms) guards against rapid double-clicks producing a double-claim; the window is read at click time, so a reloaded value applies to the next click. A page index that has stopped existing is clamped to the last real page when the page is rendered, so raising `kits_per_page` under an already-open browser, or shrinking the catalogue with `/kits reload`, shows the last page rather than an empty inventory titled with an impossible page number. A browser left open across a flip of `config/config.yml: enabled` still refuses everything it can do: a kit click is answered `The kit system is currently disabled on this server` because the claim gateway returns `SYSTEM_DISABLED`, and the page arrows answer with the same line and leave the current page on screen instead of rendering a new one | gui | `ultikits.kits.open` | n/a | n/a | player | detailed | KitBrowserGui#build, KitBrowserGui#kitItem, KitBrowserGui#claim |
| ultikits.gui.kit-editor | Chest GUI for editing a kit's item contents directly by moving real items into/out of a 45-slot grid (slots 0-44), pre-filled with all of the kit's existing items on open; a kit whose items cannot be read or that stores more than 45 item stacks does not open (see `ultikits.kits.edit`). Ordinary item transfers are handled by the framework as listed below. The bottom row (45–53) is reserved for controls. An item put into the grid leaves the player's inventory; An item taken out stays with the player only after a successful save; cancel or stale-save refusal reclaims it and returns the player's deposits. A Save button (slot 45) collects whatever is currently in those 45 slots and writes them as the kit's `items` — only that key: every other line of the kit file stays byte for byte (see `ultikits.storage.save-writes-items-only`), and a kit file changed since this editor was opened is not written (see `ultikits.storage.save-refused-after-disk-edit`); when the file write fails the button answers `Error saving kit`, and when the items cannot be written safely it answers `Kit <name> was not saved: its items could not be written safely. The file and the kit are unchanged; the server log names the reason.`, and in every such case the loaded kit keeps its items, so claims hand out what the file holds — unless more than one file in the kits folder defines the kit, in which case nothing is written and the button answers the `Kit <name> was not changed: …` line naming the files, or unless `config/config.yml: enabled` is `false`, in which case the write is refused at the save gateway (`KitServiceImpl#saveKitItems`) and the button answers `The kit system is currently disabled on this server`, which matters because this editor outlives the `/kits edit` command that opened it; a Cancel button (slot 53) discards changes by closing the inventory. When the editor closes without a successful save — Cancel, Esc, or a refused or failed Save — every item the grid holds beyond the copies it opened with goes back to the player's inventory, or to their feet when it is full, where only that player can pick it up (`EditorCustody#cancel`, `OwnedDrops#drop`; a hopper can still collect it) — on death without `keepInventory` it joins the ordinary death drops, which anyone can pick up; before, those items were thrown away with the inventory | gui | `ultikits.kits.edit` | n/a | n/a | admin | detailed | KitEditorGui, KitEditorGui, KitEditorGui, KitEditorGui, KitEditorGui#handleSave |

### Editor Gestures: API 6.4.0 → 7.8.0 / 编辑器手势变化

| Gesture / 手势 | Editable slots 0–44 / 编辑格 | Controls 45–53 / 控制行 | Player inventory / 下方背包 | Outside / 窗外 |
| --- | --- | --- | --- | --- |
| Left/right pickup / 左右取物 | Keep whole/half stack / 保留整堆和半堆 | No movement; buttons act, repeated left clicks are throttled / 不搬物品，有左键节流 | Native unchanged / 不变 | Empty cursor: no action / 无动作 |
| Left/right place into empty or matching slot / 左右放入空格或同种格 | Keep whole/one item / 保留整堆和单件 | No placement / 不可放入 | Native unchanged / 不变 | See drop row / 见丢弃 |
| Left swap different items / 左键交换不同物品 | Kept / 保留 | No swap / 不交换 | Native unchanged / 不变 | — |
| Right swap different items / 右键交换不同物品 | Allowed → cancelled / 原先允许，现取消 | No swap / 不交换 | Native unchanged / 不变 | — |
| Shift+left/right quick move / Shift 左右移送 | Kept, moves out / 保留，移出 | No movement; Save and Cancel still act / 不搬物品 | Moves into editable slots only, even if matching a control; invalid slots cancelled / 只移入编辑格，越界取消 | — |
| Number key / 数字键 | Keep slots 1–9 with swap and move-and-readd / 保留有效热栏交换 | No swap / 不交换 | Native swap stays; move-and-readd cancelled / 保留交换，取消挪出并放回 | — |
| Swap off-hand / 副手交换 | Allowed → cancelled / 原先允许，现取消 | No swap / 不交换 | Native swap kept / 保留原版交换 | — |
| Double-click collect / 双击收集 | Allowed except matching controls → cancelled / 原先部分允许，现取消 | No movement; double-click no longer activates buttons / 不搬物品，双击不触发按钮 | Allowed except matching controls → cancelled / 原先部分允许，现取消 | — |
| Q / Ctrl+Q slot drop / 丢弃槽内物品 | Remains blocked / 仍拒绝 | No movement / 不搬物品 | Module preserves 6.x cancellation settlement: drops that would strand pre-fill are refused; unrelated items can still be dropped / 模块收口，保留 6.x 取消结算，无关物品可丢弃 | — |
| Creative middle-click clone / 创造中键复制 | Remains blocked / 仍拒绝 | No movement / 不搬物品 | Allowed → cancelled / 原先允许，现取消 | — |
| Bundle-specific actions / 收纳袋专用动作 | Native → cancelled / 原版改为取消 | No movement / 不搬物品 | Native → cancelled / 原版改为取消 | — |
| Drop cursor stack or one / 丢弃光标物品 | — | — | — | Allowed except withdrawn pre-fill → always cancelled by the framework; the stack stays on the cursor / 原先仅禁止丢出预填物，现由框架一律取消，物品留在光标上 |
| Left/right drag in one region / 单区左右拖动 | Kept; applies on next tick if cursor and grid still match / 保留，下一 tick 校验后分堆 | Remains blocked / 仍拒绝 | Native drag kept / 保留原版拖动 | — |
| Left/right drag across regions / 跨区左右拖动 | Upper-to-lower drag now cancelled / 跨上下区现取消 | Any drag through controls remains blocked / 涉控制行仍拒绝 | Upper-to-lower drag now cancelled / 跨上下区现取消 | — |
| Unsupported inputs / 其他不支持的输入 | Only defined gestures move items / 只按上述手势搬运 | Known non-double inputs can still activate controls without moving them / 已知非双击可触发控件 | Other actions cancelled / 其他动作取消 | Non-drop actions have no effect / 非丢弃动作不搬物品 |

## Data Persistence

By design, a kit's CONTENTS and a player's CLAIM COOLDOWN are two
independently-persisted things, given their own rows rather than folded into one.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultikits.storage.claim-history-survives-restart | A player's claim history (last-claim timestamp, cumulative claim count) is stored per player-per-kit via `DataOperator`/`@Table("kits_claims")` in whichever ORM backend the framework has configured; a cooldown or one-time-claim restriction observed before a restart is still enforced identically after one, because `getRemainingCooldown`/`checkCooldown` read this same persisted row, not any in-memory state | persistence | claim a kit that has a cooldown or is not re-buyable, then restart the server and attempt to claim it again | n/a | n/a | admin | brief | KitClaimData#KitClaimData, KitServiceImpl#getClaimData, KitServiceImpl#updateClaimData |
| ultikits.storage.crash-safe-publication | On supported filesystems, explicit `/kits create` publishes the complete new YAML map exclusively at mode `0600`; an existing or newly appearing directory entry is never replaced. A changed editor Save stages complete bytes beside the target and replaces it atomically; semantic no-ops leave the inode and metadata unchanged. Existing files keep their nine POSIX permission bits, owner and group, but gain a new inode: hard-link aliases keep old contents. Crash-safe publication requires ordinary files on the default local POSIX filesystem with native atomic rename/link. Kit files must be owned by and writable by the server account: files created/uploaded by another user can load but fail Save; read-only targets are refused, and a failed owner/group preservation reports `Error saving kit` with the exception class and reason logged. Fix ownership/write access, `/kits reload`, and reopen the editor. Windows and parent/target layouts exposing a Java ACL view or lacking POSIX attributes instead select the 6.3 ordinary writer before calling the helper: `OperatorFiles.write` for edits, exclusive claim then YAML save for creation. Each successful operation logs one WARN naming the file, the unsupported capability and that it was written without crash-safe protection; a legacy create interrupted by a crash can leave an empty/partial file. Genuine refusals (changed files, existing entries, final symlinks, read-only targets) and attribute-read/staging/owner/group/publication I/O failures do not trigger a retry through another writer; strict-path failures keep existing bytes and the live kit unchanged. Hidden/default ACLs, xattrs, security labels, special mode bits, creation times and hard-link relationships are not promised; avoid metadata-dependent layouts. Only the crash-safe path, with a functioning OS/filesystem, leaves old/absent or complete-new final content after a process crash; this is not a power-loss, remote-storage or multi-file guarantee. No cross-process lock or automatic recovery exists. A strict-path crash can leave `<name>.yml.ultitools-stage-<32 lower-case hex>.tmp`: stop writers/server, inspect target/temp, protect the temp like kit data and delete only a temp known to be unnecessary; otherwise retain it and restore a trusted independent backup or explicitly recreate. | persistence | `/kits create <name>` or `/kits edit <name>` then Save | n/a | n/a | admin | detailed | KitServiceImpl#createKitFile, KitServiceImpl#saveKitItems |
| ultikits.storage.example-kit | On the first start, when the kits folder `plugins/UltiTools/pluginConfig/UltiTools-Kits/kits/` does not exist yet, it is created with one example kit, `starter.yml`, in the server's `language`: the jar ships `kits/en/starter.yml` (`Starter Kit`) and `kits/zh/starter.yml` (`新手礼包`), and a language it has no example for gets the English one, the same fallback its messages use. The resource is still copied byte for byte with `Files.copy`, comments included: automatic first-start copying is not an explicit operator action and must not use `CrashSafeYamlFiles.create`. An existing kits folder is never touched, so an install that already has the old example keeps it (maintainer decision 2026-09-25; before UltiKits/UltiKits#33 the one shipped example was Chinese under every language) | persistence | start the server with no kits folder, then run `/kits list` | n/a | n/a | admin | brief | KitServiceImpl#loadKits, KitServiceImpl#copyExampleKit |
| ultikits.storage.kit-contents-survive-restart | A kit's definition (display name, description, price, level requirement, permission, re-buyable flag, cooldown, player/console commands, and its serialized item contents) is stored as a plain YAML file under `plugins/UltiTools/pluginConfig/UltiTools-Kits/kits/<name>.yml`, independent of the ORM/database entirely — surviving a restart is not a database-durability question for this row, it is the trivial fact that the file itself is still on disk; `loadKits()` re-parses every `.yml` file in that folder on every boot and on `/kits reload` | persistence | create or edit a kit, then restart the server and run `/kits list`/`/kits claim <name>` to confirm its contents are unchanged | n/a | n/a | admin | brief | KitServiceImpl#loadKits, KitServiceImpl#parseKitFile, KitServiceImpl#saveKitItems, KitServiceImpl#createKitFile |
| ultikits.storage.kit-file-negative-numbers | A kit file whose `price`, `cooldown` or `levelRequired` is negative, non-finite (`.nan`, `.inf`, `-.inf`) or not a number (a quoted `"250"`, words, a boolean) is refused for that key at load: `loadKits()`/`/kits reload` log one WARNING per refused key, `Kit <name>: <key> is <value>, which cannot be negative - using the default, 0, instead.` or `Kit <name>: <key> is <value>, which is not a number - using the default, 0, instead.` (the value is the YAML parser's text for it), and the kit loads with that key at its default `0` (free, no cooldown, no level requirement) rather than the bad value being read as "none" silently; a key that is absent or empty is the default without a warning; the kit's other keys are read as written, and non-negative finite values load unchanged when exactly representable as a `double` and in the target field type. The loader reads numbers as `double` and converts `levelRequired` to `int` and `cooldown` to `long`, rounding fractional values toward zero and capping out-of-range positive values at the target type’s maximum without warning (UltiKits/UltiKits#40, #75) | persistence | hand-place `kits/<name>.yml` with a negative `price`, `cooldown` or `levelRequired`, then `/kits reload` | n/a | n/a | admin | brief | KitServiceImpl#parseKitFile, KitServiceImpl#nonNegativeNumber |
| ultikits.storage.save-refused-after-disk-edit | When the kit's file changed on disk after the kit was loaded (edited, replaced or deleted — for example an operator changing `price` while the server runs), the kit editor's Save writes nothing: the file keeps the operator's edit byte for byte, the loaded kit keeps its items, and the button answers `Kit <name> was not saved: its file changed on disk since it was loaded, and the editor never writes over that edit. Run /kits reload, then edit the kit again.` (red). A value-changing edit that lands between a Save's write and its snapshot re-read is not adopted: that Save completes, and the next Save is refused. A comment/layout-only edit in that window may be adopted as the new snapshot; the next Save need not refuse, and those comments/layout are preserved. After `/kits reload` the edit is loaded and the next Save writes only the items, keeping the other values. By design, an editor already open before `/kits reload` retains its old grid: pressing Save explicitly replaces the reloaded kit's `items` with that grid, while keeping the reloaded non-item values. Close and reopen editors after reloading hand-edited items to avoid replacing them with an old grid (UltiKits/UltiKits#43; maintainer decision 2026-10-04, an explicit edit never overwrites what the operator wrote) | persistence | `/kits edit <name>`, then the editor's Save button (`ultikits.gui.kit-editor`) | n/a | n/a | admin | detailed | KitServiceImpl#saveKitItems, KitEditorGui#handleSave |
| ultikits.storage.save-writes-items-only | The kit editor's Save writes only the kit's `items` key into the kit file the kit was loaded from, through the framework's `CrashSafeYamlFiles.write` on supported filesystems, or `OperatorFiles.write` only when the ACL/POSIX preflight reports an unsupported filesystem, using the `OperatorFiles` snapshot captured when the editor opened; a genuine refusal or I/O failure is never retried through the other writer (see `ultikits.storage.crash-safe-publication`): comments, keys the module does not know, and values the loader replaced in memory (an invalid `icon` shown as `CHEST`; a negative or non-numeric `price`, `levelRequired` or `cooldown` read as `0`; a mistyped `reBuyable` read as `false`) stay byte for byte, and no key is added or removed. Before UltiKits/UltiKits#43 the save rebuilt the whole file from the loaded kit. A file the framework cannot write that way — YAML anchors, aliases or merge keys, a layout its write gate cannot keep byte for byte, or a file without a safe load-time snapshot because of an I/O read failure or invalid UTF-8 — is not written: the button answers `Kit <name> was not saved: its items could not be written safely. The file and the kit are unchanged; the server log names the reason.` (red) and the server log names the file and the reason. A load-time I/O failure advises checking file access and the server log before `/kits reload`; only invalid UTF-8 advises saving as UTF-8 before reloading. A kit just made with `/kits create` can be edited at once: the create keeps a re-read of the newly written file as the kit's snapshot. Known limitation: an external tool changing that new file between the create's write and snapshot read can have its contents adopted as the initial snapshot; do not concurrently edit files while `/kits create` is running, and run `/kits reload` after external edits. `/kits create` itself is the only path that writes a whole kit file, and only a new one (`ultikits.kits.create`) | persistence | `/kits edit <name>`, then the editor's Save button (`ultikits.gui.kit-editor`) | n/a | n/a | admin | detailed | KitServiceImpl#saveKitItems, KitServiceImpl#parseKitFile, KitServiceImpl#createKitFile, KitEditorGui#handleSave |

## Configuration

Every `@ConfigEntry`-annotated field on this module's one `@ConfigEntity` class (3 keys total,
matching the reconciliation table's own `@ConfigEntry` count of 3 exactly). This module ships a
real `config/config.yml` resource under `src/main/resources` with all three keys at the same
defaults `KitsConfig` itself declares.

**All three keys were declared but read nowhere until `UltiKits/UltiKits#13` was fixed.** All
three are now wired, and each declared default was deliberately left at the value the hardcoded
constant it replaced already had (28, 200, `true`), so wiring them changed nothing on a server
that never edited the file: the defect was that the key was dead, not that its value was wrong.

**Where the `enabled` master switch short-circuits, and why there.** It is checked at each
`@CmdMapping` entry point of `KitCommands` (`KitCommands#refusedAsDisabled`, called as the first
statement of all seven), not by withholding the command registration. Two reasons, both
observable: an unregistered command answers with Bukkit's own `Unknown command`, which reads to a
player as a typo rather than as a deliberate setting; and `@ConditionalOnConfig` is evaluated once
at component scan, so a flip either way would need a full server restart, while a read at command
time follows `/ul reload UltiTools-Kits`.

**`/kits` is not the only way a browser appears, and the browser outlives the command that opened
it.** Its own page arrows open a further browser, and a click in an already-open one can still try
to claim. Those two are handled by two different mechanisms on purpose, because they are two
different surfaces:

- **Claiming** is refused at `KitServiceImpl#claimKit`, which returns a `SYSTEM_DISABLED` outcome
  that each caller renders. That method is the module's only gateway to a kit — `deliverKit` is
  private with `claimKit` as its single caller, and the item, command and claim-row effects are
  reachable only from there — so one guard there covers every caller, **including callers that do
  not exist yet**. The alternative, repeating the check at each caller, is only as good as whoever
  remembers the next one: this module's own enumeration came up short twice while this key was
  being wired. Issue `UltiKits/UltiKits#13` named this chokepoint as the minimum in its own
  suggested fix.
- **Turning a page** never reaches the service, so it is refused by `KitBrowserGui`'s single
  page-turn method, which both arrows route through. A refused turn leaves the current page on
  screen and renders no new one.

An open inventory is deliberately NOT force-closed in either case: closing a window out from under
a player to enforce a setting is a larger and more surprising action than declining what they did.
Inside the click handler the debounce runs before the claim, which has two consequences and both
are real. It stops a disabled module answering every click and becoming a message-spam surface —
the reverse ordering would do exactly that. It also means the *refusal* is rate-limited by
`click_cooldown_ms`, a key whose stated purpose is claim debouncing: at its legal maximum of 5000 a
player clicking four seconds apart gets one message and then silence, which reads as a broken GUI
rather than a disabled system. The trade is accepted because the alternative is worse, not because
the second half does not exist.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultikits.config.config.click_cooldown_ms | The kit browser GUI's click-debounce window, in milliseconds: a click on a kit icon less than this long after the previous one is dropped without a message and without a claim attempt. Read at click time (`KitBrowserGui#claim`), so `/ul reload UltiTools-Kits` applies a change to the next click without reopening the browser or restarting. `@Range(min = 50, max = 5000)` | config | `config/config.yml: click_cooldown_ms (default: 200)` | n/a | n/a | admin | brief | KitsConfig#clickCooldownMs, KitBrowserGui#claim |
| ultikits.config.config.enabled | Master switch for the kit system. While `false`, every `/kits` (`/kit`) sub-command replies `The kit system is currently disabled on this server` (red) and does nothing else for the seven mapped commands and framework-generated `help`. An unknown subcommand gets the framework's `Unknown command, please enter /kits help for help` first and then the same disabled reply, in place of the help list. | config | `config/config.yml: enabled (default: true)` | n/a | n/a | admin | brief | KitsConfig#enabled, KitServiceImpl#claimKit, KitCommands#refusedAsDisabled |
| ultikits.config.config.kits_per_page | The kit browser GUI's page size: how many kit icons one page shows, which also determines the start index of every later page and the `y` in the browser's `Page x/y` indicator. Read once per open (`KitBrowserGui#build`), so `/ul reload UltiTools-Kits` applies a change to the next open without a restart. `@Range(min = 7, max = 28)`, so the configured size can never exceed the 36 slots the browser reserves for kit icons | config | `config/config.yml: kits_per_page (default: 28)` | n/a | n/a | admin | brief | KitsConfig#kitsPerPage, KitBrowserGui#onOpen |
