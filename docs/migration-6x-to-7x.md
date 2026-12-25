# Migrating UltiKits text from 6.x

Back up the server and its UltiKits files before upgrading. Existing kit definitions keep their values and `&` color codes.
The old `lang/*.json` overrides are not loaded. Copy your edited lines into
`plugins/UltiTools/pluginConfig/UltiTools-Kits/messages/<locale>.yml`, using the keys below and the named
parameters in the shipped catalogue. Replace legacy colors with MiniMessage tags in the override.
Run `/ul reload UltiTools-Kits` after editing a module override.

Since 4.0.2, the console error for kit items that cannot be read uses `kits.log.kit_items_unreadable`, with `<kit>`,
`<file>` and `<reason>`. Put a customized `kits.log.deserialize_failed` text there.

| New key | Former Chinese | Former English |
| --- | --- | --- |
| `kits.startup.framework_required` | `Minecraft 低于 1.21 时，UltiKits 需要 UltiTools 6.4.0 或更高版本（服务器：%s，UltiTools：%s）。请更新 UltiTools。` | `UltiKits needs UltiTools 6.4.0 or later on Minecraft versions below 1.21 (server: %s, UltiTools: %s). Please update UltiTools.` |
| `kits.startup.version_unknown` | `UltiKits 无法检查启动兼容性（服务器：%s，UltiTools：%s）。将继续启动，不根据未知版本拒绝加载。` | `UltiKits could not check start-up compatibility (server: %s, UltiTools: %s). Continuing without a version-based refusal.` |
| `kits.log.no_kit_files` | `没有找到礼包配置文件` | `No kit configuration files found` |
| `kits.log.load_failed` | `加载礼包失败: %s - %s` | `Failed to load kit: %s - %s` |
| `kits.log.loaded_count` | `共加载 %d 个礼包` | `Loaded %d kits` |
| `kits.reload.success` | `已重新加载 %d 个礼包` | `Reloaded %d kits` |
| `kits.kit.not_found` | `礼包 '%s' 不存在` | `Kit '%s' does not exist` |
| `kits.claim.success` | `成功领取礼包: %s` | `Successfully claimed kit: %s` |
| `kits.claim.no_permission` | `你没有权限使用此礼包` | `You don't have permission to use this kit` |
| `kits.claim.level_too_low` | `等级不足，需要 %d 级` | `Level too low, requires level %d` |
| `kits.claim.insufficient_funds_price` | `余额不足，需要 %s` | `Insufficient balance, requires %s` |
| `kits.claim.charged` | `已扣除 %s` | `Deducted %s` |
| `kits.claim.economy_unavailable` | `此礼包需要付费，但服务器没有可用的经济插件` | `This kit has a price, but the server has no economy plugin to pay it with` |
| `kits.claim.payment_failed` | `扣款失败，礼包未领取` | `Payment failed - the kit was not claimed` |
| `kits.claim.already_claimed` | `你已经领取过此礼包` | `You have already claimed this kit` |
| `kits.claim.on_cooldown` | `礼包冷却中，剩余: %s` | `Kit on cooldown, remaining: %s` |
| `kits.claim.inventory_full` | `背包空间不足` | `Inventory full` |
| `kits.claim.reward_command_failed` | `此礼包的一项奖励未能执行：/%s。管理员可以在服务器控制台查看详情。` | `One of this kit's rewards did not run: /%s. An administrator can see the details in the server console.` |
| `kits.claim.leftovers_dropped` | `礼包中有部分物品放不下，已掉落在你脚下。` | `Part of the kit did not fit in your inventory and was dropped at your feet.` |
| `kits.claim.empty_kit` | `礼包内容为空` | `Kit is empty` |
| `kits.claim.not_recorded` | `领取记录无法保存，本次未扣款，也未发放任何物品，请重试。` | `Your claim could not be recorded, so nothing was charged or given. Please try again.` |
| `kits.claim.not_recorded_refund_failed` | `领取记录无法保存，未发放任何物品，但退还你的付款失败。管理员可在服务器控制台查看详情。` | `Your claim could not be recorded, so nothing was given, but returning your payment failed. An administrator can see the details in the server console.` |
| `kits.log.player_reward_command_failed` | `礼包 '%s'：以玩家身份执行的奖励命令 "%s"（玩家 %s）未能执行。领取仍然有效且未退款；如需补发请手动处理。` | `Kit '%s': the reward command "%s" run as player %s did not run. The claim stands and was not refunded; give the reward by hand if it is owed.` |
| `kits.log.console_reward_command_failed` | `礼包 '%s'：为玩家执行的控制台奖励命令 "%s"（玩家 %s）未能执行。领取仍然有效且未退款；如需补发请手动处理。` | `Kit '%s': the reward command "%s" run from the console for player %s did not run. The claim stands and was not refunded; give the reward by hand if it is owed.` |
| `kits.log.refund_failed` | `玩家 %s 领取礼包 '%s' 的记录无法保存，退款也失败：该玩家被扣除 %s 且未收到任何物品，请手动退款。` | `Could not refund %s after their claim of kit '%s' could not be recorded: they were charged %s and received nothing. Refund them by hand.` |
| `kits.list.empty` | `没有可用的礼包` | `No kits available` |
| `kits.gui.free_price_line` | `免费` | `Free` |
| `kits.status.available` | `可领取` | `Available` |
| `kits.status.claimed` | `已领取` | `Claimed` |
| `kits.gui.cooldown_status` | `冷却中` | `Cooldown` |
| `kits.gui.price_line` and `kits.gui.free_price_line` | `价格` | `Price` |
| `kits.gui.level_line` | `等级要求` | `Level Required` |
| `kits.gui.status_line` | `状态` | `Status` |
| `kits.list.title` | `礼包列表` | `Kit List` |
| `kits.gui.previous_page` | `上一页` | `Previous` |
| `kits.gui.next_page` | `下一页` | `Next` |
| `kits.gui.page` | `第 %d/%d 页` | `Page %d/%d` |
| `kits.editor.save` | `保存` | `Save` |
| `kits.editor.cancel` | `取消` | `Cancel` |
| `kits.editor.saved` | `已保存礼包: %s` | `Saved kit: %s` |
| `kits.create.success` | `已创建礼包: %s` | `Created kit: %s` |
| `kits.delete.success` | `已删除礼包: %s` | `Deleted kit: %s` |
| `kits.delete.file_not_deleted` | `礼包 %s 未被删除：无法删除其文件，控制台已记录文件路径。` | `Kit %s was not deleted: its file could not be removed. The console names the file.` |
| `kits.conflict.not_changed` | `礼包 %s 未被修改：礼包文件夹中有多个文件定义了它（%s）。请只保留其中一个文件，重命名或移除其余文件，然后执行 /kits reload。` | `Kit %s was not changed: more than one file in the kits folder defines it (%s). Keep one of these files, rename or remove the others, then run /kits reload.` |
| `kits.log.kit_file_conflict` | `礼包文件夹 %s 中有多个文件定义了礼包 %s：%s。已加载 %s；在只剩其中一个文件之前，此礼包无法编辑或删除。` | `More than one file in the kits folder %s defines kit %s: %s. Loaded %s; the kit cannot be edited or deleted until only one of these files remains.` |
| `kits.log.delete_file_failed` | `无法删除礼包文件 %s，该礼包会保持加载，直到此文件可以被删除。` | `Could not delete the kit file %s - the kit stays loaded until this file can be removed.` |
| `kits.log.kits_folder_unreadable` | `无法读取礼包文件夹 %s，因此礼包 %s 未被删除，会保持加载。` | `Could not read the kits folder %s, so kit %s was not deleted and stays loaded.` |
| `kits.log.kits_folder_unreadable_save` | `无法读取礼包文件夹 %s，因此礼包 %s 未被保存。` | `Could not read the kits folder %s, so kit %s was not saved.` |
| `kits.log.kit_name_outside_folder` | `礼包 %s 未保存：其文件不会直接位于礼包文件夹 %s 中。` | `Kit %s was not saved: its file would not be directly in the kits folder %s.` |
| `kits.create.already_exists` | `礼包名已存在: %s` | `Kit name already exists: %s` |
| `kits.create.invalid_name` | `无效的礼包名` | `Invalid kit name` |
| `kits.create.name_has_path` | `无效的礼包名 %s：礼包名不能包含 /、\ 或 ..` | `Invalid kit name %s: a kit name cannot contain /, \ or ..` |
| `kits.create.file_exists` | `未创建礼包 %s：礼包文件夹中已有它的文件（%s）。请用 /kits reload 加载它，或先移除该文件。` | `Kit %s was not created: a file for it already exists in the kits folder (%s). Load it with /kits reload, or remove it first.` |
| `kits.create.empty_inventory` | `物品栏为空` | `Inventory is empty` |
| `kits.cooldown.hours` | `%d小时` | `%dh` |
| `kits.cooldown.minutes` | `%d分钟` | `%dm` |
| `kits.cooldown.seconds` | `%d秒` | `%ds` |
| `kits.command.no_permission` | `你没有权限执行此命令` | `You don't have permission to execute this command` |
| `kits.claim.insufficient_funds` | `余额不足` | `Insufficient balance` |
| `kits.status.level_too_low` | `等级不足` | `Level too low` |
| `kits.disabled` | `礼包系统当前已关闭` | `The kit system is currently disabled on this server` |
| `kits.log.invalid_icon` | `加载礼包失败: %s - 图标无效: %s` | `Failed to load kit: %s - invalid icon: %s` |
| `kits.log.negative_value` | `礼包 %s：%s 的值 %s 不能为负数，已改用默认值 %s。` | `Kit %s: %s is %s, which cannot be negative - using the default, %s, instead.` |
| `kits.log.not_a_number` | `礼包 %s：%s 的值 %s 不是数字，已改用默认值 %s。` | `Kit %s: %s is %s, which is not a number - using the default, %s, instead.` |
| `kits.log.payment_refused` | `礼包 '%s' 未发放给 %s：经济系统拒绝扣款 %s。在重新加载礼包之前，该礼包的后续拒绝不再记录。` | `Kit '%s' was not delivered to %s: the economy refused to withdraw %s. Further refusals for this kit are not logged until the kits are reloaded.` |
| `kits.log.serialize_failed` | `序列化礼包物品失败: %s` | `Failed to serialize kit items: %s` |
| `kits.log.deserialize_failed` | `反序列化礼包物品失败: %s` | `Failed to deserialize kit items: %s` |
| `kits.log.claim_update_failed` | `更新礼包领取记录失败: %s` | `Failed to update kit claim data: %s` |
| `kits.log.save_file_failed` | `保存礼包文件失败: %s - %s` | `Failed to save kit file: %s - %s` |
| `kits.log.write_without_crash_safety` | `礼包文件 %s 已使用不提供崩溃安全保护的普通写入：%s。` | `Kit file %s was written without crash-safe protection: %s.` |
| `kits.log.crash_safe_acl_unsupported` | `文件系统暴露了 Java ACL 视图` | `the filesystem exposes a Java ACL view` |
| `kits.log.crash_safe_posix_unsupported` | `文件系统没有 POSIX 属性视图` | `the filesystem has no POSIX attribute view` |
| `kits.log.example_copy_failed` | `复制示例礼包失败: %s` | `Failed to copy example kit: %s` |
| `kits.editor.save_hint` | `点击保存礼包内容` | `Click to save kit contents` |
| `kits.editor.save_error` | `保存礼包时发生错误` | `Error saving kit` |
| `kits.editor.save_file_changed` | `礼包 %s 未保存：加载后它的文件在磁盘上被修改过，编辑器不会覆盖这些修改。请先执行 /kits reload，再重新编辑该礼包。` | `Kit %s was not saved: its file changed on disk since it was loaded, and the editor never writes over that edit. Run /kits reload, then edit the kit again.` |
| `kits.editor.save_refused` | `礼包 %s 未保存：无法安全写入物品。文件和礼包均未改变，原因见服务器日志。` | `Kit %s was not saved: its items could not be written safely. The file and the kit are unchanged; the server log names the reason.` |
| `kits.log.save_unread_file` | `礼包 %s 未保存：加载时无法读取它在 %s 中的文件，因此没有可安全写入的快照。请检查文件访问权限及服务器日志，然后执行 /kits reload。` | `Kit %s was not saved: its file in %s could not be read at load time, so no safe snapshot is available. Check file access and the server log, then run /kits reload.` |
| `kits.log.save_invalid_utf8` | `礼包 %s 未保存：加载时它在 %s 中的文件不是有效的 UTF-8，写入物品会要求重新编码文件的其余部分。请将该文件另存为 UTF-8，然后执行 /kits reload。` | `Kit %s was not saved: its file in %s was not valid UTF-8 when the kit was loaded, so writing its items would require re-encoding the rest of the file. Save the file as UTF-8, then run /kits reload.` |
| `kits.create.error` | `创建礼包时发生错误` | `Error creating kit` |
| `kits.help.claim` | `领取礼包` | `Claim a kit` |
| `kits.help.edit` | `编辑礼包` | `Edit kit` |
| `kits.help.create` | `创建礼包` | `Create kit` |
| `kits.help.delete` | `删除礼包` | `Delete kit` |
| `kits.help.reload` | `重新加载礼包` | `Reload kits` |
| `kits.status.insufficient_funds` | `余额不足` | `Insufficient balance` |
| `kits.status.economy_unavailable` | `服务器没有经济系统` | `No economy on this server` |
| `kits.kit.default_display_name` | `礼包` | `Kit` |
| `kits.command.description` | `礼包管理命令` | `Kit management command` |
| `kits.help.open` | `礼包列表` | `Kit List` |
| `kits.help.list` | `礼包列表` | `Kit List` |
