package com.ultikits.plugins.kits;

import com.ultikits.ultitools.testkit.server.RealServer;
import com.ultikits.ultitools.testkit.server.UltiToolsServerTest;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsServerTest(alsoInstall = {"target/paper-plugins/Vault.jar", "target/paper-plugins/PlaceholderAPI-2.12.3.jar",
        "target/paper-plugins/UltiKitsPaperProbe.jar"})
class UltiKitsServerIT {
    private static final String PROBE = "[UltiKitsPaperProbe] KitsProbe ";
    private static final List<String> PLAYER_COMMANDS = List.of("kits edit starter", "kits claim starter", "kits create console-test");

    @Test
    void packagedKitsLoadsWithVaultAndPlaceholderApi(RealServer server) throws IOException, InterruptedException {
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
        assertThat(server.console("kitspaperprobe")).isEqualTo("KitsProbe scheduled");
        String log = awaitProbe(server, "end " + PLAYER_COMMANDS.getLast());
        for (String command : PLAYER_COMMANDS) {
            int begin = log.indexOf(PROBE + "begin " + command);
            int end = log.indexOf(PROBE + "end " + command);
            assertThat(begin).as("native console dispatch of %s", command).isNotNegative();
            assertThat(end).as("native console finished %s", command).isGreaterThan(begin);
            assertThat(log.substring(begin, end))
                    .containsAnyOf("Unknown command, please enter /kits help for help", "未知指令，请使用/kits help获取帮助")
                    .contains("=== UltiKits ===", "/kits claim <name>");
        }
        var kitsDirectory = server.directory().resolve("plugins/UltiTools/pluginConfig/UltiTools-Kits/kits");
        assertThat(kitsDirectory.resolve("console-test.yml")).doesNotExist();

        byte[] fixture;
        try (var input = getClass().getResourceAsStream("/legacy/storageprobe.yml")) {
            assertThat(input).isNotNull();
            fixture = input.readAllBytes();
        }
        var installed = kitsDirectory.resolve("storageprobe.yml");
        Files.write(installed, fixture);
        assertThat(server.console("kitspaperprobe storage")).isEqualTo("KitsProbe storage scheduled");
        awaitProbe(server, "legacy storage verified");
        assertThat(Files.readAllBytes(installed)).isEqualTo(fixture);
        server.assertNoErrors();
    }

    private static String awaitProbe(RealServer server, String marker) throws IOException, InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        do {
            String log = Files.readString(server.consoleLog());
            if (log.contains(PROBE + marker)) {
                return log;
            }
            Thread.sleep(50);
        } while (System.nanoTime() < deadline);
        server.assertNoErrors();
        throw new AssertionError("Probe did not log " + marker + "; see " + server.consoleLog());
    }
}
