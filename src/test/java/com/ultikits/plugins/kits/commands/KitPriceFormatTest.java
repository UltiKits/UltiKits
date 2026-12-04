package com.ultikits.plugins.kits.commands;

import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.beans.BeanOverrides;
import com.ultikits.ultitools.testkit.beans.ConfigureTestBeans;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.utils.EconomyUtils;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

/**
 * A kit's price in chat is formatted by the server's economy, as the kit browser already formats it:
 * {@code /kits list} and the insufficient-balance reply printed a hard-coded {@code $} and the raw
 * double, so a server whose currency is not dollars showed two different prices (UltiKits/UltiKits#34).
 */
@DisplayName("kit prices in chat use the economy's format")
@UltiToolsTest(UltiKits.class)
class KitPriceFormatTest {

    @Autowired
    private KitService kitService;
    @Autowired
    private KitCommands commands;
    @Autowired
    private Messages messages;
    private PlayerMock player;

    @ConfigureTestBeans
    static void claimOutcomes(BeanOverrides beans) {
        beans.replace(UltiKits.class, KitService.class, mock(KitService.class));
    }

    @BeforeEach
    void setUp(ServerMock server) {
        var framework = (JavaPlugin) server.getPluginManager().getPlugin("UltiTools");
        framework.getConfig().set("language", "en");
        framework.getConfig().set("fallback-language", "en");
        reset(kitService);
        Economy economy = mock(Economy.class);
        when(economy.format(250.0)).thenReturn("250 Coins");
        var vault = server.getPluginManager().getPlugin("Vault");
        if (vault == null) {
            vault = MockBukkit.createMockPlugin("Vault");
        }
        server.getServicesManager().register(Economy.class, economy, vault, ServicePriority.Normal);
        EconomyUtils.reset();
        assertThat(EconomyUtils.isAvailable()).isTrue();
        player = server.addPlayer();
    }

    @AfterEach
    void tearDown(ServerMock server) {
        server.getServicesManager().unregisterAll(server.getPluginManager().getPlugin("Vault"));
        EconomyUtils.reset();
    }

    private KitDefinition paidKit() {
        KitDefinition kit = new KitDefinition();
        kit.setName("vip");
        kit.setDisplayName("&6VIP Kit");
        kit.setPrice(250.0);
        return kit;
    }

    @Test
    @DisplayName("/kits list shows the economy-formatted price, not a hard-coded dollar sign")
    void listUsesTheEconomyFormat() {
        when(kitService.getAvailableKits(player)).thenReturn(List.of(paidKit()));

        commands.onList(player);

        new MessageAssertions(messages).assertMessage(player, messages.key("kits.list.title"));
        var kitLine = player.nextComponentMessage();
        assertThat(PlainTextComponentSerializer.plainText().serialize(kitLine))
                .isEqualTo("vip - VIP Kit (250 Coins)");
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    @DisplayName("the insufficient-balance reply names the economy-formatted price")
    void insufficientBalanceUsesTheEconomyFormat() {
        when(kitService.getKit("vip")).thenReturn(paidKit());
        when(kitService.claimKit(player, "vip")).thenReturn(KitService.ClaimResult.INSUFFICIENT_FUNDS);

        commands.onClaim(player, "vip");

        new MessageAssertions(messages).assertMessage(player, messages.key("kits.claim.insufficient_funds_price"),
                Arg.string("price", "250 Coins"));
        assertThat(player.nextComponentMessage()).isNull();
    }
}
