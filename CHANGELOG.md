# Changelog

All notable changes to this project are documented in this file.
Format based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

本文件记录本项目的所有重要更改，格式基于 [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)。

## [5.1.2] - 2027-01-02

### Fixed

- Opening or paging through `/kits` now loads claim history once per list page in the background. Details and payment confirmation reuse that page's history. If loading fails, the player gets a retry message and the server logs the error.

### Known limitations

- If a player dies and respawns while a slow database is still loading `/kits`, the kit list still opens after the respawn. Items and payments are not affected.

### 修复

- 打开或翻看 `/kits` 时，每个列表页只在后台读取一次领取记录。详情和付款确认沿用该页的记录。读取失败时，玩家会收到重试提示，服务器会记录异常。

### 已知限制

- 数据库较慢、`/kits` 还在读取时，玩家若死亡并重生，礼包列表仍会在重生后打开。物品和扣款不受影响。

## [5.1.1] - 2027-01-01

### Fixed

- In `/kits edit`, only plain left or right clicks activate Save and Cancel. Inventory shortcuts leave the editor open with your changes pending.
- Kits load in case-sensitive filename order on startup and reload. If multiple files define the same kit, the last file that loads successfully wins. For example, `vip.yml` wins over `VIP.yml` when both are valid. Check the console for duplicate kit warnings before upgrading because a different file may take effect than in 5.1.0. Keep only one file per kit to enable editing and deletion.

### 修复

- 在 `/kits edit` 中，只有普通左键或右键点击才能保存或取消。使用背包快捷键时，窗口保持打开，未保存的编辑内容保留。
- 启动和重载时按文件名升序加载礼包，区分大小写。同一礼包有多个文件时，最后一个成功加载的文件生效。例如，`VIP.yml` 和 `vip.yml` 都有效时，以 `vip.yml` 为准。升级前请查看控制台的礼包重名警告，同一礼包有多个文件时，升级后生效的文件可能与 5.1.0 不同。每个礼包只保留一个文件后才能编辑保存或删除。

## [5.1.0] - 2027-01-01

Requires UltiTools-API 7.15.0 or later. To upgrade from 5.0.0, stop the server, back up your settings, `kits/` and claim records, replace the UltiKits JAR and restart. No settings, kit files or claim records need conversion. For earlier versions, read the 5.0.0 section first.

### Changed

- **Save and Cancel have switched places in `/kits edit`.** Cancel is now at the bottom left (slot 45) and Save at the bottom right (slot 53).
- The editor title is now dark blue. If a long name is shortened in the title, hover over the book in the middle of the bottom row to see the full name. Your configured kit names and translations are left intact.
- Plain dialog buttons and detail text are now white. Kit descriptions and custom item names appear without their configured colors in these dialogs. Custom kit names and list tooltips retain their colors.

### Known limitations

The kit details panel currently shows English names for items without custom names. Hover over an item to see its name in your client's language. Enchantment names on enchanted books and potion effect names remain in English both on the panel and in the tooltip.

### 中文

需要 UltiTools-API 7.15.0 或更高版本。从 5.0.0 升级时，请停服，备份设置、`kits/` 和领取记录，替换 UltiKits JAR 后启动。设置、礼包文件和领取记录都无需修改。从更早版本升级，请先阅读 5.0.0 一节。

### 变更

- **`/kits edit` 中的保存和取消已对调。** 左下角（槽位 45）是取消，右下角（槽位 53）是保存。
- 编辑器标题改为深蓝色。标题中的长名称若被截短，可将鼠标移到底栏中央的书上查看全名。服主自定义的礼包名和翻译不会被覆盖。
- 普通对话框的按钮和详情正文改用白字，礼包描述和物品自定义名的颜色在这里不显示。自定义礼包名和列表悬停提示保留原色。

### 已知限制

礼包详情面板中，没有自定义名称的物品暂时显示英文名。将鼠标移到物品上即可看到客户端语言对应的名称。附魔书的附魔名和药水效果名在面板和悬停提示中都显示英文。

## [5.0.0] - 2026-12-31

Requires UltiTools-API 7.15.0 or later (previously 7.8.0). Stop the server, back up your settings, `kits/` and claim records, replace both the UltiTools and UltiKits JARs, then start the server. Upgrading from 4.0.2 or 4.0.3 requires no changes to settings, kit files or claim records. If you use an earlier version, first read the sections newer than your version in this order:

1. [2.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#400---2026-12-24)
5. [4.0.1](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#401---2026-12-25)
6. [4.0.2](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#402---2026-12-25)

### Kit browser

- Open a kit in `/kits` to check its item stacks, price, cooldown and requirements. In the browser, paid kits charge you only after you confirm the displayed price. Cancel comes before the payment button, which shows the amount. The plain dialog and optional panel run the same checks. The kit editor is unchanged.
- If your client cannot display dialogs, use `/kits list` to see available kits and `/kits claim <name>` to claim one. The claim command still charges for paid kits without a confirmation screen.
- In the plain list, hover over a kit name to see its price and status. The panel shows prices on kit cards, previews three item stacks per detail page and shows progress if you are below the required level. Items without a static sprite use substitute artwork.
- `kits_per_page` still accepts 7–28. Values above 8 show 8 kits per page.

### Optional resource pack

After someone first opens a panel or dialog on the server, players may be asked to download the pack on subsequent joins. Players already online need to reconnect to see the prompt. They can decline and use the plain dialog. To disable the panel, set `mode` under `dialog-panel` to `"off"` in `plugins/UltiTools/config.yml`. Framework upgrades do not add this section to existing files. Add it if missing, then run `/ul reload`.

### Custom translations

5.0.0 adds 28 translation keys and removes none. Here are some of the new keys.

- The panel list uses `kits.panel.count` and `kits.panel.select`, with `kits.panel.free` for the short free label. The plain list uses `kits.gui.choose`.
- On the plain payment screen, `kits.panel.cancel` returns to kit details and `kits.panel.leave` closes the dialog.
- Singular forms use `kits.panel.count_one`, `kits.panel.missing_one` and `kits.reload.success_one`.

### 升级说明

UltiTools-API 最低版本从 7.8.0 提升至 7.15.0。请先停服，备份配置、`kits/` 和领取记录，再替换 UltiTools 和 UltiKits 的两个 JAR，最后启动服务器。从 4.0.2 或 4.0.3 升级无需修改配置、礼包文件或领取记录。从更早的版本升级时，请先按以下顺序阅读比当前版本新的章节。

1. [2.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#400---2026-12-24)
5. [4.0.1](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#401---2026-12-25)
6. [4.0.2](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#402---2026-12-25)

### 礼包浏览

- 在 `/kits` 中打开礼包即可查看物品、价格、冷却时间和领取条件。付费礼包要确认页面显示的价格后才会扣款。付款页先列出取消按钮，再列出标有金额的支付按钮。普通对话框和可选面板执行相同的检查。礼包编辑器不变。
- 如果客户端无法显示对话框，可以用 `/kits list` 查看可用礼包，用 `/kits claim <名字>` 领取。用命令领取付费礼包时仍会直接扣款，没有确认页。
- 在普通列表中，将鼠标悬停在礼包名称上即可查看价格和状态。面板的礼包卡片直接显示价格，详情页每页预览三组物品，等级不足时显示进度。没有静态图标的物品使用替代图案。
- `kits_per_page` 仍接受 7–28，大于 8 时每页显示 8 个礼包。

### 可选材质包

服务器上第一次有人打开面板或对话框后，玩家再进服时才可能收到下载材质包的询问。当时在线的玩家需要重新进服才能看到提示。拒绝后仍可使用普通对话框。要关闭面板，请在 `plugins/UltiTools/config.yml` 中将 `dialog-panel` 下的 `mode` 设为 `"off"`。框架升级不会自动在已有配置中添加这一节。若缺少这一节，请手动添加，改完执行 `/ul reload`。

### 自定义翻译

5.0.0 新增了 28 个翻译键，没有删除旧键。以下是部分新增键。

- 面板列表使用 `kits.panel.count` 和 `kits.panel.select`，免费短标签使用 `kits.panel.free`。普通列表使用 `kits.gui.choose`。
- 普通付款页中，`kits.panel.cancel` 返回礼包详情，`kits.panel.leave` 关闭对话框。
- 单数形式使用 `kits.panel.count_one`、`kits.panel.missing_one` 和 `kits.reload.success_one`。

## [4.0.3] - 2026-12-26

Requires UltiTools-API 7.8.0 or later.

When updating from an older version, first read each of these changelog sections that is newer than your version, in
this order:

1. [2.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#400---2026-12-24)
5. [4.0.1](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#401---2026-12-25)
6. [4.0.2](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#402---2026-12-25)

需要 UltiTools-API 7.8.0 或更高版本。

从更早的版本升级时，请先按下面的顺序，阅读更新日志里比你当前版本新的每一节：

1. [2.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#400---2026-12-24)
5. [4.0.1](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#401---2026-12-25)
6. [4.0.2](https://github.com/UltiKits/UltiKits/blob/v4.0.3/CHANGELOG.md#402---2026-12-25)

### Changed

- When a player claims a kit and part of it does not fit in the inventory, the items dropped at their feet can now be picked up only by that player. Before, any player could pick them up. A kit that does not fit is still refused before anything is charged; items are dropped only when the inventory fills up during the claim, for example because another plugin adds items to it.
- 玩家领取礼包时，背包放不下而掉落在脚下的物品，现在只有该玩家能捡起。此前任何玩家都能捡起。放不下的礼包仍会在扣费前拒绝领取；只有在领取过程中背包被占满时才会掉落，例如其他插件往背包里放了物品。
- When the kit editor closes without saving and an administrator's own items do not fit back in their inventory, the items dropped at their feet can now be picked up only by that administrator. If the administrator dies without `keepInventory`, those items still join the ordinary death drops.
- 礼包编辑器未保存就关闭时，管理员自己的物品如果放不回背包，掉落在脚下的部分现在只有该管理员能捡起。管理员死亡且没有开启 `keepInventory` 时，这些物品仍并入普通死亡掉落。
- Mobs no longer pick up these two kinds of dropped items, until the chunk unloads or the server restarts. Hoppers can still collect them.
- 生物不再捡起这两种掉落的物品，但区块卸载或服务器重启后又可以捡起。漏斗仍可收走它们。
- An item still on the cursor when the editor closes is not part of this change. The server handles it by its usual rules, as with any other inventory window.
- 关闭编辑器时仍拿在光标上的物品不在这次改动内，由服务器按原版规则处理，与其他物品界面相同。

## [4.0.2] - 2026-12-25

Requires UltiTools-API 7.8.0 or later.

**Check before updating:**

- **Kits that store more than 45 item stacks:** they can still be listed and claimed, but `/kits edit` no longer opens
  them. If you saved such a kit in the editor of an older version, the stacks after the 45th are already gone; restore
  the kit file from a backup. To change the contents of such a kit:
  1. Back up the kit file outside the `kits` folder, because every `.yml` file in that folder loads as a kit. Replace the
     whole `items` value in the original with `""`, then run `/kits reload`. Until you save new items, nobody can claim
     the kit and nothing is charged.
  2. Run `/kits edit <name>`, put in the new items (up to 45 stacks) and click Save. The other settings and the claim
     records stay as they were.
- **A customized `kits.log.deserialize_failed`:** kits no longer use this text. When a kit's items cannot be read, the
  console error now uses `kits.log.kit_items_unreadable`. Write your text again under the new key; it can use `<kit>`,
  `<file>` and `<reason>`.

When updating from an older version, first read each of these changelog sections that is newer than your version, in
this order:

1. [2.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.2/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiKits/blob/v4.0.2/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.2/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.2/CHANGELOG.md#400---2026-12-24)
5. [4.0.1](https://github.com/UltiKits/UltiKits/blob/v4.0.2/CHANGELOG.md#401---2026-12-25)

需要 UltiTools-API 7.8.0 或更高版本。

**升级前先检查：**

- **保存了超过 45 组物品的礼包：** 仍可列出和领取，但 `/kits edit` 不再打开它。如果你在旧版本的编辑器里保存过这种礼包，
  第 45 组之后的物品已经丢失，请从备份恢复礼包文件。要更换这种礼包的内容：
  1. 把礼包文件备份到 `kits` 文件夹之外，因为该文件夹里的每个 `.yml` 文件都会作为礼包加载。把原文件中 `items` 的整个值改为 `""`，
     然后执行 `/kits reload`。保存新物品之前，没有人能领取这个礼包，也不会扣费。
  2. 执行 `/kits edit <名字>`，放入新物品（最多 45 组），点击保存。其他设置和领取记录保持不变。
- **自定义过 `kits.log.deserialize_failed`：** 礼包不再使用这条文案。礼包物品无法读取时，控制台错误日志现在使用
  `kits.log.kit_items_unreadable`。请在新键下重新写一遍，可以使用 `<kit>`、`<file>` 和 `<reason>`。

从更早的版本升级时，请先按下面的顺序，阅读更新日志里比你当前版本新的每一节：

1. [2.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.2/CHANGELOG.md#200---2026-10-21)
2. [2.1.0](https://github.com/UltiKits/UltiKits/blob/v4.0.2/CHANGELOG.md#210---2026-11-09)
3. [3.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.2/CHANGELOG.md#300---2026-12-07)
4. [4.0.0](https://github.com/UltiKits/UltiKits/blob/v4.0.2/CHANGELOG.md#400---2026-12-24)
5. [4.0.1](https://github.com/UltiKits/UltiKits/blob/v4.0.2/CHANGELOG.md#401---2026-12-25)

### Fixed

- `/kits edit` no longer opens a kit that stores more item stacks than the editor can show (45). Before, Save kept only the stacks it showed and deleted the rest. The administrator is now told how many stacks the kit has and what to do, and the kit file is not changed. Listing and claiming such a kit work as before. The text can be customized as `kits.editor.too_many_items`.
- 礼包保存的物品超过编辑器能显示的 45 组时，`/kits edit` 不再打开该礼包。此前点击保存只会保留显示出来的物品，其余会被删除。现在会告知管理员礼包有多少组物品、该怎么办，礼包文件不会改变。列出和领取这种礼包与之前一样。文案可通过 `kits.editor.too_many_items` 自定义。
- When a kit's stored items cannot be read, the console error now names the kit and its file. The text can be customized as `kits.log.kit_items_unreadable`.
- 礼包保存的物品无法读取时，控制台错误日志现在会写明是哪个礼包和哪个文件。文案可通过 `kits.log.kit_items_unreadable` 自定义。

## [4.0.1] - 2026-12-25

Requires UltiTools-API 7.8.0 or later. If you are upgrading from a version earlier than 4.0.0, read the 4.0.0 upgrade notes first.

需要 UltiTools-API 7.8.0 或更高版本。从 4.0.0 以前的版本升级，请先阅读 4.0.0 的升级说明。

### Fixed

- `/kits edit` no longer opens a kit whose stored items cannot be read. Before, the editor could open empty, and Save then replaced the stored items. The administrator is now told why, and the kit file is not changed. The text can be customized as `kits.editor.items_unreadable`.
- 礼包保存的物品无法读取时，`/kits edit` 不再打开该礼包。此前编辑器可能以空白状态打开，点击保存就会覆盖原有物品。现在会告知管理员原因，礼包文件不会改变。文案可通过 `kits.editor.items_unreadable` 自定义。
- When a player meets all other claim conditions, claiming a kit whose stored items are damaged now always answers `Kit is empty`. Otherwise the reply still names the condition that is not met, such as permission, level, balance or cooldown. Some kinds of damage used to show `Command execution failed` with an internal error. Nothing is charged or recorded, as before.
- 玩家满足其他所有领取条件时，领取物品数据损坏的礼包现在一律提示「礼包内容为空」。不满足时，仍提示未满足的条件，例如权限、等级、余额或冷却时间。此前某些损坏会显示「命令执行出错」和内部错误。与之前一样，不扣费，也不记录领取。
- Tab completion for `/kits claim` suggests only the kits that `/kits list` shows to that player. Completion for `/kits edit` and `/kits delete` is unchanged.
- `/kits claim` 的 Tab 补全只列出该玩家在 `/kits list` 中能看到的礼包。`/kits edit` 和 `/kits delete` 的补全不变。

## [4.0.0] - 2026-12-24

### Changed

- Requires UltiTools-API 7.8.0 or later (`api-version: 780`, previously 7.1.0). An older framework refuses to load the module; upgrade the framework first. Kit files, claim data and settings need no migration.
- 需要 UltiTools-API 7.8.0 或更高版本（`api-version: 780`，原为 7.1.0）。更旧的框架会拒绝加载本模块，请先升级框架。礼包文件、领取数据和设置无需迁移。
- While the kit editor is open, clicking outside the window no longer drops the stack on the cursor, including the player's own unrelated items. The stack stays on the cursor. Q and Ctrl+Q over the player's own inventory still drop unrelated items. This follows a framework change made in UltiTools-API 7.3.0.
- 礼包编辑器打开时，点击窗口外不再丢出光标上的物品，玩家自己的无关物品也一样，物品会留在光标上。在下方背包按 Q 或 Ctrl+Q 仍可丢弃无关物品。此变化来自 UltiTools-API 7.3.0。
- With SQLite storage, UltiTools-API 7.8.0 no longer syncs every commit to disk by default. A power loss or operating system crash can lose the last few claim records; a server process crash does not. To sync every commit, set `sqlite.synchronous` to `FULL` in UltiTools' `config.yml` and restart.
- 使用 SQLite 存储时，UltiTools-API 7.8.0 默认不再对每次提交都强制落盘。断电或操作系统崩溃可能丢失最后几条领取记录，仅服务器进程崩溃则不会。如需每次提交都落盘，请在 UltiTools 的 `config.yml` 中将 `sqlite.synchronous` 设为 `FULL` 并重启。
- `price`, `cooldown` or `levelRequired` written as `.inf` or `.nan` in a kit file is now refused with a warning and read as `0`. **A kit with `price: .inf` therefore becomes free.** If you used an infinite value to stop players from claiming a kit, set a `permission` on it before upgrading.
- 礼包文件中写成 `.inf` 或 `.nan` 的 `price`、`cooldown`、`levelRequired` 现在会被拒绝：记录警告并按 `0` 处理。**因此 `price: .inf` 的礼包会变成免费。** 如果您用无穷大来阻止玩家领取，请在升级前改为给该礼包设置 `permission`。

### Fixed

- If a kit's price changes while a player has the kit browser open, clicking the kit no longer charges the new price unseen. The player is asked to reopen `/kits`, and nothing is charged. The text can be customized as `kits.claim.price_changed`.
- 玩家打开礼包浏览器期间礼包价格发生变化时，点击礼包不再直接按新价格扣款，而是提示重新打开 `/kits`，不扣任何费用。文案可通过 `kits.claim.price_changed` 自定义。
- An extremely large `cooldown` no longer overflows. In 3.0.0 it could count as already over, so the kit could be claimed again at once.
- 极大的 `cooldown` 不再溢出。在 3.0.0 中，它可能被当作冷却已结束，导致礼包可以立即重复领取。
- After a kit reload, a refusal in a browser that was already open shows the kit's current level requirement and cooldown instead of the old ones.
- 重载礼包后，在已打开的浏览器中领取被拒绝时，会显示当前的等级要求和冷却时间，而不是旧值。
- A claim refused just as the cooldown ends now shows zero seconds remaining instead of `Available`.
- 冷却恰好在领取被拒绝时结束，现在显示剩余 0 秒，不再显示「可领取」。

## [3.0.0] - 2026-12-07

### Changed

- Requires Paper 26.3, Java 25, UltiTools-API 7.1.0 (`api-version: 710`), and PlaceholderAPI 2.12.3 or later if installed. Back up kit files and claim data before upgrading. Do not rely on 6.x reading items written by Paper 26.3; restore the backup for a rollback. Look up custom `lang/` text in [the migration table](docs/migration-6x-to-7x.md), then put it under the new key in `plugins/UltiTools/pluginConfig/UltiTools-Kits/messages/<locale>.yml` using MiniMessage.
- 需要 Paper 26.3、Java 25、UltiTools-API 7.1.0（`api-version: 710`）；若安装 PlaceholderAPI，需 2.12.3 或更高。升级前备份礼包文件及领取数据；不要依赖 6.x 读回 Paper 26.3 写出的物品，回滚时恢复备份。请按[迁移对照表](docs/migration-6x-to-7x.md)手动把旧 `lang/` 自定义文案以新键和 MiniMessage 写到 `plugins/UltiTools/pluginConfig/UltiTools-Kits/messages/<locale>.yml`。
- The framework now rejects player-only subcommands from the server console with its unknown-command reply followed by `/kits help`. The bare `/kits` console command still says it can only run in game. / 控制台执行玩家专用子命令，框架提示「未知指令」并列出 `/kits help`；裸 `/kits` 仍提示仅游戏内可用。
- Ordinary clicks and Shift-clicks still move real items in the editor. The gesture table below lists the differences. / 编辑器普通点击和 Shift 点击仍搬运实物，手势变化见下表。

- On Windows (or a filesystem with a Java-exposed ACL view or no POSIX attribute view), kit files fall back to an
  ordinary write without crash-safe protection. Editor saves retain `OperatorFiles.write`'s snapshot and unrelated-byte
  checks; creation restores the exclusive-claim-then-save path and can leave an empty/partial file after a crash.
  Each successful operation logs one WARN naming the file and the unsupported capability.
- Windows（或暴露 Java ACL 视图或没有 POSIX 属性视图的文件系统）上的礼包文件会退回不提供崩溃安全保护的普通写入。
  编辑器保留 `OperatorFiles.write` 的快照和其他字节检查；创建恢复为先排他占用文件再保存，崩溃时可能留下空文件或残缺文件。
  每次成功操作记录一条 WARN，列出文件和不支持的能力。
- On supported filesystems, kit creation and explicit editor saves use UltiTools-API 6.4.0's `CrashSafeYamlFiles`.
  New files are published complete and exclusively at mode `0600`, without exposing an empty file. Editor saves
  change only `items` and refuse stale snapshots. Genuine refusals and staging/metadata/publication failures never
  trigger the ordinary writer. Existing reply texts and result mappings are retained, but read-only/foreign-owned
  files can now refuse/fail where the old writer succeeded; failures log their exception class and reason.
- 在支持的文件系统上，礼包创建和编辑器的显式保存使用 UltiTools-API 6.4.0 的 `CrashSafeYamlFiles`。新文件以 `0600`
  权限排他发布完整内容，不暴露空文件。编辑器只修改 `items` 并拒绝过期快照。真实拒绝和暂存、元数据或发布失败不会触发
  普通写入。回复文字和结果映射保留，但只读或由其他账号拥有的文件可能在旧 writer 成功的地方拒绝或失败；失败日志包含异常类名和原因。
- Crash-safe publication requires a local default POSIX filesystem with native atomic rename/link and no
  Java-exposed ACL view. Kit files must be owned by
  and writable by the server account. Edits preserve ordinary POSIX permissions and owner/group, but replace the
  inode; hard-link aliases retain old contents. See README's Known limitations. Process-crash completeness on this
  path is not a power-loss guarantee.
- 崩溃安全发布要求默认本地 POSIX 文件系统支持原生原子 rename/link，且不暴露 Java ACL 视图。
  礼包文件必须由服务器账号拥有且可写。编辑保留普通 POSIX 权限、所有者和组，但会替换 inode；硬链接别名仍保留旧内容。
  详情见 README 的已知限制；此路径在进程崩溃时的完整发布不等于断电安全保证。
- The automatic first-start `starter.yml` resource copy is unchanged, including its comments; it is not an explicit
  operator create/edit action (UltiKits/UltiTools-Reborn#890).
- 首次启动自动复制的 `starter.yml`（包括注释）保持不变；它不属于管理员显式创建或编辑操作（UltiKits/UltiTools-Reborn#890）。

### Fixed

- Two editors of one kit cannot both keep the same pre-filled items by saving in succession. The first save wins; an out-of-date editor closes without writing, takes back the withdrawn pre-fill, and returns the administrator's own deposits. The editor also prevents dropping pre-filled items that it must still be able to reclaim on cancellation.
- 同一礼包的两个编辑窗口不能先后保存并各自保留同一份预填物。先保存者成功；过期页面不写文件，关闭时归还玩家投入并收回取出的预填物。编辑器也会拒绝丢掉取消时必须收回的预填物。
- Closing an unchanged editor no longer mistakes the player's own matching stack for borrowed pre-fill if the inventory close listener is unavailable. / 即使库存关闭监听器未收到事件，关闭未更改的编辑器也不会误收玩家自己的同类物品。

### Known Limitations / 已知限制

- Unloading UltiKits before the tick after a successful claim cancels any pending reward commands. It does not undo the claim record, payment, or item delivery. / 领取成功后的下一刻之前卸载 UltiKits，会取消尚未执行的奖励命令，不回滚领取记录、扣款或物品发放。

### Editor Gestures: API 6.4.0 → 7.1.0 / 编辑器手势变化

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
| Drop cursor stack or one / 丢弃光标物品 | — | — | — | Module retains 6.x protection of withdrawn pre-fill; unrelated cursor items may still be dropped / 模块收口，保持 6.x 禁止丢出待回收预填物，无关物品可丢弃 |
| Left/right drag in one region / 单区左右拖动 | Kept; applies on next tick if cursor and grid still match / 保留，下一 tick 校验后分堆 | Remains blocked / 仍拒绝 | Native drag kept / 保留原版拖动 | — |
| Left/right drag across regions / 跨区左右拖动 | Upper-to-lower drag now cancelled / 跨上下区现取消 | Any drag through controls remains blocked / 涉控制行仍拒绝 | Upper-to-lower drag now cancelled / 跨上下区现取消 | — |
| Unsupported inputs / 其他不支持的输入 | Only defined gestures move items / 只按上述手势搬运 | Known non-double inputs can still activate controls without moving them / 已知非双击可触发控件 | Other actions cancelled / 其他动作取消 | Non-drop actions have no effect / 非丢弃动作不搬物品 |

## [2.1.0] - 2026-11-09

### Added

- Start-up compatibility check: on a server running Minecraft below 1.21 with UltiTools older than
  6.4.0, the module now refuses to load before registering any command, with the error
  `UltiKits needs UltiTools 6.4.0 or later on Minecraft versions below 1.21 (server: <version>, UltiTools: <version>). Please update UltiTools.`
  The UltiTools core and other modules keep running. Minecraft 1.21 and later stays supported on UltiTools 6.3.0
  and later. When either version cannot be read, the module logs a warning and starts anyway
  (UltiKits/UltiKits#58, UltiKits/UltiTools-Reborn#655).
- 启动兼容性检查：服务器运行低于 1.21 的 Minecraft 且 UltiTools 低于 6.4.0 时，本模块会在注册任何命令之前拒绝加载，并输出错误
  `Minecraft 低于 1.21 时，UltiKits 需要 UltiTools 6.4.0 或更高版本（服务器：<版本>，UltiTools：<版本>）。请更新 UltiTools。`
  UltiTools 核心和其他模块照常运行。Minecraft 1.21 及以上在 UltiTools 6.3.0 及以上仍受支持。任一版本号无法识别时，模块记录警告并照常启动
  （UltiKits/UltiKits#58，UltiKits/UltiTools-Reborn#655）。
- The repository now carries the MIT `LICENSE` file, and `pom.xml` declares the licence (UltiKits/UltiKits#50).
- 仓库新增 MIT `LICENSE` 文件，`pom.xml` 声明了该许可证（UltiKits/UltiKits#50）。

### Changed

- When the kit editor's Save refuses to write, the chat reply now reads `Kit <name> was not saved: its items could not
  be written safely. The file and the kit are unchanged; the server log names the reason.` The server log now tells a
  kit file that could not be read at load time (check file access, then `/kits reload`) apart from one that was not
  valid UTF-8 (save it as UTF-8, then `/kits reload`). What Save writes or refuses is unchanged (UltiKits/UltiKits#44).
- 礼包编辑器的保存被拒绝时，聊天回复改为 `礼包 <名称> 未保存：无法安全写入物品。文件和礼包均未改变，原因见服务器日志。`
  服务器日志现在区分加载时读取失败的礼包文件（检查文件访问权限后执行 `/kits reload`）与不是有效 UTF-8 的文件
  （另存为 UTF-8 后执行 `/kits reload`）。保存会写入或拒绝的内容不变（UltiKits/UltiKits#44）。
- The README and the 2.0.0 notes now state the upgrade order: upgrade UltiTools first, then replace this module's JAR
  (UltiKits/UltiKits#54, UltiKits/UltiKits#59).
- README 和 2.0.0 说明现在写明升级顺序：先升级 UltiTools，再更换本模块 JAR（UltiKits/UltiKits#54，UltiKits/UltiKits#59）。

## [2.0.0] - 2026-10-21

### Changed

- This version requires UltiTools 6.3.0 or later and declares `api-version: 630` in `plugin.yml`
  (the last release, 1.0.0, declared `620`). UltiTools 6.2.0 to 6.2.5 accepted the 1.0.0
  declaration; they now refuse the module at load, with a warning that the UltiTools version is
  outdated that names the module by its `plugin.yml` `name:`, `UltiTools-Kits`. Frameworks before
  6.2.0 already refused 1.0.0 (UltiKits/UltiTools-Reborn#544). Upgrade UltiTools to 6.3.0 or later
  before replacing this module's JAR.
- 本版本需要 UltiTools 6.3.0 或更高版本，并在 `plugin.yml` 中声明 `api-version: 630`（上一个发布版本 1.0.0
  声明的是 `620`）。UltiTools 6.2.0 至 6.2.5 会接受 1.0.0 的声明；现在它们会在加载时拒绝本模块，并给出 UltiTools
  版本过旧的警告，以 `plugin.yml` 的 `name:` 即 `UltiTools-Kits` 指代本模块。6.2.0 之前的框架本来就拒绝 1.0.0
  （UltiKits/UltiTools-Reborn#544）。更换本模块 JAR 前，请先将 UltiTools 升级到 6.3.0 或更高版本。

- `plugin.yml` now declares `identify-string: ultikits.kits`, the key of this module's entry in the
  UltiCloud catalogue. The framework's update check and `/upm update` skip a module that does not
  declare it, so this module now takes part in both: a later published version carrying the same key
  is reported at startup and can be installed with `/upm update` (UltiKits/UltiTools-Reborn#474).
- `plugin.yml` 现在声明 `identify-string: ultikits.kits`，即本模块在 UltiCloud 模块目录中的条目键。框架的更新检查和
  `/upm update` 会跳过未声明该键的模块，因此本模块现在会参与两者：带有同一键的更高发布版本会在启动时提示，
  并可用 `/upm update` 安装（UltiKits/UltiTools-Reborn#474）。

- The example kit created on first start now follows the server's `language`: an English server gets
  a `Starter Kit` with English lore, a Chinese one `新手礼包`, and a language the module has no
  example for gets the English one. Before, the one shipped example was Chinese under every language.
  Existing installs are not affected: the example is copied only when the kits folder does not exist
  yet (UltiKits/UltiKits#33).
- 首次启动时创建的示例礼包现在跟随服务器的 `language`：英文服务器得到英文说明的 `Starter Kit`，中文服务器得到
  `新手礼包`，模块没有示例的语言使用英文版。此前唯一的示例在任何语言下都是中文。已有安装不受影响：只有礼包文件夹尚不
  存在时才会复制示例（UltiKits/UltiKits#33）。
- Language keys were renamed from Chinese sentences to ASCII keys (for example `kits.claim.success`).
  This module's official language files (`lang/en.json` and `lang/zh.json` under
  `plugins/UltiTools/pluginConfig/UltiTools-Kits/`) belong to UltiTools: from UltiTools-API 6.3.0 an edited
  official file is restored to the shipped text at every start, its edited copy kept as a backup and
  named in the server log, so edits made there are not kept. Reloading the module with
  `/ul reload UltiTools-Kits` can also restore the official language file being loaded. On the first
  upgrade, an older official file whose bytes differ from the shipped file may be backed up and
  restored with a warning even if it was never edited by hand. To customise messages, copy the official
  file under a new name that starts with its language code and a hyphen and holds only ASCII letters, digits,
  `_` and `-` (`en.json` to `en-myserver.json`), edit the copy against the new keys, and set
  `language: en-myserver` in `plugins/UltiTools/config.yml` (one setting for the framework and every module).
  Messages the copy lacks come from the official file its name starts with (`en` here), and a module with no
  file under that name uses the official language matching the prefix when it ships it, otherwise its official `en`.
  A server whose language files were never edited needs no action.
- 语言键已从中文句子改为 ASCII 键（例如 `kits.claim.success`）。本模块的官方语言文件
  （`plugins/UltiTools/pluginConfig/UltiTools-Kits/` 下的 `lang/en.json` 和 `lang/zh.json`）归 UltiTools 所有：
  自 UltiTools-API 6.3.0 起，被修改过的官方文件会在每次启动时恢复为自带内容，修改过的副本作为备份保留并在服务器日志中注明，
  因此在其中所做的修改不会保留。执行 `/ul reload UltiTools-Kits` 重载模块时，也可能恢复正在加载的官方语言文件。
  首次升级时，只要旧官方文件与自带文件的字节不同，即使从未手动修改，也可能被备份、恢复并产生警告。
  要自定义消息，请把官方文件复制为以语言代码加连字符开头、只含 ASCII 字母、数字、`_` 和 `-` 的新名称
  （`zh.json` → `zh-myserver.json`），按新键修改副本，然后在 `plugins/UltiTools/config.yml` 中设置 `language: zh-myserver`
  （框架和所有模块共用这一个设置）。副本中没有的消息取自名称开头对应的官方文件（此处为 `zh`），没有该名称文件的模块若自带该前缀对应的官方语言则使用它，否则使用其官方 `en`。从未改过语言文件的服务器无需任何操作。

### Removed

- The "Error claiming kit" message and the claim outcome behind it were removed: no claim ever
  produced that outcome, so the message could not be shown. Every claim outcome keeps its own reply.
  An operator who translated the `kits.claim.error` entry can drop it (UltiKits/UltiKits#27).
- 删除了「领取礼包时发生错误」消息及其背后的领取结果：没有任何领取会产生这个结果，因此该消息从来无法显示。每种领取结果
  仍有各自的回复。翻译过 `kits.claim.error` 条目的运维可以删掉它（UltiKits/UltiKits#27）。

### Fixed

- Saving in the kit editor (`/kits edit <kit>`, then Save) now writes only the kit's `items` into its file.
  Before, it rebuilt the whole file from the loaded kit: every comment and every key the module does not
  know was dropped, values the loader had replaced were written back (an invalid `icon` as `CHEST`, a
  negative or non-numeric `price`, `levelRequired` or `cooldown` as `0`, a mistyped `reBuyable` as
  `false`), and a hand edit made after the kit was loaded was reverted. Now every other line stays byte for
  byte. If the kit's file changed on disk since it was loaded, nothing is saved and the editor says so and
  asks for `/kits reload` first; if writing the items would change anything else in the file (YAML anchors,
  for example) or the file is not UTF-8 text, nothing is saved and the editor says the kit was not saved,
  with the reason in the server log. `/kits create` still only ever creates a new file
  (UltiKits/UltiKits#43).
- 礼包编辑器保存（`/kits edit <礼包>` 后点击保存）现在只把该礼包的 `items` 写入文件。此前它会按已加载的礼包重写整个文件：
  所有注释和模块不认识的键被删除，加载时被替换的值被写回（无效的 `icon` 写成 `CHEST`，负数或非数字的 `price`、`levelRequired`、
  `cooldown` 写成 `0`，拼错的 `reBuyable` 写成 `false`），加载后的手动修改被还原。现在其余每一行都逐字节保持不变。礼包文件在
  加载后被修改过时不保存，编辑器会提示先执行 `/kits reload`；写入物品会改动文件中的其他内容（例如 YAML 锚点）或文件不是 UTF-8
  文本时也不保存，编辑器提示未保存，原因见服务器日志。`/kits create` 仍然只会新建文件（UltiKits/UltiKits#43）。
- A kit's player reward commands (`playerCommands`) now run one tick after the claim, like its console
  commands, instead of inside the claim. Claiming from the kit browser ran them inside the inventory
  click, where a reward command that opens another GUI could not open it, or had it closed again at once
  by the browser's own close after a successful claim. The commands still run in list order and before the
  console commands; a command that does not run is still reported to the player and logged, now one tick
  later, and a player who has disconnected by then has no command run, with each logged as not run
  (UltiKits/UltiKits#41).
- 礼包的玩家奖励命令（`playerCommands`）现在和控制台命令一样，在领取后的下一刻执行，而不是在领取过程中执行。从礼包界面点击领取时，
  命令此前在背包点击事件内运行，会打开其他界面的奖励命令可能打不开，或在领取成功后被礼包界面自己的关闭立即关掉。命令仍按
  列表顺序、先于控制台命令执行；未执行的命令仍会告知玩家并记录警告，只是晚一刻；届时已离线的玩家不会执行任何玩家奖励命令，
  每条命令都会记录为未执行（UltiKits/UltiKits#41）。
- A negative or non-numeric `price`, `cooldown` or `levelRequired` in a kit file is no longer read as
  "none" without a word. Before, `price: -5` made the kit free, `levelRequired: -1` removed the level
  requirement, a negative `cooldown` removed the cooldown, and a quoted `price: "250"` was read as `0`,
  none of them logged. Now loading the kit logs one warning naming the kit, the key and the value, and
  uses that key's default (`0`) instead; `0`, positive values and absent keys are unchanged
  (UltiKits/UltiKits#40).
- 礼包文件里负数或非数字的 `price`、`cooldown`、`levelRequired` 不再被无声地当作「没有」。此前 `price: -5` 会让礼包免费，
  `levelRequired: -1` 取消等级要求，负数 `cooldown` 取消冷却，带引号的 `price: "250"` 被当作 `0`，且都不记录日志。现在加载
  礼包时会记录一条警告，点名礼包、键和原值，并改用该键的默认值（`0`）；`0`、正数和未填写的键不变（UltiKits/UltiKits#40）。
- A kit claim is no longer refused with "Inventory full" on Paper 1.21.1 and earlier when an
  over-sized stack would fit. Those versions fill an empty slot up to the inventory's maximum (99), not
  the item's (64); the module now probes which behaviour the server has once at start and counts empty
  slots accordingly. Nothing was lost before: the claim was refused before any charge
  (UltiKits/UltiKits#38).
- 在 Paper 1.21.1 及更早版本上，放得下的超量物品堆不再被误判为「背包已满」而拒绝领取。这些版本向空格放入物品时按背包上限
  （99）而不是物品上限（64）放置；模块现在会在启动时探测一次服务器的实际行为并据此计算空格。此前不会丢失物品：领取在扣款
  前就被拒绝（UltiKits/UltiKits#38）。
- A kit reward command that does not run is now reported instead of being ignored. A player command
  that is unknown, refused or throws tells the player which reward did not run; every failed reward
  command, player or console, logs a warning naming the kit, the command and the player. The claim
  still stands and is not refunded, so an operator can make the reward good by hand. Before, both
  results were discarded and the claim reported plain success (UltiKits/UltiKits#25).
- 礼包奖励命令未能执行时，现在会如实报告，而不是被忽略。以玩家身份执行的命令若不存在、被拒绝或出错，会告诉玩家是哪项
  奖励没有执行；无论玩家命令还是控制台命令，失败都会记录一条写明礼包、命令和玩家的警告。领取仍然有效且不退款，运维可
  手动补发。此前两类命令的结果都被丢弃，领取直接报告成功（UltiKits/UltiKits#25）。
- A console reward command whose scheduling itself fails (`UltiTools` registered but disabled between
  the lookup and the scheduling call, or the scheduler otherwise refuses the task) is now logged the
  same way an unschedulable one already was, and every console command after it in the kit's list is
  still attempted. Before, that failure escaped the claim after payment, recording and item delivery
  had already run, produced no warning for that command, and silently skipped every console command
  after it in the list (UltiKits/UltiKits#39 review of #25).
- 现在控制台奖励命令的调度本身失败时（`UltiTools` 在查找之后、调度之前被禁用，或调度器出于其它原因拒绝该任务），
  会像既有的「无法调度」情形一样记录日志，且该礼包列表中排在它之后的控制台命令仍会继续尝试执行。此前该失败会在扣款、
  记录和物品发放都已完成之后逃出领取流程，既不为该命令记录任何警告，也会静默跳过列表中排在它之后的所有控制台命令
  （UltiKits/UltiKits#39 复查 #25）。
- `/kits list` and the "Insufficient balance, requires …" reply now write a kit's price in the server
  economy's own format, as the kit browser already did. Before, they printed a hard-coded `$` and the
  raw number (`($100.0)`), so a server whose currency is not dollars showed one price two ways
  (UltiKits/UltiKits#34).
- `/kits list` 和「余额不足，需要 …」回复现在按服务器经济系统自己的格式显示礼包价格，与礼包浏览界面一致。此前它们写死
  `$` 并显示原始数字（`($100.0)`），货币不是美元的服务器上同一价格会有两种写法（UltiKits/UltiKits#34）。
- A paid kit claimed on a server with no economy plugin now says so ("This kit has a price, but the
  server has no economy plugin to pay it with"), and the kit browser shows "No economy on this server"
  for it. Before, both said "Insufficient balance", which no balance could fix and which hid the missing
  economy (UltiKits/UltiKits#32).
- 在没有经济插件的服务器上领取付费礼包时，现在会如实提示（「此礼包需要付费，但服务器没有可用的经济插件」），礼包浏览界面
  显示「服务器没有经济系统」。此前两处都显示「余额不足」，但任何余额都无法满足，也掩盖了经济系统缺失（UltiKits/UltiKits#32）。
- The kit editor (`/kits edit`) now saves moves and additions: items can be moved within its grid and
  added from the player's own inventory, and Save writes them into the kit. Before, the GUI library
  cancelled every click in the grid, so Save re-saved the items the editor opened with. The bottom row
  of buttons stays fixed. When the editor closes without a successful save, the items the player put
  into the grid go back to the player instead of being thrown away (UltiKits/UltiKits#16).
- 礼包编辑界面（`/kits edit`）现在会保存移动和新增的物品：可以在格子内移动物品、从自己的背包放入物品，保存后写入礼包。
  此前 GUI 库会取消格子内的每一次点击，保存时只是把打开时的物品原样再存一遍。底部按钮行保持固定。未成功保存就关闭
  编辑界面时，玩家放入格子的物品会退还给玩家，而不是随界面一起丢弃（UltiKits/UltiKits#16）。
- Taking a pre-filled kit item out of the editor's grid and then cancelling (or closing the window
  any other way that is not a successful Save) no longer leaves the player holding a free duplicate.
  Cancelling never writes the kit file, so the kit still has the item; whatever the grid opened with
  that the grid no longer accounts for at close time is now reclaimed the same way an item they added
  is given back to them, from wherever it could be: the player's own inventory (the common case), or
  still on the cursor if Esc closed the window mid-drag, before it was placed anywhere -- reclaimed
  there too, before the server would otherwise hand it back to the player once the window finishes
  closing. A cancelled edit now costs nothing in either direction (UltiKits/UltiKits#38 review of #39).
- 现在在编辑界面的格子中取出预填充的礼包物品后按取消（或以非成功保存的其它方式关闭窗口），不会再让玩家白得一份重复物品。
  取消操作从不写入礼包文件，因此礼包仍持有该物品；关闭时格子里对不上打开时数量的部分，现在会像找回玩家新增的物品那样，
  从它可能所在的任何位置收回：玩家自己的背包（常见情形），或者——如果是在拖动途中按 Esc 关闭窗口、物品尚未放置时——
  仍停留在光标上；这种情况下也会在物品被服务器交还给玩家之前收回。取消编辑现在在两个方向上都不产生任何得失
  （UltiKits/UltiKits#38 复查 #39）。
- Pressing Q (or Ctrl+Q), or Creative-mode middle-clicking (clone), over a pre-filled item in the
  editor's grid no longer does anything. The first drops the item into the world, a place the
  reconciliation above cannot see or reach; the second leaves the original in place and puts a free
  copy on the cursor, so reconciliation never even sees anything missing to reclaim. Either way,
  cancelling afterward left the kit file unchanged and a free duplicate of its item, on the ground or
  in the player's inventory. Both are refused only for the grid: the GUI library this editor is built
  on only honours a refusal there, not for a click confined to the player's own inventory, where a
  pre-filled item taken out first (an ordinary move) and then Q-dropped or cloned still reaches the
  same outcome in two steps -- a known limitation reported for a decision, not fixed here
  (UltiKits/UltiKits#39 review).
- 现在在编辑界面的格子中对预填充物品按 Q（或 Ctrl+Q），或在创造模式下按住鼠标中键（复制），都不再产生任何效果。前者会把
  物品扔进世界，是上面的找回机制既看不到也够不到的地方；后者会保留原物品不动、在光标上放一份免费副本，因此找回机制根本
  不会发现有任何缺失需要收回。无论哪一种，此前取消编辑都会让礼包文件保持不变，同时多出一份该物品的重复品——落在地上，
  或进了玩家的背包。两者都只在格子内被拒绝：本编辑界面所基于的 GUI 库只在格子内才会执行这类拒绝，对于完全发生在玩家
  自己背包内的点击则不会——先把预填充物品移出格子（一次普通操作），再在背包内按 Q 丢弃或克隆，仍会在两步之内达到同样的
  结果；这是已知的限制，已上报供决策，本次未修复（UltiKits/UltiKits#39 复查）。
- Cancelling the editor with a full inventory now reclaims the kit's own copy before handing back an
  item the player added, so the returned item lands in the slot the reclaim just freed instead of
  being dropped at the player's feet for want of room. Before, the order was reversed: a personal item
  swapped into the grid for a pre-filled one could be dropped on the ground -- exposed to despawning or
  another player picking it up -- even though the exact slot it needed was about to be freed one step
  later (UltiKits/UltiKits#39 review).
- 现在在背包已满的情况下取消编辑，会先收回礼包自身的物品副本，再退还玩家新增的物品，使被退还的物品落入刚刚腾出的格位，
  而不是因为没有空位被丢在玩家脚下。此前顺序相反：把个人物品与预填充物品互换进格子后，即使下一步就会腾出所需的那个格位，
  该个人物品仍可能被丢在地上——面临消失或被他人拾取的风险（UltiKits/UltiKits#39 复查）。
- When a kit claim cannot be recorded, the claim is refused and any payment refunded, so a one-time
  kit can no longer be claimed twice after a storage failure. A claim is now charged, then recorded,
  then handed over; if the record cannot be written, nothing is given, no reward command runs and
  the player is told to try again. If the refund fails as well, the player is told so and the console
  logs an error naming the player, the kit and the amount (UltiKits/UltiKits#26).
- 修复：领取记录写入失败时拒绝领取并退款，一次性礼包不会因存储故障被重复领取。领取顺序改为先扣款、再写入记录、再发放；
  记录无法写入时不发放任何物品、不执行奖励命令，并提示玩家重试。若退款也失败，会如实告知玩家，并在控制台记录包含玩家、礼包和金额的错误（UltiKits/UltiKits#26）。

- A kit containing a stack larger than its item's maximum stack size is refused before payment when
  it will not fit — the claim now works out the fit the way the inventory fills, topping up matching
  partial stacks first and splitting each stack at its own maximum — and anything that still does not fit is dropped at the player's feet with a message
  instead of being destroyed (UltiKits/UltiKits#24).
- 修复：超出最大堆叠数的物品不再在领取时被销毁。领取前按背包实际的放置方式判断能否放下（先补满相同物品的未满堆，每个物品堆按自身的最大堆叠数拆分），放不下时先拒绝领取且不扣款；
  仍放不下的部分会掉落在玩家脚下并提示（UltiKits/UltiKits#24）。

- `/kits delete` no longer reports a kit as deleted when its file could not be removed (or the kits
  folder could not be read). The kit now stays loaded, the sender is told it was not deleted, and the
  console names the file or folder, so a kit an
  admin was told is gone can no longer come back on the next `/kits reload` or restart. Deleting and
  saving a kit now use the file the kit was loaded from, so a hand-placed kit file whose name has
  capital letters (`VIP.yml`) is deleted, and saved from the editor, like any other. A save from the
  editor that fails no longer changes the loaded kit, so a claim still hands out what the file holds.
  When more than one file defines the same kit (`VIP.yml` and `vip.yml` on a case-sensitive file
  system), `/kits edit`, the editor's Save button, `/kits create` and `/kits delete` change nothing
  and name the files; one of them still loads, so the kit can be claimed, and `/kits reload` names
  them on the console (UltiKits/UltiKits#23). `/kits create` now refuses a name holding `/`, `\` or
  `..`, which used to write the kit file outside the kits folder, and refuses a name that a file in
  the kits folder already loads as (placed by hand without a reload, or unreadable), naming the file
  instead of overwriting it (UltiKits/UltiKits#37). A new kit's file (`/kits create`) is still written the
  way earlier versions wrote it, so a crash during the create can leave it cut off; crash-safe writes for
  modules are tracked in UltiKits/UltiTools-Reborn#545. The editor's save replaces the file atomically since
  UltiKits/UltiKits#43.
- 修复：礼包文件删除失败（或礼包文件夹无法读取）时，`/kits delete` 不再报告删除成功。礼包会保持加载，执行者会被告知未删除，控制台会记录该文件或文件夹的路径，
  因此被告知已删除的礼包不会在下次 `/kits reload` 或重启后重新出现。删除和保存礼包现在使用礼包加载时的那个文件，因此文件名含大写字母的手放礼包文件（如 `VIP.yml`）
  也能像其他礼包一样被删除，并能从编辑界面保存。编辑界面保存失败时不再改动已加载的礼包，领取时发放的仍是文件中的物品。当多个文件定义同一礼包时（在区分大小写的文件系统上同时存在 `VIP.yml` 和 `vip.yml`），`/kits edit`、编辑界面的保存按钮、`/kits create` 和 `/kits delete` 不做任何修改并列出这些文件；其中一个仍会被加载，礼包照常可以领取，`/kits reload` 也会在控制台列出这些文件（UltiKits/UltiKits#23）。`/kits create` 现在会拒绝含 `/`、`\` 或 `..` 的礼包名（以前会把礼包文件写到 kits 文件夹之外），也会拒绝礼包文件夹中已有文件（手工放入但未 reload 的，或无法解析的）加载为该名字的礼包名，并列出该文件而不是覆盖它（UltiKits/UltiKits#37）。新礼包的文件（`/kits create`）仍按以前版本的方式写入，创建过程中崩服可能留下残缺文件；模块的崩溃安全写入在 UltiKits/UltiTools-Reborn#545 中跟踪。自 UltiKits/UltiKits#43 起，编辑界面的保存以原子方式替换文件。

- `language: zh` now applies to the text that was fixed English: the kit editor's save-button lore
  (`Click to save kit contents`), the `/kits help` lines for `edit`, `create`, `delete` and `reload`,
  and eight console lines (a refused kit payment, a kit file that fails to load or has an invalid
  icon, failures to save a kit file, copy the example kit, serialize or deserialize kit items, and
  update a claim record). The fallback display name of a kit file with no `displayName` is now
  `Kit` / `礼包` by language instead of always `Kit`. The `/kits` command description, which showed a
  Chinese sentence in every language because it was missing from both language files, is now
  `Kit management command` under `language: en`. English wording is unchanged except where it was wrong:
  the `/kits help` line for `claim` said `Available` (the GUI status label) and now says `Claim a kit`;
  a failed `/kits create` and a failed save in the kit editor said `Error claiming kit` and now say
  `Error creating kit` and `Error saving kit` (UltiKits/UltiKits#31).
- `language: zh` 现在对原先写死为英文的文本生效：礼包编辑器保存按钮的说明（`Click to save kit contents`）、
  `/kits help` 中 `edit`、`create`、`delete`、`reload` 四行，以及八条控制台日志（礼包扣款被拒、礼包文件加载失败或图标无效、
  保存礼包文件、复制示例礼包、序列化或反序列化礼包物品、更新领取记录失败）。没有 `displayName` 的礼包文件的后备显示名
  现在按语言为 `Kit` / `礼包`，不再总是 `Kit`。`/kits` 命令描述此前在两份语言文件中都缺失、在任何语言下都显示中文句子，
  现在 `language: en` 下为 `Kit management command`。英文措辞不变，错误之处除外：`/kits help` 中 `claim` 一行原为 `Available`
  （界面状态标签），现为 `Claim a kit`；`/kits create` 失败和礼包编辑器保存失败原先都显示 `Error claiming kit`，现分别为
  `Error creating kit` 和 `Error saving kit`（UltiKits/UltiKits#31）。

- Saving a kit from the kit editor is now refused while the kit system is switched off. An admin
  who had `/kits edit` open when an operator set `enabled: false` could still press Save and change
  the kit's contents; the Save button now answers `The kit system is currently disabled on this
  server` and writes nothing (UltiKits/UltiKits#13).
- 礼包系统关闭期间，礼包编辑界面的保存操作现在会被拒绝。此前管理员若在运维把 `enabled` 改为 `false`
  之前就打开了 `/kits edit`，仍可点击保存并修改礼包内容；现在保存按钮会回复“礼包系统当前已关闭”，
  且不写入任何内容（UltiKits/UltiKits#13）。
- The kit browser no longer shows an empty page titled with a page number that cannot exist. If the
  kit list shrinks while a browser is open — `/kits reload` removing kits, or `kits_per_page` being
  raised so there are fewer pages — the page the browser was on can stop existing; it now shows the
  last real page instead, with working navigation arrows (UltiKits/UltiKits#13).
- 礼包浏览界面不会再出现「页码超出总页数的空白页面」。当界面打开期间礼包列表变短时——`/kits reload`
  删除了礼包，或 `kits_per_page` 被调大导致总页数减少——原先所在的页可能已不存在；现在会改为显示最后
  一个真实存在的页面，翻页按钮同样正常（UltiKits/UltiKits#13）。
- `config/config.yml: kits_per_page` now decides how many kits one page of the kit browser shows.
  Previously the browser paged on a hardcoded 28 regardless of what the key said; it now follows
  `kits_per_page`, whose default is still 28, so a server that never edited the key sees no change.
  The page count in the browser's `Page x/y` indicator follows the same value
  (UltiKits/UltiKits#13).
- `config/config.yml: click_cooldown_ms` now decides the kit browser's click-debounce window.
  Previously the browser used a hardcoded 200 milliseconds regardless of what the key said; it now
  follows `click_cooldown_ms`, whose default is still 200, so a server that never edited the key
  sees no change (UltiKits/UltiKits#13).
- `config/config.yml: enabled` now really switches the kit system off. Previously nothing read it
  and the kit system was active whatever it said. With `enabled: false`, every `/kits` (`/kit`)
  sub-command — including the bare `/kits` browser, `claim`, `list`, `edit`, `create`, `delete` and
  `reload` — now replies `The kit system is currently disabled on this server` and does nothing
  else. The default is still `true`, so a server that never edited the key sees no change. The
  switch is read when a command runs, not when the module loads, so `/ul reload UltiTools-Kits`
  applies a change without a server restart. `/kits help`, and any unrecognised `/kits` argument,
  are refused too rather than printing a usage list for sub-commands that all refuse. A kit browser
  that was already open when the switch was flipped is not force-closed, but clicking a kit in it
  gets the same refusal instead of a claim and its page arrows refuse to open a further page, so
  while the switch is off no kit can be taken and no new page of the catalogue is shown. Claiming
  is refused inside the kit service itself rather than at each command, so the guarantee holds for
  any future way of claiming as well (UltiKits/UltiKits#13).
- `config/config.yml: kits_per_page` 现在真正决定礼包浏览界面一页显示多少个礼包。此前无论该键写什么，
  界面都按硬编码的 28 分页；现在按 `kits_per_page` 取值，其默认值仍为 28，因此从未修改过该键的服务器
  行为不变。界面 `Page x/y` 指示器的总页数同样依据该值（UltiKits/UltiKits#13）。
- `config/config.yml: click_cooldown_ms` 现在真正决定礼包浏览界面的点击防抖窗口。此前无论该键写什么，
  界面都使用硬编码的 200 毫秒；现在按 `click_cooldown_ms` 取值，其默认值仍为 200，因此从未修改过该键的
  服务器行为不变（UltiKits/UltiKits#13）。
- `config/config.yml: enabled` 现在真正可以关闭礼包系统。此前没有任何代码读取它，无论其取值如何礼包系统
  都处于启用状态。设为 `false` 后，`/kits`（`/kit`）的每一条子命令——包括不带参数的浏览界面、`claim`、
  `list`、`edit`、`create`、`delete` 与 `reload`——都会回复“礼包系统当前已关闭”并不再执行任何操作。默认值
  仍为 `true`，因此从未修改过该键的服务器行为不变。该开关在命令执行时读取，而非模块加载时读取，因此
  `/ul reload UltiTools-Kits` 即可生效，无需重启服务器。`/kits help` 以及任何无法识别的 `/kits` 参数同样会被
  拒绝，而不是列出一串全部会被拒绝的子命令。开关切换时玩家已经打开的浏览界面不会被强制关闭，但在其中点击礼包
  会收到同样的拒绝提示而不是领取成功，翻页按钮也会拒绝打开新页面，因此开关关闭期间既领取不到礼包，也看不到
  新的礼包列表页。领取的拦截放在礼包服务内部而非各个命令中，因此将来新增的领取入口同样受该开关约束
  （UltiKits/UltiKits#13）。
- A paid kit whose price could not actually be withdrawn is no longer delivered. Previously, when
  the balance check passed but the withdrawal itself did not go through — the balance was spent
  elsewhere in between, or the economy plugin rejected the transaction — `/kits claim <name>` and
  the kit browser still gave the player the items, ran the kit's configured player and console
  commands, recorded a one-time kit as claimed, and the browser told the player the price had been
  deducted. Both paths now reply `Payment failed - the kit was not claimed`, deliver nothing and
  record nothing, and the server console gets a `WARNING` naming the kit, the player and the
  amount — written for the first refusal of each kit in each server session, so an economy
  outage cannot bury the log; `/kits reload` re-arms it (UltiKits/UltiKits#20).
- A successful claim now records the claim before running the kit's configured player and
  console commands, instead of after. A reward command that fails used to leave the player
  charged and holding the items with no claim recorded, which silently made a one-time kit
  claimable again (UltiKits/UltiKits#20).
- 付费礼包若扣款未真正成功，现在不再发放。此前只要余额检查通过而扣款本身失败——余额在两次调用之间被
  花掉，或经济插件拒绝了该笔交易——`/kits claim <名称>` 与礼包浏览界面仍会把物品发给玩家、执行礼包
  配置的玩家命令与控制台命令、把一次性礼包记为已领取，浏览界面还会提示价格“已扣除”。现在两条路径都会
  回复“扣款失败，礼包未领取”，既不发放也不记录，服务器控制台还会输出一条包含礼包名、玩家名与金额的
  `WARNING`——每个礼包每个会话只输出一次，避免经济系统故障时刷屏；`/kits reload` 可重置
  （UltiKits/UltiKits#20）。
- 领取成功时，领取记录现在先于礼包配置的玩家命令与控制台命令写入，而非之后。此前奖励命令若执行
  失败，会出现玩家已被扣款、已拿到物品、却没有领取记录的状态，使一次性礼包被悄悄重新变为可领取
  （UltiKits/UltiKits#20）。
- After `/upm uninstall UltiTools-Kits`, this module's `/kits` (`/kit`) command is now really removed.
  Previously the command stayed registered until the server restarted, because this module replaced
  the framework's unload method with an empty one (UltiKits/UltiKits#18).
- 执行 `/upm uninstall UltiTools-Kits` 后，本模块的 `/kits`（`/kit`）命令现在会被真正移除。此前该命令会一直
  保留到服务器重启，因为本模块用一个空方法替换了框架的卸载方法（UltiKits/UltiKits#18）。
