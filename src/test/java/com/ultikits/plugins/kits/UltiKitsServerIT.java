package com.ultikits.plugins.kits;

import com.ultikits.ultitools.testkit.server.RealServer;
import com.ultikits.ultitools.testkit.server.UltiToolsServerTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsServerTest(alsoInstall = {"target/paper-plugins/Vault.jar", "target/paper-plugins/PlaceholderAPI-2.12.3.jar"})
class UltiKitsServerIT {
    @Test
    void packagedKitsLoadsWithVaultAndPlaceholderApi(RealServer server) {
        server.assertModuleLoaded("UltiTools-Kits");
        server.assertCommandRegistered("kits");
        server.assertCommandRegistered("kit");
        assertThat(server.console("version Vault")).contains("1.7.3-b131");
        assertThat(server.console("version PlaceholderAPI")).contains("2.12.3");
        assertThat(server.console("kits help")).contains("/kits claim <name>", "/kits list", "/kits edit <name>",
                "/kits create <name>", "/kits delete <name>", "/kits reload");
        assertThat(server.console("kit list")).contains("starter");
        assertThat(server.console("kits reload")).containsAnyOf("Reloaded 1 kits", "已重新加载 1 个礼包");
        assertThat(server.console("kits")).containsAnyOf("This command can only be performed in GAME!", "只有游戏内可以执行这个指令！");
        assertThat(server.console("kits edit starter")).contains("Incorrect argument for command");
        assertThat(server.console("kits claim starter")).contains("Incorrect argument for command");
        server.assertNoErrors();
    }
}
