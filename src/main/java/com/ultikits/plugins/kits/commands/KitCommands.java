package com.ultikits.plugins.kits.commands;

import com.ultikits.plugins.kits.config.KitsConfig;
import com.ultikits.plugins.kits.gui.EditorInventoryGuard;
import com.ultikits.plugins.kits.gui.KitBrowserGui;
import com.ultikits.plugins.kits.gui.KitEditorGui;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.model.KitPrice;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.plugins.kits.text.KitMessages;
import com.ultikits.ultitools.abstracts.command.BaseCommandExecutor;
import com.ultikits.ultitools.annotations.command.CmdExecutor;
import com.ultikits.ultitools.annotations.command.CmdMapping;
import com.ultikits.ultitools.annotations.command.CmdParam;
import com.ultikits.ultitools.annotations.command.CmdSender;
import com.ultikits.ultitools.annotations.command.CmdTarget;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.UiService;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Clock;
import java.util.List;

@CmdExecutor(permission = "ultikits.kits.use", description = "kits.command.description", alias = {"kits", "kit"})
public class KitCommands extends BaseCommandExecutor {
    private final KitService kitService;
    private final KitsConfig config;
    private final Messages messages;
    private final UiService ui;
    private final Scheduler scheduler;
    private final EditorInventoryGuard guard;
    private final Clock clock;

    public KitCommands(KitService kitService, KitsConfig config, Messages messages, UiService ui, Scheduler scheduler,
                       EditorInventoryGuard guard, Clock clock) {
        this.kitService = kitService;
        this.config = config;
        this.messages = messages;
        this.ui = ui;
        this.scheduler = scheduler;
        this.guard = guard;
        this.clock = clock;
    }

    private boolean refusedAsDisabled(CommandSender sender) {
        if (config.isEnabled()) {
            return false;
        }
        send(sender, "kits.disabled");
        return true;
    }

    private boolean refusedAsAdmin(CommandSender sender) {
        if (refusedAsDisabled(sender)) {
            return true;
        }
        if (sender.hasPermission("ultikits.kits.admin")) {
            return false;
        }
        send(sender, "kits.command.no_permission");
        return true;
    }

    @CmdMapping(format = "")
    @CmdTarget(CmdTarget.CmdTargetType.PLAYER)
    public void onOpenGui(@CmdSender Player player) {
        if (!refusedAsDisabled(player)) {
            new KitBrowserGui(ui, messages, player, kitService, config, clock, 0).open(scheduler);
        }
    }

    @CmdMapping(format = "claim <name>")
    @CmdTarget(CmdTarget.CmdTargetType.PLAYER)
    public void onClaim(@CmdSender Player player,
                        @CmdParam(value = "name", suggest = "suggestAvailableKitNames") String name) {
        if (!refusedAsDisabled(player)) {
            KitMessages.claim(messages, kitService, player, name, null, kitService.claimKit(player, name));
        }
    }

    @CmdMapping(format = "list")
    public void onList(@CmdSender CommandSender sender) {
        if (refusedAsDisabled(sender)) {
            return;
        }
        List<KitDefinition> kits = sender instanceof Player player ? kitService.getAvailableKits(player)
                : kitService.getKitNames().stream().map(kitService::getKit).toList();
        if (kits.isEmpty()) {
            send(sender, "kits.list.empty");
            return;
        }
        send(sender, "kits.list.title");
        for (KitDefinition kit : kits) {
            Arg name = Arg.string("kit", kit.getName());
            Arg display = Arg.text("display", KitMessages.name(messages, kit, false));
            if (kit.isFree()) {
                send(sender, "kits.list.entry", name, display);
            } else {
                send(sender, "kits.list.paid_entry", name, display, Arg.string("price", KitPrice.format(kit.getPrice())));
            }
        }
    }

    @CmdMapping(format = "edit <name>")
    @CmdTarget(CmdTarget.CmdTargetType.PLAYER)
    public void onEdit(@CmdSender Player player, @CmdParam(value = "name", suggest = "suggestKitNames") String name) {
        if (refusedAsAdmin(player)) {
            return;
        }
        KitDefinition kit = kitService.getKit(name);
        if (kit == null) {
            send(player, "kits.kit.not_found", Arg.string("kit", name));
            return;
        }
        List<String> conflicting = kitService.conflictingFiles(kit.getName());
        if (!conflicting.isEmpty()) {
            conflict(player, kit.getName(), conflicting);
            return;
        }
        if (kit.hasItems()) {
            // Save writes what the grid shows, so a kit the grid cannot show in full would lose the rest.
            ItemStack[] items = kitService.readItems(kit);
            if (items == null) {
                send(player, "kits.editor.items_unreadable", Arg.string("kit", kit.getName()));
                return;
            }
            int stacks = KitEditorGui.stacks(items).size();
            if (stacks > KitEditorGui.ITEM_SLOTS) {
                send(player, "kits.editor.too_many_items", Arg.string("kit", kit.getName()),
                        Arg.number("count", stacks), Arg.number("max", KitEditorGui.ITEM_SLOTS));
                return;
            }
        }
        new KitEditorGui(ui, scheduler, messages, player, kitService, kit, guard).open();
    }

    @CmdMapping(format = "create <name>")
    @CmdTarget(CmdTarget.CmdTargetType.PLAYER)
    public void onCreate(@CmdSender Player player, @CmdParam("name") String name) {
        if (refusedAsAdmin(player)) {
            return;
        }
        Arg argument = Arg.string("kit", name);
        switch (kitService.createKit(player, name)) {
            case SUCCESS -> send(player, "kits.create.success", argument);
            case ALREADY_EXISTS -> send(player, "kits.create.already_exists", argument);
            case INVALID_NAME -> send(player, "kits.create.invalid_name");
            case FILE_EXISTS -> send(player, "kits.create.file_exists", Arg.string("kit", name.toLowerCase().trim()),
                    Arg.string("files", String.join(", ", kitService.kitFileNames(name))));
            case NAME_HAS_PATH -> send(player, "kits.create.name_has_path", argument);
            case EMPTY_INVENTORY -> send(player, "kits.create.empty_inventory");
            case FILE_CONFLICT -> conflict(player, name.toLowerCase().trim(), kitService.conflictingFiles(name));
            case ERROR -> send(player, "kits.create.error");
        }
    }

    @CmdMapping(format = "delete <name>")
    public void onDelete(@CmdSender CommandSender sender, @CmdParam(value = "name", suggest = "suggestKitNames") String name) {
        if (refusedAsAdmin(sender)) {
            return;
        }
        Arg argument = Arg.string("kit", name);
        switch (kitService.deleteKit(name)) {
            case DELETED -> send(sender, "kits.delete.success", argument);
            case FILE_NOT_DELETED -> send(sender, "kits.delete.file_not_deleted", argument);
            case FILE_CONFLICT -> conflict(sender, name, kitService.conflictingFiles(name));
            case NOT_FOUND -> send(sender, "kits.kit.not_found", argument);
        }
    }

    @CmdMapping(format = "reload")
    public void onReload(@CmdSender CommandSender sender) {
        if (!refusedAsAdmin(sender)) {
            kitService.reload();
            int count = kitService.getAllKits().size();
            if (count == 1) send(sender, "kits.reload.success_one", Arg.number("count", count));
            else send(sender, "kits.reload.success", Arg.number("count", count));
        }
    }

    @Override
    protected void handleHelp(CommandSender sender) {
        if (refusedAsDisabled(sender)) {
            return;
        }
        send(sender, "kits.help.header");
        help(sender, "/kits", "kits.help.open");
        help(sender, "/kits claim <name>", "kits.help.claim");
        help(sender, "/kits list", "kits.help.list");
        help(sender, "/kits edit <name>", "kits.help.edit");
        help(sender, "/kits create <name>", "kits.help.create");
        help(sender, "/kits delete <name>", "kits.help.delete");
        help(sender, "/kits reload", "kits.help.reload");
    }

    private void help(CommandSender sender, String command, String description) {
        send(sender, "kits.help.line", Arg.string("command", command),
                Arg.text("description", Text.of(messages.key(description))));
    }

    private void conflict(CommandSender sender, String kit, List<String> files) {
        send(sender, "kits.conflict.not_changed", Arg.string("kit", kit), Arg.string("files", String.join(", ", files)));
    }

    private void send(CommandSender sender, String message, Arg... args) {
        messages.send(sender, messages.key(message), args);
    }

    private List<String> suggestKitNames(Player player) {
        return kitService.getKitNames();
    }

    /** The kits {@code /kits list} shows the player; the catalogue is in memory, so nothing is read from storage. */
    private List<String> suggestAvailableKitNames(Player player) {
        return kitService.getAvailableKits(player).stream().map(KitDefinition::getName).toList();
    }
}
