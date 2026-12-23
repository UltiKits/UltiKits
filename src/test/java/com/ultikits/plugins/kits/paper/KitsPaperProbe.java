package com.ultikits.plugins.kits.paper;

import com.ultikits.ultitools.UltiTools;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class KitsPaperProbe extends JavaPlugin {
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] arguments) {
        if (!sender.isOp()) {
            return false;
        }
        if (arguments.length == 0) {
            getServer().getScheduler().runTask(this, this::probeConsole);
            sender.sendMessage("KitsProbe scheduled");
        } else if (arguments.length == 1 && arguments[0].equals("storage")) {
            getServer().getScheduler().runTask(this, this::probeLegacyStorage);
            sender.sendMessage("KitsProbe storage scheduled");
        } else {
            return false;
        }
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

    private void probeLegacyStorage() {
        try {
            var framework = (UltiTools) getServer().getPluginManager().getPlugin("UltiTools");
            var module = framework.getPluginManager().getPluginList().stream()
                    .filter(candidate -> candidate.getPluginName().equals("UltiTools-Kits")).findFirst().orElseThrow();
            var interfaceType = module.getClass().getClassLoader().loadClass("com.ultikits.plugins.kits.service.KitService");
            var kits = module.getBeanRegistry().getBean(interfaceType);
            interfaceType.getMethod("loadKits").invoke(kits);
            var kit = Objects.requireNonNull(interfaceType.getMethod("getKit", String.class).invoke(kits, "storageprobe"));
            var encoded = kit.getClass().getMethod("getItems").invoke(kit);
            var items = (ItemStack[]) interfaceType.getMethod("deserializeItems", String.class).invoke(kits, encoded);

            check("stack count", 2, items.length);
            var sword = items[0];
            check("sword type", Material.DIAMOND_SWORD, sword.getType());
            check("sword count", 1, sword.getAmount());
            check("sword enchantments", Map.of(Enchantment.SHARPNESS, 3), sword.getEnchantments());
            var meta = sword.getItemMeta();
            check("sword name", Component.text("Kits 6.x legacy", NamedTextColor.AQUA).decorate(TextDecoration.BOLD), meta.displayName());
            check("sword lore", List.of(Component.text("第一行", NamedTextColor.GRAY), Component.text("second line")), meta.lore());
            check("sword PDC", "legacy-pdc-v1", meta.getPersistentDataContainer()
                    .get(new NamespacedKey("kitstorageprobe", "marker"), PersistentDataType.STRING));
            check("sword glint override", false, sword.getData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE));
            check("apples type", Material.GOLDEN_APPLE, items[1].getType());
            check("apples count", 7, items[1].getAmount());
            check("apples max stack size", 16, items[1].getData(DataComponentTypes.MAX_STACK_SIZE));
            getLogger().info("KitsProbe legacy storage verified");
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot read the installed legacy fixture through UltiKits", failure);
        }
    }

    private static void check(String field, Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new IllegalStateException(field + ": expected " + expected + ", got " + actual);
        }
    }
}
