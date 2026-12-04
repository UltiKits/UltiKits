package com.ultikits.plugins.kits.commands;

import com.ultikits.plugins.kits.i18n.CatalogueText;
import com.ultikits.plugins.kits.config.KitsConfig;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.plugins.kits.service.KitService;
import com.ultikits.plugins.kits.UltiKits;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.beans.BeanOverrides;
import com.ultikits.ultitools.testkit.beans.ConfigureTestBeans;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.plugin.java.JavaPlugin;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.command.ConsoleCommandSenderMock;
import org.mockbukkit.mockbukkit.command.MessageTarget;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;

import java.lang.reflect.Method;
import java.util.*;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@DisplayName("KitCommands")
@UltiToolsTest(UltiKits.class)
class KitCommandsTest {

    @Autowired
    private KitService kitService;
    @Autowired
    private KitsConfig config;
    @Autowired
    private KitCommands kitCommands;
    @Autowired
    private Messages messages;
    private PlayerMock player;
    private ConsoleCommandSenderMock consoleSender;
    private JavaPlugin framework;

    @ConfigureTestBeans
    static void serviceResults(BeanOverrides beans) {
        beans.replace(UltiKits.class, KitService.class, mock(KitService.class));
    }

    @BeforeEach
    void setUp(ServerMock server) {
        reset(kitService);
        config.setEnabled(true);
        framework = (JavaPlugin) server.getPluginManager().getPlugin("UltiTools");
        language("zh");
        player = server.addPlayer();
        consoleSender = new ConsoleCommandSenderMock();
    }

    private void language(String code) {
        framework.getConfig().set("language", code);
        framework.getConfig().set("fallback-language", code);
    }

    private void assertRefusedAsDisabled(MessageTarget sender) {
        if (sender instanceof PlayerMock viewer) {
            new MessageAssertions(messages).assertMessage(viewer, messages.key("kits.disabled"));
        } else {
            assertThat(sender.nextComponentMessage())
                    .isEqualTo(messages.render(messages.key("kits.disabled"), consoleSender));
        }
        assertThat(sender.nextComponentMessage()).isNull();
    }

    private static List<String> replies(MessageTarget sender) {
        List<String> replies = new ArrayList<>();
        Component message;
        while ((message = sender.nextComponentMessage()) != null) {
            replies.add(LegacyComponentSerializer.legacySection().serialize(message));
        }
        return replies;
    }

    private KitDefinition createKit(String name, String displayName, double price, int level) {
        KitDefinition kit = new KitDefinition();
        kit.setName(name);
        kit.setDisplayName(displayName);
        kit.setPrice(price);
        kit.setLevelRequired(level);
        return kit;
    }

    @Nested
    @DisplayName("Claim Tests")
    class ClaimTests {

        @Test
        @DisplayName("SUCCESS sends success message with kit name")
        void successSendsMessage() {
            when(kitService.claimKit(player, "starter")).thenReturn(KitService.ClaimResult.SUCCESS);

            kitCommands.onClaim(player, "starter");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("成功领取礼包").contains("starter");
        }

        @Test
        @DisplayName("NOT_FOUND sends not found message")
        void notFoundSendsMessage() {
            when(kitService.claimKit(player, "missing")).thenReturn(KitService.ClaimResult.NOT_FOUND);

            kitCommands.onClaim(player, "missing");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("不存在").contains("missing");
        }

        @Test
        @DisplayName("NO_PERMISSION sends permission denied message")
        void noPermissionSendsMessage() {
            when(kitService.claimKit(player, "vip")).thenReturn(KitService.ClaimResult.NO_PERMISSION);

            kitCommands.onClaim(player, "vip");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("没有权限");
        }

        @Test
        @DisplayName("INSUFFICIENT_LEVEL sends level required message")
        void insufficientLevelSendsMessage() {
            KitDefinition kit = createKit("elite", "&cElite", 0, 30);
            when(kitService.claimKit(player, "elite")).thenReturn(KitService.ClaimResult.INSUFFICIENT_LEVEL);
            when(kitService.getKit("elite")).thenReturn(kit);

            kitCommands.onClaim(player, "elite");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("等级不足").contains("30");
        }

        @Test
        @DisplayName("INSUFFICIENT_LEVEL with null kit shows 0 level")
        void insufficientLevelNullKit() {
            when(kitService.claimKit(player, "gone")).thenReturn(KitService.ClaimResult.INSUFFICIENT_LEVEL);
            when(kitService.getKit("gone")).thenReturn(null);

            kitCommands.onClaim(player, "gone");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("等级不足").contains("0");
        }

        @Test
        @DisplayName("INSUFFICIENT_FUNDS sends balance required message")
        void insufficientFundsSendsMessage() {
            KitDefinition kit = createKit("premium", "&6Premium", 500.0, 0);
            when(kitService.claimKit(player, "premium")).thenReturn(KitService.ClaimResult.INSUFFICIENT_FUNDS);
            when(kitService.getKit("premium")).thenReturn(kit);

            kitCommands.onClaim(player, "premium");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("余额不足").contains("500");
        }

        @Test
        @DisplayName("INSUFFICIENT_FUNDS with null kit shows question mark")
        void insufficientFundsNullKit() {
            when(kitService.claimKit(player, "gone")).thenReturn(KitService.ClaimResult.INSUFFICIENT_FUNDS);
            when(kitService.getKit("gone")).thenReturn(null);

            kitCommands.onClaim(player, "gone");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("余额不足").contains("?");
        }

        @Test
        @DisplayName("ECONOMY_UNAVAILABLE says the server has no economy, not insufficient balance (UltiKits/UltiKits#32)")
        void economyUnavailableSendsItsOwnMessage() {
            when(kitService.claimKit(player, "premium")).thenReturn(KitService.ClaimResult.ECONOMY_UNAVAILABLE);

            kitCommands.onClaim(player, "premium");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst())
                    .isEqualTo(ChatColor.RED + CatalogueText.text("zh", "kits.claim.economy_unavailable"));
        }

        @Test
        @DisplayName("ALREADY_CLAIMED sends already claimed message")
        void alreadyClaimedSendsMessage() {
            when(kitService.claimKit(player, "one-time")).thenReturn(KitService.ClaimResult.ALREADY_CLAIMED);

            kitCommands.onClaim(player, "one-time");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("已经领取过");
        }

        @Test
        @DisplayName("ON_COOLDOWN sends cooldown message with remaining time")
        void onCooldownSendsMessage() {
            KitDefinition kit = createKit("daily", "&eDaily", 0, 0);
            when(kitService.claimKit(player, "daily")).thenReturn(KitService.ClaimResult.ON_COOLDOWN);
            when(kitService.getKit("daily")).thenReturn(kit);
            when(kitService.getRemainingCooldown(player, kit)).thenReturn(3600000L);
            when(kitService.formatCooldown(3600000L, player)).thenReturn(Component.text("1h 0m"));

            kitCommands.onClaim(player, "daily");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("冷却中").contains("1h 0m");
        }

        @Test
        @DisplayName("INVENTORY_FULL sends inventory full message")
        void inventoryFullSendsMessage() {
            when(kitService.claimKit(player, "big")).thenReturn(KitService.ClaimResult.INVENTORY_FULL);

            kitCommands.onClaim(player, "big");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("背包空间不足");
        }

        @Test
        @DisplayName("EMPTY_KIT sends empty kit message")
        void emptyKitSendsMessage() {
            when(kitService.claimKit(player, "empty")).thenReturn(KitService.ClaimResult.EMPTY_KIT);

            kitCommands.onClaim(player, "empty");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("礼包内容为空");
        }

        /**
         * UltiKits/UltiKits#20: a refused payment gets its own reply, not the generic
         * "error claiming kit" line the {@code default} branch would otherwise produce, and not
         * the "insufficient balance" line - the balance check passed, the withdrawal did not.
         */
        @Test
        @DisplayName("PAYMENT_FAILED sends its own message, not insufficient balance")
        void paymentFailedSendsOwnMessage() {
            when(kitService.claimKit(player, "paid")).thenReturn(KitService.ClaimResult.PAYMENT_FAILED);

            kitCommands.onClaim(player, "paid");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst())
                    .contains("扣款失败")
                    .doesNotContain("余额不足");
        }

        @Test
        @DisplayName("NOT_RECORDED tells the player nothing was charged or given (UltiKits/UltiKits#26)")
        void notRecordedSendsItsOwnMessage() {
            when(kitService.claimKit(player, "vip")).thenReturn(KitService.ClaimResult.NOT_RECORDED);

            kitCommands.onClaim(player, "vip");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst())
                    .isEqualTo(ChatColor.RED + CatalogueText.text("zh", "kits.claim.not_recorded"));
        }

        @Test
        @DisplayName("NOT_RECORDED_REFUND_FAILED does not claim the payment was returned")
        void notRecordedRefundFailedSendsItsOwnMessage() {
            when(kitService.claimKit(player, "vip")).thenReturn(KitService.ClaimResult.NOT_RECORDED_REFUND_FAILED);

            kitCommands.onClaim(player, "vip");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst())
                    .isEqualTo(ChatColor.RED + CatalogueText.text("zh", "kits.claim.not_recorded_refund_failed"));
        }

        /**
         * Sweep by class: the renderer has no {@code default:} (every outcome has a producer, see
         * {@code ClaimResultProducerTest}), so a result the switch forgets would say nothing at all.
         * Every result must have a reply of its own (UltiKits/UltiKits#27).
         */
        @Test
        @DisplayName("every claim result has a reply of its own")
        void everyResultHasItsOwnReply() {
            when(kitService.getKit(anyString())).thenReturn(null);
            when(kitService.formatCooldown(eq(0L), eq(player))).thenReturn(Component.text("可领取"));
            for (KitService.ClaimResult result : KitService.ClaimResult.values()) {
                assertThat(player.nextComponentMessage()).isNull();
                when(kitService.claimKit(player, "k")).thenReturn(result);

                kitCommands.onClaim(player, "k");

                List<String> received = replies(player);
                assertThat(received).hasSizeGreaterThanOrEqualTo(1);
                assertThat(received).as(result.name()).isNotEmpty();
            }
        }
    }

    @Nested
    @DisplayName("List Tests")
    class ListTests {

        @Test
        @DisplayName("empty list sends no kits message for player")
        void emptyListPlayer() {
            when(kitService.getAvailableKits(player)).thenReturn(Collections.emptyList());

            kitCommands.onList(player);

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("没有可用的礼包");
        }

        @Test
        @DisplayName("empty list sends no kits message for console")
        void emptyListConsole() {
            when(kitService.getKitNames()).thenReturn(Collections.emptyList());

            kitCommands.onList(consoleSender);

            List<String> received = replies(consoleSender);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("没有可用的礼包");
        }

        @Test
        @DisplayName("player sees available kits with header")
        void playerSeesKits() {
            KitDefinition kit1 = createKit("starter", "&aStarter Kit", 0, 0);
            KitDefinition kit2 = createKit("vip", "&6VIP Kit", 100.0, 0);
            when(kitService.getAvailableKits(player)).thenReturn(Arrays.asList(kit1, kit2));

            kitCommands.onList(player);

            List<String> received = replies(player);
            assertThat(received).hasSize(3);
            List<String> messages = received;
            assertThat(messages.get(0)).contains("礼包列表");
            assertThat(messages.get(1)).contains("starter");
            // No economy is registered here, so the price is the plain number (UltiKits/UltiKits#34).
            assertThat(messages.get(2)).contains("vip").contains("(100.0)").doesNotContain("$");
        }

        @Test
        @DisplayName("free kit does not show price")
        void freeKitNoPrice() {
            KitDefinition kit = createKit("free", "&fFree Kit", 0, 0);
            when(kitService.getAvailableKits(player)).thenReturn(Collections.singletonList(kit));

            kitCommands.onList(player);

            List<String> received = replies(player);
            assertThat(received).hasSize(2);
            List<String> messages = received;
            assertThat(messages.get(1)).doesNotContain("$");
        }

        @Test
        @DisplayName("console gets all kits via getKitNames")
        void consoleGetsAllKits() {
            KitDefinition kit = createKit("admin", "&cAdmin Kit", 0, 0);
            when(kitService.getKitNames()).thenReturn(Collections.singletonList("admin"));
            when(kitService.getKit("admin")).thenReturn(kit);

            kitCommands.onList(consoleSender);

            List<String> received = replies(consoleSender);
            assertThat(received).hasSize(2);
            List<String> messages = received;
            assertThat(messages.get(0)).contains("礼包列表");
            assertThat(messages.get(1)).contains("admin");
        }
    }

    @Nested
    @DisplayName("Edit Tests")
    class EditTests {

        @Test
        @DisplayName("no admin permission sends denied message")
        void noPermission() {
            player.addAttachment(framework, "ultikits.kits.admin", false);

            kitCommands.onEdit(player, "starter");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("没有权限");
            verify(kitService, never()).getKit(anyString());
        }

        @Test
        @DisplayName("nonexistent kit sends not found message")
        void kitNotFound() {
            player.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.getKit("missing")).thenReturn(null);

            kitCommands.onEdit(player, "missing");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("不存在").contains("missing");
        }

        /**
         * An editor for a kit that more than one file defines could never be saved, so it is not
         * opened: the admin is told which files conflict instead.
         */
        @Test
        @DisplayName("a kit more than one file defines is not opened for editing, and the files are named")
        void fileConflictIsNotOpened() {
            player.addAttachment(framework, "ultikits.kits.admin", true);
            KitDefinition kit = new KitDefinition();
            kit.setName("vip");
            when(kitService.getKit("vip")).thenReturn(kit);
            when(kitService.conflictingFiles("vip")).thenReturn(Arrays.asList("VIP.yml", "vip.yml"));

            var before = player.getOpenInventory();
            kitCommands.onEdit(player, "vip");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst())
                    .isEqualTo(ChatColor.RED + String.format(
                            CatalogueText.text("zh", "kits.conflict.not_changed"), "vip", "VIP.yml, vip.yml"));
            assertThat(player.getOpenInventory()).isSameAs(before);
        }
    }

    @Nested
    @DisplayName("Create Tests")
    class CreateTests {

        @Test
        @DisplayName("no admin permission sends denied message")
        void noPermission() {
            player.addAttachment(framework, "ultikits.kits.admin", false);

            kitCommands.onCreate(player, "newkit");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("没有权限");
            verify(kitService, never()).createKit(any(), anyString());
        }

        @Test
        @DisplayName("SUCCESS sends created message")
        void success() {
            player.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.createKit(player, "newkit")).thenReturn(KitService.CreateResult.SUCCESS);

            kitCommands.onCreate(player, "newkit");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("已创建礼包").contains("newkit");
        }

        @Test
        @DisplayName("ALREADY_EXISTS sends exists message")
        void alreadyExists() {
            player.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.createKit(player, "dupe")).thenReturn(KitService.CreateResult.ALREADY_EXISTS);

            kitCommands.onCreate(player, "dupe");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("礼包名已存在").contains("dupe");
        }

        @Test
        @DisplayName("FILE_CONFLICT names the files that already define the name")
        void fileConflictNamesTheFiles() {
            player.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.createKit(player, "vip")).thenReturn(KitService.CreateResult.FILE_CONFLICT);
            when(kitService.conflictingFiles("vip")).thenReturn(Arrays.asList("VIP.yml", "vip.yml"));

            kitCommands.onCreate(player, "vip");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst())
                    .isEqualTo(ChatColor.RED + String.format(
                            CatalogueText.text("zh", "kits.conflict.not_changed"), "vip", "VIP.yml, vip.yml"));
        }

        @Test
        @DisplayName("FILE_EXISTS names the file that already exists")
        void fileExistsNamesTheFile() {
            player.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.createKit(player, "vip")).thenReturn(KitService.CreateResult.FILE_EXISTS);
            when(kitService.kitFileNames("vip")).thenReturn(Collections.singletonList("VIP.yml"));

            kitCommands.onCreate(player, "vip");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst())
                    .isEqualTo(ChatColor.RED + String.format(CatalogueText.text("zh", "kits.create.file_exists"), "vip", "VIP.yml"));
        }

        @Test
        @DisplayName("NAME_HAS_PATH says a kit name cannot contain a path")
        void nameHasPathSaysWhy() {
            player.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.createKit(player, "../x")).thenReturn(KitService.CreateResult.NAME_HAS_PATH);

            kitCommands.onCreate(player, "../x");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst())
                    .isEqualTo(ChatColor.RED + String.format(CatalogueText.text("zh", "kits.create.name_has_path"), "../x"));
        }

        @Test
        @DisplayName("INVALID_NAME sends invalid name message")
        void invalidName() {
            player.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.createKit(player, "!bad")).thenReturn(KitService.CreateResult.INVALID_NAME);

            kitCommands.onCreate(player, "!bad");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("无效的礼包名");
        }

        @Test
        @DisplayName("EMPTY_INVENTORY sends empty inventory message")
        void emptyInventory() {
            player.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.createKit(player, "empty")).thenReturn(KitService.CreateResult.EMPTY_INVENTORY);

            kitCommands.onCreate(player, "empty");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("物品栏为空");
        }

        @Test
        @DisplayName("ERROR sends generic error message")
        void error() {
            player.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.createKit(player, "broken")).thenReturn(KitService.CreateResult.ERROR);

            kitCommands.onCreate(player, "broken");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("创建礼包时发生错误");
        }
    }

    @Nested
    @DisplayName("Delete Tests")
    class DeleteTests {

        @Test
        @DisplayName("no admin permission sends denied message")
        void noPermission() {
            consoleSender.addAttachment(framework, "ultikits.kits.admin", false);

            kitCommands.onDelete(consoleSender, "starter");

            List<String> received = replies(consoleSender);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("没有权限");
            verify(kitService, never()).deleteKit(anyString());
        }

        @Test
        @DisplayName("successful delete sends deleted message")
        void successfulDelete() {
            consoleSender.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.deleteKit("old")).thenReturn(KitService.DeleteResult.DELETED);

            kitCommands.onDelete(consoleSender, "old");

            List<String> received = replies(consoleSender);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("已删除礼包").contains("old");
        }

        @Test
        @DisplayName("nonexistent kit sends not found message")
        void nonexistent() {
            consoleSender.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.deleteKit("missing")).thenReturn(KitService.DeleteResult.NOT_FOUND);

            kitCommands.onDelete(consoleSender, "missing");

            List<String> received = replies(consoleSender);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("不存在").contains("missing");
        }

        @Test
        @DisplayName("a kit whose file could not be deleted gets a failure reply, not the deleted message")
        void fileNotDeleted() {
            consoleSender.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.deleteKit("premium")).thenReturn(KitService.DeleteResult.FILE_NOT_DELETED);

            kitCommands.onDelete(consoleSender, "premium");

            List<String> received = replies(consoleSender);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst())
                    .isEqualTo(ChatColor.RED + String.format(
                            CatalogueText.text("zh", "kits.delete.file_not_deleted"), "premium"))
                    .doesNotContain("已删除礼包");
        }

        @Test
        @DisplayName("a kit more than one file defines is not deleted, and the reply names the files")
        void fileConflictNamesTheFiles() {
            consoleSender.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.deleteKit("vip")).thenReturn(KitService.DeleteResult.FILE_CONFLICT);
            when(kitService.conflictingFiles("vip")).thenReturn(Arrays.asList("VIP.yml", "vip.yml"));

            kitCommands.onDelete(consoleSender, "vip");

            List<String> received = replies(consoleSender);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst())
                    .isEqualTo(ChatColor.RED + String.format(
                            CatalogueText.text("zh", "kits.conflict.not_changed"), "vip", "VIP.yml, vip.yml"));
        }

        @Test
        @DisplayName("each delete outcome has its own reply, in both languages")
        void everyOutcomeHasADistinctReply() {
            for (String code : new String[] {"en", "zh"}) {
                language(code);
                Set<String> replies = new HashSet<>();
                for (KitService.DeleteResult outcome : KitService.DeleteResult.values()) {
                    assertThat(consoleSender.nextComponentMessage()).isNull();
                    consoleSender.addAttachment(framework, "ultikits.kits.admin", true);
                    when(kitService.deleteKit("k")).thenReturn(outcome);

                    kitCommands.onDelete(consoleSender, "k");

                    List<String> received = replies(consoleSender);
                    assertThat(received).hasSize(1);
                    replies.add(received.getFirst());
                }
                assertThat(replies).as("distinct replies under language " + code)
                        .hasSize(KitService.DeleteResult.values().length);
            }
            assertThat(CatalogueText.text("en", "kits.delete.file_not_deleted"))
                    .contains("%s").doesNotContainPattern("[\\u4e00-\\u9fff]");
        }

        @Test
        @DisplayName("player can also delete kits with permission")
        void playerDelete() {
            player.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.deleteKit("test")).thenReturn(KitService.DeleteResult.DELETED);

            kitCommands.onDelete(player, "test");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("已删除礼包");
        }
    }

    @Nested
    @DisplayName("Reload Tests")
    class ReloadTests {

        @Test
        @DisplayName("no admin permission sends denied message")
        void noPermission() {
            consoleSender.addAttachment(framework, "ultikits.kits.admin", false);

            kitCommands.onReload(consoleSender);

            List<String> received = replies(consoleSender);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("没有权限");
            verify(kitService, never()).reload();
        }

        @Test
        @DisplayName("reload sends count message")
        void reloadSendsCount() {
            consoleSender.addAttachment(framework, "ultikits.kits.admin", true);
            List<KitDefinition> kits = Arrays.asList(
                    createKit("a", "A", 0, 0),
                    createKit("b", "B", 0, 0),
                    createKit("c", "C", 0, 0));
            when(kitService.getAllKits()).thenReturn(kits);

            kitCommands.onReload(consoleSender);

            verify(kitService).reload();
            List<String> received = replies(consoleSender);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("已重新加载").contains("3");
        }

        @Test
        @DisplayName("player can reload with admin permission")
        void playerReload() {
            player.addAttachment(framework, "ultikits.kits.admin", true);
            when(kitService.getAllKits()).thenReturn(Collections.emptyList());

            kitCommands.onReload(player);

            verify(kitService).reload();
            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst()).contains("已重新加载").contains("0");
        }
    }

    @Nested
    @DisplayName("Tab Completion Tests")
    class TabCompletionTests {

        @Test
        @DisplayName("suggestKitNames returns kit names from service")
        @SuppressWarnings("unchecked")
        void suggestKitNamesReturnsNames() throws Exception {
            List<String> names = Arrays.asList("starter", "vip", "daily");
            when(kitService.getKitNames()).thenReturn(names);

            Method method = KitCommands.class.getDeclaredMethod("suggestKitNames", Player.class);
            method.setAccessible(true); // NOPMD
            List<String> result = (List<String>) method.invoke(kitCommands, player);

            assertThat(result).containsExactlyElementsOf(names);
        }

        @Test
        @DisplayName("suggestKitNames returns empty list when no kits")
        @SuppressWarnings("unchecked")
        void suggestKitNamesEmpty() throws Exception {
            when(kitService.getKitNames()).thenReturn(Collections.emptyList());

            Method method = KitCommands.class.getDeclaredMethod("suggestKitNames", Player.class);
            method.setAccessible(true); // NOPMD
            List<String> result = (List<String>) method.invoke(kitCommands, player);

            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("Help Tests")
    class HelpTests {

        @Test
        @DisplayName("handleHelp sends multiple help lines")
        void helpSendsLines() {
            kitCommands.handleHelp(player);

            List<String> received = replies(player);
            assertThat(received).hasSizeGreaterThanOrEqualTo(7);
            List<String> messages = received;
            assertThat(messages.get(0)).contains("UltiKits");
            assertThat(messages).anyMatch(m -> m.contains("/kits claim"));
            assertThat(messages).anyMatch(m -> m.contains("/kits list"));
            assertThat(messages).anyMatch(m -> m.contains("/kits edit"));
            assertThat(messages).anyMatch(m -> m.contains("/kits create"));
            assertThat(messages).anyMatch(m -> m.contains("/kits delete"));
            assertThat(messages).anyMatch(m -> m.contains("/kits reload"));
        }

        @Test
        @DisplayName("handleHelp works for console sender")
        void helpConsole() {
            kitCommands.handleHelp(consoleSender);

            List<String> received = replies(consoleSender);
            assertThat(received).hasSizeGreaterThanOrEqualTo(7);
            assertThat(received).isNotEmpty();
        }
    }

    @Nested
    @DisplayName("Master Switch Tests")
    class MasterSwitchTests {

        @Test
        @DisplayName("declared default true lets a claim reach the service")
        void declaredDefaultAllowsClaim() {
            when(kitService.claimKit(player, "starter")).thenReturn(KitService.ClaimResult.SUCCESS);

            kitCommands.onClaim(player, "starter");

            verify(kitService).claimKit(player, "starter");
        }

        @Test
        @DisplayName("declared default true lets a list reach the service")
        void declaredDefaultAllowsList() {
            when(kitService.getAvailableKits(player)).thenReturn(Collections.emptyList());

            kitCommands.onList(player);

            verify(kitService).getAvailableKits(player);
        }

        @Test
        @DisplayName("disabled refuses the bare /kits browser without opening it")
        void disabledRefusesOpenGui() {
            config.setEnabled(false);

            kitCommands.onOpenGui(player);

            verifyNoInteractions(kitService);
            assertRefusedAsDisabled(player);
        }

        @Test
        @DisplayName("disabled refuses a claim without touching the service")
        void disabledRefusesClaim() {
            config.setEnabled(false);

            kitCommands.onClaim(player, "starter");

            verifyNoInteractions(kitService);
            assertRefusedAsDisabled(player);
        }

        @Test
        @DisplayName("disabled refuses a list without touching the service")
        void disabledRefusesList() {
            config.setEnabled(false);

            kitCommands.onList(player);

            verifyNoInteractions(kitService);
            assertRefusedAsDisabled(player);
        }

        @Test
        @DisplayName("disabled refuses an edit before the admin-permission check")
        void disabledRefusesEdit() {
            config.setEnabled(false);

            kitCommands.onEdit(player, "starter");

            verifyNoInteractions(kitService);
            assertRefusedAsDisabled(player);
        }

        @Test
        @DisplayName("disabled refuses a create before the admin-permission check")
        void disabledRefusesCreate() {
            config.setEnabled(false);

            kitCommands.onCreate(player, "newkit");

            verifyNoInteractions(kitService);
            assertRefusedAsDisabled(player);
        }

        @Test
        @DisplayName("disabled refuses a delete from the console before the admin-permission check")
        void disabledRefusesDelete() {
            config.setEnabled(false);
            consoleSender.addAttachment(framework, "ultikits.kits.admin", false);
            assertThat(consoleSender.hasPermission("ultikits.kits.admin")).isFalse();

            kitCommands.onDelete(consoleSender, "starter");

            verifyNoInteractions(kitService);
            assertRefusedAsDisabled(consoleSender);
        }

        @Test
        @DisplayName("disabled refuses a reload from the console before the admin-permission check")
        void disabledRefusesReload() {
            config.setEnabled(false);
            consoleSender.addAttachment(framework, "ultikits.kits.admin", false);
            assertThat(consoleSender.hasPermission("ultikits.kits.admin")).isFalse();

            kitCommands.onReload(consoleSender);

            verifyNoInteractions(kitService);
            assertRefusedAsDisabled(consoleSender);
        }

        @Test
        @DisplayName("a switch flip after construction takes effect on the very next command")
        void flipTakesEffectWithoutReconstruction() {
            when(kitService.claimKit(player, "starter")).thenReturn(KitService.ClaimResult.SUCCESS);

            kitCommands.onClaim(player, "starter");
            verify(kitService, times(1)).claimKit(player, "starter");

            // Mirrors what ConfigManager#reloadConfigs does on /ul reload: it re-reads the file into
            // the SAME KitsConfig instance this command object already holds. Nothing is rebuilt, so
            // a command that cached the value at construction would keep serving the old one.
            config.setEnabled(false);
            kitCommands.onClaim(player, "starter");

            verify(kitService, times(1)).claimKit(player, "starter");
        }

        @Test
        @DisplayName("disabled refuses /kits help, which the framework short-circuits past every mapping")
        void disabledRefusesHelp() {
            config.setEnabled(false);

            kitCommands.handleHelp(consoleSender);

            verifyNoInteractions(kitService);
            assertRefusedAsDisabled(consoleSender);
        }

        @Test
        @DisplayName("declared default true still prints the usage summary")
        void declaredDefaultStillPrintsHelp() {
            kitCommands.handleHelp(consoleSender);

            List<String> received = replies(consoleSender);
            assertThat(received).hasSizeGreaterThanOrEqualTo(2);
            assertThat(received).anyMatch(line -> line.contains("/kits claim <name>"));
            assertThat(received).noneMatch(line -> line.contains("礼包系统当前已关闭"));
        }

        @Test
        @DisplayName("SYSTEM_DISABLED from the gateway renders the refusal")
        void systemDisabledFromTheGatewayIsRendered() {
            // The command gate is left ON deliberately: this is the shape of a future caller that
            // reaches the service without pre-checking, which is the case the gateway guard exists
            // for. The renderer must name the switch.
            when(kitService.claimKit(player, "starter"))
                    .thenReturn(KitService.ClaimResult.SYSTEM_DISABLED);

            kitCommands.onClaim(player, "starter");

            List<String> received = replies(player);
            assertThat(received).hasSize(1);
            assertThat(received.getFirst())
                    .contains("礼包系统当前已关闭");
        }

        @Test
        @DisplayName("a switch flip back to true re-enables the command in the same way")
        void flipBackReEnables() {
            when(kitService.claimKit(player, "starter")).thenReturn(KitService.ClaimResult.SUCCESS);
            config.setEnabled(false);

            kitCommands.onClaim(player, "starter");
            verifyNoInteractions(kitService);

            config.setEnabled(true);
            kitCommands.onClaim(player, "starter");

            verify(kitService, times(1)).claimKit(player, "starter");
        }
    }
}
