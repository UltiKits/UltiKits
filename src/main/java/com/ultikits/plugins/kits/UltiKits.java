package com.ultikits.plugins.kits;

import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.UltiToolsModule;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

@UltiToolsModule
public class UltiKits extends UltiToolsPlugin {
    @Autowired
    private Messages messages;

    @Override
    public boolean registerSelf() {
        String minecraftVersion = Bukkit.getBukkitVersion();
        Plugin core = Bukkit.getPluginManager().getPlugin("UltiTools");
        String frameworkVersion = core == null ? null : core.getDescription().getVersion();
        StartupCompatibility.Result compatibility = StartupCompatibility.check(minecraftVersion, frameworkVersion);
        // The api-version: 71500 descriptor rejects these versions before normal registration.
        // Retain this guard for direct registerSelf() callers, which do not pass through the descriptor gate;
        // it does not add another refusal on any supported framework. UNKNOWN still warns as before.
        if (compatibility == StartupCompatibility.Result.REFUSE) {
            getLogger().error(startupText("kits.startup.framework_required", minecraftVersion, frameworkVersion));
            return false;
        }
        if (compatibility == StartupCompatibility.Result.UNKNOWN) {
            getLogger().warn(startupText("kits.startup.version_unknown", minecraftVersion, frameworkVersion));
        }
        return true;
    }

    private String startupText(String key, String server, String framework) {
        return PlainTextComponentSerializer.plainText().serialize(messages.render(messages.key(key), Audience.empty(),
                Arg.string("server", String.valueOf(server)), Arg.string("framework", String.valueOf(framework))));
    }
}
