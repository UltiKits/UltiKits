package com.ultikits.plugins.kits.service;

import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.plugins.kits.entity.KitClaimData;
import com.ultikits.plugins.kits.text.KitMessages;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.beans.BeanOverrides;
import com.ultikits.ultitools.testkit.beans.ConfigureTestBeans;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.spy;

@UltiToolsTest(UltiKits.class)
class KitClaimTimingTest {
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    @Autowired
    private UltiKits plugin;
    @Autowired
    private KitService kits;
    @Autowired
    private Messages messages;
    @Autowired
    private Clock clock;

    @ConfigureTestBeans
    static void freezeClock(BeanOverrides beans) {
        beans.replace(UltiKits.class, Clock.class, spy(Clock.fixed(NOW, ZoneOffset.UTC)));
    }

    @ParameterizedTest
    @CsvSource({"-999,1,0s,kits.cooldown.seconds,ON_COOLDOWN", "-1000,0,Available,kits.status.available,SUCCESS"})
    void cooldownUsesTheSameFloorAndExactExpiryAsSixX(long lastClaimDelta, long remaining, String expectedEnglish,
                                                      String key, KitService.ClaimResult result, ServerMock server)
            throws IOException {
        var player = server.addPlayer();
        fixture("clock", "cooldown: 1\nreBuyable: true\n");
        plugin.getDataOperator(KitClaimData.class).insert(KitClaimData.builder()
                .uuid(player.getUniqueId() + "_clock").playerUuid(player.getUniqueId().toString())
                .kitName("clock").lastClaim(NOW.toEpochMilli() + lastClaimDelta).claimCount(1).build());
        var kit = kits.getKit("clock");
        assertThat(kits.getRemainingCooldown(player, kit)).isEqualTo(remaining);
        var englishReference = remaining == 0 ? messages.render(messages.key(key), Locale.ENGLISH)
                : messages.render(messages.key(key), Locale.ENGLISH, Arg.number("count", 0));
        assertThat(PlainTextComponentSerializer.plainText().serialize(englishReference)).isEqualTo(expectedEnglish);
        assertThat(kits.formatCooldown(remaining, player)).isEqualTo(englishReference);
        assertThat(kits.claimKit(player, "clock")).isEqualTo(result);
        assertThat(player.getInventory().contains(Material.GOLDEN_APPLE)).isEqualTo(remaining == 0);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void refusalKeepsDurationWhenCooldownExpiresBeforeReply(boolean browser, ServerMock server) throws IOException {
        var player = server.addPlayer();
        fixture("clock", "cooldown: 1\nreBuyable: true\n");
        plugin.getDataOperator(KitClaimData.class).insert(KitClaimData.builder()
                .uuid(player.getUniqueId() + "_clock").playerUuid(player.getUniqueId().toString())
                .kitName("clock").lastClaim(NOW.toEpochMilli() - 999).claimCount(1).build());

        var result = kits.claimKit(player, "clock");
        assertThat(result).isEqualTo(KitService.ClaimResult.ON_COOLDOWN);
        doReturn(NOW.toEpochMilli() + 1).when(clock).millis();
        try {
            KitMessages.claim(messages, kits, player, "clock", browser ? kits.getKit("clock") : null, result);
        } finally {
            reset(clock);
        }

        assertThat(PlainTextComponentSerializer.plainText().serialize(player.nextComponentMessage()))
                .contains("Kit on cooldown, remaining: 0s");
        assertThat(player.getInventory().contains(Material.GOLDEN_APPLE)).isFalse();
    }

    @Test
    void physicalDeliveryAndRecordingPrecedeOneTickPlayerThenConsoleRewards(ServerMock server) throws IOException {
        var player = server.addPlayer();
        var rewards = new ArrayList<String>();
        var command = new Command("kitsrewardprobe") {
            @Override
            public boolean execute(CommandSender sender, String label, String[] arguments) {
                rewards.add((sender == player ? "player:" : "console:") + String.join(" ", arguments));
                return true;
            }
        };
        server.getCommandMap().register("kitsprobe", command);
        fixture("rewards", "playerCommands: ['kitsrewardprobe one {player}', 'kitsrewardprobe two']\n"
                + "consoleCommands: ['kitsrewardprobe three {player}', 'kitsrewardprobe four']\n");
        assertThat(kits.claimKit(player, "rewards")).isEqualTo(KitService.ClaimResult.SUCCESS);
        assertThat(player.getInventory().all(Material.GOLDEN_APPLE).values())
                .singleElement().isEqualTo(new ItemStack(Material.GOLDEN_APPLE, 2));
        assertThat(kits.claimKit(player, "rewards")).isEqualTo(KitService.ClaimResult.ALREADY_CLAIMED);
        assertThat(rewards).isEmpty();
        var time = new TestTime(server);
        time.advanceTicks(1);
        assertThat(rewards).containsExactlyElementsOf(List.of("player:one " + player.getName(), "player:two",
                "console:three " + player.getName(), "console:four"));
        time.advanceTicks(3);
        assertThat(rewards).hasSize(4);
    }

    private void fixture(String name, String config) throws IOException {
        Path folder = Path.of(plugin.getResourceFolderPath(), "kits");
        Files.createDirectories(folder);
        Files.writeString(folder.resolve(name + ".yml"), config);
        kits.loadKits();
        assertThat(kits.saveKitItems(name, new ItemStack[]{new ItemStack(Material.GOLDEN_APPLE, 2)}))
                .isEqualTo(KitService.SaveResult.SUCCESS);
    }
}
