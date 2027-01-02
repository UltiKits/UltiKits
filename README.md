# UltiKits - 礼包模块 / Kit System Module

[![UltiTools-API](https://img.shields.io/badge/UltiTools--API-7.15.0%2B-blue)](https://github.com/UltiKits/UltiTools-Reborn)
[![License](https://img.shields.io/badge/License-MIT-green)](LICENSE)

A standalone kit/gift package module for UltiTools-API. Create, manage, and distribute item kits to players with economy integration, cooldowns, permissions, and GUI browsing.

UltiTools-API 的独立礼包模块。支持创建、管理和分发物品礼包，集成经济系统、冷却时间、权限控制和 GUI 浏览。

**Requires UltiTools-API 7.15.0 or later** (`api-version: 71500`). / 需要 UltiTools-API 7.15.0 或更高版本（`api-version: 71500`）。

Before upgrading, back up `kits/` and claim data. Do not rely on old servers reading items saved after the upgrade; restore the pre-upgrade backup if you roll back. Configured kit titles and lore still accept `&` colour codes. For customized translations, find the old text in [the migration table](docs/migration-6x-to-7x.md), then copy the translated value to `plugins/UltiTools/pluginConfig/UltiTools-Kits/messages/<locale>.yml` using its new key and MiniMessage syntax. Neither the old `lang/` entries nor their `%s` arguments are migrated automatically.

升级前备份 `kits/` 和领取记录。不要依赖旧服务器读取升级后保存的物品；回滚时请用升级前的备份。礼包标题和说明仍接受 `&` 颜色码。若修改过旧翻译，在[迁移对照表](docs/migration-6x-to-7x.md)中找到旧原句，将对应的新键和值放入 `plugins/UltiTools/pluginConfig/UltiTools-Kits/messages/<locale>.yml`，值改用 MiniMessage。旧 `lang/` 条目和其中的 `%s` 不会自动转换。

## Features / 功能

- **GUI Browser** - Inspect items and requirements before claiming. Paid kits ask for confirmation. The plain dialog works without the optional pack. / 领取前可查看物品与条件，收费礼包需确认价格。未安装材质包也可使用普通对话框。
- **GUI Editor** - In-game kit content editor for admins / 游戏内礼包内容编辑器
- **Economy Integration** - Vault economy support for kit pricing / Vault 经济系统支持
- **Cooldowns** - Per-kit cooldown timers, one-time kits / 每礼包冷却计时器，一次性礼包
- **Level Requirements** - Minimum player level to claim / 最低玩家等级限制
- **Permissions** - Per-kit permission nodes / 每礼包权限节点
- **Commands on Claim** - Execute player and console commands when kits are claimed / 领取时执行命令
- **YAML Configuration** - One file per kit in `kits/` folder / 每礼包一个 YAML 配置文件
- **i18n** - Chinese and English language support / 中英文支持

## Commands / 命令

| Command | Description | Permission |
|---------|-------------|------------|
| `/kits` | Open kit browser GUI / 打开礼包浏览器 | `ultikits.kits.use` |
| `/kits claim <name>` | Claim a kit / 领取礼包 | `ultikits.kits.use` |
| `/kits list` | List all kits / 列出所有礼包 | `ultikits.kits.use` |
| `/kits edit <name>` | Open kit editor GUI / 编辑礼包内容 | `ultikits.kits.use` + `ultikits.kits.admin` |
| `/kits create <name>` | Create kit from inventory / 从物品栏创建礼包 | `ultikits.kits.use` + `ultikits.kits.admin` |
| `/kits delete <name>` | Delete a kit / 删除礼包 | `ultikits.kits.use` + `ultikits.kits.admin` |
| `/kits reload` | Reload kit configurations / 重新加载配置 | `ultikits.kits.use` + `ultikits.kits.admin` |

The browser loads claim history in the background when you open the list, turn a page or return to the list. Details use the same history. Claiming always checks current records. If loading fails, try `/kits` again.

打开列表、翻页或返回列表时，浏览器会在后台读取领取记录。详情沿用列表的记录，领取时会重新核实。读取失败时，请重试 `/kits`。

If the inventory changes during delivery, check chat after closing the result dialog. Any items that no longer fit drop at your feet for you to pick up.

若发放过程中背包空间发生变化，请关闭结果窗口查看聊天提示。放不下的物品会掉在脚下，只有你能拾取。

If a kit's stored `items` cannot be read, `/kits edit` does not open it and leaves the kit file unchanged. Restore the
file from a backup, or set `items: ""` to start with an empty kit, then run `/kits reload`.

如果礼包保存的 `items` 无法读取，`/kits edit` 不会打开它，礼包文件保持不变。请从备份恢复该文件，或把它改为 `items: ""`
以从空礼包开始，然后执行 `/kits reload`。

In `/kits edit`, **Cancel** is at the bottom left and **Save** at the bottom right. Only plain left or right clicks activate these buttons. Hover over the center book for the full kit name and description.

`/kits edit` 底栏左侧为**取消**，右侧为**保存**。两个按钮只响应普通左键或右键点击。悬停在中间的书上可查看礼包全名和描述。

The editor shows at most 45 item stacks. `/kits edit` does not open a kit that stores more and leaves the kit file
unchanged; the kit can still be listed and claimed. To change its contents, back up the kit file outside the
`kits/` folder, replace the whole `items` value in the original with `""` and run `/kits reload`. Then run
`/kits edit <name>`, put in the new items and click Save. The other settings and the claim records stay as they were.
Until you save, nobody can claim the kit.

编辑器最多显示 45 组物品。礼包保存的物品超过 45 组时，`/kits edit` 不会打开它，礼包文件保持不变，仍可列出和领取。
如需更换内容，请先把礼包文件备份到 `kits/` 文件夹之外，再把原文件中 `items` 的整个值改为 `""`，
执行 `/kits reload`；再执行 `/kits edit <名字>`，放入新物品并点击保存。其他设置和领取记录保持不变。保存之前没有人能领取这个礼包。

## Permissions / 权限

| Permission | Description |
|-----------|-------------|
| `ultikits.kits.use` | Every `/kits` command; enough on its own to browse, claim and list / 所有 `/kits` 命令都需要；单独拥有即可浏览、领取、列出礼包 |
| `ultikits.kits.admin` | Admin kit management (create, edit, delete, reload), together with `ultikits.kits.use` / 管理员礼包管理，需同时拥有 `ultikits.kits.use` |

## Kit Configuration / 礼包配置

Store one YAML file per kit in `kits/`. Startup and reload use case-sensitive filename order. New kits appear at the end of the list until the next reload or restart. If files define the same kit, the last valid file wins. Resolve duplicates before saving or deleting that kit.

每个礼包在 `kits/` 下使用一个 YAML 文件。启动和重载时按文件名升序加载，区分大小写。新建的礼包先排在列表末尾，下次重载或重启后才按文件名排列。多个文件定义同一礼包时，最后一个有效文件生效。保存或删除该礼包前请先解决文件冲突。

```yaml
displayName: "&a&lStarter Kit"
description:
  - "&7Basic items for new players"
  - "&7新手基础物品"
icon: CHEST
price: 0
levelRequired: 0
permission: ""
reBuyable: false
cooldown: 0
playerCommands: []
consoleCommands:
  - "say {player} claimed the starter kit!"
items: "" # Base64 serialized - managed via /kits create or /kits edit
```

| Field | Type | Description |
|-------|------|-------------|
| `displayName` | String | Display name with color codes / 显示名称（支持颜色代码） |
| `description` | List | Lore lines with color codes / 描述行 |
| `icon` | String | Material name for GUI icon / GUI 图标材质名 |
| `price` | Double | Cost to claim (0 = free; never negative or non-numeric: such a value is refused with a warning and `0` is used) / 领取费用（0 = 免费；不能为负或非数字，否则会被警告并改用 0） |
| `levelRequired` | Int | Minimum player level (never negative or non-numeric: such a value is refused with a warning and `0` is used) / 最低玩家等级（不能为负或非数字，否则会被警告并改用 0） |
| `permission` | String | Required permission node / 所需权限节点 |
| `reBuyable` | Boolean | Can be claimed multiple times / 是否可重复领取 |
| `cooldown` | Long | Cooldown in seconds between claims (never negative or non-numeric: such a value is refused with a warning and `0` is used) / 领取冷却时间（秒；不能为负或非数字，否则会被警告并改用 0） |
| `playerCommands` | List | Commands run as the player / 以玩家身份执行的命令 |
| `consoleCommands` | List | Commands run from console / 以控制台执行的命令 |
| `items` | String | Base64 serialized items (auto-managed) / Base64 序列化物品 |

## Known limitations / 已知限制

Kit items that do not fit in the inventory during a claim, and items the editor returns to an administrator whose
inventory is full, land at that player's feet. Only that player can pick them up. A hopper can still collect them, and
they disappear after the usual time for items on the ground. Mobs do not pick them up, but the server does not save this
part: after the chunk unloads or the server restarts, they can. If an administrator dies without `keepInventory` while
the editor is open, their items in it join the ordinary death drops, which anyone can pick up. An item still on the cursor when the editor
closes is handled by the server's usual rules, as with any other inventory window, and is not reserved for the player.

领取礼包时背包放不下的物品，以及管理员背包已满时编辑器退还的物品，会掉落在该玩家脚下，只有该玩家能捡起。漏斗仍可收走它们，
它们也会像其他地上的物品一样到时间消失。生物不会捡起它们，但服务器不保存这一项：区块卸载或服务器重启后，生物就可以捡起。
管理员打开编辑器时死亡且没有开启 `keepInventory`，编辑器里属于该管理员的物品会并入普通死亡掉落，任何人都能捡起。
关闭编辑器时仍拿在光标上的物品由服务器按原版规则处理，与其他物品界面相同，不会设为只有该玩家能捡起。

If a player dies and respawns while a slow database is still loading `/kits`, the kit list still opens after the
respawn. Items and payments are not affected.

数据库较慢、`/kits` 还在读取时，玩家若死亡并重生，礼包列表仍会在重生后打开。物品和扣款不受影响。

Reward commands run one tick after a successful claim. Unloading UltiKits before that tick cancels pending
reward commands; the claim record, payment, and items already delivered are not rolled back.

礼包领取成功后一刻才运行奖励命令。在此之前卸载 UltiKits 会取消尚未运行的命令；已写入的领取记录、扣款和已发物品不会回滚。

A player who disconnects right after claiming, before that tick, may not get the reward commands. `playerCommands`
do not run, and the server log gets a WARN naming the kit, the command and the player. `consoleCommands` still run,
but a command aimed at a player who is no longer online usually does nothing; it is logged only when the server reports
that it did not run. In both cases the claim stands: the claim record, payment, and items already delivered are not
undone or refunded. The log records whether a command could be scheduled and whether the server reported that it did
not run, not whether the player got the reward: a console command can run, give an offline player nothing and log
nothing, and a command that could not be scheduled is logged although it never reached the server. Treat the log as
a lead only; before giving owed rewards by hand, check what the player actually received.

玩家领取后在这一刻之前立即下线时，奖励命令可能不生效。`playerCommands` 不会运行，服务器日志记录一条 WARN，写明礼包、
命令和玩家；`consoleCommands` 仍会运行，但针对已下线玩家的命令通常不起作用，只有服务器报告命令未执行时才记日志。两种
情况下领取都成立：已写入的领取记录、扣款和已发物品不撤销、不退款。日志记录的是命令能否调度、服务器是否报告未执行，
而不是玩家是否拿到奖励：控制台命令可能照常运行、对离线玩家毫无效果却不留日志，而无法调度的命令根本没交给服务器也会
记录。日志只能作为线索；手动补发前，请先核对玩家实际拿到了什么。

On supported filesystems, explicit `/kits create` and editor Save actions use `CrashSafeYamlFiles`. A new kit is
published as a complete file with permissions `0600` (only its owner can read/write it); an edit changes only `items`,
preserving all unrelated bytes, the existing nine POSIX permission bits, owner and group. A semantic no-op does not
replace the file. A changed edit replaces the inode: hard-link aliases keep their old contents instead of following it.

在支持的文件系统上，显式 `/kits create` 和编辑器保存使用 `CrashSafeYamlFiles`。新礼包以 `0600` 权限发布完整文件
（仅所有者可读写）；编辑只修改 `items`，保留其他字节、原有九位 POSIX 权限、所有者和组。值未改变时不替换文件；
实际修改会替换 inode（文件身份），其他硬链接仍保留旧内容，不会跟随修改。

On Windows (or a filesystem whose parent/target exposes a Java ACL view or has no POSIX attribute view), kit files
fall back to an ordinary write without crash-safe protection. Editor saves use `OperatorFiles.write`, retaining
snapshot and unrelated-byte checks; creation uses the previous exclusive-claim-then-YAML-save path, so a crash can
leave an empty or partial file. Each successful create/save logs one WARN naming the file and the unsupported
capability. This is a compatibility choice, not a crash-safe fallback after a refused or failed publication.

Windows（或父目录、目标文件暴露 Java ACL 视图或没有 POSIX 属性视图的文件系统）上的礼包文件会退回不提供崩溃安全
保护的普通写入。编辑器使用 `OperatorFiles.write`，仍保留快照和其他字节检查；创建恢复为先排他占用文件再保存 YAML，
崩溃时可能留下空文件或残缺文件。每次成功创建或保存都记录一条 WARN，列出文件和不支持的能力。这是兼容性选择，
不会在安全发布被拒绝或失败后换个入口重试。

Crash-safe publication requires ordinary files on the default local POSIX filesystem with native atomic rename/link.
Kit files must be owned by, and writable by, the account running the server. A file created/uploaded as another user
(for example `root`) can load but fail editor Save: read-only files are refused; a failure to preserve a foreign
owner/group gives `Error saving kit`, with the exception class and reason in the log. On POSIX, fix ownership with
`chown <server-user> kits/<name>.yml` and grant that account write access, then `/kits reload` and reopen the editor.
Final symlinks, changed files and existing create entries do not trigger the ordinary writer. If attribute reads,
staging, owner/group preservation or atomic publication fails on a supported layout, the operation fails without
an in-place/copy retry: existing file contents and the loaded kit are unchanged. Do not use a layout that depends on
preserving hidden/default ACLs, xattrs, security labels, special permission bits, creation times, inode identity or
hard-link relationships; use ordinary kit files and independent backups. Not every incompatible layout is detectable.

崩溃安全发布要求普通文件位于支持原生原子 rename/link 的默认本地 POSIX 文件系统。礼包文件必须由服务器运行账号拥有，
且该账号有写权限。由其他用户（例如 `root`）创建或上传的文件可能可以加载，但无法从编辑器保存：只读文件会被拒绝；
保留其他所有者或组失败时显示保存错误，日志记录异常类名及原因。在 POSIX 上可用 `chown <服务器账号> kits/<名称>.yml`
修复所有者并赋予该账号写权限，再执行 `/kits reload` 并重新打开编辑器。末尾符号链接、磁盘冲突和已存在的创建目标不会
触发普通写入。在支持的布局上读取属性、暂存、保留所有者或组、原子发布失败时，操作失败，不会改用原地写入或复制重试；
原文件内容和已加载礼包不变。不要使用依赖隐藏或默认 ACL、扩展属性、安全标签、特殊权限位、创建时间、文件身份或硬链接
关系的布局；请使用普通礼包文件并保留独立备份。并非所有不兼容布局都能被检测。

Only on the crash-safe path, with a functioning OS/filesystem, a process crash leaves old/absent or complete-new content.
This is not a power-loss, remote-storage or multi-file transaction guarantee. A crash may leave a sibling named
`<name>.yml.ultitools-stage-<32 lower-case hex>.tmp`; no startup scan or automatic recovery promotes or deletes it.
Protect it like the kit file. Stop competing writers and the server, inspect the target and the named temporary
file, and delete only a temporary file known to be unneeded; otherwise keep it and restore an independently trusted
backup or explicitly recreate the kit. Do not edit kit files concurrently with create/save: there is no cross-process
lock, and a change between creation and its snapshot read may be adopted. After external edits, run `/kits reload`
and close/reopen old editors before saving. The automatic first-start `starter.yml` copy is unchanged and keeps the
shipped resource's comments; it is not an explicit operator action and does not use this helper.

仅在崩溃安全路径上，操作系统和文件系统正常时，进程崩溃后最终文件是旧内容、不存在或完整新内容；这不是断电、
远程存储或多文件事务保证。崩溃可能遗留同目录的 `<name>.yml.ultitools-stage-<32 位小写十六进制>.tmp`，启动时不会扫描、
提升或自动删除它。请像保护礼包文件一样保护它；先停止其他写入者和服务器，检查目标文件与该临时文件，只删除确认不再需要
的临时文件，否则保留它并使用独立可信备份恢复，或显式重新创建礼包。创建和保存时不要并发手改礼包文件：没有跨进程锁，
创建完成到读取快照之间的外部修改也可能成为初始快照。外部修改后先执行 `/kits reload`，关闭并重新打开旧编辑器再保存。
首次启动自动复制的 `starter.yml` 保持不变，保留随包资源的注释；它不是管理员显式操作，不使用此 helper。

## Soft Dependencies / 可选依赖

- **Vault** - Economy integration for kit pricing
- **PlaceholderAPI 2.12.3 or later / 或更高版本** — the older 2.11.6 does not load / 旧版 2.11.6 无法加载

## UltiTools-API Features Used

- `@Service` + constructor injection (IoC)
- `@UltiToolsModule` plugin registration
- `@CmdExecutor` / `@CmdMapping` command system
- `@ConfigEntity` / `@ConfigEntry` / `@Range` config validation
- `BaseDataEntity` + `@Table` / `@Column` ORM
- Query DSL (`operator.query().where("x").eq(y).list()`)
- `DataOperator<T>` for claim persistence
- `Messages` with per-recipient translations
- `UiPage` and `Layout` for browsing, `DeclarativeGui` for the editable chest
