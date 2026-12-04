package com.ultikits.plugins.kits.paper;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class KitsPaperProbe extends JavaPlugin {
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] arguments) {
        if (!sender.isOp() || arguments.length != 0) {
            return false;
        }
        getServer().getScheduler().runTask(this, this::probeConsole);
        sender.sendMessage("KitsProbe scheduled");
        return true;
    }

    private void probeConsole() {
        for (String input : List.of("kits edit starter", "kits claim starter", "kits create console-test")) {
            getLogger().info("KitsProbe begin " + input);
            if (!getServer().getCommandMap().dispatch(getServer().getConsoleSender(), input)) {
                throw new IllegalStateException("No registered command accepted: " + input);
            }
            getLogger().info("KitsProbe end " + input);
        }
    }
}
