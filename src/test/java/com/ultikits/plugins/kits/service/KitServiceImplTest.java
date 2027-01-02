package com.ultikits.plugins.kits.service;

import com.ultikits.plugins.kits.DropRecordingWorld;
import com.ultikits.plugins.kits.i18n.CatalogueText;
import com.ultikits.plugins.kits.MockBukkitSupport;
import com.ultikits.plugins.kits.config.KitsConfig;
import com.ultikits.plugins.kits.entity.KitClaimData;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.config.CrashSafeYamlFiles;
import com.ultikits.ultitools.config.OperatorFiles;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.interfaces.Query;
import com.ultikits.ultitools.interfaces.impl.logger.PluginLogger;
import com.ultikits.ultitools.utils.EconomyUtils;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicePriority;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.scheduling.TaskContext;
import com.ultikits.ultitools.scheduling.TaskHandle;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.*;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DisplayName("KitServiceImpl")
class KitServiceImplTest {

    @TempDir
    File tempDir;

    private UltiToolsPlugin plugin;
    private PluginLogger mockLogger;
    @SuppressWarnings("unchecked")
    private DataOperator<KitClaimData> mockClaimOperator;
    @SuppressWarnings("unchecked")
    private Query<KitClaimData> mockQuery;
    private KitsConfig config;
    private KitServiceImpl service;
    private final Clock clock = Clock.fixed(Instant.ofEpochMilli(2_000_000_000), ZoneOffset.UTC);
    private CatalogueText catalogue;
    private Messages messages;
    private Scheduler ownedScheduler;
    private TaskContext global;
    private TaskHandle handle;
    private final List<Runnable> pendingRewards = new ArrayList<>();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        catalogue = new CatalogueText(tempDir.toPath().resolve("messages"));
        messages = catalogue.messages();
        ownedScheduler = mock(Scheduler.class);
        global = mock(TaskContext.class);
        handle = mock(TaskHandle.class);
        when(ownedScheduler.global()).thenReturn(global);
        when(global.runLater(eq(Duration.ofMillis(50)), any(Runnable.class))).thenAnswer(call -> {
            pendingRewards.add(call.getArgument(1));
            return handle;
        });
        when(handle.completion()).thenReturn(CompletableFuture.completedFuture(null));
        plugin = mock(UltiToolsPlugin.class);
        config = new KitsConfig("config/config.yml");
        mockLogger = mock(PluginLogger.class);
        mockClaimOperator = mock(DataOperator.class);
        mockQuery = mock(Query.class);

        when(plugin.getLogger()).thenReturn(mockLogger);
        when(plugin.getResourceFolderPath()).thenReturn(tempDir.getAbsolutePath());
        catalogue.language("zh");
        when(plugin.getDataOperator(KitClaimData.class)).thenReturn(mockClaimOperator);
        when(mockClaimOperator.query()).thenReturn(mockQuery);
        when(mockQuery.where(anyString())).thenReturn(mockQuery);
        when(mockQuery.eq(any())).thenReturn(mockQuery);
        when(mockQuery.and(anyString())).thenReturn(mockQuery);
        when(mockQuery.list()).thenReturn(Collections.emptyList());
    }

    @AfterEach
    void tearDown() {
        catalogue.close();
        EconomyUtils.reset();
        if (MockBukkit.isMocked()) {
            MockBukkitSupport.shutdown();
        }
    }

    /**
     * Create a KitServiceImpl after kit files have been set up in tempDir.
     * The constructor calls loadKits(), so files must exist before construction.
     */
    private KitServiceImpl createService() {
        return new KitServiceImpl(plugin, config, clock, messages, catalogue, ownedScheduler);
    }

    /**
     * Create a minimal kit YAML file in the kits folder.
     */
    private File createKitFile(String name, String displayName, String icon, double price,
                               int levelRequired, String permission, boolean reBuyable, long cooldown) throws IOException {
        File kitsFolder = new File(tempDir, "kits");
        kitsFolder.mkdirs();
        File kitFile = new File(kitsFolder, name + ".yml");

        StringBuilder yaml = new StringBuilder();
        yaml.append("displayName: \"").append(displayName).append("\"\n");
        yaml.append("icon: ").append(icon).append("\n");
        yaml.append("price: ").append(price).append("\n");
        yaml.append("levelRequired: ").append(levelRequired).append("\n");
        yaml.append("permission: \"").append(permission).append("\"\n");
        yaml.append("reBuyable: ").append(reBuyable).append("\n");
        yaml.append("cooldown: ").append(cooldown).append("\n");
        yaml.append("items: \"someBase64Data\"\n");
        yaml.append("description:\n  - \"A test kit\"\n");
        yaml.append("playerCommands: []\n");
        yaml.append("consoleCommands: []\n");

        FileWriter writer = new FileWriter(kitFile);
        writer.write(yaml.toString());
        writer.close();
        return kitFile;
    }

    private File createSimpleKitFile(String name) throws IOException {
        return createKitFile(name, "&a" + name, "CHEST", 0, 0, "", false, 0);
    }

    private File createKitFileWithItems(String name, String items) throws IOException {
        File kitsFolder = new File(tempDir, "kits");
        kitsFolder.mkdirs();
        File kitFile = new File(kitsFolder, name + ".yml");

        StringBuilder yaml = new StringBuilder();
        yaml.append("displayName: \"&a").append(name).append("\"\n");
        yaml.append("icon: CHEST\n");
        yaml.append("price: 0\n");
        yaml.append("levelRequired: 0\n");
        yaml.append("permission: \"\"\n");
        yaml.append("reBuyable: false\n");
        yaml.append("cooldown: 0\n");
        yaml.append("items: \"").append(items).append("\"\n");
        yaml.append("description:\n  - \"A test kit\"\n");
        yaml.append("playerCommands: []\n");
        yaml.append("consoleCommands: []\n");

        FileWriter writer = new FileWriter(kitFile);
        writer.write(yaml.toString());
        writer.close();
        return kitFile;
    }

    /**
     * Inject a KitDefinition into the service's internal kits map via reflection.
     */
    private void injectKit(KitServiceImpl svc, KitDefinition kit) throws Exception {
        Field kitsField = KitServiceImpl.class.getDeclaredField("kits");
        kitsField.setAccessible(true); // NOPMD
        @SuppressWarnings("unchecked")
        Map<String, KitDefinition> kitsMap = (Map<String, KitDefinition>) kitsField.get(svc);
        kitsMap.put(kit.getName().toLowerCase(), kit);
    }

    /**
     * Makes a mock Vault economy available through the public Bukkit/Vault types only
     * (UltiKits/UltiKits#19): boots the module's shared MockBukkit server (shut down again in
     * {@link #tearDown()}), adds a mock plugin named {@code Vault} and registers the returned
     * {@link Economy} with the live services manager, which is exactly what the framework's
     * default economy bridge resolves. No framework-internal seam or private field is touched.
     */
    private Economy setupMockEconomy() {
        Economy mockEconomy = mock(Economy.class);
        MockBukkitSupport.bootstrap();
        Plugin vault = MockBukkit.createMockPlugin("Vault");
        Bukkit.getServicesManager().register(Economy.class, mockEconomy, vault, ServicePriority.Normal);
        EconomyUtils.reset();
        assertThat(EconomyUtils.isAvailable()).isTrue();
        return mockEconomy;
    }

    /**
     * With a live MockBukkit server: registers the plugin named {@code UltiTools} that the service
     * schedules its reward commands for (UltiKits/UltiKits#41). Without it the service reports the
     * commands as not run, exactly as on a server where the framework plugin is missing.
     */
    private static void registerUltiToolsPlugin() {
        if (Bukkit.getPluginManager().getPlugin("UltiTools") == null) {
            MockBukkit.createMockPlugin("UltiTools");
        }
    }

    /** With a live MockBukkit server: runs the tasks scheduled so far, as the next server tick does. */
    private void runDeferredTasks() {
        List<Runnable> due = List.copyOf(pendingRewards);
        pendingRewards.clear();
        due.forEach(Runnable::run);
    }

    private Player createMockPlayer() {
        Player player = mock(Player.class);
        when(player.getName()).thenReturn("TestPlayer");
        when(player.getUniqueId()).thenReturn(UUID.fromString("00000000-0000-0000-0000-000000000001"));
        when(player.getLevel()).thenReturn(10);
        when(player.isOnline()).thenReturn(true);
        doCallRealMethod().when(player).forEachAudience(any());
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        return player;
    }

    private Player createMockPlayerWithUuid(UUID uuid, String name, int level) {
        Player player = mock(Player.class);
        when(player.getName()).thenReturn(name);
        when(player.getUniqueId()).thenReturn(uuid);
        when(player.getLevel()).thenReturn(level);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        return player;
    }

    private KitDefinition createTestKit(String name) {
        KitDefinition kit = new KitDefinition();
        kit.setName(name);
        kit.setDisplayName("&a" + name);
        kit.setIcon("CHEST");
        kit.setItems("someBase64Data");
        return kit;
    }

    private ItemStack mockItemStack(Material material) {
        ItemStack item = mock(ItemStack.class);
        when(item.getType()).thenReturn(material);
        return item;
    }

    // =========================================================================
    // Constructor Tests
    // =========================================================================
    @Nested
    @DisplayName("Constructor Tests")
    class ConstructorTests {

        @Test
        @DisplayName("constructor initializes all fields from plugin")
        void constructorInitializesFields() {
            new File(tempDir, "kits").mkdirs();
            service = createService();

            verify(plugin).getLogger();
            verify(plugin).getDataOperator(KitClaimData.class);
            verify(plugin, atLeastOnce()).getResourceFolderPath();
        }

        @Test
        @DisplayName("constructor calls loadKits during initialization")
        void constructorCallsLoadKits() throws IOException {
            createSimpleKitFile("autoloaded");

            service = createService();

            assertThat(service.getKit("autoloaded")).isNotNull();
        }
    }

    // =========================================================================
    // Loading Tests
    // =========================================================================
    @Nested
    @DisplayName("Loading Tests")
    class LoadingTests {

        @Test
        @DisplayName("loads kits from YAML files in kits folder")
        void loadsFromYamlFiles() throws IOException {
            createKitFile("starter", "&aStarter Kit", "CHEST", 0, 0, "", false, 0);
            createKitFile("vip", "&bVIP Kit", "DIAMOND", 100, 5, "kit.vip", true, 3600);

            service = createService();

            assertThat(service.getAllKits()).hasSize(2);
            assertThat(service.getKit("starter")).isNotNull();
            assertThat(service.getKit("vip")).isNotNull();
        }

        @Test
        @DisplayName("creates kits folder if not exists")
        void createsFolderIfNotExists() {
            service = createService();

            File kitsFolder = new File(tempDir, "kits");
            assertThat(kitsFolder).exists().isDirectory();
        }

        @Test
        @DisplayName("logs warning when no kit files found")
        void logsWarningWhenEmpty() {
            new File(tempDir, "kits").mkdirs();

            service = createService();

            verify(mockLogger).warn(contains("没有找到礼包配置文件"));
            assertThat(service.getAllKits()).isEmpty();
        }

        @Test
        @DisplayName("loads multiple kits and reports count")
        void loadsMultipleKits() throws IOException {
            createSimpleKitFile("kit1");
            createSimpleKitFile("kit2");
            createSimpleKitFile("kit3");

            service = createService();

            assertThat(service.getAllKits()).hasSize(3);
            verify(mockLogger).info(contains("3"));
        }

        @Test
        @DisplayName("normalizes kit names to lowercase")
        void normalizesNamesToLowercase() throws IOException {
            createKitFile("MyKit", "&aMy Kit", "CHEST", 0, 0, "", false, 0);

            service = createService();

            assertThat(service.getKit("mykit")).isNotNull();
        }

        @Test
        @DisplayName("handles invalid icon material gracefully with CHEST fallback")
        void handlesInvalidIcon() throws IOException {
            createKitFile("badicon", "&aBad", "NOT_A_MATERIAL", 0, 0, "", false, 0);

            service = createService();

            KitDefinition kit = service.getKit("badicon");
            assertThat(kit).isNotNull();
            assertThat(kit.getIcon()).isEqualTo("CHEST");
            verify(mockLogger).warn(contains("图标无效: NOT_A_MATERIAL"));
        }

        @Test
        @DisplayName("parses all kit fields from YAML")
        void parsesAllFields() throws IOException {
            createKitFile("full", "&6Full Kit", "DIAMOND_SWORD", 50.5, 10,
                    "kit.full", true, 7200);

            service = createService();

            KitDefinition kit = service.getKit("full");
            assertThat(kit).isNotNull();
            assertThat(kit.getDisplayName()).isEqualTo("&6Full Kit");
            assertThat(kit.getIcon()).isEqualTo("DIAMOND_SWORD");
            assertThat(kit.getPrice()).isEqualTo(50.5);
            assertThat(kit.getLevelRequired()).isEqualTo(10);
            assertThat(kit.getPermission()).isEqualTo("kit.full");
            assertThat(kit.isReBuyable()).isTrue();
            assertThat(kit.getCooldown()).isEqualTo(7200);
        }

        @Test
        @DisplayName("ignores non-yml files in kits folder")
        void ignoresNonYmlFiles() throws IOException {
            createSimpleKitFile("valid");
            File kitsFolder = new File(tempDir, "kits");
            new File(kitsFolder, "readme.txt").createNewFile();
            new File(kitsFolder, "backup.bak").createNewFile();

            service = createService();

            assertThat(service.getAllKits()).hasSize(1);
        }

        @Test
        @DisplayName("reload clears and reloads kits")
        void reloadClearsAndReloads() throws IOException {
            createSimpleKitFile("original");
            service = createService();
            assertThat(service.getAllKits()).hasSize(1);

            createSimpleKitFile("added");
            service.reload();

            assertThat(service.getAllKits()).hasSize(2);
            assertThat(service.getKit("added")).isNotNull();
        }

        @Test
        @DisplayName("reload removes kits whose files were deleted")
        void reloadRemovesDeletedKits() throws IOException {
            File kitFile = createSimpleKitFile("temporary");
            service = createService();
            assertThat(service.getKit("temporary")).isNotNull();

            kitFile.delete();
            service.reload();

            assertThat(service.getKit("temporary")).isNull();
            assertThat(service.getAllKits()).isEmpty();
        }

        @Test
        @DisplayName("kit name is set from file name, not YAML content")
        void kitNameFromFileName() throws IOException {
            createSimpleKitFile("warrior");

            service = createService();

            KitDefinition kit = service.getKit("warrior");
            assertThat(kit).isNotNull();
            assertThat(kit.getName()).isEqualTo("warrior");
        }

        @Test
        @DisplayName("loads kit with empty items field")
        void loadsKitWithEmptyItems() throws IOException {
            createKitFileWithItems("emptyitems", "");

            service = createService();

            KitDefinition kit = service.getKit("emptyitems");
            assertThat(kit).isNotNull();
            assertThat(kit.hasItems()).isFalse();
        }

        @Test
        @DisplayName("loadKits clears existing kits before loading")
        void loadKitsClearsExisting() throws Exception {
            new File(tempDir, "kits").mkdirs();
            service = createService();
            injectKit(service, createTestKit("injected"));
            assertThat(service.getAllKits()).hasSize(1);

            service.loadKits();

            assertThat(service.getAllKits()).isEmpty();
        }

        @Test
        @DisplayName("parses kit description as string list")
        void parsesDescriptionList() throws IOException {
            File kitsFolder = new File(tempDir, "kits");
            kitsFolder.mkdirs();
            File kitFile = new File(kitsFolder, "desc.yml");

            StringBuilder yaml = new StringBuilder();
            yaml.append("displayName: \"&aDesc Kit\"\n");
            yaml.append("icon: CHEST\n");
            yaml.append("description:\n");
            yaml.append("  - \"&7Line one\"\n");
            yaml.append("  - \"&eLine two\"\n");
            yaml.append("  - \"&6Line three\"\n");
            yaml.append("items: \"\"\n");

            FileWriter writer = new FileWriter(kitFile);
            writer.write(yaml.toString());
            writer.close();

            service = createService();

            KitDefinition kit = service.getKit("desc");
            assertThat(kit).isNotNull();
            assertThat(kit.getDescription()).hasSize(3);
            assertThat(kit.getDescription()).containsExactly("&7Line one", "&eLine two", "&6Line three");
        }

        @Test
        @DisplayName("parses kit with player and console commands")
        void parsesCommandLists() throws IOException {
            File kitsFolder = new File(tempDir, "kits");
            kitsFolder.mkdirs();
            File kitFile = new File(kitsFolder, "cmdkit.yml");

            StringBuilder yaml = new StringBuilder();
            yaml.append("displayName: \"&aCmd Kit\"\n");
            yaml.append("icon: CHEST\n");
            yaml.append("items: \"data\"\n");
            yaml.append("playerCommands:\n");
            yaml.append("  - \"spawn\"\n");
            yaml.append("  - \"msg {player} hello\"\n");
            yaml.append("consoleCommands:\n");
            yaml.append("  - \"give {player} diamond 1\"\n");

            FileWriter writer = new FileWriter(kitFile);
            writer.write(yaml.toString());
            writer.close();

            service = createService();

            KitDefinition kit = service.getKit("cmdkit");
            assertThat(kit).isNotNull();
            assertThat(kit.getPlayerCommands()).containsExactly("spawn", "msg {player} hello");
            assertThat(kit.getConsoleCommands()).containsExactly("give {player} diamond 1");
        }

        @Test
        @DisplayName("handles kits folder being a file instead of directory")
        void kitsFolderIsFile() throws IOException {
            File kitsFile = new File(tempDir, "kits");
            kitsFile.createNewFile(); // create as FILE, not directory

            service = createService();

            verify(mockLogger).warn(contains("没有找到礼包配置文件"));
            assertThat(service.getAllKits()).isEmpty();
        }
    }

    // =========================================================================
    // Retrieval Tests
    // =========================================================================
    @Nested
    @DisplayName("Retrieval Tests")
    class RetrievalTests {

        @BeforeEach
        void setUp() throws Exception {
            new File(tempDir, "kits").mkdirs();
            service = createService();
        }

        @Test
        @DisplayName("getKit returns kit by name (case insensitive)")
        void getKitCaseInsensitive() throws Exception {
            KitDefinition kit = createTestKit("starter");
            injectKit(service, kit);

            assertThat(service.getKit("starter")).isSameAs(kit);
            assertThat(service.getKit("STARTER")).isSameAs(kit);
            assertThat(service.getKit("Starter")).isSameAs(kit);
        }

        @Test
        @DisplayName("getKit returns null for nonexistent kit")
        void getKitReturnsNull() {
            assertThat(service.getKit("nonexistent")).isNull();
        }

        @Test
        @DisplayName("getKit with empty string returns null")
        void getKitEmptyString() {
            assertThat(service.getKit("")).isNull();
        }

        @Test
        @DisplayName("getAllKits returns unmodifiable collection")
        void getAllKitsUnmodifiable() throws Exception {
            KitDefinition kit = createTestKit("test");
            injectKit(service, kit);

            Collection<KitDefinition> allKits = service.getAllKits();
            assertThat(allKits).hasSize(1);

            Assertions.assertThrows(UnsupportedOperationException.class, () ->
                    allKits.add(new KitDefinition()));
        }

        @Test
        @DisplayName("getAllKits returns empty when no kits loaded")
        void getAllKitsEmpty() {
            assertThat(service.getAllKits()).isEmpty();
        }

        @Test
        @DisplayName("getAvailableKits filters by permission")
        void getAvailableKitsFiltersByPermission() throws Exception {
            KitDefinition freeKit = createTestKit("free");
            freeKit.setPermission("");
            injectKit(service, freeKit);

            KitDefinition vipKit = createTestKit("vip");
            vipKit.setPermission("kit.vip");
            injectKit(service, vipKit);

            KitDefinition adminKit = createTestKit("admin");
            adminKit.setPermission("kit.admin");
            injectKit(service, adminKit);

            Player player = createMockPlayer();
            when(player.hasPermission("kit.vip")).thenReturn(true);
            when(player.hasPermission("kit.admin")).thenReturn(false);

            List<KitDefinition> available = service.getAvailableKits(player);

            assertThat(available).hasSize(2);
            assertThat(available).contains(freeKit, vipKit);
            assertThat(available).doesNotContain(adminKit);
        }

        @Test
        @DisplayName("getAvailableKits returns all kits when player has all permissions")
        void getAvailableKitsAllPermissions() throws Exception {
            KitDefinition kit1 = createTestKit("kit1");
            kit1.setPermission("kit.one");
            injectKit(service, kit1);

            KitDefinition kit2 = createTestKit("kit2");
            kit2.setPermission("kit.two");
            injectKit(service, kit2);

            Player player = createMockPlayer();
            when(player.hasPermission(anyString())).thenReturn(true);

            List<KitDefinition> available = service.getAvailableKits(player);
            assertThat(available).hasSize(2);
        }

        @Test
        @DisplayName("getAvailableKits returns empty when no kits loaded")
        void getAvailableKitsEmptyWhenNoKits() {
            Player player = createMockPlayer();

            List<KitDefinition> available = service.getAvailableKits(player);
            assertThat(available).isEmpty();
        }

        @Test
        @DisplayName("getAvailableKits includes kits with null permission")
        void getAvailableKitsIncludesNullPermKits() throws Exception {
            KitDefinition kit = createTestKit("noperm");
            kit.setPermission(null);
            injectKit(service, kit);

            Player player = createMockPlayer();

            List<KitDefinition> available = service.getAvailableKits(player);
            assertThat(available).hasSize(1);
            assertThat(available).contains(kit);
        }

        @Test
        @DisplayName("getKitNames returns list of all kit names")
        void getKitNamesReturnsList() throws Exception {
            injectKit(service, createTestKit("alpha"));
            injectKit(service, createTestKit("beta"));

            List<String> names = service.getKitNames();

            assertThat(names).containsExactlyInAnyOrder("alpha", "beta");
        }

        @Test
        @DisplayName("getKitNames returns empty list when no kits")
        void getKitNamesEmpty() {
            assertThat(service.getKitNames()).isEmpty();
        }

        @Test
        @DisplayName("getKitNames returns a mutable list independent of internal state")
        void getKitNamesReturnsMutableList() throws Exception {
            injectKit(service, createTestKit("test"));

            List<String> names = service.getKitNames();
            names.add("extra");
            assertThat(names).hasSize(2);

            // Original kits should not be affected
            assertThat(service.getKitNames()).hasSize(1);
        }

        @Test
        @DisplayName("kits map preserves insertion order")
        void kitsMapPreservesOrder() throws Exception {
            injectKit(service, createTestKit("alpha"));
            injectKit(service, createTestKit("beta"));
            injectKit(service, createTestKit("gamma"));

            List<String> names = service.getKitNames();
            assertThat(names).containsExactly("alpha", "beta", "gamma");
        }
    }

    // =========================================================================
    // Create Tests
    // =========================================================================
    @Nested
    @DisplayName("Create Tests")
    class CreateTests {

        private Player player;
        private PlayerInventory inventory;

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();

            player = createMockPlayer();
            inventory = player.getInventory();
        }

        @Test
        @DisplayName("createKit returns ALREADY_EXISTS for duplicate name")
        void createKitDuplicate() throws Exception {
            injectKit(service, createTestKit("existing"));

            ItemStack[] contents = new ItemStack[]{ mockItemStack(Material.STONE) };
            when(inventory.getStorageContents()).thenReturn(contents);

            KitService.CreateResult result = service.createKit(player, "EXISTING");
            assertThat(result).isEqualTo(KitService.CreateResult.ALREADY_EXISTS);
        }

        @Test
        @DisplayName("createKit returns INVALID_NAME for empty name")
        void createKitEmptyName() {
            KitService.CreateResult result = service.createKit(player, "   ");
            assertThat(result).isEqualTo(KitService.CreateResult.INVALID_NAME);
        }

        @Test
        @DisplayName("createKit returns INVALID_NAME for name longer than 32 characters")
        void createKitLongName() {
            StringBuilder longName = new StringBuilder();
            for (int i = 0; i < 33; i++) {
                longName.append("a");
            }
            KitService.CreateResult result = service.createKit(player, longName.toString());
            assertThat(result).isEqualTo(KitService.CreateResult.INVALID_NAME);
        }

        @Test
        @DisplayName("createKit accepts name exactly 32 characters long")
        void createKitExactly32Chars() {
            StringBuilder name = new StringBuilder();
            for (int i = 0; i < 32; i++) {
                name.append("x");
            }

            ItemStack[] contents = new ItemStack[]{ mockItemStack(Material.STONE) };
            when(inventory.getStorageContents()).thenReturn(contents);

            // Should NOT return INVALID_NAME -- proceeds past validation
            KitService.CreateResult result = service.createKit(player, name.toString());
            assertThat(result).isNotEqualTo(KitService.CreateResult.INVALID_NAME);
        }

        @Test
        @DisplayName("createKit returns EMPTY_INVENTORY when all slots are air or null")
        void createKitEmptyInventory() {
            ItemStack airItem = mockItemStack(Material.AIR);
            ItemStack[] contents = new ItemStack[]{ null, airItem, null };
            when(inventory.getStorageContents()).thenReturn(contents);

            KitService.CreateResult result = service.createKit(player, "empty");
            assertThat(result).isEqualTo(KitService.CreateResult.EMPTY_INVENTORY);
        }

        @Test
        @DisplayName("createKit returns EMPTY_INVENTORY for completely empty array")
        void createKitEmptyArray() {
            when(inventory.getStorageContents()).thenReturn(new ItemStack[0]);

            KitService.CreateResult result = service.createKit(player, "emptyarray");
            assertThat(result).isEqualTo(KitService.CreateResult.EMPTY_INVENTORY);
        }

        @Test
        @DisplayName("createKit normalizes name to lowercase for duplicate check")
        void createKitNormalizesName() throws Exception {
            injectKit(service, createTestKit("mykit"));

            ItemStack[] contents = new ItemStack[]{ mockItemStack(Material.STONE) };
            when(inventory.getStorageContents()).thenReturn(contents);

            KitService.CreateResult result = service.createKit(player, "MyKit");
            assertThat(result).isEqualTo(KitService.CreateResult.ALREADY_EXISTS);
        }

        @Test
        @DisplayName("createKit trims whitespace from name before validation")
        void createKitTrimsWhitespace() throws Exception {
            injectKit(service, createTestKit("padded"));

            ItemStack[] contents = new ItemStack[]{ mockItemStack(Material.STONE) };
            when(inventory.getStorageContents()).thenReturn(contents);

            KitService.CreateResult result = service.createKit(player, "  Padded  ");
            assertThat(result).isEqualTo(KitService.CreateResult.ALREADY_EXISTS);
        }
    }

    // =========================================================================
    // Delete Tests
    // =========================================================================
    @Nested
    @DisplayName("Delete Tests")
    class DeleteTests {

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();
        }

        /**
         * A service whose kit-file deletion reports failure, standing in for a read-only kits folder,
         * a file owned by another user, or a Windows file lock. The failure is injected through the
         * package-private deletion seam rather than through file permissions: a build running as root
         * deletes a read-only file anyway, so a permission-based test would pass without testing
         * anything (UltiKits/UltiKits#23).
         */
        private KitServiceImpl createServiceWhoseFileDeleteFails(AtomicInteger attempts) {
            return new KitServiceImpl(plugin, config, clock, messages, catalogue, ownedScheduler) {
                @Override
                void deleteKitFile(File kitFile) throws IOException {
                    attempts.incrementAndGet();
                    throw new java.nio.file.AccessDeniedException(kitFile.getPath());
                }
            };
        }

        @Test
        @DisplayName("deleteKit returns DELETED and removes kit and file")
        void deleteKitSuccess() throws Exception {
            injectKit(service, createTestKit("todelete"));

            File kitFile = new File(tempDir, "kits/todelete.yml");
            kitFile.createNewFile();
            assertThat(kitFile).exists();

            KitService.DeleteResult result = service.deleteKit("todelete");

            assertThat(result).isEqualTo(KitService.DeleteResult.DELETED);
            assertThat(service.getKit("todelete")).isNull();
            assertThat(kitFile).doesNotExist();
        }

        @Test
        @DisplayName("a kit whose file cannot be deleted is reported as not deleted and stays loaded")
        void deleteKitFileNotDeletedKeepsKit() throws Exception {
            File kitFile = createSimpleKitFile("premium");
            AtomicInteger attempts = new AtomicInteger();
            service = createServiceWhoseFileDeleteFails(attempts);
            assertThat(service.getKit("premium")).isNotNull();

            KitService.DeleteResult result = service.deleteKit("premium");

            assertThat(attempts.get()).isEqualTo(1);
            assertThat(result).isEqualTo(KitService.DeleteResult.FILE_NOT_DELETED);
            assertThat(kitFile).exists();
            assertThat(service.getKit("premium")).isNotNull();
            assertThat(service.getKitNames()).contains("premium");
        }

        @Test
        @DisplayName("a failed kit-file deletion logs a warning naming the file's path")
        void deleteKitFileNotDeletedWarnsWithPath() throws Exception {
            File kitFile = createSimpleKitFile("premium");
            service = createServiceWhoseFileDeleteFails(new AtomicInteger());

            service.deleteKit("premium");

            ArgumentCaptor<String> warning = ArgumentCaptor.forClass(String.class);
            verify(mockLogger, atLeastOnce()).warn(warning.capture());
            assertThat(warning.getAllValues())
                    .anyMatch(line -> line.contains(kitFile.getAbsolutePath()));
        }

        @Test
        @DisplayName("after a failed deletion a reload still lists the kit, matching what the admin was told")
        void deleteKitFileNotDeletedSurvivesReload() throws Exception {
            createSimpleKitFile("premium");
            service = createServiceWhoseFileDeleteFails(new AtomicInteger());

            KitService.DeleteResult result = service.deleteKit("premium");
            service.reload();

            assertThat(result).isEqualTo(KitService.DeleteResult.FILE_NOT_DELETED);
            assertThat(service.getKit("premium")).isNotNull();
        }

        @Test
        @DisplayName("a file another process removed before the delete ran counts as deleted")
        void deleteKitFileAlreadyGoneIsDeleted() throws Exception {
            File kitFile = createSimpleKitFile("racy");
            service = new KitServiceImpl(plugin, config, clock, messages, catalogue, ownedScheduler) {
                @Override
                void deleteKitFile(File file) throws IOException {
                    file.delete(); // NOPMD - another process removed it first
                    throw new java.nio.file.NoSuchFileException(file.getPath());
                }
            };

            KitService.DeleteResult result = service.deleteKit("racy");

            assertThat(result).isEqualTo(KitService.DeleteResult.DELETED);
            assertThat(kitFile).doesNotExist();
            assertThat(service.getKit("racy")).isNull();
        }

        /**
         * {@code loadKits} maps a file to a kit by lower-casing its name, so a hand-placed {@code
         * VIP.yml} loads as {@code vip}. Deleting must remove the file the kit was loaded from, not a
         * rebuilt {@code vip.yml}: on a case-sensitive file system that path does not exist, and the
         * kit was reported deleted while {@code VIP.yml} stayed to be loaded again (UltiKits/UltiKits#23).
         */
        @Test
        @DisplayName("a kit loaded from a file with capitals is deleted from that file and stays gone after a reload")
        void deleteKitFromCapitalisedFile() throws Exception {
            File kitFile = createSimpleKitFile("VIP");
            service = createService();
            assertThat(service.getKit("vip")).isNotNull();

            KitService.DeleteResult result = service.deleteKit("vip");
            service.reload();

            assertThat(result).isEqualTo(KitService.DeleteResult.DELETED);
            assertThat(kitFile).doesNotExist();
            assertThat(service.getKit("vip")).isNull();
        }

        @Test
        @DisplayName("a kit loaded from a file with capitals whose deletion fails is reported as not deleted")
        void deleteKitFromCapitalisedFileThatCannotBeDeleted() throws Exception {
            File kitFile = createSimpleKitFile("VIP");
            service = createServiceWhoseFileDeleteFails(new AtomicInteger());

            KitService.DeleteResult result = service.deleteKit("vip");

            assertThat(result).isEqualTo(KitService.DeleteResult.FILE_NOT_DELETED);
            assertThat(kitFile).exists();
            assertThat(service.getKit("vip")).isNotNull();
        }

        /**
         * Two files that load as one kit are not deleted one by one - that could stop part-way and
         * leave a different file to load next time. The deletion is refused, both files stay and the
         * kit stays loaded until only one file defines it (this replaced "delete every such file").
         */
        @Test
        @DisplayName("a kit two files load as is not deleted, so a half-finished delete cannot swap its file")
        void deleteKitWithTwoFilesDeletesNeither() throws Exception {
            File upper = createSimpleKitFile("VIP");
            File lower = createSimpleKitFile("vip");
            service = createService();

            KitService.DeleteResult result = service.deleteKit("vip");
            service.reload();

            assertThat(result).isEqualTo(KitService.DeleteResult.FILE_CONFLICT);
            assertThat(upper).exists();
            assertThat(lower).exists();
            assertThat(service.getKit("vip")).isNotNull();
        }

        /**
         * A kits folder that cannot be listed ({@code File#listFiles} returns null on an I/O or
         * permission error) is not "no file": the kit's file may still be there to come back on the
         * next reload, so the deletion is reported as failed and the kit stays loaded. The failure is
         * injected through the listing seam, not through permissions, for the same reason as the delete
         * seam.
         */
        @Test
        @DisplayName("an unreadable kits folder is a failed deletion, not a missing file")
        void deleteKitWhenTheKitsFolderCannotBeListed() throws Exception {
            File kitFile = createSimpleKitFile("premium");
            service = new KitServiceImpl(plugin, config, clock, messages, catalogue, ownedScheduler) {
                @Override
                File[] listKitFiles(File folder) {
                    return null;
                }
            };
            assertThat(service.getKit("premium")).isNotNull();

            KitService.DeleteResult result = service.deleteKit("premium");

            assertThat(result).isEqualTo(KitService.DeleteResult.FILE_NOT_DELETED);
            assertThat(kitFile).exists();
            assertThat(service.getKit("premium")).isNotNull();
            ArgumentCaptor<String> warning = ArgumentCaptor.forClass(String.class);
            verify(mockLogger, atLeastOnce()).warn(warning.capture());
            assertThat(warning.getAllValues())
                    .anyMatch(line -> line.contains(kitFile.getParentFile().getAbsolutePath()));
        }

        /**
         * A deletion the file system refused is a failure, whatever a later existence check says -
         * in a folder the server may list but not search, {@code File#exists} answers false for a
         * file that is still there. The delete reports its own reason ({@code Files#delete}), so
         * no existence check is consulted: here the refusal is reported while the file has gone,
         * and the result is still "not deleted".
         */
        @Test
        @DisplayName("a refused deletion is a failure even when the file no longer appears to exist")
        void aRefusedDeletionIsAFailureWhateverExistsSays() throws Exception {
            File kitFile = createSimpleKitFile("premium");
            service = new KitServiceImpl(plugin, config, clock, messages, catalogue, ownedScheduler) {
                @Override
                void deleteKitFile(File file) throws IOException {
                    file.delete(); // NOPMD - makes File#exists answer false, as an unsearchable folder does
                    throw new java.nio.file.AccessDeniedException(file.getPath());
                }
            };

            KitService.DeleteResult result = service.deleteKit("premium");

            assertThat(kitFile).doesNotExist();
            assertThat(result).isEqualTo(KitService.DeleteResult.FILE_NOT_DELETED);
            assertThat(service.getKit("premium")).isNotNull();
        }

        @Test
        @DisplayName("the kit-file listing tells a missing folder, a failed listing and a readable folder apart")
        void theListingHasThreeAnswers() throws Exception {
            File kits = new File(tempDir, "kits");
            File yml = createSimpleKitFile("alpha");
            new File(kits, "notes.txt").createNewFile();
            File plainFile = new File(tempDir, "not-a-folder");
            plainFile.createNewFile();

            assertThat(service.listKitFiles(new File(tempDir, "missing"))).isEmpty();
            assertThat(service.listKitFiles(plainFile)).isNull();
            assertThat(service.listKitFiles(kits)).containsExactly(yml);
        }

        @Test
        @DisplayName("deleteKit returns NOT_FOUND for nonexistent kit")
        void deleteKitNotFound() {
            KitService.DeleteResult result = service.deleteKit("nosuchkit");
            assertThat(result).isEqualTo(KitService.DeleteResult.NOT_FOUND);
        }

        @Test
        @DisplayName("deleteKit handles case-insensitive names")
        void deleteKitCaseInsensitive() throws Exception {
            injectKit(service, createTestKit("mykit"));

            KitService.DeleteResult result = service.deleteKit("MYKIT");
            assertThat(result).isEqualTo(KitService.DeleteResult.DELETED);
            assertThat(service.getKit("mykit")).isNull();
        }

        @Test
        @DisplayName("deleteKit reports DELETED when the kit is loaded but its file is already gone")
        void deleteKitNoFile() throws Exception {
            injectKit(service, createTestKit("nofile"));

            KitService.DeleteResult result = service.deleteKit("nofile");
            assertThat(result).isEqualTo(KitService.DeleteResult.DELETED);
            assertThat(service.getKit("nofile")).isNull();
        }

        @Test
        @DisplayName("deleteKit removes kit from getAllKits result")
        void deleteKitRemovesFromGetAll() throws Exception {
            injectKit(service, createTestKit("a"));
            injectKit(service, createTestKit("b"));
            assertThat(service.getAllKits()).hasSize(2);

            service.deleteKit("a");

            assertThat(service.getAllKits()).hasSize(1);
            assertThat(service.getKitNames()).containsExactly("b");
        }

        @Test
        @DisplayName("deleteKit trims and lowercases the name")
        void deleteKitTrimsName() throws Exception {
            injectKit(service, createTestKit("trimme"));

            KitService.DeleteResult result = service.deleteKit("  TRIMME  ");
            assertThat(result).isEqualTo(KitService.DeleteResult.DELETED);
            assertThat(service.getKit("trimme")).isNull();
        }

        @Test
        @DisplayName("deleteKit with empty string returns NOT_FOUND")
        void deleteKitEmptyString() {
            assertThat(service.deleteKit("")).isEqualTo(KitService.DeleteResult.NOT_FOUND);
        }
    }

    // =========================================================================
    // Claim Tests
    // =========================================================================
    @Nested
    @DisplayName("Claim Tests")
    class ClaimTests {

        private Player player;
        private PlayerInventory inventory;

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();

            player = createMockPlayer();
            inventory = player.getInventory();
            // Default: plenty of empty slots
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);
        }

        /**
         * The master switch, enforced at the claim gateway rather than at its callers.
         * <p>
         * This is the test that fails when the guard is gone. It exercises {@code claimKit}
         * directly, i.e. as an arbitrary caller with no pre-check of its own, which is exactly the
         * shape of the future caller the guard exists for - the module's own enumeration of callers
         * came up short twice before the guard moved here (UltiKits/UltiKits#13).
         */
        @Nested
        @DisplayName("Master Switch Tests")
        class MasterSwitchTests {

            /** A free, unrestricted, deliverable kit, so only the switch can decide the outcome. */
            private KitServiceImpl serviceWithDeliverableKit(ItemStack item) throws Exception {
                KitDefinition kit = createTestKit("free");
                kit.setPrice(0);
                kit.setItems("someBase64Data");

                KitServiceImpl spyService = spy(service);
                injectKit(spyService, kit);
                doReturn(new ItemStack[]{item}).when(spyService).readItems(any());
                when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);
                return spyService;
            }

            @Test
            @DisplayName("declared default true: the same claim succeeds and delivers")
            void declaredDefaultAllowsTheClaim() throws Exception {
                ItemStack mockItem = mock(ItemStack.class);
                when(mockItem.clone()).thenReturn(mockItem);
                KitServiceImpl spyService = serviceWithDeliverableKit(mockItem);

                KitService.ClaimResult result = spyService.claimKit(player, "free");

                assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);
                verify(inventory).addItem(mockItem);
            }

            @Test
            @DisplayName("enabled false: SYSTEM_DISABLED, no items delivered, no claim row written")
            void disabledRefusesAtTheGatewayAndDeliversNothing() throws Exception {
                ItemStack mockItem = mock(ItemStack.class);
                KitServiceImpl spyService = serviceWithDeliverableKit(mockItem);

                config.setEnabled(false);

                KitService.ClaimResult result = spyService.claimKit(player, "free");

                assertThat(result).isEqualTo(KitService.ClaimResult.SYSTEM_DISABLED);
                verify(inventory, never()).addItem(any(ItemStack.class));
                verify(mockClaimOperator, never()).insert(any(KitClaimData.class));
                verify(mockClaimOperator, never()).update(any(KitClaimData.class));
            }

            @Test
            @DisplayName("the switch is read per claim, so a flip applies to the very next one")
            void theSwitchIsReadPerClaim() throws Exception {
                ItemStack mockItem = mock(ItemStack.class);
                when(mockItem.clone()).thenReturn(mockItem);
                KitServiceImpl spyService = serviceWithDeliverableKit(mockItem);

                assertThat(spyService.claimKit(player, "free"))
                        .isEqualTo(KitService.ClaimResult.SUCCESS);

                // Mirrors ConfigManager#reloadConfigs: the file is re-read into the SAME instance
                // the service already holds. A value cached in the constructor would survive this.
                config.setEnabled(false);

                assertThat(spyService.claimKit(player, "free"))
                        .isEqualTo(KitService.ClaimResult.SYSTEM_DISABLED);
            }

            @Test
            @DisplayName("the switch is checked before the kit is even looked up")
            void theSwitchPrecedesTheLookup() {
                config.setEnabled(false);

                // "nonexistent" would be NOT_FOUND if the lookup ran first. SYSTEM_DISABLED proves
                // the guard is the gateway's first statement, so no later branch can step around it.
                assertThat(service.claimKit(player, "nonexistent"))
                        .isEqualTo(KitService.ClaimResult.SYSTEM_DISABLED);
            }
        }

        @Test
        @DisplayName("claimKit returns NOT_FOUND for nonexistent kit")
        void claimNotFound() {
            KitService.ClaimResult result = service.claimKit(player, "nonexistent");
            assertThat(result).isEqualTo(KitService.ClaimResult.NOT_FOUND);
        }

        @Test
        @DisplayName("claimKit returns NOT_FOUND for empty string")
        void claimNotFoundEmptyString() {
            KitService.ClaimResult result = service.claimKit(player, "");
            assertThat(result).isEqualTo(KitService.ClaimResult.NOT_FOUND);
        }

        @Test
        @DisplayName("claimKit returns NO_PERMISSION when player lacks permission")
        void claimNoPermission() throws Exception {
            KitDefinition kit = createTestKit("vip");
            kit.setPermission("kit.vip");
            injectKit(service, kit);

            when(player.hasPermission("kit.vip")).thenReturn(false);

            KitService.ClaimResult result = service.claimKit(player, "vip");
            assertThat(result).isEqualTo(KitService.ClaimResult.NO_PERMISSION);
        }

        @Test
        @DisplayName("claimKit passes permission check when player has permission")
        void claimWithPermission() throws Exception {
            KitDefinition kit = createTestKit("vipok");
            kit.setPermission("kit.vip");
            kit.setItems(""); // will hit EMPTY_KIT
            injectKit(service, kit);

            when(player.hasPermission("kit.vip")).thenReturn(true);

            KitService.ClaimResult result = service.claimKit(player, "vipok");
            assertThat(result).isEqualTo(KitService.ClaimResult.EMPTY_KIT);
        }

        @Test
        @DisplayName("claimKit returns INSUFFICIENT_LEVEL when player level too low")
        void claimInsufficientLevel() throws Exception {
            KitDefinition kit = createTestKit("highlevel");
            kit.setLevelRequired(20);
            injectKit(service, kit);

            when(player.getLevel()).thenReturn(5);

            KitService.ClaimResult result = service.claimKit(player, "highlevel");
            assertThat(result).isEqualTo(KitService.ClaimResult.INSUFFICIENT_LEVEL);
        }

        @Test
        @DisplayName("claimKit passes level check when player has exact level required")
        void claimExactLevel() throws Exception {
            KitDefinition kit = createTestKit("exactlevel");
            kit.setLevelRequired(10);
            kit.setItems("");
            injectKit(service, kit);

            when(player.getLevel()).thenReturn(10);

            KitService.ClaimResult result = service.claimKit(player, "exactlevel");
            assertThat(result).isEqualTo(KitService.ClaimResult.EMPTY_KIT);
        }

        @Test
        @DisplayName("claimKit skips level check when no level required")
        void claimNoLevelRequired() throws Exception {
            KitDefinition kit = createTestKit("nolevel");
            kit.setLevelRequired(0);
            kit.setItems("");
            injectKit(service, kit);

            when(player.getLevel()).thenReturn(0);

            KitService.ClaimResult result = service.claimKit(player, "nolevel");
            assertThat(result).isEqualTo(KitService.ClaimResult.EMPTY_KIT);
        }

        @Test
        @DisplayName("claimKit returns INSUFFICIENT_FUNDS when player can't afford")
        void claimInsufficientFunds() throws Exception {
            KitDefinition kit = createTestKit("expensive");
            kit.setPrice(500);
            injectKit(service, kit);

            Economy mockEconomy = setupMockEconomy();
            when(mockEconomy.has(eq(player), eq(500.0))).thenReturn(false);

            KitService.ClaimResult result = service.claimKit(player, "expensive");
            assertThat(result).isEqualTo(KitService.ClaimResult.INSUFFICIENT_FUNDS);
            verify(mockEconomy).has(player, 500.0);
            verify(mockEconomy, never()).withdrawPlayer(any(org.bukkit.OfflinePlayer.class), anyDouble());
        }

        /**
         * With no economy provider the player's balance is never read and no balance would do, so the
         * claim must not say "Insufficient balance": it has its own outcome, and nothing is charged,
         * recorded or given (UltiKits/UltiKits#32).
         */
        @Test
        @DisplayName("claimKit on a paid kit with no economy provider says the economy is unavailable")
        void paidKitWithNoEconomyIsEconomyUnavailable() throws Exception {
            MockBukkitSupport.bootstrap();
            EconomyUtils.reset();
            assertThat(EconomyUtils.isAvailable()).as("no economy provider is registered").isFalse();
            KitDefinition kit = createTestKit("expensive");
            kit.setPrice(500);
            injectKit(service, kit);

            KitService.ClaimResult result = service.claimKit(player, "expensive");

            assertThat(result).isEqualTo(KitService.ClaimResult.ECONOMY_UNAVAILABLE);
            verify(mockClaimOperator, never()).insert(any());
            verify(inventory, never()).addItem(any());
        }

        @Test
        @DisplayName("claimKit skips economy check for free kit")
        void claimFreeKitSkipsEconomy() throws Exception {
            KitDefinition kit = createTestKit("freebie");
            kit.setPrice(0);
            kit.setItems("");
            injectKit(service, kit);

            KitService.ClaimResult result = service.claimKit(player, "freebie");
            assertThat(result).isEqualTo(KitService.ClaimResult.EMPTY_KIT);
        }

        @Test
        @DisplayName("claimKit treats negative price as free")
        void claimNegativePriceIsFree() throws Exception {
            KitDefinition kit = createTestKit("negprice");
            kit.setPrice(-10);
            kit.setItems("");
            injectKit(service, kit);

            KitService.ClaimResult result = service.claimKit(player, "negprice");
            assertThat(result).isEqualTo(KitService.ClaimResult.EMPTY_KIT);
        }

        @Test
        @DisplayName("claimKit returns ALREADY_CLAIMED for one-time kit already claimed")
        void claimAlreadyClaimed() throws Exception {
            KitDefinition kit = createTestKit("onetime");
            kit.setReBuyable(false);
            injectKit(service, kit);

            KitClaimData existingClaim = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid(player.getUniqueId().toString())
                    .kitName("onetime")
                    .lastClaim(clock.millis())
                    .claimCount(1)
                    .build();

            when(mockQuery.list()).thenReturn(Collections.singletonList(existingClaim));

            KitService.ClaimResult result = service.claimKit(player, "onetime");
            assertThat(result).isEqualTo(KitService.ClaimResult.ALREADY_CLAIMED);
        }

        @Test
        @DisplayName("claimKit returns ON_COOLDOWN when cooldown active")
        void claimOnCooldown() throws Exception {
            KitDefinition kit = createTestKit("cooldown");
            kit.setReBuyable(true);
            kit.setCooldown(3600);
            injectKit(service, kit);

            KitClaimData existingClaim = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid(player.getUniqueId().toString())
                    .kitName("cooldown")
                    .lastClaim(clock.millis())
                    .claimCount(1)
                    .build();

            when(mockQuery.list()).thenReturn(Collections.singletonList(existingClaim));

            KitService.ClaimResult result = service.claimKit(player, "cooldown");
            assertThat(result).isEqualTo(KitService.ClaimResult.ON_COOLDOWN);
        }

        @Test
        @DisplayName("claimKit returns EMPTY_KIT when kit has no items")
        void claimEmptyKit() throws Exception {
            KitDefinition kit = createTestKit("empty");
            kit.setItems("");
            injectKit(service, kit);

            KitService.ClaimResult result = service.claimKit(player, "empty");
            assertThat(result).isEqualTo(KitService.ClaimResult.EMPTY_KIT);
        }

        @Test
        @DisplayName("claimKit returns EMPTY_KIT when items is null")
        void claimNullItems() throws Exception {
            KitDefinition kit = createTestKit("nullitems");
            kit.setItems(null);
            injectKit(service, kit);

            KitService.ClaimResult result = service.claimKit(player, "nullitems");
            assertThat(result).isEqualTo(KitService.ClaimResult.EMPTY_KIT);
        }

        @Test
        @DisplayName("claimKit returns INVENTORY_FULL when not enough slots")
        void claimInventoryFull() throws Exception {
            KitDefinition kit = createTestKit("big");
            kit.setItems("someBase64Data");
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem1 = mock(ItemStack.class);
            ItemStack mockItem2 = mock(ItemStack.class);
            doReturn(new ItemStack[]{mockItem1, mockItem2}).when(spyService).readItems(any());

            ItemStack occupied = mock(ItemStack.class);
            when(occupied.getType()).thenReturn(Material.STONE);
            ItemStack[] fullInv = new ItemStack[36];
            Arrays.fill(fullInv, occupied);
            fullInv[0] = null; // only 1 empty slot, need 2
            when(inventory.getStorageContents()).thenReturn(fullInv);

            KitService.ClaimResult result = spyService.claimKit(player, "big");
            assertThat(result).isEqualTo(KitService.ClaimResult.INVENTORY_FULL);
        }

        @Test
        @DisplayName("claimKit succeeds for free kit with no restrictions")
        void claimFreeKitSuccess() throws Exception {
            KitDefinition kit = createTestKit("free");
            kit.setPrice(0);
            kit.setItems("someBase64Data");
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());

            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            KitService.ClaimResult result = spyService.claimKit(player, "free");
            assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);

            verify(inventory).addItem(mockItem);
        }

        @Test
        @DisplayName("claimKit deducts price for paid kit")
        void claimPaidKitDeductsPrice() throws Exception {
            KitDefinition kit = createTestKit("paid");
            kit.setPrice(100);
            kit.setItems("someBase64Data");
            injectKit(service, kit);

            Economy mockEconomy = setupMockEconomy();
            when(mockEconomy.has(eq(player), eq(100.0))).thenReturn(true);
            EconomyResponse successResponse = new EconomyResponse(100, 900, EconomyResponse.ResponseType.SUCCESS, "");
            when(mockEconomy.withdrawPlayer(eq(player), eq(100.0))).thenReturn(successResponse);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            KitService.ClaimResult result = spyService.claimKit(player, "paid");
            assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);

            verify(mockEconomy).withdrawPlayer(eq(player), eq(100.0));
        }

        /**
         * What this test guards: a free kit is still claimed and delivered when a Vault economy is
         * present, and the economy never sees a withdrawal.
         * <p>
         * What it does NOT guard: the module's own {@code !kit.isFree()} check in
         * {@code KitServiceImpl#deliverKit}. Through the public Vault path, the framework's economy
         * bridge refuses a zero amount before it reaches the registered {@link Economy}, so the
         * {@code never()} verification below would hold even if that check were removed (measured
         * when reviewing UltiKits/UltiKits#19). On a live server the same framework refusal also
         * stops a free kit from being charged. The GUI's separate {@code !kit.isFree()} check
         * (the "deducted" message) is guarded by {@code KitBrowserGuiTest#successFreeKit}.
         */
        @Test
        @DisplayName("claimKit delivers a free kit with an economy present and the economy sees no withdrawal")
        void claimFreeKitDeliveredWithEconomyPresent() throws Exception {
            KitDefinition kit = createTestKit("freenodeduct");
            kit.setPrice(0);
            kit.setItems("someBase64Data");
            injectKit(service, kit);

            Economy mockEconomy = setupMockEconomy();

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            KitService.ClaimResult result = spyService.claimKit(player, "freenodeduct");
            assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);
            verify(inventory).addItem(mockItem);

            // Also enforced by the framework bridge's zero-amount refusal; see the javadoc above.
            verify(mockEconomy, never()).withdrawPlayer(any(Player.class), anyDouble());
        }

        @Test
        @DisplayName("claimKit updates claim record for new claim")
        void claimUpdatesNewRecord() throws Exception {
            KitDefinition kit = createTestKit("tracked");
            kit.setItems("someBase64Data");
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            spyService.claimKit(player, "tracked");

            verify(mockClaimOperator).insert(any(KitClaimData.class));
        }

        @Test
        @DisplayName("claimKit allows re-claim when cooldown expired")
        void claimWhenCooldownExpired() throws Exception {
            KitDefinition kit = createTestKit("reclaim");
            kit.setReBuyable(true);
            kit.setCooldown(10);
            kit.setItems("someBase64Data");
            injectKit(service, kit);

            KitClaimData oldClaim = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid(player.getUniqueId().toString())
                    .kitName("reclaim")
                    .lastClaim(clock.millis() - 20000) // 20s ago, cooldown 10s
                    .claimCount(1)
                    .build();

            when(mockQuery.list()).thenReturn(Collections.singletonList(oldClaim));

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            KitService.ClaimResult result = spyService.claimKit(player, "reclaim");
            assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);
        }

        @Test
        @DisplayName("claimKit skips permission check when kit has no permission")
        void claimSkipsPermissionCheckWhenEmpty() throws Exception {
            KitDefinition kit = createTestKit("noperm");
            kit.setPermission("");
            kit.setItems("someBase64Data");
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            KitService.ClaimResult result = spyService.claimKit(player, "noperm");
            assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);

            verify(player, never()).hasPermission(anyString());
        }

        @Test
        @DisplayName("claimKit allows rebuyable kit with zero cooldown to be re-claimed")
        void claimRebuyableZeroCooldown() throws Exception {
            KitDefinition kit = createTestKit("rebuyable");
            kit.setReBuyable(true);
            kit.setCooldown(0);
            kit.setItems("someBase64Data");
            injectKit(service, kit);

            KitClaimData existingClaim = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid(player.getUniqueId().toString())
                    .kitName("rebuyable")
                    .lastClaim(clock.millis())
                    .claimCount(5)
                    .build();

            when(mockQuery.list()).thenReturn(Collections.singletonList(existingClaim));

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            KitService.ClaimResult result = spyService.claimKit(player, "rebuyable");
            assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);
        }

        @Test
        @DisplayName("claimKit gives multiple items to player")
        void claimMultipleItems() throws Exception {
            KitDefinition kit = createTestKit("multi");
            kit.setItems("someBase64Data");
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack item1 = mock(ItemStack.class);
            ItemStack item2 = mock(ItemStack.class);
            ItemStack item3 = mock(ItemStack.class);
            when(item1.clone()).thenReturn(item1);
            when(item2.clone()).thenReturn(item2);
            when(item3.clone()).thenReturn(item3);
            doReturn(new ItemStack[]{item1, item2, item3}).when(spyService).readItems(any());
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            KitService.ClaimResult result = spyService.claimKit(player, "multi");
            assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);

            verify(inventory).addItem(item1);
            verify(inventory).addItem(item2);
            verify(inventory).addItem(item3);
        }

        @Test
        @DisplayName("claimKit counts AIR slots as empty for capacity check")
        void claimCountsAirAsEmpty() throws Exception {
            KitDefinition kit = createTestKit("aircheck");
            kit.setItems("someBase64Data");
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());

            ItemStack occupied = mock(ItemStack.class);
            when(occupied.getType()).thenReturn(Material.STONE);
            ItemStack airItem = mock(ItemStack.class);
            when(airItem.getType()).thenReturn(Material.AIR);

            ItemStack[] inv = new ItemStack[]{null, airItem, occupied};
            when(inventory.getStorageContents()).thenReturn(inv);

            KitService.ClaimResult result = spyService.claimKit(player, "aircheck");
            assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);
        }
    }

    // =========================================================================
    // Payment Failure Tests (UltiKits/UltiKits#20)
    // =========================================================================

    /**
     * Covers UltiKits/UltiKits#20: a paid kit whose withdrawal does NOT go through must deliver
     * nothing, record nothing and report a non-SUCCESS result.
     * <p>
     * Every test here drives a Vault {@link Economy} backed by a real mutable balance, so the
     * assertion "the player was not charged" reads the balance itself rather than only which
     * methods were called. {@link #successfulPaymentChargesAndDelivers()} is the control that
     * makes the other tests non-vacuous: on the same fixture, a successful withdrawal DOES move
     * the balance, DOES deliver the items and DOES write a claim row — so a "balance unchanged /
     * nothing delivered / nothing recorded" assertion cannot be passing merely because the
     * fixture is inert.
     */
    @Nested
    @DisplayName("Payment Failure Tests")
    class PaymentFailureTests {

        private static final double PRICE = 100.0;

        private Player player;
        private PlayerInventory inventory;
        private ItemStack kitItem;

        /** The economy's real balance. Index 0 so the lambdas below can mutate it on Java 8. */
        private final double[] balance = {500.0};

        /** Counts calls the module makes to {@code Economy#has}, to prove the race actually ran. */
        private final AtomicInteger hasCalls = new AtomicInteger();

        @BeforeEach
        void setUp() {
            // These tests read the refusal line in English: answer from the real en catalogue.
            catalogue.language("en");
            new File(tempDir, "kits").mkdirs();
            service = createService();
            player = createMockPlayer();
            inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);
            kitItem = mock(ItemStack.class);
            when(kitItem.clone()).thenReturn(kitItem);
        }

        /**
         * Registers a Vault economy whose {@code has} reads {@link #balance} and whose
         * {@code withdrawPlayer} debits it only when {@code withdrawalSucceeds}. Registration goes
         * through the public Bukkit/Vault types only (UltiKits/UltiKits#19).
         */
        private Economy statefulEconomy(boolean withdrawalSucceeds) {
            Economy mockEconomy = setupMockEconomy();
            when(mockEconomy.has(any(org.bukkit.OfflinePlayer.class), anyDouble())).thenAnswer(inv -> {
                hasCalls.incrementAndGet();
                return balance[0] >= (Double) inv.getArgument(1);
            });
            when(mockEconomy.withdrawPlayer(any(org.bukkit.OfflinePlayer.class), anyDouble())).thenAnswer(inv -> {
                double amount = inv.getArgument(1);
                if (!withdrawalSucceeds) {
                    return new EconomyResponse(amount, balance[0],
                            EconomyResponse.ResponseType.FAILURE, "economy rejected the transaction");
                }
                balance[0] -= amount;
                return new EconomyResponse(amount, balance[0], EconomyResponse.ResponseType.SUCCESS, "");
            });
            return mockEconomy;
        }

        private KitDefinition buildPaidKit(String name, boolean oneTime) {
            KitDefinition kit = createTestKit(name);
            kit.setPrice(PRICE);
            kit.setReBuyable(!oneTime);
            kit.setItems("someBase64Data");
            return kit;
        }

        private KitServiceImpl serviceWithKits(KitDefinition... kits) throws Exception {
            for (KitDefinition kit : kits) {
                injectKit(service, kit);
            }
            KitServiceImpl spyService = spy(service);
            for (KitDefinition kit : kits) {
                injectKit(spyService, kit);
            }
            doReturn(new ItemStack[]{kitItem}).when(spyService).readItems(any());
            return spyService;
        }

        private KitServiceImpl paidKitService(String name, boolean oneTime) throws Exception {
            return serviceWithKits(buildPaidKit(name, oneTime));
        }

        /**
         * Every console line the module wrote that is a payment refusal.
         * <p>
         * Filtering by content is not cosmetic: {@code loadKits()} writes its own
         * "no kit configuration files found" warning when the service is constructed against an
         * empty fixture folder, so a bare {@code verify(mockLogger, times(n)).warn(...)} would be
         * counting that line too and would silently mean something other than it says.
         */
        private List<String> refusalWarnings() {
            ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
            verify(mockLogger, atLeastOnce()).warn(captor.capture());
            List<String> refusals = new ArrayList<>();
            for (String message : captor.getAllValues()) {
                if (message.contains("refused")) {
                    refusals.add(message);
                }
            }
            return refusals;
        }

        /** Nothing was delivered, nothing was recorded, and no reward command ran. */
        private void assertNothingHappened() throws IllegalAccessException {
            verify(inventory, never()).addItem(any(ItemStack.class));
            verify(mockClaimOperator, never()).insert(any(KitClaimData.class));
            verify(mockClaimOperator, never()).update(any(KitClaimData.class));
            verify(player, never()).performCommand(anyString());
        }

        @Test
        @DisplayName("balance spent between the affordability check and the withdrawal: nothing is delivered, recorded or charged")
        void balanceSpentBetweenCheckAndWithdrawal() throws Exception {
            // The issue's own scenario: has() passes, then the balance is spent elsewhere (an
            // economy backed by a database shared with another server) before the withdrawal.
            Economy mockEconomy = setupMockEconomy();
            when(mockEconomy.has(any(org.bukkit.OfflinePlayer.class), anyDouble())).thenAnswer(inv -> {
                boolean affordable = balance[0] >= (Double) inv.getArgument(1);
                if (hasCalls.incrementAndGet() == 1) {
                    balance[0] = 50.0; // spent on the other server, right after the check
                }
                return affordable;
            });

            KitServiceImpl spyService = paidKitService("racy", true);
            KitService.ClaimResult result = spyService.claimKit(player, "racy");

            // Pre-assertion: the race really ran. Without a second has() the module never got
            // as far as the withdrawal, and a non-SUCCESS result would prove nothing.
            assertThat(hasCalls.get()).isGreaterThanOrEqualTo(2);
            assertThat(result).isEqualTo(KitService.ClaimResult.PAYMENT_FAILED);
            assertThat(balance[0]).isEqualTo(50.0); // only the external spend; the kit charged nothing
            verify(mockEconomy, never()).withdrawPlayer(any(org.bukkit.OfflinePlayer.class), anyDouble());
            assertNothingHappened();
        }

        @Test
        @DisplayName("economy rejects the transaction: nothing is delivered, recorded or charged")
        void economyRejectsTheWithdrawal() throws Exception {
            Economy mockEconomy = statefulEconomy(false);

            KitServiceImpl spyService = paidKitService("rejected", true);
            KitService.ClaimResult result = spyService.claimKit(player, "rejected");

            // Pre-assertion: the withdrawal was actually attempted, so the failure below cannot
            // have come from an earlier check short-circuiting the payment away.
            verify(mockEconomy).withdrawPlayer(player, PRICE);
            assertThat(result).isEqualTo(KitService.ClaimResult.PAYMENT_FAILED);
            assertThat(balance[0]).isEqualTo(500.0);
            assertNothingHappened();
        }

        @Test
        @DisplayName("a refused payment leaves a one-time kit claimable, and the second attempt is not ALREADY_CLAIMED")
        void refusedPaymentLeavesOneTimeKitClaimable() throws Exception {
            statefulEconomy(false);

            KitServiceImpl spyService = paidKitService("onetimepaid", true);
            spyService.claimKit(player, "onetimepaid");

            // The claim row is what makes a one-time kit unclaimable. Nothing was written, so the
            // player has not burned their single claim on a kit they never received and never
            // paid for.
            verify(mockClaimOperator, never()).insert(any(KitClaimData.class));
            KitService.ClaimResult second = spyService.claimKit(player, "onetimepaid");
            assertThat(second).isEqualTo(KitService.ClaimResult.PAYMENT_FAILED);
            assertThat(second).isNotEqualTo(KitService.ClaimResult.ALREADY_CLAIMED);
        }

        @Test
        @DisplayName("control: a successful payment charges the balance, delivers the items and records the claim")
        void successfulPaymentChargesAndDelivers() throws Exception {
            statefulEconomy(true);

            KitServiceImpl spyService = paidKitService("bought", true);
            KitService.ClaimResult result = spyService.claimKit(player, "bought");

            assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);
            assertThat(balance[0]).isEqualTo(400.0);
            verify(inventory).addItem(kitItem);
            verify(mockClaimOperator).insert(any(KitClaimData.class));
        }

        @Test
        @DisplayName("ordering: the money moves first, then the claim record, then the items (UltiKits/UltiKits#26)")
        void withdrawalHappensBeforeClaimRecordAndDelivery() throws Exception {
            Economy mockEconomy = statefulEconomy(true);

            KitServiceImpl spyService = paidKitService("ordered", true);
            assertThat(spyService.claimKit(player, "ordered")).isEqualTo(KitService.ClaimResult.SUCCESS);

            InOrder order = inOrder(mockEconomy, inventory, mockClaimOperator);
            order.verify(mockEconomy).withdrawPlayer(player, PRICE);
            order.verify(mockClaimOperator).insert(any(KitClaimData.class));
            order.verify(inventory).addItem(kitItem);
        }

        /**
         * The console line is promised by {@code FEATURES.md} and {@code CHANGELOG.md} to name the
         * kit, the player AND the amount, so all three are asserted. The kit is named {@code
         * vipcrate} rather than something like {@code logged}, which occurs in the message
         * template itself and would let almost any warning satisfy the assertion.
         */
        @Test
        @DisplayName("the refused-payment line is in the server's language (zh)")
        void refusedPaymentLineFollowsTheLanguage() throws Exception {
            statefulEconomy(false);
            catalogue.language("zh");

            KitServiceImpl spyService = paidKitService("vipcrate", true);
            spyService.claimKit(player, "vipcrate");

            verify(mockLogger).warn(String.format(zh("kits.log.payment_refused"), "vipcrate", player.getName(), PRICE));
        }

        @Test
        @DisplayName("a refused payment is reported to the console naming the kit, the player and the amount")
        void refusedPaymentIsLoggedWithKitPlayerAndAmount() throws Exception {
            statefulEconomy(false);

            KitServiceImpl spyService = paidKitService("vipcrate", true);
            spyService.claimKit(player, "vipcrate");

            List<String> refusals = refusalWarnings();
            assertThat(refusals).hasSize(1);
            assertThat(refusals.get(0))
                    .contains("vipcrate")
                    .contains(player.getName())
                    .contains(String.valueOf(PRICE));
        }

        /**
         * Throttling. The claim path is player-triggered behind only a 200ms GUI debounce, and
         * {@code /kits claim} carries no cooldown at all, so one line per refused attempt floods
         * the console during an economy outage - in the window an operator most needs to read it.
         * The framework's own {@code EconomyUtils} already took this position for the adjacent
         * condition: one line per calling module per server session.
         */
        @Test
        @DisplayName("repeated refusals for the same kit are logged once, not once per attempt")
        void repeatedRefusalsForTheSameKitAreLoggedOnce() throws Exception {
            statefulEconomy(false);

            KitServiceImpl spyService = paidKitService("vipcrate", false);
            for (int attempt = 0; attempt < 5; attempt++) {
                // each iteration asserts a refusal really happened, so "one line" cannot be
                // passing because the later attempts never reached the guard
                assertThat(spyService.claimKit(player, "vipcrate"))
                        .isEqualTo(KitService.ClaimResult.PAYMENT_FAILED);
            }

            assertThat(refusalWarnings()).hasSize(1);
        }

        @Test
        @DisplayName("a second kit gets its own warning: the throttle is per kit, not global")
        void refusalsForDifferentKitsAreEachLogged() throws Exception {
            statefulEconomy(false);

            KitServiceImpl spyService = serviceWithKits(
                    buildPaidKit("vipcrate", false), buildPaidKit("goldcrate", false));

            assertThat(spyService.claimKit(player, "vipcrate"))
                    .isEqualTo(KitService.ClaimResult.PAYMENT_FAILED);
            assertThat(spyService.claimKit(player, "goldcrate"))
                    .isEqualTo(KitService.ClaimResult.PAYMENT_FAILED);

            List<String> refusals = refusalWarnings();
            assertThat(refusals).hasSize(2);
            assertThat(refusals.get(0)).contains("vipcrate");
            assertThat(refusals.get(1)).contains("goldcrate");
        }

        @Test
        @DisplayName("reloading the kits re-arms the warning, so an operator has a way to see it again")
        void reloadingKitsReArmsTheRefusalWarning() throws Exception {
            statefulEconomy(false);

            KitDefinition kit = buildPaidKit("vipcrate", false);
            KitServiceImpl spyService = serviceWithKits(kit);

            assertThat(spyService.claimKit(player, "vipcrate"))
                    .isEqualTo(KitService.ClaimResult.PAYMENT_FAILED);
            assertThat(refusalWarnings()).hasSize(1);

            spyService.reload();
            injectKit(spyService, kit); // a real server re-reads this kit from its own kits/*.yml

            assertThat(spyService.claimKit(player, "vipcrate"))
                    .isEqualTo(KitService.ClaimResult.PAYMENT_FAILED);
            assertThat(refusalWarnings()).hasSize(2);
        }

        /**
         * The guard this fix first wrote read {@code !kit.isFree() && EconomyUtils.isAvailable() &&
         * !EconomyUtils.withdraw(...)}. If the Vault provider is deregistered after {@code
         * canAfford} passed, that middle term short-circuits the whole condition to false and
         * control falls through to delivery - reproducing #20's own outcome inside the guard that
         * closes #20. The term bought nothing:
         * the framework's bridge already returns false when no provider is registered.
         */
        @Test
        @DisplayName("economy deregistered between the affordability check and the withdrawal: nothing is delivered")
        void economyDeregisteredBetweenCheckAndWithdrawal() throws Exception {
            Economy mockEconomy = setupMockEconomy();
            when(mockEconomy.has(any(org.bukkit.OfflinePlayer.class), anyDouble())).thenAnswer(inv -> {
                if (hasCalls.incrementAndGet() == 1) {
                    // an economy plugin re-registering its provider during its own reload
                    Bukkit.getServicesManager().unregister(Economy.class, mockEconomy);
                }
                return true;
            });

            KitServiceImpl spyService = paidKitService("dereg", true);
            KitService.ClaimResult result = spyService.claimKit(player, "dereg");

            // Pre-assertions: the affordability check really passed, and the provider really went
            // away - so neither an earlier refusal nor an inert fixture is producing the result.
            assertThat(hasCalls.get()).isEqualTo(1);
            assertThat(EconomyUtils.isAvailable()).isFalse();
            assertThat(result).isEqualTo(KitService.ClaimResult.PAYMENT_FAILED);
            verify(mockEconomy, never()).withdrawPlayer(any(org.bukkit.OfflinePlayer.class), anyDouble());
            assertNothingHappened();
        }

        /**
         * {@code player.performCommand} propagates {@code CommandException} out of any third-party
         * executor that throws, so a reward command failing between the money moving and the claim
         * being recorded would leave a one-time kit silently claimable again. The claim record is
         * therefore written before the reward commands run.
         */
        @Test
        @DisplayName("ordering: the claim is recorded before the reward commands, the likeliest step to fail")
        void claimIsRecordedBeforeTheRewardCommands() throws Exception {
            statefulEconomy(true);

            KitDefinition kit = buildPaidKit("rewarded", true);
            kit.setPlayerCommands(Collections.singletonList("warp vip"));
            KitServiceImpl spyService = serviceWithKits(kit);
            registerUltiToolsPlugin();

            assertThat(spyService.claimKit(player, "rewarded")).isEqualTo(KitService.ClaimResult.SUCCESS);
            // Reward commands run on the next tick, after the claim has returned (UltiKits/UltiKits#41).
            verify(player, never()).performCommand(anyString());
            runDeferredTasks();

            InOrder order = inOrder(inventory, mockClaimOperator, player);
            order.verify(mockClaimOperator).insert(any(KitClaimData.class));
            order.verify(inventory).addItem(kitItem);
            order.verify(player).performCommand("warp vip");
        }

        @Test
        @DisplayName("a free kit is unaffected: it is still delivered when an economy is present")
        void freeKitStillDelivered() throws Exception {
            statefulEconomy(false);

            KitDefinition kit = createTestKit("freebie");
            kit.setPrice(0);
            kit.setItems("someBase64Data");
            injectKit(service, kit);
            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);
            doReturn(new ItemStack[]{kitItem}).when(spyService).readItems(any());

            assertThat(spyService.claimKit(player, "freebie")).isEqualTo(KitService.ClaimResult.SUCCESS);
            verify(inventory).addItem(kitItem);
            assertThat(balance[0]).isEqualTo(500.0);
        }
    }

    // =========================================================================
    // Claim record failure tests (UltiKits/UltiKits#26)
    // =========================================================================

    /**
     * A one-time claim whose record cannot be written. The maintainer's answer of 2026-09-24 decides
     * the behaviour: write the record before handing anything over, and refuse the claim when the
     * write fails; a paid kit keeps the charge-first order - charge, write the record, give - and is
     * refunded when the record cannot be written; if the refund also fails, an ERROR names the
     * player, the kit and the amount (UltiKits/UltiKits#26).
     * <p>
     * Every assertion reads state: the balance, the items handed to the inventory, the commands run
     * and the rows in a claim table that - like the relational backends - is read back on every
     * claim. The fake table hands out copies, so an object the service mutates before a failed write
     * does not count as stored.
     */
    @Nested
    @DisplayName("Claim Record Failure Tests")
    class ClaimRecordFailureTests {

        private static final double PRICE = 100.0;

        private final double[] balance = {500.0};
        private final List<KitClaimData> rows = new ArrayList<>();
        private final List<ItemStack> given = new ArrayList<>();
        private final List<String> commandsRun = new ArrayList<>();
        /** Thrown by the next claim-table write while non-null. */
        private Exception writeFailure;
        private boolean refundSucceeds = true;
        /** The number of items handed over when the claim row was written, per write. */
        private final List<Integer> givenAtWrite = new ArrayList<>();
        /** The balance when the claim row was written, per write. */
        private final List<Double> balanceAtWrite = new ArrayList<>();

        private Player player;
        private ItemStack kitItem;

        @BeforeEach
        void setUp() throws Exception {
            catalogue.language("en");
            new File(tempDir, "kits").mkdirs();
            service = createService();
            player = createMockPlayer();
            PlayerInventory inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);
            when(inventory.addItem(any(ItemStack.class))).thenAnswer(inv -> {
                given.add(inv.getArgument(0));
                return new HashMap<Integer, ItemStack>();
            });
            when(player.performCommand(anyString())).thenAnswer(inv -> {
                commandsRun.add(inv.getArgument(0));
                return true;
            });
            kitItem = mock(ItemStack.class);
            when(kitItem.clone()).thenReturn(kitItem);

            when(mockQuery.list()).thenAnswer(inv -> {
                List<KitClaimData> copies = new ArrayList<>();
                for (KitClaimData row : rows) {
                    copies.add(copyOf(row));
                }
                return copies;
            });
            doAnswer(inv -> {
                recordWriteAttempt();
                rows.add(copyOf(inv.getArgument(0)));
                return null;
            }).when(mockClaimOperator).insert(any(KitClaimData.class));
            doAnswer(inv -> {
                recordWriteAttempt();
                KitClaimData updated = inv.getArgument(0);
                rows.removeIf(row -> row.getUuid().equals(updated.getUuid()));
                rows.add(copyOf(updated));
                return null;
            }).when(mockClaimOperator).update(any(KitClaimData.class));

            Economy economy = setupMockEconomy();
            registerUltiToolsPlugin();
            when(economy.has(any(org.bukkit.OfflinePlayer.class), anyDouble()))
                    .thenAnswer(inv -> balance[0] >= (Double) inv.getArgument(1));
            when(economy.withdrawPlayer(any(org.bukkit.OfflinePlayer.class), anyDouble())).thenAnswer(inv -> {
                double amount = inv.getArgument(1);
                balance[0] -= amount;
                return new EconomyResponse(amount, balance[0], EconomyResponse.ResponseType.SUCCESS, "");
            });
            when(economy.depositPlayer(any(org.bukkit.OfflinePlayer.class), anyDouble())).thenAnswer(inv -> {
                double amount = inv.getArgument(1);
                if (!refundSucceeds) {
                    return new EconomyResponse(amount, balance[0], EconomyResponse.ResponseType.FAILURE, "economy down");
                }
                balance[0] += amount;
                return new EconomyResponse(amount, balance[0], EconomyResponse.ResponseType.SUCCESS, "");
            });
        }

        private void recordWriteAttempt() throws Exception {
            givenAtWrite.add(given.size());
            balanceAtWrite.add(balance[0]);
            if (writeFailure != null) {
                throw writeFailure;
            }
        }

        private KitClaimData copyOf(KitClaimData row) {
            return KitClaimData.builder().uuid(row.getUuid()).playerUuid(row.getPlayerUuid())
                    .kitName(row.getKitName()).lastClaim(row.getLastClaim()).claimCount(row.getClaimCount())
                    .build();
        }

        private KitServiceImpl serviceWithKit(String name, double price, boolean oneTime) throws Exception {
            KitDefinition kit = createTestKit(name);
            kit.setPrice(price);
            kit.setReBuyable(!oneTime);
            kit.setItems("someBase64Data");
            kit.setPlayerCommands(Collections.singletonList("reward " + name));
            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);
            doReturn(new ItemStack[]{kitItem}).when(spyService).readItems(any());
            return spyService;
        }

        private List<String> errors() {
            ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
            verify(mockLogger, atLeast(0)).error(captor.capture());
            return captor.getAllValues();
        }

        @Test
        @DisplayName("paid one-time kit, the new claim row cannot be inserted: refused, refunded, nothing given or run")
        void insertFailureRefusesAndRefunds() throws Exception {
            writeFailure = new com.ultikits.ultitools.exceptions.DataAccessException("connection lost");
            KitServiceImpl spyService = serviceWithKit("vip", PRICE, true);

            KitService.ClaimResult result = spyService.claimKit(player, "vip");

            assertThat(result).isEqualTo(KitService.ClaimResult.NOT_RECORDED);
            assertThat(balanceAtWrite).containsExactly(400.0); // charged before the record, as decided
            assertThat(balance[0]).isEqualTo(500.0);          // and refunded after it failed
            assertThat(given).isEmpty();
            runDeferredTasks(); // a command scheduled by a refused claim would run now
            assertThat(commandsRun).isEmpty();
            assertThat(rows).isEmpty();
        }

        @Test
        @DisplayName("the one-time guarantee holds across a failure: refused, then claimed once, then ALREADY_CLAIMED")
        void oneTimeKitIsHandedOverExactlyOnce() throws Exception {
            KitServiceImpl spyService = serviceWithKit("vip", PRICE, true);

            writeFailure = new com.ultikits.ultitools.exceptions.DataAccessException("connection lost");
            assertThat(spyService.claimKit(player, "vip")).isEqualTo(KitService.ClaimResult.NOT_RECORDED);
            writeFailure = null;
            assertThat(spyService.claimKit(player, "vip")).isEqualTo(KitService.ClaimResult.SUCCESS);
            assertThat(spyService.claimKit(player, "vip")).isEqualTo(KitService.ClaimResult.ALREADY_CLAIMED);

            assertThat(given).containsExactly(kitItem);
            // The command was scheduled, not run, inside the claim (UltiKits/UltiKits#41); the tick runs it, once.
            assertThat(commandsRun).isEmpty();
            runDeferredTasks();
            assertThat(commandsRun).containsExactly("reward vip");
            assertThat(rows).hasSize(1);
            assertThat(balance[0]).isEqualTo(400.0);
        }

        @Test
        @DisplayName("the claim row is written before any item is handed over")
        void recordIsWrittenBeforeDelivery() throws Exception {
            KitServiceImpl spyService = serviceWithKit("vip", PRICE, true);

            assertThat(spyService.claimKit(player, "vip")).isEqualTo(KitService.ClaimResult.SUCCESS);

            assertThat(givenAtWrite).containsExactly(0);
            assertThat(given).containsExactly(kitItem);
        }

        @Test
        @DisplayName("repeat claim whose update throws the unchecked database exception: refused and refunded")
        void uncheckedUpdateFailureRefusesAndRefunds() throws Exception {
            KitServiceImpl spyService = serviceWithKit("daily", PRICE, false);
            assertThat(spyService.claimKit(player, "daily")).isEqualTo(KitService.ClaimResult.SUCCESS);
            long firstClaim = rows.get(0).getLastClaim();
            given.clear();
            runDeferredTasks();
            commandsRun.clear();

            writeFailure = new com.ultikits.ultitools.exceptions.DataAccessException("connection lost");
            KitService.ClaimResult result = spyService.claimKit(player, "daily");

            assertThat(result).isEqualTo(KitService.ClaimResult.NOT_RECORDED);
            assertThat(balance[0]).isEqualTo(400.0); // the first claim's charge only
            assertThat(given).isEmpty();
            runDeferredTasks(); // a command scheduled by a refused claim would run now
            assertThat(commandsRun).isEmpty();
            assertThat(rows).hasSize(1);
            assertThat(rows.get(0).getClaimCount()).isEqualTo(1);
            assertThat(rows.get(0).getLastClaim()).isEqualTo(firstClaim);
        }

        @Test
        @DisplayName("repeat claim whose update throws IllegalAccessException: refused and refunded")
        void checkedUpdateFailureRefusesAndRefunds() throws Exception {
            KitServiceImpl spyService = serviceWithKit("daily", PRICE, false);
            assertThat(spyService.claimKit(player, "daily")).isEqualTo(KitService.ClaimResult.SUCCESS);
            given.clear();

            writeFailure = new IllegalAccessException("field not accessible");
            KitService.ClaimResult result = spyService.claimKit(player, "daily");

            assertThat(result).isEqualTo(KitService.ClaimResult.NOT_RECORDED);
            assertThat(balance[0]).isEqualTo(400.0);
            assertThat(given).isEmpty();
        }

        @Test
        @DisplayName("free kit, the record cannot be written: refused, nothing given, no money moves")
        void freeKitRecordFailureRefuses() throws Exception {
            writeFailure = new com.ultikits.ultitools.exceptions.DataAccessException("connection lost");
            KitServiceImpl spyService = serviceWithKit("starter", 0, true);

            KitService.ClaimResult result = spyService.claimKit(player, "starter");

            assertThat(result).isEqualTo(KitService.ClaimResult.NOT_RECORDED);
            assertThat(given).isEmpty();
            runDeferredTasks(); // a command scheduled by a refused claim would run now
            assertThat(commandsRun).isEmpty();
            assertThat(rows).isEmpty();
            assertThat(balance[0]).isEqualTo(500.0);
        }

        /** An economy that throws while refunding counts as a failed refund. */
        @Test
        @DisplayName("an economy that throws during the refund is a failed refund, reported as such")
        void refundThatThrowsIsAFailedRefund() throws Exception {
            writeFailure = new com.ultikits.ultitools.exceptions.DataAccessException("connection lost");
            Economy economy = Bukkit.getServicesManager().getRegistration(Economy.class).getProvider();
            when(economy.depositPlayer(any(org.bukkit.OfflinePlayer.class), anyDouble()))
                    .thenThrow(new IllegalStateException("economy offline"));
            KitServiceImpl spyService = serviceWithKit("vipcrate", PRICE, true);

            KitService.ClaimResult result = spyService.claimKit(player, "vipcrate");

            assertThat(result).isEqualTo(KitService.ClaimResult.NOT_RECORDED_REFUND_FAILED);
            assertThat(balance[0]).isEqualTo(400.0);
            assertThat(given).isEmpty();
            assertThat(errors()).anyMatch(line -> line.contains(player.getName())
                    && line.contains("vipcrate") && line.contains(String.valueOf(PRICE)));
        }

        @Test
        @DisplayName("the refund also fails: its own result, and an ERROR naming the player, the kit and the amount")
        void refundFailureIsLoggedWithPlayerKitAndAmount() throws Exception {
            writeFailure = new com.ultikits.ultitools.exceptions.DataAccessException("connection lost");
            refundSucceeds = false;
            KitServiceImpl spyService = serviceWithKit("vipcrate", PRICE, true);

            KitService.ClaimResult result = spyService.claimKit(player, "vipcrate");

            assertThat(result).isEqualTo(KitService.ClaimResult.NOT_RECORDED_REFUND_FAILED);
            assertThat(balance[0]).isEqualTo(400.0);
            assertThat(given).isEmpty();
            runDeferredTasks(); // a command scheduled by a refused claim would run now
            assertThat(commandsRun).isEmpty();
            assertThat(errors()).anyMatch(line -> line.contains(player.getName())
                    && line.contains("vipcrate") && line.contains(String.valueOf(PRICE)));
        }
    }

    // =========================================================================
    // Over-sized stack tests (UltiKits/UltiKits#24)
    // =========================================================================

    /**
     * A kit stack larger than its item's maximum stack size occupies more than one slot. The claim
     * must count the slots the stacks really need, refuse before charging when they will not fit,
     * and drop at the player's feet anything the inventory still cannot take - never destroy it
     * (UltiKits/UltiKits#24). These run against a real MockBukkit player inventory, so the
     * assertions read the inventory's contents, the balance and the world's dropped items.
     */
    @Nested
    @DisplayName("Over-sized Stack Tests")
    class OversizedStackTests {

        private static final double PRICE = 100.0;
        private final double[] balance = {500.0};
        private org.mockbukkit.mockbukkit.ServerMock server;
        private org.mockbukkit.mockbukkit.entity.PlayerMock player;

        @BeforeEach
        void setUp() {
            catalogue.language("en");
            new File(tempDir, "kits").mkdirs();
            service = createService();
            Economy economy = setupMockEconomy(); // boots the shared MockBukkit server
            when(economy.has(any(org.bukkit.OfflinePlayer.class), anyDouble()))
                    .thenAnswer(inv -> balance[0] >= (Double) inv.getArgument(1));
            when(economy.withdrawPlayer(any(org.bukkit.OfflinePlayer.class), anyDouble())).thenAnswer(inv -> {
                double amount = inv.getArgument(1);
                balance[0] -= amount;
                return new EconomyResponse(amount, balance[0], EconomyResponse.ResponseType.SUCCESS, "");
            });
            server = MockBukkit.getMock();
            player = server.addPlayer();
        }

        /** A paid, re-buyable kit whose single stack is {@code stack}. */
        private KitServiceImpl serviceWithKit(String name, ItemStack stack) throws Exception {
            KitDefinition kit = createTestKit(name);
            kit.setPrice(PRICE);
            kit.setReBuyable(true);
            kit.setItems("someBase64Data");
            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);
            doReturn(new ItemStack[]{stack}).when(spyService).readItems(any());
            return spyService;
        }

        /** Fills every storage slot but the first {@code free} with a full stack of dirt. */
        private void leaveFreeSlots(int free) {
            ItemStack[] contents = new ItemStack[36];
            for (int i = free; i < contents.length; i++) {
                contents[i] = new ItemStack(Material.DIRT, 64);
            }
            player.getInventory().setStorageContents(contents);
        }

        private int count(Material material) {
            int total = 0;
            for (ItemStack stack : player.getInventory().getStorageContents()) {
                if (stack != null && stack.getType() == material) {
                    total += stack.getAmount();
                }
            }
            return total;
        }

        @Test
        @DisplayName("128 cobblestone needs two slots: with one free slot the claim is refused before any charge")
        void oversizedStackRefusedBeforeCharging() throws Exception {
            leaveFreeSlots(1);
            ItemStack[] before = player.getInventory().getStorageContents().clone();
            KitServiceImpl spyService = serviceWithKit("bigstone", new ItemStack(Material.COBBLESTONE, 128));

            KitService.ClaimResult result = spyService.claimKit(player, "bigstone");

            assertThat(result).isEqualTo(KitService.ClaimResult.INVENTORY_FULL);
            assertThat(balance[0]).isEqualTo(500.0);
            assertThat(player.getInventory().getStorageContents()).containsExactly(before);
            assertThat(count(Material.COBBLESTONE)).isZero();
            verify(mockClaimOperator, never()).insert(any(KitClaimData.class));
        }

        /**
         * Paper 1.21.1 and earlier put an over-sized stack into an empty slot up to the INVENTORY's maximum
         * (99 by default), not the item's, so 70 cobblestone fit one empty slot there; the fit check,
         * modelling only the later behaviour, refused that claim (UltiKits/UltiKits#38). The capacity is
         * probed once at start; these fix it per server behaviour.
         */
        @Test
        @DisplayName("on a server whose empty slots take the inventory's maximum, 70 cobblestone fit one free slot")
        void inventoryMaxServerFitsAnOversizedStackInOneSlot() throws Exception {
            leaveFreeSlots(1);
            player.getInventory().setMaxStackSize(99);
            KitServiceImpl spyService = serviceWithKit("bigstone", new ItemStack(Material.COBBLESTONE, 70));
            spyService.useEmptySlotCapacity(KitServiceImpl.EmptySlotCapacity.INVENTORY_MAX);

            KitService.ClaimResult result = spyService.claimKit(player, "bigstone");

            assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);
            assertThat(balance[0]).isEqualTo(400.0);
        }

        @Test
        @DisplayName("on a server whose empty slots take the item's maximum, the same claim is refused before any charge")
        void itemMaxServerRefusesTheSameClaim() throws Exception {
            leaveFreeSlots(1);
            player.getInventory().setMaxStackSize(99);
            KitServiceImpl spyService = serviceWithKit("bigstone", new ItemStack(Material.COBBLESTONE, 70));
            spyService.useEmptySlotCapacity(KitServiceImpl.EmptySlotCapacity.ITEM_MAX);

            assertThat(spyService.claimKit(player, "bigstone")).isEqualTo(KitService.ClaimResult.INVENTORY_FULL);
            assertThat(balance[0]).isEqualTo(500.0);
        }

        @Test
        @DisplayName("on a server whose empty slots take the inventory's maximum, that maximum still caps a slot")
        void inventoryMaxServerStillCapsAtTheInventoryMaximum() throws Exception {
            leaveFreeSlots(1);
            player.getInventory().setMaxStackSize(99);
            KitServiceImpl spyService = serviceWithKit("bigstone", new ItemStack(Material.COBBLESTONE, 128));
            spyService.useEmptySlotCapacity(KitServiceImpl.EmptySlotCapacity.INVENTORY_MAX);

            assertThat(spyService.claimKit(player, "bigstone")).isEqualTo(KitService.ClaimResult.INVENTORY_FULL);
            assertThat(balance[0]).isEqualTo(500.0);
        }

        @Test
        @DisplayName("with the two slots it needs, the whole over-sized stack arrives and nothing is dropped")
        void oversizedStackDeliveredInFull() throws Exception {
            leaveFreeSlots(2);
            KitServiceImpl spyService = serviceWithKit("bigstone", new ItemStack(Material.COBBLESTONE, 128));

            KitService.ClaimResult result = spyService.claimKit(player, "bigstone");

            assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);
            assertThat(balance[0]).isEqualTo(400.0);
            assertThat(count(Material.COBBLESTONE)).isEqualTo(128);
            assertThat(player.getWorld().getEntitiesByClass(org.bukkit.entity.Item.class)).isEmpty();
        }

        @Test
        @DisplayName("the slot count uses the stack's own maximum, not its material's default")
        void slotCountUsesTheStacksOwnMaximum() throws Exception {
            ItemStack stack = new ItemStack(Material.COBBLESTONE, 32);
            org.bukkit.inventory.meta.ItemMeta meta = stack.getItemMeta();
            meta.setMaxStackSize(16);
            stack.setItemMeta(meta);
            // Pre-assertion: the component is what the stack reports, so a count by the material's
            // default (64, one slot) and a count by the stack's own maximum (16, two slots) differ.
            assertThat(stack.getMaxStackSize()).isEqualTo(16);
            assertThat(Material.COBBLESTONE.getMaxStackSize()).isEqualTo(64);
            leaveFreeSlots(1);
            KitServiceImpl spyService = serviceWithKit("capped", stack);

            KitService.ClaimResult result = spyService.claimKit(player, "capped");

            assertThat(result).isEqualTo(KitService.ClaimResult.INVENTORY_FULL);
            assertThat(balance[0]).isEqualTo(500.0);
        }

        /**
         * {@code addItem} tops up matching partial stacks before it takes an empty slot, so the check
         * must count that room too - counting only empty slots refused a claim that fits. 65
         * cobblestone fit a matching 63-stack (1 more) plus one empty slot (64).
         */
        @Test
        @DisplayName("room left in a matching partial stack counts towards the fit")
        void mergeIntoAPartialStackCountsTowardsTheFit() throws Exception {
            leaveFreeSlots(1);
            player.getInventory().setItem(1, new ItemStack(Material.COBBLESTONE, 63));
            KitServiceImpl spyService = serviceWithKit("bigstone", new ItemStack(Material.COBBLESTONE, 65));

            KitService.ClaimResult result = spyService.claimKit(player, "bigstone");

            assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);
            assertThat(balance[0]).isEqualTo(400.0);
            assertThat(count(Material.COBBLESTONE)).isEqualTo(128);
        }

        @Test
        @DisplayName("a partial stack of a different item is no room at all")
        void aDissimilarPartialStackIsNoRoom() throws Exception {
            leaveFreeSlots(1);
            player.getInventory().setItem(1, new ItemStack(Material.STONE, 63));
            KitServiceImpl spyService = serviceWithKit("bigstone", new ItemStack(Material.COBBLESTONE, 65));

            assertThat(spyService.claimKit(player, "bigstone")).isEqualTo(KitService.ClaimResult.INVENTORY_FULL);
            assertThat(balance[0]).isEqualTo(500.0);
        }

        @Test
        @DisplayName("two kit stacks of one item share the slot the first of them starts")
        void kitStacksShareTheSlotAnEarlierOneStarts() throws Exception {
            leaveFreeSlots(1);
            KitDefinition kit = createTestKit("halves");
            kit.setPrice(PRICE);
            kit.setReBuyable(true);
            kit.setItems("someBase64Data");
            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);
            doReturn(new ItemStack[]{new ItemStack(Material.COBBLESTONE, 32), new ItemStack(Material.COBBLESTONE, 32)})
                    .when(spyService).readItems(any());

            assertThat(spyService.claimKit(player, "halves")).isEqualTo(KitService.ClaimResult.SUCCESS);
            assertThat(count(Material.COBBLESTONE)).isEqualTo(64);
        }

        @Test
        @DisplayName("control: ordinary stacks still need one slot each")
        void ordinaryStacksNeedOneSlotEach() throws Exception {
            leaveFreeSlots(1);
            KitServiceImpl spyService = serviceWithKit("onestack", new ItemStack(Material.COBBLESTONE, 64));

            assertThat(spyService.claimKit(player, "onestack")).isEqualTo(KitService.ClaimResult.SUCCESS);
            assertThat(count(Material.COBBLESTONE)).isEqualTo(64);
        }

        /**
         * The second line of defence: whatever {@code addItem} still hands back - an inventory another
         * plugin filled between the check and the delivery - is dropped at the player's location,
         * each leftover once and reserved for that player before it enters the world, and the player is
         * told. The inventory is a mock here only because MockBukkit's {@code addItem} does not report
         * leftovers; the world records what was dropped.
         */
        @Test
        @DisplayName("anything addItem cannot place is dropped once at the player's feet for that player only, and the player is told")
        void leftoversAreDroppedForTheClaimant() throws Exception {
            DropRecordingWorld world = DropRecordingWorld.create();
            org.bukkit.Location feet = new org.bukkit.Location(world, 10, 64, 10);
            Player mocked = createMockPlayer();
            when(mocked.getWorld()).thenReturn(world);
            when(mocked.getLocation()).thenReturn(feet);
            PlayerInventory inventory = mocked.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);
            ItemStack leftover = new ItemStack(Material.COBBLESTONE, 64);
            HashMap<Integer, ItemStack> leftovers = new HashMap<>();
            leftovers.put(0, leftover);
            when(inventory.addItem(any(ItemStack.class))).thenReturn(leftovers);
            KitServiceImpl spyService = serviceWithKit("bigstone", new ItemStack(Material.COBBLESTONE, 128));

            KitService.ClaimResult result = spyService.claimKit(mocked, "bigstone");

            assertThat(result).isEqualTo(KitService.ClaimResult.SUCCESS);
            assertThat(world.drops()).containsExactly(
                    new DropRecordingWorld.Drop(leftover, feet, mocked.getUniqueId(), false));
            ArgumentCaptor<Component> told = ArgumentCaptor.forClass(Component.class);
            verify(mocked, atLeastOnce()).sendMessage(told.capture());
            assertThat(told.getAllValues())
                    .anyMatch(line -> PlainTextComponentSerializer.plainText().serialize(line).contains(CatalogueText.text("en", "kits.claim.leftovers_dropped")));
        }
    }

    // =========================================================================
    // Cooldown Tests
    // =========================================================================
    @Nested
    @DisplayName("Cooldown Tests")
    class CooldownTests {

        private Player player;

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();
            player = createMockPlayer();
        }

        @Test
        @DisplayName("getRemainingCooldown returns 0 when never claimed (rebuyable)")
        void neverClaimedRebuyable() {
            KitDefinition kit = createTestKit("fresh");
            kit.setReBuyable(true);
            kit.setCooldown(3600);

            when(mockQuery.list()).thenReturn(Collections.emptyList());

            long remaining = service.getRemainingCooldown(player, kit);
            assertThat(remaining).isEqualTo(0);
        }

        @Test
        @DisplayName("getRemainingCooldown returns -1 for one-time kit already claimed")
        void oneTimeAlreadyClaimed() {
            KitDefinition kit = createTestKit("once");
            kit.setReBuyable(false);

            KitClaimData claim = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid(player.getUniqueId().toString())
                    .kitName("once")
                    .lastClaim(clock.millis())
                    .claimCount(1)
                    .build();

            when(mockQuery.list()).thenReturn(Collections.singletonList(claim));

            long remaining = service.getRemainingCooldown(player, kit);
            assertThat(remaining).isEqualTo(-1);
        }

        @Test
        @DisplayName("getRemainingCooldown returns 0 for one-time kit never claimed")
        void oneTimeNeverClaimed() {
            KitDefinition kit = createTestKit("once2");
            kit.setReBuyable(false);

            when(mockQuery.list()).thenReturn(Collections.emptyList());

            long remaining = service.getRemainingCooldown(player, kit);
            assertThat(remaining).isEqualTo(0);
        }

        @Test
        @DisplayName("getRemainingCooldown returns positive value when cooldown active")
        void activeCooldown() {
            KitDefinition kit = createTestKit("cd");
            kit.setReBuyable(true);
            kit.setCooldown(3600);

            KitClaimData claim = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid(player.getUniqueId().toString())
                    .kitName("cd")
                    .lastClaim(clock.millis())
                    .claimCount(1)
                    .build();

            when(mockQuery.list()).thenReturn(Collections.singletonList(claim));

            long remaining = service.getRemainingCooldown(player, kit);
            assertThat(remaining).isGreaterThan(0);
            assertThat(remaining).isLessThanOrEqualTo(3600 * 1000L);
        }

        @org.junit.jupiter.params.ParameterizedTest
        @org.junit.jupiter.params.provider.CsvSource({
                // cooldown seconds, elapsed milliseconds, remaining milliseconds
                "9223372036854775, 0, 9223372036854775000",
                "9223372036854776, 0, 9223372036854775807",
                "9223372036854775807, 0, 9223372036854775807",
                "9223372036854776, 1000, 9223372036854775000"
        })
        void largeCooldownBlocksRepeatClaim(long seconds, long elapsed, long expected) throws Exception {
            KitDefinition kit = createTestKit("large");
            kit.setReBuyable(true);
            kit.setCooldown(seconds);
            injectKit(service, kit);
            KitClaimData claim = KitClaimData.builder()
                    .kitName(kit.getName())
                    .lastClaim(clock.millis() - elapsed)
                    .build();
            when(mockQuery.list()).thenReturn(Collections.singletonList(claim));

            assertThat(service.getRemainingCooldown(player, kit)).isEqualTo(expected);
            assertThat(service.claimKit(player, kit.getName())).isEqualTo(KitService.ClaimResult.ON_COOLDOWN);
        }

        @Test
        void cooldownStaysActiveUntilTheLastMillisecond() throws ReflectiveOperationException {
            Clock fixedClock = Clock.fixed(Instant.ofEpochMilli(120_000), ZoneOffset.UTC);
            Field clockField = KitServiceImpl.class.getDeclaredField("clock");
            clockField.setAccessible(true);
            clockField.set(service, fixedClock);
            KitDefinition kit = createTestKit("boundary");
            kit.setReBuyable(true);
            kit.setCooldown(10);
            KitClaimData claim = KitClaimData.builder()
                    .kitName(kit.getName())
                    .lastClaim(fixedClock.millis() - 9_999)
                    .build();
            when(mockQuery.list()).thenReturn(Collections.singletonList(claim));

            assertThat(service.getRemainingCooldown(player, kit)).isEqualTo(1);
            claim.setLastClaim(fixedClock.millis() - 10_000);
            assertThat(service.getRemainingCooldown(player, kit)).isZero();
        }

        @Test
        @DisplayName("getRemainingCooldown returns 0 when cooldown expired")
        void expiredCooldown() {
            KitDefinition kit = createTestKit("expired");
            kit.setReBuyable(true);
            kit.setCooldown(10);

            KitClaimData claim = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid(player.getUniqueId().toString())
                    .kitName("expired")
                    .lastClaim(clock.millis() - 20000)
                    .claimCount(1)
                    .build();

            when(mockQuery.list()).thenReturn(Collections.singletonList(claim));

            long remaining = service.getRemainingCooldown(player, kit);
            assertThat(remaining).isEqualTo(0);
        }

        @Test
        @DisplayName("getRemainingCooldown returns 0 for rebuyable kit with zero cooldown")
        void zeroCooldownRebuyable() {
            KitDefinition kit = createTestKit("zerocool");
            kit.setReBuyable(true);
            kit.setCooldown(0);

            KitClaimData claim = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid(player.getUniqueId().toString())
                    .kitName("zerocool")
                    .lastClaim(clock.millis())
                    .claimCount(3)
                    .build();

            when(mockQuery.list()).thenReturn(Collections.singletonList(claim));

            long remaining = service.getRemainingCooldown(player, kit);
            assertThat(remaining).isEqualTo(0);
        }

        @Test
        @DisplayName("getRemainingCooldown clamps negative remaining to zero")
        void remainingNeverNegative() {
            KitDefinition kit = createTestKit("veryold");
            kit.setReBuyable(true);
            kit.setCooldown(1);

            KitClaimData claim = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid(player.getUniqueId().toString())
                    .kitName("veryold")
                    .lastClaim(clock.millis() - 1000000)
                    .claimCount(1)
                    .build();

            when(mockQuery.list()).thenReturn(Collections.singletonList(claim));

            long remaining = service.getRemainingCooldown(player, kit);
            assertThat(remaining).isEqualTo(0);
        }
    }

    // =========================================================================
    // Format Cooldown Tests
    // =========================================================================
    @Nested
    @DisplayName("Format Cooldown Tests")
    class FormatCooldownTests {

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();
        }

        @Test
        @DisplayName("formats zero as claimable")
        void formatZero() {
            assertThat(service.formatCooldown(0)).isEqualTo("可领取");
        }

        @Test
        @DisplayName("formats negative values as claimable")
        void formatNegative() {
            assertThat(service.formatCooldown(-100)).isEqualTo("可领取");
            assertThat(service.formatCooldown(-1)).isEqualTo("可领取");
        }

        @Test
        @DisplayName("formats seconds only")
        void formatSecondsOnly() {
            String result = service.formatCooldown(45_000); // 45 seconds
            assertThat(result).contains("45").contains("秒");
            assertThat(result).doesNotContain("小时").doesNotContain("分钟");
        }

        @Test
        @DisplayName("formats minutes and seconds")
        void formatMinutesSeconds() {
            String result = service.formatCooldown(150_000); // 2 min 30 sec
            assertThat(result).contains("2").contains("分钟");
            assertThat(result).contains("30").contains("秒");
        }

        @Test
        @DisplayName("formats hours, minutes, and seconds")
        void formatHoursMinutesSeconds() {
            long millis = (2 * 3600 + 15 * 60 + 30) * 1000L; // 2h 15m 30s
            String result = service.formatCooldown(millis);
            assertThat(result).contains("2").contains("小时");
            assertThat(result).contains("15").contains("分钟");
            assertThat(result).contains("30").contains("秒");
        }

        @Test
        @DisplayName("formats hours only (exact)")
        void formatHoursOnly() {
            long millis = 2 * 3600 * 1000L; // exactly 2 hours
            String result = service.formatCooldown(millis);
            assertThat(result).contains("2").contains("小时");
            assertThat(result).doesNotContain("分钟");
        }

        @Test
        @DisplayName("formats 1 second")
        void formatOneSecond() {
            String result = service.formatCooldown(1000);
            assertThat(result).contains("1").contains("秒");
        }

        @Test
        @DisplayName("formats sub-second as 0 seconds")
        void formatSubSecond() {
            String result = service.formatCooldown(500); // 500ms = 0 seconds
            assertThat(result).contains("0").contains("秒");
        }

        @Test
        @DisplayName("formats hours and seconds with no minutes")
        void formatHoursAndSecondsNoMinutes() {
            long millis = (1 * 3600 + 0 * 60 + 45) * 1000L; // 1h 0m 45s
            String result = service.formatCooldown(millis);
            assertThat(result).contains("1").contains("小时");
            assertThat(result).contains("45").contains("秒");
            assertThat(result).doesNotContain("分钟");
        }

        @Test
        @DisplayName("formats minutes only with no seconds")
        void formatMinutesOnlyNoSeconds() {
            long millis = 5 * 60 * 1000L; // exactly 5 minutes
            String result = service.formatCooldown(millis);
            assertThat(result).contains("5").contains("分钟");
            // seconds = 0, sb.length() > 0 after minutes, so no seconds appended
            assertThat(result).doesNotContain("秒");
        }

        @Test
        @DisplayName("formats large values correctly")
        void formatLargeValue() {
            long millis = (24 * 3600 + 59 * 60 + 59) * 1000L; // 24h 59m 59s
            String result = service.formatCooldown(millis);
            assertThat(result).contains("24").contains("小时");
            assertThat(result).contains("59").contains("分钟");
            assertThat(result).contains("59").contains("秒");
        }
    }

    // =========================================================================
    // Serialization Tests
    // =========================================================================
    @Nested
    @DisplayName("Serialization Tests")
    class SerializationTests {

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();
        }

        @Test
        @DisplayName("deserializeItems returns null for null data")
        void deserializeNullReturnsNull() {
            assertThat(service.deserializeItems(null)).isNull();
        }

        @Test
        @DisplayName("deserializeItems returns null for empty data")
        void deserializeEmptyReturnsNull() {
            assertThat(service.deserializeItems("")).isNull();
        }

        @Test
        @DisplayName("deserializeItems returns null for invalid base64 and logs error")
        void deserializeInvalidDataReturnsNull() {
            assertThat(service.deserializeItems("AAAA")).isNull();
            verify(mockLogger).error(contains("反序列化礼包物品失败"));
        }

        @Test
        @DisplayName("serializeItems logs a failed write in the server's language (zh)")
        void serializeFailureIsLoggedInTheServersLanguage() {
            ItemStack unserializable = mock(ItemStack.class);
            when(unserializable.serialize()).thenReturn(Collections.<String, Object>singletonMap("x", new Object()));

            assertThat(service.serializeItems(new ItemStack[]{unserializable})).isNull();

            ArgumentCaptor<String> line = ArgumentCaptor.forClass(String.class);
            verify(mockLogger).error(line.capture());
            assertThat(line.getValue()).startsWith(String.format(zh("kits.log.serialize_failed"), ""));
        }

        @Test
        @DisplayName("deserializeItems returns null for whitespace-only data")
        void deserializeWhitespaceReturnsNull() {
            // Non-empty but will fail base64 decode or stream read
            assertThat(service.deserializeItems("   ")).isNull();
        }
    }

    // =========================================================================
    // Save Tests
    // =========================================================================
    @Nested
    @DisplayName("Save Tests")
    class SaveTests {

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();
        }

        @Test
        @DisplayName("saveKitItems returns SYSTEM_DISABLED and writes nothing while the switch is off")
        void saveRefusedWhileDisabled() throws Exception {
            File file = createSimpleKitFile("editable");
            byte[] before = Files.readAllBytes(file.toPath());
            KitServiceImpl spyService = spy(createService());
            doReturn("data").when(spyService).serializeItems(any(ItemStack[].class));
            ItemStack stone = mock(ItemStack.class);
            lenient().when(stone.getType()).thenReturn(Material.STONE);

            config.setEnabled(false);

            KitService.SaveResult result = spyService.saveKitItems("editable", new ItemStack[]{stone});

            assertThat(result).isEqualTo(KitService.SaveResult.SYSTEM_DISABLED);
            // Nothing was written and nothing was even serialized: the guard is the gateway's first
            // statement, so a caller that outlives the command gate cannot get past it.
            assertThat(Files.readAllBytes(file.toPath())).isEqualTo(before);
            verify(spyService, never()).serializeItems(any(ItemStack[].class));
        }

        @Test
        @DisplayName("saveKitItems still saves at the declared default")
        void saveAllowedAtTheDeclaredDefault() throws Exception {
            File file = createSimpleKitFile("editable");
            KitServiceImpl spyService = spy(createService());
            doReturn("data").when(spyService).serializeItems(any(ItemStack[].class));
            ItemStack stone = mock(ItemStack.class);
            when(stone.getType()).thenReturn(Material.STONE);

            KitService.SaveResult result = spyService.saveKitItems("editable", new ItemStack[]{stone});

            assertThat(result).isEqualTo(KitService.SaveResult.SUCCESS);
            assertThat(YamlConfiguration.loadConfiguration(file).getString("items")).isEqualTo("data");
            assertThat(spyService.getKit("editable").getItems()).isEqualTo("data");
        }

        /**
         * A save the file does not take must leave the kit as it was: the editor reports the failure,
         * so a claim afterwards must still hand out the items the file holds, not the unsaved ones.
         */
        @Test
        @DisplayName("a failed save leaves the kit's live items unchanged")
        void failedSaveLeavesLiveItemsUnchanged() throws Exception {
            File upper = createSimpleKitFile("VIP");
            service = new KitServiceImpl(plugin, config, clock, messages, catalogue, ownedScheduler) {
                @Override
                File[] listKitFiles(File folder) {
                    return null;
                }
            };
            KitServiceImpl spyService = spy(service);
            KitDefinition kit = spyService.getKit("vip");
            String before = kit.getItems();
            doReturn("unsaved-items").when(spyService).serializeItems(any(ItemStack[].class));
            ItemStack stone = mock(ItemStack.class);
            when(stone.getType()).thenReturn(Material.STONE);

            KitService.SaveResult result = spyService.saveKitItems("vip", new ItemStack[]{stone});

            assertThat(result).isEqualTo(KitService.SaveResult.FAILED);
            assertThat(spyService.getKit("vip").getItems()).isEqualTo(before).isNotEqualTo("unsaved-items");
            assertThat(YamlConfiguration.loadConfiguration(upper).getString("items", "")).isEqualTo(before);
        }

        @Test
        @DisplayName("saveKitItems returns false for nonexistent kit")
        void saveNonexistentKit() {
            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.getType()).thenReturn(Material.STONE);

            KitService.SaveResult result = service.saveKitItems("nosuchkit", new ItemStack[]{mockItem});
            assertThat(result).isEqualTo(KitService.SaveResult.FAILED);
        }

        /**
         * The save half of the same root cause: a save must write the file the kit loads from. Writing
         * a rebuilt {@code vip.yml} beside {@code VIP.yml} left two files mapping to one kit, and
         * which one a reload kept depended on directory order, so a save reported as done could
         * silently revert.
         */
        @Test
        @DisplayName("saving a kit loaded from a file with capitals writes that file, not a second one")
        void saveWritesTheFileTheKitLoadsFrom() throws Exception {
            File upper = createSimpleKitFile("VIP");
            KitServiceImpl spyService = spy(createService());
            doReturn("new-items").when(spyService).serializeItems(any(ItemStack[].class));

            assertThat(spyService.saveKitItems("vip", new ItemStack[]{mockItemStack(Material.STONE)}))
                    .isEqualTo(KitService.SaveResult.SUCCESS);

            File[] files = new File(tempDir, "kits").listFiles((dir, name) -> name.endsWith(".yml"));
            assertThat(files).extracting(File::getName).containsExactly("VIP.yml");
            assertThat(YamlConfiguration.loadConfiguration(upper).getString("items")).isEqualTo("new-items");
        }

        /**
         * A kits folder that cannot be listed gives no way to know which file the kit loads from, so
         * the save fails rather than writing a second file beside the real one - in a folder the
         * server may write to but not list, that second file would win or lose against the stale one
         * in filename order after the next reload.
         */
        @Test
        @DisplayName("a save fails, writing nothing, when the kits folder cannot be listed")
        void saveFailsWhenTheKitsFolderCannotBeListed() throws Exception {
            File upper = createSimpleKitFile("VIP");
            String before = new String(java.nio.file.Files.readAllBytes(upper.toPath()), "UTF-8");
            service = new KitServiceImpl(plugin, config, clock, messages, catalogue, ownedScheduler) {
                @Override
                File[] listKitFiles(File folder) {
                    return null;
                }
            };
            KitServiceImpl spyService = spy(service);
            doReturn("new-items").when(spyService).serializeItems(any(ItemStack[].class));

            assertThat(spyService.saveKitItems("vip", new ItemStack[]{mockItemStack(Material.STONE)}))
                    .isEqualTo(KitService.SaveResult.FAILED);

            assertThat(new File(tempDir, "kits").list()).containsExactly("VIP.yml");
            assertThat(new String(java.nio.file.Files.readAllBytes(upper.toPath()), "UTF-8")).isEqualTo(before);
            ArgumentCaptor<String> error = ArgumentCaptor.forClass(String.class);
            verify(mockLogger, atLeastOnce()).error(error.capture());
            assertThat(error.getAllValues()).anyMatch(line -> line.contains(upper.getParentFile().getAbsolutePath()));
        }

        @Test
        @DisplayName("createKitFile creates a YAML file holding every key of the kit")
        void createKitFileCreatesYaml() throws Exception {
            KitDefinition kit = new KitDefinition();
            kit.setName("saved");
            kit.setDisplayName("&aSaved Kit");
            kit.setIcon("DIAMOND");
            kit.setPrice(50.0);
            kit.setLevelRequired(5);
            kit.setPermission("kit.saved");
            kit.setReBuyable(true);
            kit.setCooldown(1800);
            kit.setItems("base64data");
            kit.setDescription(Arrays.asList("Line 1", "Line 2"));
            kit.setPlayerCommands(Arrays.asList("cmd1", "cmd2"));
            kit.setConsoleCommands(Arrays.asList("give {player} diamond 1"));

            boolean result = service.createKitFile("saved", kit);
            assertThat(result).isTrue();

            File kitFile = new File(tempDir, "kits/saved.yml");
            assertThat(kitFile).exists();
            assertThat(YamlConfiguration.loadConfiguration(kitFile).getKeys(false)).containsExactlyInAnyOrder(
                    "displayName", "description", "icon", "price", "levelRequired", "permission", "reBuyable",
                    "cooldown", "playerCommands", "consoleCommands", "items");
        }

        @Test
        @DisplayName("createKitFile handles IO errors gracefully")
        void createKitFileHandlesErrors() {
            when(plugin.getResourceFolderPath()).thenReturn("/nonexistent/path/that/wont/work");

            KitDefinition kit = new KitDefinition();
            kit.setName("fail");

            boolean result = service.createKitFile("fail", kit);
            assertThat(result).isFalse();
            verify(mockLogger).error(contains("保存礼包文件失败"));
        }

        @Test
        @DisplayName("createKitFile creates a file that can be reloaded correctly")
        void saveAndReload() throws Exception {
            KitDefinition kit = new KitDefinition();
            kit.setName("roundtrip");
            kit.setDisplayName("&cRound Trip");
            kit.setIcon("CHEST");
            kit.setPrice(25.0);
            kit.setLevelRequired(3);
            kit.setPermission("kit.rt");
            kit.setReBuyable(true);
            kit.setCooldown(600);
            kit.setItems("testdata");
            kit.setDescription(Arrays.asList("Test description"));
            kit.setPlayerCommands(Collections.emptyList());
            kit.setConsoleCommands(Collections.emptyList());

            boolean saved = service.createKitFile("roundtrip", kit);
            assertThat(saved).isTrue();

            service.reload();

            KitDefinition loaded = service.getKit("roundtrip");
            assertThat(loaded).isNotNull();
            assertThat(loaded.getDisplayName()).isEqualTo("&cRound Trip");
            assertThat(loaded.getPrice()).isEqualTo(25.0);
            assertThat(loaded.getLevelRequired()).isEqualTo(3);
            assertThat(loaded.getPermission()).isEqualTo("kit.rt");
            assertThat(loaded.isReBuyable()).isTrue();
            assertThat(loaded.getCooldown()).isEqualTo(600);
            assertThat(loaded.getItems()).isEqualTo("testdata");
        }
    }

    // =========================================================================
    // The kit editor writes only the kit's items (UltiKits/UltiKits#43)
    // =========================================================================

    /**
     * Kit files are created by the operator; on an explicit edit the module writes only the edited part
     * (maintainer decision of 2026-10-04, "what code may write, by file type": the kit editor writes that
     * kit's items only, comments and other keys kept). The save goes through the framework's
     * {@code OperatorFiles} against the file as it was loaded, so a file edited on disk since then is never
     * written over. The results new in this fix are compared by name so these tests compile, and fail by
     * behaviour, without the fix.
     */
    @Nested
    @DisplayName("The kit editor writes only the kit's items (UltiKits#43)")
    class EditorSaveWritesOnlyItemsTests {

        private static final String HAND_WRITTEN = "# The VIP kit, written by hand / 手写的 VIP 礼包\n"
                + "displayName: \"&6VIP\" # shown in the kit browser\n"
                + "note: keep me\n"
                + "icon: NOT_A_MATERIAL\n"
                + "price: -5\n"
                + "levelRequired: abc\n"
                + "cooldown: -1\n"
                + "reBuyable: yse\n"
                + "description:\n"
                + "  - \"&7For supporters\"\n"
                + "playerCommands: []\n"
                + "consoleCommands: []\n"
                + "# Serialized items, set by /kits edit\n"
                + "items: \"old-items\"\n";

        private File writeKit(String fileName, String text) throws IOException {
            File folder = new File(tempDir, "kits");
            folder.mkdirs();
            File file = new File(folder, fileName);
            Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
            return file;
        }

        private String read(File file) throws IOException {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        }

        private KitServiceImpl spyServiceSaving(String serialized) {
            KitServiceImpl spyService = spy(createService());
            doReturn(serialized).when(spyService).serializeItems(any(ItemStack[].class));
            return spyService;
        }

        private KitService.SaveResult save(KitServiceImpl spyService, String kit) {
            return spyService.saveKitItems(kit, new ItemStack[]{mockItemStack(Material.STONE)});
        }

        /** Every line before the {@code items} line is byte-identical, and the file's {@code items} is {@code expected}. */
        private void assertOnlyItemsChanged(String before, String after, String expected) throws Exception {
            String prefix = before.substring(0, before.indexOf("\nitems:") + 1);
            assertThat(after).as("every byte before the items line").startsWith(prefix);
            YamlConfiguration onDisk = new YamlConfiguration();
            onDisk.loadFromString(after);
            assertThat(onDisk.getString("items")).isEqualTo(expected);
            assertThat(onDisk.getKeys(false)).as("no key added or removed").containsExactlyElementsOf(
                    keysOf(before));
        }

        private Set<String> keysOf(String text) throws Exception {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(text);
            return yaml.getKeys(false);
        }

        @Test
        @DisplayName("comments, an unknown key and every value the loader replaced stay byte for byte; only items change")
        void onlyTheItemsLineChanges() throws Exception {
            File file = writeKit("vip.yml", HAND_WRITTEN);
            KitServiceImpl spyService = spyServiceSaving("new-items");
            KitDefinition kit = spyService.getKit("vip");
            // Control: the loader did replace these in memory, so a whole-kit write would change them.
            assertThat(kit.getIcon()).isEqualTo("CHEST");
            assertThat(kit.getPrice()).isEqualTo(0.0);
            assertThat(kit.getLevelRequired()).isEqualTo(0);
            assertThat(kit.getCooldown()).isEqualTo(0L);
            assertThat(kit.isReBuyable()).isFalse();

            assertThat(save(spyService, "vip")).isEqualTo(KitService.SaveResult.SUCCESS);

            String after = read(file);
            assertOnlyItemsChanged(HAND_WRITTEN, after, "new-items");
            assertThat(after).endsWith("\n").doesNotContain("old-items");
            assertThat(spyService.getKit("vip").getItems()).isEqualTo("new-items");
        }

        /**
         * The shipped example kit holds {@code items} last, under its own comment, and real serialized items are
         * several base64 lines ending in a line break; the second save proves the editor keeps saving after the
         * first one changed the file.
         */
        @Test
        @DisplayName("the shipped example kit takes multi-line items twice in a row, every other line unchanged")
        void theExampleKitTakesMultiLineItemsTwice() throws Exception {
            KitServiceImpl spyService = spy(createService());
            File file = new File(tempDir, "kits/starter.yml");
            String shipped = read(file);
            assertThat(shipped).contains("\n# Serialized items").contains("\nitems: \"\"");
            String first = "rO0ABXcEAAAAAXNyABpvcmcuYnVra2l0LnV0aWwuaW8uV3JhcHBlcvJQR+zxEm8FAgABTAADbWFwdAAP\n"
                    + "TGphdmEvdXRpbC9NYXA7eHBzcgA1Y29tLmdvb2dsZS5jb21tb24uY29sbGVjdC5JbW11dGFibGVN\n";
            String second = "c2VyaWFsaXplZC1zZWNvbmQtc2F2ZQ==\n";
            doReturn(first).doReturn(second).when(spyService).serializeItems(any(ItemStack[].class));

            assertThat(save(spyService, "starter")).isEqualTo(KitService.SaveResult.SUCCESS);
            assertOnlyItemsChanged(shipped, read(file), first);

            assertThat(save(spyService, "starter")).isEqualTo(KitService.SaveResult.SUCCESS);
            assertOnlyItemsChanged(shipped, read(file), second);
            assertThat(spyService.getKit("starter").getItems()).isEqualTo(second);
        }

        @Test
        @DisplayName("a kit file edited on disk since it was loaded is not saved; after /kits reload the save keeps the edit")
        void aFileEditedOnDiskSinceItWasLoadedIsNotSaved() throws Exception {
            File file = writeKit("vip.yml", HAND_WRITTEN.replace("price: -5", "price: 100"));
            KitServiceImpl spyService = spyServiceSaving("new-items");
            String edited = read(file).replace("price: 100", "price: 250");
            Files.write(file.toPath(), edited.getBytes(StandardCharsets.UTF_8));

            KitService.SaveResult refused = save(spyService, "vip");

            assertThat(refused.name()).isEqualTo("FILE_CHANGED_ON_DISK");
            assertThat(read(file)).isEqualTo(edited);
            assertThat(spyService.getKit("vip").getItems()).isEqualTo("old-items");

            spyService.reload();
            assertThat(save(spyService, "vip")).isEqualTo(KitService.SaveResult.SUCCESS);
            assertOnlyItemsChanged(edited, read(file), "new-items");
            assertThat(read(file)).contains("price: 250");
        }

        @Test
        @DisplayName("a kit file using YAML anchors is not saved, the file is unchanged, and the server log names it")
        void anAnchoredFileIsRefused() throws Exception {
            String anchored = "lines: &lines\n  - \"&7line\"\ndescription: *lines\nicon: CHEST\nitems: \"old-items\"\n";
            File file = writeKit("anchored.yml", anchored);
            KitServiceImpl spyService = spyServiceSaving("new-items");
            assertThat(spyService.getKit("anchored").getDescription()).containsExactly("&7line");
            List<String> warnings = new ArrayList<>();
            java.util.logging.Handler handler = new java.util.logging.Handler() {
                @Override
                public void publish(java.util.logging.LogRecord record) {
                    if (record.getLevel().intValue() >= java.util.logging.Level.WARNING.intValue()) {
                        warnings.add(record.getMessage());
                    }
                }

                @Override
                public void flush() {
                    // nothing is buffered
                }

                @Override
                public void close() {
                    // nothing is held
                }
            };
            java.util.logging.Logger gate = java.util.logging.Logger.getLogger(
                    "com.ultikits.ultitools.config.document.OperatorFileWriter");
            gate.addHandler(handler);
            KitService.SaveResult result;
            try {
                result = save(spyService, "anchored");
            } finally {
                gate.removeHandler(handler);
            }

            assertThat(result.name()).isEqualTo("REFUSED");
            assertThat(read(file)).isEqualTo(anchored);
            assertThat(spyService.getKit("anchored").getItems()).isEqualTo("old-items");
            assertThat(warnings).anyMatch(line -> line.contains("anchored.yml")).noneMatch(line -> line.contains("old-items"));
        }

        /**
         * A file that is not UTF-8 still loads exactly as before (Bukkit's reader replaces what it cannot
         * decode), but the editor cannot write only its items without re-encoding the rest, so it refuses and
         * the console says what to do.
         */
        @Test
        @DisplayName("a kit file that is not UTF-8 still loads, is not saved, and the console says why")
        void aFileThatIsNotUtf8LoadsButIsNotSaved() throws Exception {
            File folder = new File(tempDir, "kits");
            folder.mkdirs();
            File file = new File(folder, "latin.yml");
            byte[] latin = "icon: CHEST\ndescription:\n  - \"Caf\u00e9\"\nitems: \"old-items\"\n"
                    .getBytes(StandardCharsets.ISO_8859_1);
            Files.write(file.toPath(), latin);
            KitServiceImpl spyService = spyServiceSaving("new-items");
            assertThat(spyService.getKit("latin")).isNotNull();
            assertThat(spyService.getKit("latin").getItems()).isEqualTo("old-items");

            KitService.SaveResult result = save(spyService, "latin");

            assertThat(result.name()).isEqualTo("REFUSED");
            assertThat(Files.readAllBytes(file.toPath())).isEqualTo(latin);
            assertThat(spyService.getKit("latin").getItems()).isEqualTo("old-items");
            ArgumentCaptor<String> warning = ArgumentCaptor.forClass(String.class);
            verify(mockLogger, atLeastOnce()).warn(warning.capture());
            assertThat(warning.getAllValues()).anyMatch(line -> line.contains("latin") && line.contains("UTF-8"));
        }

        @Test
        @DisplayName("an ordinary snapshot I/O failure refuses without telling the operator to re-encode the file")
        void readFailureDoesNotSuggestReencoding() throws Exception {
            assertLoadFailureDiagnostic(new IOException("read unavailable"),
                    "could not be read at load time", "UTF-8", "无法读取", "UTF-8");
        }

        @Test
        @DisplayName("a malformed UTF-8 diagnostic is retained from load even when the next read would succeed")
        void invalidUtf8DiagnosticIsRememberedFromLoad() throws Exception {
            assertLoadFailureDiagnostic(new java.nio.charset.MalformedInputException(1),
                    "not valid UTF-8", "Check file access", "不是有效的 UTF-8", "检查文件访问");
        }

        private void assertLoadFailureDiagnostic(IOException failure, String englishReason, String englishAbsent,
                                                 String chineseReason, String chineseAbsent) throws Exception {
            File file = writeKit("unread.yml", "icon: CHEST\nitems: old-items\n");
            String before = read(file);
            for (String language : Arrays.asList("en", "zh")) {
                catalogue.language(language);
                KitServiceImpl loaded;
                try (MockedStatic<com.ultikits.ultitools.config.OperatorFiles> reads = mockStatic(
                        com.ultikits.ultitools.config.OperatorFiles.class, CALLS_REAL_METHODS)) {
                    reads.when(() -> com.ultikits.ultitools.config.OperatorFiles.read(file)).thenThrow(failure);
                    loaded = createService();
                }
                // The actual file is valid/readable again, but the loaded kit must retain its original diagnostic.
                assertThat(loaded.getKit("unread").getItems()).isEqualTo("old-items");
                KitServiceImpl saving = spy(loaded);
                doReturn("new-items").when(saving).serializeItems(any(ItemStack[].class));
                clearInvocations(mockLogger);

                assertThat(save(saving, "unread")).isEqualTo(KitService.SaveResult.REFUSED);

                assertThat(read(file)).isEqualTo(before);
                assertThat(saving.getKit("unread").getItems()).isEqualTo("old-items");
                ArgumentCaptor<String> warning = ArgumentCaptor.forClass(String.class);
                verify(mockLogger).warn(warning.capture());
                assertThat(warning.getValue()).contains("unread", file.getParentFile().getAbsolutePath())
                        .contains("en".equals(language) ? englishReason : chineseReason)
                        .doesNotContain("en".equals(language) ? englishAbsent : chineseAbsent);
                saving.reload();
                assertThat(save(saving, "unread")).as("a successful reload clears the old refusal")
                        .isEqualTo(KitService.SaveResult.SUCCESS);
                Files.write(file.toPath(), before.getBytes(StandardCharsets.UTF_8));
            }
        }

        /**
         * An operator's edit that lands between the editor's write and the re-read after it must not be adopted as
         * "the file as loaded": the next save would then pass the fingerprint check and write over that edit. The
         * re-read is adopted only when it is this save's own result (local Codex run 2 on PR #42, P2).
         */
        @Test
        @DisplayName("an operator edit landing between the save and its re-read is not adopted: the next save is refused, the edit stays")
        void anEditBetweenTheWriteAndTheReReadIsNotAdopted() throws Exception {
            File file = writeKit("vip.yml", HAND_WRITTEN);
            KitServiceImpl spyService = spy(createService());
            doReturn("first-items").doReturn("second-items").when(spyService).serializeItems(any(ItemStack[].class));
            doAnswer(invocation -> {
                // The operator saves the file in the window after the gate's write.
                String now = read(file);
                Files.write(file.toPath(), now.replaceAll("(?m)^items: .*$", "items: hand-items")
                        .getBytes(StandardCharsets.UTF_8));
                return invocation.callRealMethod();
            }).doCallRealMethod().when(spyService).readSnapshot(any(File.class));

            assertThat(save(spyService, "vip")).isEqualTo(KitService.SaveResult.SUCCESS);
            String edited = read(file);
            assertThat(edited).as("control: the operator's edit landed").contains("items: hand-items");

            KitService.SaveResult second = save(spyService, "vip");

            assertThat(second.name()).isEqualTo("FILE_CHANGED_ON_DISK");
            assertThat(read(file)).as("the operator's edit stays").isEqualTo(edited);
        }

        /** As above, for an edit of another key: the in-memory kit does not hold it, so the next save asks for a reload. */
        @Test
        @DisplayName("an edit of another key landing between the save and its re-read is not adopted either")
        void anEditOfAnotherKeyBetweenTheWriteAndTheReReadIsNotAdopted() throws Exception {
            File file = writeKit("vip.yml", HAND_WRITTEN);
            KitServiceImpl spyService = spy(createService());
            doReturn("first-items").doReturn("second-items").when(spyService).serializeItems(any(ItemStack[].class));
            doAnswer(invocation -> {
                Files.write(file.toPath(), read(file).replace("note: keep me", "note: changed in the window")
                        .getBytes(StandardCharsets.UTF_8));
                return invocation.callRealMethod();
            }).doCallRealMethod().when(spyService).readSnapshot(any(File.class));

            assertThat(save(spyService, "vip")).isEqualTo(KitService.SaveResult.SUCCESS);
            String edited = read(file);

            assertThat(save(spyService, "vip").name()).isEqualTo("FILE_CHANGED_ON_DISK");
            assertThat(read(file)).isEqualTo(edited);
            // Control: after a reload the save goes through and keeps the edit.
            spyService.reload();
            assertThat(save(spyService, "vip")).isEqualTo(KitService.SaveResult.SUCCESS);
            assertThat(read(file)).contains("note: changed in the window");
        }

        /** A kit created with /kits create can be edited at once, without a reload, and its new file has every key. */
        @Test
        @DisplayName("a kit just created by /kits create has every key in its file and can be edited at once")
        void aKitJustCreatedCanBeEditedAtOnce() throws Exception {
            new File(tempDir, "kits").mkdirs();
            KitServiceImpl spyService = spy(createService());
            doReturn("created-items").doReturn("edited-items").when(spyService).serializeItems(any(ItemStack[].class));
            Player player = createMockPlayer();
            ItemStack stone = mockItemStack(Material.STONE);
            when(player.getInventory().getStorageContents()).thenReturn(new ItemStack[]{stone});

            assertThat(spyService.createKit(player, "fresh")).isEqualTo(KitService.CreateResult.SUCCESS);
            File file = new File(tempDir, "kits/fresh.yml");
            String created = read(file);
            assertThat(keysOf(created)).containsExactlyInAnyOrder("displayName", "description", "icon", "price",
                    "levelRequired", "permission", "reBuyable", "cooldown", "playerCommands", "consoleCommands", "items");

            assertThat(save(spyService, "fresh")).isEqualTo(KitService.SaveResult.SUCCESS);

            YamlConfiguration onDisk = new YamlConfiguration();
            onDisk.loadFromString(read(file));
            assertThat(onDisk.getString("items")).isEqualTo("edited-items");
            assertThat(keysOf(read(file))).containsExactlyElementsOf(keysOf(created));
        }
    }

    @Nested
    @DisplayName("Crash-safe operator kit files")
    class CrashSafeKitFileTests {

        @org.junit.jupiter.params.ParameterizedTest
        @org.junit.jupiter.params.provider.EnumSource(OperatorFiles.WriteResult.class)
        @DisplayName("an exposed ACL view selects the legacy editor writer without changing result mapping")
        void unsupportedEditKeepsLegacyResultMapping(OperatorFiles.WriteResult outcome) throws Exception {
            catalogue.language("en");
            File file = createSimpleKitFile("editable");
            KitServiceImpl saving = spy(createService());
            KitDefinition kit = saving.getKit("editable");
            OperatorFiles.Snapshot snapshot = kit.getLoadedFrom();
            Map<List<String>, Object> edit = Collections.singletonMap(Collections.singletonList("items"), "new-items");
            doReturn("new-items").when(saving).serializeItems(any(ItemStack[].class));
            boolean accepted = outcome == OperatorFiles.WriteResult.WRITTEN || outcome == OperatorFiles.WriteResult.UNCHANGED;
            KitService.SaveResult expected = accepted ? KitService.SaveResult.SUCCESS
                    : outcome == OperatorFiles.WriteResult.FILE_CHANGED
                    ? KitService.SaveResult.FILE_CHANGED_ON_DISK : KitService.SaveResult.REFUSED;
            clearInvocations(mockLogger);

            try (MockedStatic<Files> attributes = mockStatic(Files.class, CALLS_REAL_METHODS);
                 MockedStatic<CrashSafeYamlFiles> strict = mockStatic(CrashSafeYamlFiles.class);
                 // Answers write() without running it: stubbing through CALLS_REAL_METHODS would call the real writer.
                 MockedStatic<OperatorFiles> legacy = mockStatic(OperatorFiles.class, call ->
                         call.getMethod().getName().equals("write") ? outcome : call.callRealMethod())) {
                attributes.when(() -> Files.getFileAttributeView(file.getParentFile().toPath().toRealPath(),
                        java.nio.file.attribute.AclFileAttributeView.class, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                        .thenReturn(mock(java.nio.file.attribute.AclFileAttributeView.class));
                strict.when(() -> CrashSafeYamlFiles.write(snapshot, edit)).thenReturn(OperatorFiles.WriteResult.REFUSED);

                assertThat(saving.saveKitItems("editable", new ItemStack[]{mockItemStack(Material.STONE)})).isEqualTo(expected);

                legacy.verify(() -> OperatorFiles.write(snapshot, edit));
                strict.verifyNoInteractions();
            }
            assertThat(kit.getItems()).isEqualTo(accepted ? "new-items" : "someBase64Data");
            if (accepted) {
                ArgumentCaptor<String> warning = ArgumentCaptor.forClass(String.class);
                verify(mockLogger).warn(warning.capture());
                assertThat(warning.getValue()).contains(file.getAbsolutePath(), "without crash-safe protection", "ACL");
            } else {
                verify(mockLogger, never()).warn(anyString());
            }
        }

        @org.junit.jupiter.params.ParameterizedTest
        @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
        @DisplayName("unsupported ACL or non-POSIX creation uses exclusive claim then YAML save with one warning")
        void unsupportedCreateUsesLegacyWriter(boolean acl) throws Exception {
            catalogue.language("en");
            new File(tempDir, "kits").mkdirs();
            KitServiceImpl creating = spy(createService());
            doReturn("created-items").when(creating).serializeItems(any(ItemStack[].class));
            Player player = createMockPlayer();
            ItemStack stone = mockItemStack(Material.STONE);
            when(player.getInventory().getStorageContents()).thenReturn(new ItemStack[]{stone});
            File file = new File(tempDir, "kits/ordinary.yml");
            java.nio.file.Path parent = file.getParentFile().toPath().toRealPath();
            clearInvocations(mockLogger);

            try (MockedStatic<Files> attributes = mockStatic(Files.class, CALLS_REAL_METHODS);
                 MockedStatic<CrashSafeYamlFiles> strict = mockStatic(CrashSafeYamlFiles.class)) {
                if (acl) {
                    attributes.when(() -> Files.getFileAttributeView(parent,
                            java.nio.file.attribute.AclFileAttributeView.class, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                            .thenReturn(mock(java.nio.file.attribute.AclFileAttributeView.class));
                } else {
                    attributes.when(() -> Files.getFileAttributeView(parent,
                            java.nio.file.attribute.PosixFileAttributeView.class, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                            .thenReturn(null);
                }
                strict.when(() -> CrashSafeYamlFiles.create(eq(file), anyMap())).thenReturn(OperatorFiles.WriteResult.REFUSED);

                assertThat(creating.createKit(player, "ordinary")).isEqualTo(KitService.CreateResult.SUCCESS);

                attributes.verify(() -> Files.createFile(file.toPath()));
                strict.verifyNoInteractions();
            }
            YamlConfiguration written = YamlConfiguration.loadConfiguration(file);
            assertThat(written.getString("items")).isEqualTo("created-items");
            assertThat(written.getKeys(false)).containsExactlyInAnyOrder("displayName", "description", "icon", "price",
                    "levelRequired", "permission", "reBuyable", "cooldown", "playerCommands", "consoleCommands", "items");
            assertThat(creating.getKit("ordinary").getLoadedFrom().getText())
                    .isEqualTo(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            ArgumentCaptor<String> warning = ArgumentCaptor.forClass(String.class);
            verify(mockLogger).warn(warning.capture());
            assertThat(warning.getValue()).contains(file.getAbsolutePath(), "without crash-safe protection", acl ? "ACL" : "POSIX");
        }

        @org.junit.jupiter.params.ParameterizedTest
        @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
        @DisplayName("unsupported attributes on the target select the real legacy writer, retaining unrelated bytes")
        void targetAclUsesLegacyItemsOnlyWriter(boolean acl) throws Exception {
            catalogue.language("en");
            File file = createSimpleKitFile("editable");
            String before = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            KitServiceImpl saving = spy(createService());
            doReturn("new-items").when(saving).serializeItems(any(ItemStack[].class));
            clearInvocations(mockLogger);
            try (MockedStatic<Files> attributes = mockStatic(Files.class, CALLS_REAL_METHODS);
                 MockedStatic<CrashSafeYamlFiles> strict = mockStatic(CrashSafeYamlFiles.class)) {
                if (acl) {
                    attributes.when(() -> Files.getFileAttributeView(file.toPath(),
                            java.nio.file.attribute.AclFileAttributeView.class, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                            .thenReturn(mock(java.nio.file.attribute.AclFileAttributeView.class));
                } else {
                    attributes.when(() -> Files.getFileAttributeView(file.toPath(),
                            java.nio.file.attribute.PosixFileAttributeView.class, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                            .thenReturn(null);
                }
                strict.when(() -> CrashSafeYamlFiles.write(any(), anyMap())).thenReturn(OperatorFiles.WriteResult.REFUSED);

                assertThat(saving.saveKitItems("editable", new ItemStack[]{mockItemStack(Material.STONE)}))
                        .isEqualTo(KitService.SaveResult.SUCCESS);

                strict.verifyNoInteractions();
            }
            String after = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            assertThat(after).isEqualTo(before.replace("items: \"someBase64Data\"", "items: \"new-items\""));
            assertThat(saving.getKit("editable").getItems()).isEqualTo("new-items");
            verify(mockLogger).warn(contains("without crash-safe protection"));
        }

        @org.junit.jupiter.params.ParameterizedTest
        @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
        @DisplayName("save and create diagnostics include the exception class as well as its reason")
        void ioFailureLogsExceptionClassAndReason(boolean creating) throws Exception {
            catalogue.language("en");
            File file = createSimpleKitFile("editable");
            KitServiceImpl saving = spy(createService());
            doReturn("new-items").when(saving).serializeItems(any(ItemStack[].class));
            clearInvocations(mockLogger);
            try (MockedStatic<CrashSafeYamlFiles> strict = mockStatic(CrashSafeYamlFiles.class);
                 MockedStatic<OperatorFiles> legacy = mockStatic(OperatorFiles.class, CALLS_REAL_METHODS)) {
                IOException failure = new java.nio.file.AccessDeniedException("stage", null, "foreign owner");
                if (creating) {
                    strict.when(() -> CrashSafeYamlFiles.create(any(), anyMap())).thenThrow(failure);
                    assertThat(saving.createKitFile("newkit", createTestKit("newkit"))).isFalse();
                    assertThat(new File(tempDir, "kits/newkit.yml")).doesNotExist();
                } else {
                    strict.when(() -> CrashSafeYamlFiles.write(any(), anyMap())).thenThrow(failure);
                    assertThat(saving.saveKitItems("editable", new ItemStack[]{mockItemStack(Material.STONE)}))
                            .isEqualTo(KitService.SaveResult.FAILED);
                    assertThat(saving.getKit("editable").getItems()).isEqualTo("someBase64Data");
                }
                legacy.verify(() -> OperatorFiles.write(any(), anyMap()), never());
            }
            ArgumentCaptor<String> error = ArgumentCaptor.forClass(String.class);
            verify(mockLogger).error(error.capture());
            assertThat(error.getValue()).contains("AccessDeniedException", "foreign owner");
            verify(mockLogger, never()).warn(anyString());
        }

        @org.junit.jupiter.params.ParameterizedTest
        @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
        @DisplayName("an unreadable attribute view is an I/O failure, not permission to use the legacy writer")
        void attributeReadFailureNeverFallsBack(boolean creating) throws Exception {
            catalogue.language("en");
            File file = createSimpleKitFile("editable");
            java.nio.file.Path parent = file.getParentFile().toPath().toRealPath();
            KitServiceImpl saving = spy(createService());
            doReturn("new-items").when(saving).serializeItems(any(ItemStack[].class));
            java.nio.file.attribute.PosixFileAttributeView view = mock(java.nio.file.attribute.PosixFileAttributeView.class);
            when(view.readAttributes()).thenThrow(new java.nio.file.AccessDeniedException("attribute lookup"));
            clearInvocations(mockLogger);
            try (MockedStatic<Files> attributes = mockStatic(Files.class, CALLS_REAL_METHODS);
                 MockedStatic<CrashSafeYamlFiles> strict = mockStatic(CrashSafeYamlFiles.class);
                 MockedStatic<OperatorFiles> legacy = mockStatic(OperatorFiles.class, CALLS_REAL_METHODS)) {
                attributes.when(() -> Files.getFileAttributeView(parent,
                        java.nio.file.attribute.PosixFileAttributeView.class, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                        .thenReturn(view);
                if (creating) {
                    assertThat(saving.createKitFile("newkit", createTestKit("newkit"))).isFalse();
                    assertThat(new File(tempDir, "kits/newkit.yml")).doesNotExist();
                } else {
                    assertThat(saving.saveKitItems("editable", new ItemStack[]{mockItemStack(Material.STONE)}))
                            .isEqualTo(KitService.SaveResult.FAILED);
                    assertThat(saving.getKit("editable").getItems()).isEqualTo("someBase64Data");
                }
                strict.verifyNoInteractions();
                legacy.verify(() -> OperatorFiles.write(any(), anyMap()), never());
            }
            verify(mockLogger).error(contains("AccessDeniedException: attribute lookup"));
            verify(mockLogger, never()).warn(anyString());
        }

        @org.junit.jupiter.params.ParameterizedTest
        @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
        @DisplayName("read-only targets stay refused even when an unsupported ACL view is present")
        void readOnlyTargetNeverFallsBack(boolean noWriteBits) throws Exception {
            File file = createSimpleKitFile("editable");
            java.nio.file.Path parent = file.getParentFile().toPath().toRealPath();
            KitServiceImpl saving = spy(createService());
            doReturn("new-items").when(saving).serializeItems(any(ItemStack[].class));
            java.nio.file.attribute.PosixFileAttributeView view = mock(java.nio.file.attribute.PosixFileAttributeView.class);
            java.nio.file.attribute.PosixFileAttributes mode = mock(java.nio.file.attribute.PosixFileAttributes.class);
            when(view.readAttributes()).thenReturn(mode);
            when(mode.permissions()).thenReturn(Collections.emptySet());
            try (MockedStatic<Files> attributes = mockStatic(Files.class, CALLS_REAL_METHODS);
                 MockedStatic<CrashSafeYamlFiles> strict = mockStatic(CrashSafeYamlFiles.class);
                 MockedStatic<OperatorFiles> legacy = mockStatic(OperatorFiles.class, CALLS_REAL_METHODS)) {
                attributes.when(() -> Files.isWritable(file.toPath())).thenReturn(noWriteBits);
                attributes.when(() -> Files.getFileAttributeView(file.toPath(),
                        java.nio.file.attribute.PosixFileAttributeView.class, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                        .thenReturn(view);
                attributes.when(() -> Files.getFileAttributeView(parent,
                        java.nio.file.attribute.AclFileAttributeView.class, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                        .thenReturn(mock(java.nio.file.attribute.AclFileAttributeView.class));
                strict.when(() -> CrashSafeYamlFiles.write(any(), anyMap())).thenReturn(OperatorFiles.WriteResult.REFUSED);

                assertThat(saving.saveKitItems("editable", new ItemStack[]{mockItemStack(Material.STONE)}))
                        .isEqualTo(KitService.SaveResult.REFUSED);

                strict.verify(() -> CrashSafeYamlFiles.write(any(), anyMap()));
                legacy.verify(() -> OperatorFiles.write(any(), anyMap()), never());
            }
            assertThat(saving.getKit("editable").getItems()).isEqualTo("someBase64Data");
        }

        @Test
        @DisplayName("a legacy create never overwrites or deletes an entry appearing at the exclusive claim")
        void legacyCreateClaimCollisionPreservesForeignFile() throws Exception {
            new File(tempDir, "kits").mkdirs();
            KitServiceImpl creating = spy(createService());
            doReturn("new-items").when(creating).serializeItems(any(ItemStack[].class));
            Player player = createMockPlayer();
            ItemStack stone = mockItemStack(Material.STONE);
            when(player.getInventory().getStorageContents()).thenReturn(new ItemStack[]{stone});
            File file = new File(tempDir, "kits/raced.yml");
            java.nio.file.Path parent = file.getParentFile().toPath().toRealPath();
            byte[] foreign = "icon: CHEST\nitems: foreign-items\n".getBytes(StandardCharsets.UTF_8);
            clearInvocations(mockLogger);
            try (MockedStatic<Files> attributes = mockStatic(Files.class, CALLS_REAL_METHODS);
                 MockedStatic<CrashSafeYamlFiles> strict = mockStatic(CrashSafeYamlFiles.class)) {
                attributes.when(() -> Files.getFileAttributeView(parent,
                        java.nio.file.attribute.AclFileAttributeView.class, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                        .thenReturn(mock(java.nio.file.attribute.AclFileAttributeView.class));
                doAnswer(call -> {
                    Files.write(file.toPath(), foreign);
                    throw new java.nio.file.FileAlreadyExistsException(file.toString());
                }).when(creating).claimNewFile(file.toPath());

                assertThat(creating.createKit(player, "raced")).isEqualTo(KitService.CreateResult.FILE_EXISTS);

                attributes.verify(() -> Files.deleteIfExists(file.toPath()), never());
                strict.verifyNoInteractions();
            }
            assertThat(Files.readAllBytes(file.toPath())).isEqualTo(foreign);
            assertThat(creating.getKit("raced")).isNull();
            verify(mockLogger, never()).warn(anyString());
        }

        @Test
        @DisplayName("a failed legacy YAML save removes its claimed file and a retry succeeds")
        void legacyCreateFailureAllowsRetry() throws Exception {
            catalogue.language("en");
            new File(tempDir, "kits").mkdirs();
            KitServiceImpl creating = spy(createService());
            doReturn("new-items").when(creating).serializeItems(any(ItemStack[].class));
            Player player = createMockPlayer();
            ItemStack stone = mockItemStack(Material.STONE);
            when(player.getInventory().getStorageContents()).thenReturn(new ItemStack[]{stone});
            File file = new File(tempDir, "kits/retry.yml");
            java.nio.file.Path parent = file.getParentFile().toPath().toRealPath();
            clearInvocations(mockLogger);
            try (MockedStatic<Files> attributes = mockStatic(Files.class, CALLS_REAL_METHODS)) {
                attributes.when(() -> Files.getFileAttributeView(parent,
                        java.nio.file.attribute.AclFileAttributeView.class, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                        .thenReturn(mock(java.nio.file.attribute.AclFileAttributeView.class));
                try (MockedConstruction<YamlConfiguration> yaml = mockConstruction(YamlConfiguration.class,
                        (mock, context) -> doThrow(new IOException("legacy save failed")).when(mock).save(any(File.class)))) {
                    assertThat(creating.createKit(player, "retry")).isEqualTo(KitService.CreateResult.ERROR);
                    assertThat(file).doesNotExist();
                    assertThat(creating.getKit("retry")).isNull();
                }
                assertThat(creating.createKit(player, "retry")).isEqualTo(KitService.CreateResult.SUCCESS);
            }
            assertThat(creating.getKit("retry").getLoadedFrom()).isNotNull();
            verify(mockLogger).error(contains("IOException: legacy save failed"));
            verify(mockLogger).warn(contains("without crash-safe protection"));
        }

        @org.junit.jupiter.params.ParameterizedTest
        @org.junit.jupiter.params.provider.EnumSource(OperatorFiles.WriteResult.class)
        @DisplayName("every crash-safe edit result keeps the existing service result and live-item mapping")
        void editMapsEveryWriterResult(OperatorFiles.WriteResult outcome) throws Exception {
            File file = createSimpleKitFile("editable");
            byte[] before = Files.readAllBytes(file.toPath());
            KitServiceImpl saving = spy(createService());
            KitDefinition kit = saving.getKit("editable");
            String oldItems = kit.getItems();
            OperatorFiles.Snapshot snapshot = kit.getLoadedFrom();
            Map<List<String>, Object> edit = Collections.singletonMap(Collections.singletonList("items"), "new-items");
            doReturn("new-items").when(saving).serializeItems(any(ItemStack[].class));
            boolean accepted = outcome == OperatorFiles.WriteResult.WRITTEN || outcome == OperatorFiles.WriteResult.UNCHANGED;
            KitService.SaveResult expected = accepted ? KitService.SaveResult.SUCCESS
                    : outcome == OperatorFiles.WriteResult.FILE_CHANGED
                    ? KitService.SaveResult.FILE_CHANGED_ON_DISK : KitService.SaveResult.REFUSED;

            try (MockedStatic<CrashSafeYamlFiles> writer = mockStatic(CrashSafeYamlFiles.class);
                 MockedStatic<OperatorFiles> legacy = mockStatic(OperatorFiles.class, CALLS_REAL_METHODS)) {
                writer.when(() -> CrashSafeYamlFiles.write(snapshot, edit)).thenReturn(outcome);

                assertThat(saving.saveKitItems("editable", new ItemStack[]{mockItemStack(Material.STONE)})).isEqualTo(expected);

                writer.verify(() -> CrashSafeYamlFiles.write(snapshot, edit));
                legacy.verify(() -> OperatorFiles.write(any(), anyMap()), never());
            }
            assertThat(kit.getItems()).isEqualTo(accepted ? "new-items" : oldItems);
            assertThat(Files.readAllBytes(file.toPath())).as("the test writer publishes no bytes").isEqualTo(before);
        }

        @Test
        @DisplayName("unsupported atomic edit publication fails without a legacy in-place fallback")
        void failedPublicationKeepsFileAndLiveItems() throws Exception {
            File file = createSimpleKitFile("editable");
            byte[] before = Files.readAllBytes(file.toPath());
            KitServiceImpl saving = spy(createService());
            KitDefinition kit = saving.getKit("editable");
            OperatorFiles.Snapshot snapshot = kit.getLoadedFrom();
            doReturn("new-items").when(saving).serializeItems(any(ItemStack[].class));
            try (MockedStatic<CrashSafeYamlFiles> writer = mockStatic(CrashSafeYamlFiles.class);
                 MockedStatic<OperatorFiles> legacy = mockStatic(OperatorFiles.class, CALLS_REAL_METHODS)) {
                writer.when(() -> CrashSafeYamlFiles.write(eq(snapshot), anyMap()))
                        .thenThrow(new java.nio.file.AtomicMoveNotSupportedException("stage", "target", "test refusal"));

                assertThat(saving.saveKitItems("editable", new ItemStack[]{mockItemStack(Material.STONE)}))
                        .isEqualTo(KitService.SaveResult.FAILED);

                legacy.verify(() -> OperatorFiles.write(any(), anyMap()), never());
            }
            assertThat(Files.readAllBytes(file.toPath())).isEqualTo(before);
            assertThat(kit.getItems()).isEqualTo("someBase64Data");
            assertThat(kit.getLoadedFrom()).isSameAs(snapshot);
            verify(mockLogger).error(contains("test refusal"));
        }

        @Test
        @DisplayName("a real new kit is a complete root map at mode 0600 with an editable snapshot")
        void createPublishesCompletePrivateFile() throws Exception {
            Assumptions.assumeTrue(java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
            new File(tempDir, "kits").mkdirs();
            service = createService();
            KitDefinition kit = createTestKit("private");
            kit.setItems("complete-items");

            assertThat(service.createKitFile("private", kit)).isTrue();

            File file = new File(tempDir, "kits/private.yml");
            assertThat(Files.getPosixFilePermissions(file.toPath()))
                    .isEqualTo(java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
            YamlConfiguration written = YamlConfiguration.loadConfiguration(file);
            assertThat(written.getString("items")).isEqualTo("complete-items");
            assertThat(written.getString("displayName")).isEqualTo(kit.getDisplayName());
            assertThat(written.getKeys(false)).containsExactlyInAnyOrder("displayName", "description", "icon", "price",
                    "levelRequired", "permission", "reBuyable", "cooldown", "playerCommands", "consoleCommands", "items");
            assertThat(kit.getLoadedFrom().getText()).isEqualTo(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            assertThat(file.getParentFile().list()).containsExactly("private.yml");
        }

        @org.junit.jupiter.params.ParameterizedTest
        @org.junit.jupiter.params.provider.EnumSource(value = OperatorFiles.WriteResult.class, names = {"FILE_CHANGED", "REFUSED"})
        @DisplayName("an unsuccessful crash-safe create returns false without claiming or adopting a file")
        void createRefusalsKeepNoFileOrSnapshot(OperatorFiles.WriteResult outcome) throws Exception {
            new File(tempDir, "kits").mkdirs();
            service = createService();
            KitDefinition kit = createTestKit("refused");
            File file = new File(tempDir, "kits/refused.yml");
            try (MockedStatic<CrashSafeYamlFiles> writer = mockStatic(CrashSafeYamlFiles.class)) {
                writer.when(() -> CrashSafeYamlFiles.create(eq(file), anyMap())).thenAnswer(call -> {
                    assertThat(file).as("no empty final file is claimed before publication").doesNotExist();
                    Map<String, Object> values = call.getArgument(1);
                    assertThat(values).containsEntry("items", kit.getItems()).containsEntry("icon", kit.getIcon());
                    return outcome;
                });

                assertThat(service.createKitFile("refused", kit)).isFalse();

                writer.verify(() -> CrashSafeYamlFiles.create(eq(file), anyMap()));
            }
            assertThat(file).doesNotExist();
            assertThat(kit.getLoadedFrom()).isNull();
        }

        @Test
        @DisplayName("a successful edit replaces the inode, preserves ordinary permissions, and leaves hard-link aliases unchanged")
        void editUsesReplacementSemantics() throws Exception {
            Assumptions.assumeTrue(java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
            File file = createSimpleKitFile("editable");
            java.nio.file.Path alias = tempDir.toPath().resolve("alias.yml");
            Files.createLink(alias, file.toPath());
            byte[] before = Files.readAllBytes(file.toPath());
            Set<java.nio.file.attribute.PosixFilePermission> mode = java.nio.file.attribute.PosixFilePermissions.fromString("rw-r-----");
            Files.setPosixFilePermissions(file.toPath(), mode);
            KitServiceImpl saving = spy(createService());
            doReturn("new-items").when(saving).serializeItems(any(ItemStack[].class));

            assertThat(saving.saveKitItems("editable", new ItemStack[]{mockItemStack(Material.STONE)}))
                    .isEqualTo(KitService.SaveResult.SUCCESS);

            assertThat(Files.isSameFile(file.toPath(), alias)).isFalse();
            assertThat(Files.readAllBytes(alias)).isEqualTo(before);
            assertThat(Files.getPosixFilePermissions(file.toPath())).isEqualTo(mode);
            assertThat(YamlConfiguration.loadConfiguration(file).getString("items")).isEqualTo("new-items");
        }
    }

    // =========================================================================
    // Kit names that would become a path outside the kits folder
    // =========================================================================

    /**
     * A kit name becomes the file {@code kits/<name>.yml}, so a name holding a path separator or
     * {@code ..} would make {@code /kits create} write outside the kits folder. Such a name is refused
     * before any file is written.
     */
    @Nested
    @DisplayName("Kit names with a path")
    class KitNamePathTests {

        private Player playerWithOneItem() {
            Player player = createMockPlayer();
            ItemStack stone = mockItemStack(Material.STONE);
            PlayerInventory inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[]{stone});
            return player;
        }

        private List<java.nio.file.Path> filesUnder(java.nio.file.Path root) throws IOException {
            try (java.util.stream.Stream<java.nio.file.Path> paths = java.nio.file.Files.walk(root)) {
                return paths.filter(java.nio.file.Files::isRegularFile).collect(java.util.stream.Collectors.toList());
            }
        }

        @Test
        @DisplayName("/kits create refuses a name with a path separator or .., writing nothing anywhere")
        void createRefusesNamesWithAPath() throws Exception {
            java.nio.file.Path outside = tempDir.toPath().resolve("outside");
            java.nio.file.Files.createDirectories(outside);
            new File(tempDir, "kits").mkdirs();
            KitServiceImpl spyService = spy(createService());
            doReturn("items").when(spyService).serializeItems(any(ItemStack[].class));
            Player player = playerWithOneItem();
            List<java.nio.file.Path> before = filesUnder(tempDir.toPath());

            for (String name : new String[] {"../escape", "../outside/x", "a/b", "a\\b", "..", "x/../../y"}) {
                assertThat(spyService.createKit(player, name)).as(name).isEqualTo(KitService.CreateResult.NAME_HAS_PATH);
            }

            assertThat(filesUnder(tempDir.toPath())).isEqualTo(before);
            assertThat(tempDir.toPath().getParent().resolve("y.yml")).doesNotExist();
            verify(spyService, never()).createKitFile(anyString(), any(KitDefinition.class));
        }

        /**
         * The rule a sender is told is "no /, \\ or .." and it holds literally: {@code a..b} is refused too,
         * while a single dot is an ordinary character.
         */
        @Test
        @DisplayName("a name holding .. anywhere is refused, a single dot is accepted")
        void dotDotAnywhereIsRefused() throws Exception {
            new File(tempDir, "kits").mkdirs();
            KitServiceImpl spyService = spy(createService());
            doReturn("items").when(spyService).serializeItems(any(ItemStack[].class));

            assertThat(spyService.createKit(playerWithOneItem(), "a..b")).isEqualTo(KitService.CreateResult.NAME_HAS_PATH);
            assertThat(spyService.createKit(playerWithOneItem(), "a.b")).isEqualTo(KitService.CreateResult.SUCCESS);

            assertThat(new File(tempDir, "kits").list()).containsExactly("a.b.yml");
        }

        /**
         * A name the platform cannot turn into a path at all (a NUL here; {@code *} or {@code ?} on
         * Windows) is a failed create, not an exception escaping the command.
         */
        @Test
        @DisplayName("a name the platform cannot make a path of fails the create without an exception")
        void nameThatIsNoPathFailsCleanly() throws Exception {
            new File(tempDir, "kits").mkdirs();
            KitServiceImpl spyService = spy(createService());
            doReturn("items").when(spyService).serializeItems(any(ItemStack[].class));

            assertThat(spyService.createKit(playerWithOneItem(), "a\u0000b")).isEqualTo(KitService.CreateResult.ERROR);

            assertThat(new File(tempDir, "kits").list()).isEmpty();
        }

        /**
         * The file writer is where a kit name becomes a path, so it refuses a name that resolves outside
         * the kits folder whatever called it.
         */
        @Test
        @DisplayName("the kit file writer refuses a name that resolves outside the kits folder")
        void fileWriterRefusesAPathOutsideTheKitsFolder() throws Exception {
            new File(tempDir, "kits").mkdirs();
            service = createService();
            KitDefinition kit = createTestKit("../escape");

            assertThat(service.createKitFile("../escape", kit)).isFalse();

            assertThat(tempDir.toPath().resolve("escape.yml")).doesNotExist();
            assertThat(new File(tempDir, "kits").list()).isEmpty();
        }
    }

    // =========================================================================
    // /kits create over an existing file
    // =========================================================================

    /**
     * {@code /kits create} only ever creates a kit file. A file that already loads as the name - one
     * placed by hand without a reload, an unreadable one, a case variant such as {@code VIP.yml} for
     * {@code vip}, or one that appears while the command runs - is refused, named, and left untouched.
     */
    @Nested
    @DisplayName("/kits create over an existing file")
    class CreateOverExistingFileTests {

        private Player playerWithOneItem() {
            Player player = createMockPlayer();
            ItemStack stone = mockItemStack(Material.STONE);
            PlayerInventory inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[]{stone});
            return player;
        }

        private byte[] write(String fileName, String content) throws IOException {
            File folder = new File(tempDir, "kits");
            folder.mkdirs();
            byte[] bytes = content.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            java.nio.file.Files.write(new File(folder, fileName).toPath(), bytes);
            return bytes;
        }

        @Test
        @DisplayName("a hand-placed file not yet reloaded is not overwritten, and is named")
        void unloadedFileIsNotOverwritten() throws Exception {
            new File(tempDir, "kits").mkdirs();
            KitServiceImpl spyService = spy(createService());
            doReturn("admin-items").when(spyService).serializeItems(any(ItemStack[].class));
            byte[] operator = write("fresh.yml", "icon: CHEST\nitems: \"operator-items\"\n");

            assertThat(spyService.createKit(playerWithOneItem(), "fresh")).isEqualTo(KitService.CreateResult.FILE_EXISTS);

            assertThat(java.nio.file.Files.readAllBytes(new File(tempDir, "kits/fresh.yml").toPath())).isEqualTo(operator);
            assertThat(spyService.kitFileNames("fresh")).containsExactly("fresh.yml");
            assertThat(spyService.getKit("fresh")).isNull();
        }

        @Test
        @DisplayName("an unreadable case-variant file (VIP.yml for vip) is not overwritten")
        void unreadableCaseVariantIsNotOverwritten() throws Exception {
            byte[] broken = write("VIP.yml", "icon: [unclosed");
            KitServiceImpl spyService = spy(createService());
            doReturn("admin-items").when(spyService).serializeItems(any(ItemStack[].class));

            assertThat(spyService.createKit(playerWithOneItem(), "vip")).isEqualTo(KitService.CreateResult.FILE_EXISTS);

            assertThat(java.nio.file.Files.readAllBytes(new File(tempDir, "kits/VIP.yml").toPath())).isEqualTo(broken);
            assertThat(new File(tempDir, "kits").list()).containsExactly("VIP.yml");
            assertThat(spyService.kitFileNames("vip")).containsExactly("VIP.yml");
        }

        @Test
        @DisplayName("a file that appears while the kit is being created is not overwritten")
        void fileAppearingMeanwhileIsNotOverwritten() throws Exception {
            new File(tempDir, "kits").mkdirs();
            java.nio.file.Path appeared = tempDir.toPath().resolve("kits").resolve("race.yml");
            byte[] operator = "icon: CHEST\nitems: \"operator-items\"\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            KitServiceImpl racing = new KitServiceImpl(plugin, config, clock, messages, catalogue, ownedScheduler) {
                @Override
                public String serializeItems(ItemStack[] items) {
                    try {
                        java.nio.file.Files.write(appeared, operator);
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                    return "admin-items";
                }
            };

            assertThat(racing.createKit(playerWithOneItem(), "race")).isEqualTo(KitService.CreateResult.FILE_EXISTS);

            assertThat(java.nio.file.Files.readAllBytes(appeared)).isEqualTo(operator);
        }

        /**
         * The file is created exclusively, so one that appears after the writer's own scan - the last
         * moment a listing can see it - is not overwritten either.
         */
        @Test
        @DisplayName("a file that appears after the writer's own scan is not overwritten")
        void fileAppearingAfterTheLastScanIsNotOverwritten() throws Exception {
            new File(tempDir, "kits").mkdirs();
            java.nio.file.Path appeared = tempDir.toPath().resolve("kits").resolve("late.yml");
            byte[] operator = "icon: CHEST\nitems: \"operator-items\"\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            int[] listings = {0};
            KitServiceImpl racing = spy(new KitServiceImpl(plugin, config, clock, messages, catalogue, ownedScheduler) {
                @Override
                File[] listKitFiles(File folder) {
                    File[] listed = super.listKitFiles(folder);
                    // The create lists the folder three times: two checks, then the writer's own scan.
                    if (++listings[0] == 3) {
                        try {
                            java.nio.file.Files.write(appeared, operator);
                        } catch (IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                    }
                    return listed;
                }
            });
            listings[0] = 0;
            doReturn("admin-items").when(racing).serializeItems(any(ItemStack[].class));

            assertThat(racing.createKit(playerWithOneItem(), "late")).isEqualTo(KitService.CreateResult.FILE_EXISTS);

            assertThat(java.nio.file.Files.readAllBytes(appeared)).isEqualTo(operator);
        }

        @Test
        @DisplayName("a failed create publication leaves no empty file or loaded kit and permits a retry")
        void failedCreateLeavesNoClaimedFile() throws Exception {
            new File(tempDir, "kits").mkdirs();
            KitServiceImpl failing = spy(createService());
            doReturn("admin-items").when(failing).serializeItems(any(ItemStack[].class));
            File target = new File(tempDir, "kits/broken.yml");
            try (MockedStatic<CrashSafeYamlFiles> writer = mockStatic(CrashSafeYamlFiles.class)) {
                writer.when(() -> CrashSafeYamlFiles.create(eq(target), anyMap())).thenThrow(new IOException("publication failed"));

                assertThat(failing.createKit(playerWithOneItem(), "broken")).isEqualTo(KitService.CreateResult.ERROR);

                writer.verify(() -> CrashSafeYamlFiles.create(eq(target), anyMap()));
                assertThat(new File(tempDir, "kits").list()).isEmpty();
                assertThat(failing.getKit("broken")).isNull();
                verify(mockLogger).error(contains("publication failed"));
            }
            assertThat(failing.createKit(playerWithOneItem(), "broken")).isEqualTo(KitService.CreateResult.SUCCESS);
            assertThat(target).isFile();
        }

        @Test
        @DisplayName("a create into a kits folder removed since the start recreates the folder")
        void createRecreatesAMissingKitsFolder() throws Exception {
            service = createService();
            java.nio.file.Path kits = tempDir.toPath().resolve("kits");
            try (java.util.stream.Stream<java.nio.file.Path> paths = java.nio.file.Files.walk(kits)) {
                paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
            }
            KitServiceImpl spyService = spy(service);
            doReturn("admin-items").when(spyService).serializeItems(any(ItemStack[].class));

            assertThat(spyService.createKit(playerWithOneItem(), "again")).isEqualTo(KitService.CreateResult.SUCCESS);

            assertThat(kits.resolve("again.yml")).isRegularFile();
        }

        @Test
        @DisplayName("a name with no file is still created (control)")
        void newNameIsCreated() throws Exception {
            new File(tempDir, "kits").mkdirs();
            KitServiceImpl spyService = spy(createService());
            doReturn("admin-items").when(spyService).serializeItems(any(ItemStack[].class));

            assertThat(spyService.createKit(playerWithOneItem(), "brand")).isEqualTo(KitService.CreateResult.SUCCESS);

            assertThat(new File(tempDir, "kits/brand.yml")).isFile();
        }
    }

    // =========================================================================
    // Duplicate kit files
    // =========================================================================

    /**
     * A kit that more than one file maps to (for example {@code VIP.yml} and {@code vip.yml} on a
     * case-sensitive file system) is neither saved nor deleted: nothing is written or removed, and the
     * caller can name the files.
     */
    @Nested
    @DisplayName("Duplicate kit files")
    class DuplicateFileTests {

        private File upper;
        private File lower;

        private File writeKitFile(String fileName, String items) throws IOException {
            File kitsFolder = new File(tempDir, "kits");
            kitsFolder.mkdirs();
            File file = new File(kitsFolder, fileName);
            String yaml = "displayName: \"&a" + fileName + "\"\nicon: CHEST\nitems: \"" + items + "\"\n";
            java.nio.file.Files.write(file.toPath(), yaml.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return file;
        }

        private byte[] bytes(File file) throws IOException {
            return java.nio.file.Files.readAllBytes(file.toPath());
        }

        @Test
        void loadsInCaseSensitiveFilenameOrderAcrossReloads() throws Exception {
            writeKitFile("zulu.yml", "");
            writeKitFile("alpha.yml", "");
            writeKitFile("Zulu2.yml", "");
            writeKitFile("beta.yml", "");
            service = createService();
            assertThat(service.getKitNames()).containsExactly("zulu2", "alpha", "beta", "zulu");
            service.reload();
            assertThat(service.getKitNames()).containsExactly("zulu2", "alpha", "beta", "zulu");
        }

        private void twoFilesForOneKit() throws IOException {
            upper = writeKitFile("VIP.yml", "upper-items");
            lower = writeKitFile("vip.yml", "lower-items");
        }

        @Test
        @DisplayName("a kit two files map to is not saved, neither file changes, and the files are named")
        void saveRefusedForDuplicateFiles() throws Exception {
            twoFilesForOneKit();
            byte[] upperBefore = bytes(upper);
            byte[] lowerBefore = bytes(lower);
            KitServiceImpl spyService = spy(createService());
            String liveBefore = spyService.getKit("vip").getItems();
            doReturn("new-items").when(spyService).serializeItems(any(ItemStack[].class));

            KitService.SaveResult result = spyService.saveKitItems("vip", new ItemStack[]{mockItemStack(Material.STONE)});

            assertThat(result).isEqualTo(KitService.SaveResult.FILE_CONFLICT);
            assertThat(bytes(upper)).isEqualTo(upperBefore);
            assertThat(bytes(lower)).isEqualTo(lowerBefore);
            assertThat(new File(tempDir, "kits").list()).containsExactlyInAnyOrder("VIP.yml", "vip.yml");
            assertThat(spyService.getKit("vip").getItems()).isEqualTo(liveBefore);
            assertThat(spyService.conflictingFiles("vip")).containsExactly("VIP.yml", "vip.yml");
        }

        /**
         * A second file that loads as the kit and appears after the kit was loaded stops the editor's
         * save too: the save never picks one of several files, so neither changes.
         */
        @Test
        @DisplayName("a second file that appears after the load stops the editor's save, and neither file changes")
        void saveRefusedWhenASecondFileAppearsAfterTheLoad() throws Exception {
            upper = writeKitFile("VIP.yml", "upper-items");
            KitServiceImpl spyService = spy(createService());
            String liveBefore = spyService.getKit("vip").getItems();
            lower = writeKitFile("vip.yml", "lower-items");
            byte[] upperBefore = bytes(upper);
            byte[] lowerBefore = bytes(lower);
            doReturn("new-items").when(spyService).serializeItems(any(ItemStack[].class));

            KitService.SaveResult result = spyService.saveKitItems("vip", new ItemStack[]{mockItemStack(Material.STONE)});

            assertThat(result).isEqualTo(KitService.SaveResult.FILE_CONFLICT);
            assertThat(bytes(upper)).isEqualTo(upperBefore);
            assertThat(bytes(lower)).isEqualTo(lowerBefore);
            assertThat(new File(tempDir, "kits").list()).containsExactlyInAnyOrder("VIP.yml", "vip.yml");
            assertThat(spyService.getKit("vip").getItems()).isEqualTo(liveBefore);
        }

        @Test
        @DisplayName("a kit two files map to is not deleted: both files stay and the kit stays loaded")
        void deleteRefusedForDuplicateFiles() throws Exception {
            twoFilesForOneKit();
            byte[] upperBefore = bytes(upper);
            byte[] lowerBefore = bytes(lower);
            service = createService();

            KitService.DeleteResult result = service.deleteKit("vip");

            assertThat(result).isEqualTo(KitService.DeleteResult.FILE_CONFLICT);
            assertThat(bytes(upper)).isEqualTo(upperBefore);
            assertThat(bytes(lower)).isEqualTo(lowerBefore);
            assertThat(service.getKit("vip")).isNotNull();
        }

        private String[] kitsFolderListing() {
            String[] names = new File(tempDir, "kits").list();
            Arrays.sort(names);
            return names;
        }

        /**
         * Loading is unchanged - one of the files loads, as before, so the kit can still be claimed -
         * but the console now names the files and the one that was loaded, because the kit can no
         * longer be edited or deleted until only one remains.
         */
        @Test
        @DisplayName("loading a kit two files define warns once, naming both files and the one loaded")
        void loadWarnsAboutDuplicateFiles() throws Exception {
            twoFilesForOneKit();

            service = createService();

            KitDefinition loaded = service.getKit("vip");
            assertThat(loaded).isNotNull();
            assertThat(loaded.getItems()).isEqualTo("lower-items");
            ArgumentCaptor<String> warning = ArgumentCaptor.forClass(String.class);
            verify(mockLogger, atLeastOnce()).warn(warning.capture());
            assertThat(warning.getAllValues()).containsOnlyOnce(String.format(
                    CatalogueText.text("zh", "kits.log.kit_file_conflict"),
                    new File(tempDir, "kits").getAbsolutePath(), "vip", "VIP.yml, vip.yml", "vip.yml"));
        }

        @Test
        @DisplayName("creating a kit two unloadable files already map to is refused as a conflict, writing nothing")
        void createRefusedForDuplicateFiles() throws Exception {
            File folder = new File(tempDir, "kits");
            folder.mkdirs();
            File upperFile = new File(folder, "VIP.yml");
            File lowerFile = new File(folder, "vip.yml");
            java.nio.file.Files.write(upperFile.toPath(), "icon: [unclosed".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            java.nio.file.Files.write(lowerFile.toPath(), "icon: [unclosed".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] upperBefore = bytes(upperFile);
            byte[] lowerBefore = bytes(lowerFile);
            KitServiceImpl spyService = spy(createService());
            assertThat(spyService.getKit("vip")).isNull();
            doReturn("items").when(spyService).serializeItems(any(ItemStack[].class));
            Player player = createMockPlayer();
            ItemStack stone = mockItemStack(Material.STONE);
            PlayerInventory inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[]{stone});

            KitService.CreateResult result = spyService.createKit(player, "vip");

            assertThat(result).isEqualTo(KitService.CreateResult.FILE_CONFLICT);
            assertThat(bytes(upperFile)).isEqualTo(upperBefore);
            assertThat(bytes(lowerFile)).isEqualTo(lowerBefore);
            assertThat(kitsFolderListing()).containsExactly("VIP.yml", "vip.yml");
        }

        /**
         * A second file that appears between the gateway's check and the write is caught by the writer;
         * the caller still gets the conflict, with the files, not a bare failure.
         */
        @Test
        @DisplayName("a conflict the writer finds after the gateway's check is still reported as a conflict")
        void conflictFoundByTheWriterIsReportedAsAConflict() throws Exception {
            twoFilesForOneKit();
            KitServiceImpl spyService = spy(createService());
            doReturn(Collections.emptyList()).doCallRealMethod().when(spyService).conflictingFiles("vip");
            doReturn("new-items").when(spyService).serializeItems(any(ItemStack[].class));

            KitService.SaveResult result = spyService.saveKitItems("vip", new ItemStack[]{mockItemStack(Material.STONE)});

            assertThat(result).isEqualTo(KitService.SaveResult.FILE_CONFLICT);
        }

        /**
         * The create side of the late-found conflict: a second file the writer finds after
         * {@code createKit}'s own check comes back as {@code FILE_CONFLICT}, not {@code ERROR}.
         */
        @Test
        @DisplayName("a conflict the writer finds after createKit's check is reported as a conflict")
        void createConflictFoundByTheWriterIsReportedAsAConflict() throws Exception {
            File folder = new File(tempDir, "kits");
            folder.mkdirs();
            java.nio.file.Files.write(new File(folder, "VIP.yml").toPath(), "icon: [unclosed".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            java.nio.file.Files.write(new File(folder, "vip.yml").toPath(), "icon: [unclosed".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            KitServiceImpl spyService = spy(createService());
            // Both early checks miss the files (they appear after them); the writer must still refuse.
            doReturn(Collections.emptyList()).doCallRealMethod().when(spyService).conflictingFiles("vip");
            doReturn(Collections.emptyList()).when(spyService).kitFileNames("vip");
            doReturn("items").when(spyService).serializeItems(any(ItemStack[].class));
            Player player = createMockPlayer();
            ItemStack stone = mockItemStack(Material.STONE);
            PlayerInventory inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[]{stone});

            assertThat(spyService.createKit(player, "vip")).isEqualTo(KitService.CreateResult.FILE_CONFLICT);
            assertThat(kitsFolderListing()).containsExactly("VIP.yml", "vip.yml");
        }

        @Test
        @DisplayName("a kit with a single file has no conflicting files")
        void singleFileIsNoConflict() throws Exception {
            writeKitFile("solo.yml", "solo-items");
            service = createService();

            assertThat(service.conflictingFiles("solo")).isEmpty();
            assertThat(service.conflictingFiles("missing")).isEmpty();
        }
    }

    // =========================================================================
    // Empty-slot capacity probe (UltiKits/UltiKits#38)
    // =========================================================================
    /**
     * The probe adds one over-sized stack to an empty scratch inventory and reads how much landed in the
     * first slot. The scratch inventory here answers the way each server version's {@code addItem} does.
     */
    @Nested
    @DisplayName("Empty-slot capacity probe tests")
    class EmptySlotCapacityProbeTests {

        @BeforeEach
        void setUp() {
            MockBukkitSupport.bootstrap(); // ItemStack needs a server
        }

        /** A 9-slot scratch inventory with maximum 99 whose addItem puts at most {@code perEmptySlot} in slot 0. */
        private org.bukkit.inventory.Inventory scratch(int inventoryMax, java.util.function.IntUnaryOperator perEmptySlot) {
            org.bukkit.inventory.Inventory inventory = mock(org.bukkit.inventory.Inventory.class);
            ItemStack[] slots = new ItemStack[9];
            when(inventory.getMaxStackSize()).thenReturn(inventoryMax);
            lenient().when(inventory.addItem(any(ItemStack[].class))).thenAnswer(inv -> {
                ItemStack added = inv.getArgument(0);
                ItemStack first = added.clone();
                first.setAmount(perEmptySlot.applyAsInt(added.getAmount()));
                slots[0] = first;
                return new HashMap<Integer, ItemStack>();
            });
            lenient().when(inventory.getItem(0)).thenAnswer(inv -> slots[0]);
            return inventory;
        }

        @Test
        @DisplayName("a server that fills an empty slot to the inventory's maximum (Paper 1.21.1) is read as INVENTORY_MAX")
        void readsInventoryMaxBehaviour() {
            org.bukkit.inventory.Inventory paper1211 = scratch(99, amount -> Math.min(amount, 99));

            assertThat(KitServiceImpl.probeEmptySlotCapacity(paper1211))
                    .isEqualTo(KitServiceImpl.EmptySlotCapacity.INVENTORY_MAX);
        }

        @Test
        @DisplayName("a server that fills an empty slot to the item's maximum (Paper 1.21.4) is read as ITEM_MAX")
        void readsItemMaxBehaviour() {
            org.bukkit.inventory.Inventory paper1214 = scratch(99, amount -> Math.min(amount, 64));

            assertThat(KitServiceImpl.probeEmptySlotCapacity(paper1214))
                    .isEqualTo(KitServiceImpl.EmptySlotCapacity.ITEM_MAX);
        }

        @Test
        @DisplayName("an inventory maximum no larger than the item's cannot tell them apart: ITEM_MAX, nothing added")
        void inventoryMaxNotAboveItemMaxIsItemMax() {
            org.bukkit.inventory.Inventory legacy = scratch(64, amount -> Math.min(amount, 64));

            assertThat(KitServiceImpl.probeEmptySlotCapacity(legacy))
                    .isEqualTo(KitServiceImpl.EmptySlotCapacity.ITEM_MAX);
            verify(legacy, never()).addItem(any(ItemStack[].class));
        }

        @Test
        @DisplayName("the service probes the running server once, at construction")
        void serviceProbesAtConstruction() {
            new File(tempDir, "kits").mkdirs();
            // MockBukkit's own addItem fills to the item's maximum, which is also the fallback, so the
            // server's scratch inventory is made to answer like Paper 1.21.1 to see the probe's result.
            org.bukkit.inventory.Inventory paper1211 = scratch(99, amount -> Math.min(amount, 99));
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class, CALLS_REAL_METHODS)) {
                bukkit.when(() -> Bukkit.createInventory(isNull(), eq(9))).thenReturn(paper1211);

                service = createService();
            }

            assertThat(service.emptySlotCapacity()).isEqualTo(KitServiceImpl.EmptySlotCapacity.INVENTORY_MAX);
            verify(paper1211).addItem(any(ItemStack[].class));
        }

        @Test
        @DisplayName("with no server to probe the service keeps the item-maximum model")
        void noServerKeepsItemMax() {
            MockBukkitSupport.shutdown();
            new File(tempDir, "kits").mkdirs();

            service = createService();

            assertThat(service.emptySlotCapacity()).isEqualTo(KitServiceImpl.EmptySlotCapacity.ITEM_MAX);
        }
    }

    // =========================================================================
    // Reward command failures (UltiKits/UltiKits#25)
    // =========================================================================
    /**
     * A kit's reward commands used to be fired and their results discarded, so a kit whose value is in
     * its commands could be claimed, recorded and reported as a success while nothing happened. The
     * maintainer's decision (2026-09-27): report the failure truthfully, do not refund, keep the claim
     * order (charge, record, give, then commands). A player command's result is checked where it runs;
     * a console command's when the deferred task runs it. {@code performCommand} returning {@code true}
     * only means an executor accepted the command, so that is all a pass claims.
     */
    @Nested
    @DisplayName("Reward command failure tests")
    class RewardCommandFailureTests {

        private Player player;
        private KitServiceImpl spyService;

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();
            player = createMockPlayer();
            when(player.getInventory().getStorageContents()).thenReturn(new ItemStack[36]);
            // Loading an empty kits folder logs a warning of its own; only the claim's lines matter here.
            clearInvocations(mockLogger);
        }

        private KitDefinition rewardKit(List<String> playerCommands, List<String> consoleCommands) throws Exception {
            KitDefinition kit = createTestKit("reward");
            kit.setPlayerCommands(playerCommands);
            kit.setConsoleCommands(consoleCommands);
            spyService = spy(service);
            injectKit(spyService, kit);
            ItemStack item = mock(ItemStack.class);
            when(item.clone()).thenReturn(item);
            doReturn(new ItemStack[]{item}).when(spyService).readItems(any());
            return kit;
        }

        private void assertClaimedAndRecorded(KitService.ClaimResult result) {
            assertThat(result).as("the claim stands: no refund, no undo").isEqualTo(KitService.ClaimResult.SUCCESS);
            verify(mockClaimOperator).insert(any(KitClaimData.class));
        }

        @Test
        @DisplayName("a player command that is not accepted is reported to the player and logged, and the claim stands")
        void refusedPlayerCommandIsReported() throws Exception {
            rewardKit(Collections.singletonList("warp vip"), null);
            when(player.performCommand("warp vip")).thenReturn(false);
            KitService.ClaimResult result;
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                TaskContext scheduler = consoleScheduler(bukkit);
                result = spyService.claimKit(player, "reward");
                runDeferredTask(scheduler);
            }

            assertClaimedAndRecorded(result);
            verify(player).sendMessage(Component.text(String.format(zh("kits.claim.reward_command_failed"), "warp vip"), NamedTextColor.RED));
            verify(mockLogger).warn(String.format(zh("kits.log.player_reward_command_failed"),
                    "reward", "warp vip", "TestPlayer"));
        }

        @Test
        @DisplayName("a player command whose executor throws is reported the same way and does not escape the claim")
        void throwingPlayerCommandIsReported() throws Exception {
            rewardKit(Arrays.asList("warp vip", "spawn"), null);
            when(player.performCommand("warp vip")).thenThrow(new org.bukkit.command.CommandException("boom"));
            when(player.performCommand("spawn")).thenReturn(true);
            KitService.ClaimResult result;
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                TaskContext scheduler = consoleScheduler(bukkit);
                result = spyService.claimKit(player, "reward");
                runDeferredTask(scheduler);
            }

            assertClaimedAndRecorded(result);
            verify(player).sendMessage(Component.text(String.format(zh("kits.claim.reward_command_failed"), "warp vip"), NamedTextColor.RED));
            verify(player).performCommand("spawn");
        }

        @Test
        @DisplayName("a reward command that throws is logged with the exception, so the operator sees why")
        void throwingRewardCommandLogsTheException() throws Exception {
            rewardKit(Collections.singletonList("warp vip"), Collections.singletonList("broken"));
            org.bukkit.command.CommandException playerFailure = new org.bukkit.command.CommandException("player boom");
            org.bukkit.command.CommandException consoleFailure = new org.bukkit.command.CommandException("console boom");
            when(player.performCommand("warp vip")).thenThrow(playerFailure);
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                TaskContext scheduler = consoleScheduler(bukkit);
                bukkit.when(() -> Bukkit.dispatchCommand(any(), eq("broken"))).thenThrow(consoleFailure);

                spyService.claimKit(player, "reward");
                runDeferredTask(scheduler);
            }

            verify(mockLogger).warn(playerFailure, String.format(zh("kits.log.player_reward_command_failed"),
                    "reward", "warp vip", "TestPlayer"));
            verify(mockLogger).warn(consoleFailure, String.format(zh("kits.log.console_reward_command_failed"),
                    "reward", "broken", "TestPlayer"));
        }

        @Test
        @DisplayName("an accepted player command reports nothing")
        void acceptedPlayerCommandReportsNothing() throws Exception {
            rewardKit(Collections.singletonList("spawn"), null);
            when(player.performCommand("spawn")).thenReturn(true);
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                TaskContext scheduler = consoleScheduler(bukkit);
                assertClaimedAndRecorded(spyService.claimKit(player, "reward"));
                runDeferredTask(scheduler);
            }

            verify(player).performCommand("spawn");
            verify(player, never()).sendMessage(any(Component.class));
            verify(mockLogger, never()).warn(anyString());
        }

        @Test
        @DisplayName("a console command that is not accepted is logged when the deferred task runs it")
        void refusedConsoleCommandIsLoggedWhenItRuns() throws Exception {
            rewardKit(null, Collections.singletonList("lp user {player} parent add vip"));
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                TaskContext scheduler = consoleScheduler(bukkit);
                bukkit.when(() -> Bukkit.dispatchCommand(any(), eq("lp user TestPlayer parent add vip"))).thenReturn(false);

                assertClaimedAndRecorded(spyService.claimKit(player, "reward"));
                verify(mockLogger, never()).warn(anyString());

                runDeferredTask(scheduler);
            }

            verify(mockLogger).warn(String.format(zh("kits.log.console_reward_command_failed"),
                    "reward", "lp user TestPlayer parent add vip", "TestPlayer"));
        }

        @Test
        @DisplayName("a console command that throws is logged the same way")
        void throwingConsoleCommandIsLogged() throws Exception {
            rewardKit(null, Collections.singletonList("broken"));
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                TaskContext scheduler = consoleScheduler(bukkit);
                bukkit.when(() -> Bukkit.dispatchCommand(any(), eq("broken")))
                        .thenThrow(new org.bukkit.command.CommandException("boom"));

                spyService.claimKit(player, "reward");
                runDeferredTask(scheduler);
            }

            verify(mockLogger).warn(any(Throwable.class), eq(String.format(zh("kits.log.console_reward_command_failed"),
                    "reward", "broken", "TestPlayer")));
        }

        @Test
        @DisplayName("an accepted console command logs nothing")
        void acceptedConsoleCommandLogsNothing() throws Exception {
            rewardKit(null, Collections.singletonList("say hi"));
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                TaskContext scheduler = consoleScheduler(bukkit);
                bukkit.when(() -> Bukkit.dispatchCommand(any(), eq("say hi"))).thenReturn(true);

                spyService.claimKit(player, "reward");
                runDeferredTask(scheduler);
            }

            verify(mockLogger, never()).warn(anyString());
        }

        @Test
        @DisplayName("console commands that cannot be scheduled are logged, not dropped silently")
        void unscheduledConsoleCommandsAreLogged() throws Exception {
            rewardKit(null, Arrays.asList("say one", "say two"));
            var retired = new IllegalStateException("owner was retired before the next tick");
            when(handle.completion()).thenReturn(CompletableFuture.failedFuture(retired));
            assertClaimedAndRecorded(spyService.claimKit(player, "reward"));

            verify(mockLogger).warn(retired, String.format(zh("kits.log.console_reward_command_failed"),
                    "reward", "say one", "TestPlayer"));
            verify(mockLogger).warn(retired, String.format(zh("kits.log.console_reward_command_failed"),
                    "reward", "say two", "TestPlayer"));
        }

        @Test
        @DisplayName("a console scheduling failure is logged and scheduling is still attempted for the next command (UltiKits/UltiKits#39)")
        void unschedulableConsoleCommandIsLoggedAndDoesNotAbortLaterCommands() throws Exception {
            rewardKit(null, Arrays.asList("broken schedule", "say two"));
            RuntimeException schedulingFailure = new RuntimeException("scheduler rejected the task");
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                TaskContext scheduler = consoleScheduler(bukkit);
                // The global scheduler rejects every runLater call before creating a task.
                doThrow(schedulingFailure).when(scheduler).runLater(eq(Duration.ofMillis(50)), any(Runnable.class));

                assertClaimedAndRecorded(spyService.claimKit(player, "reward"));
            }

            verify(mockLogger).warn(schedulingFailure, String.format(zh("kits.log.console_reward_command_failed"),
                    "reward", "broken schedule", "TestPlayer"));
            // The second scheduling attempt hits the same stub and logs its own failure.
            verify(mockLogger).warn(schedulingFailure, String.format(zh("kits.log.console_reward_command_failed"),
                    "reward", "say two", "TestPlayer"));
        }

        @Test
        @DisplayName("player commands are scheduled for the next tick, not run inside the claim: a click handler never runs one (UltiKits/UltiKits#41)")
        void playerCommandsAreDeferredOutOfTheClaim() throws Exception {
            rewardKit(Arrays.asList("warp vip", "msg {player} hi"), null);
            when(player.performCommand(anyString())).thenReturn(true);
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                TaskContext scheduler = consoleScheduler(bukkit);

                assertClaimedAndRecorded(spyService.claimKit(player, "reward"));

                // The claim has returned - the browser's click handler is about to finish - and no command ran.
                verify(player, never()).performCommand(anyString());
                verify(scheduler, times(2)).runLater(eq(Duration.ofMillis(50)), any(Runnable.class));

                runDeferredTask(scheduler);
            }

            InOrder order = inOrder(player);
            order.verify(player).performCommand("warp vip");
            order.verify(player).performCommand("msg TestPlayer hi");
        }

        @Test
        @DisplayName("player commands run before the console commands, as they did when both ran in the claim")
        void playerCommandsRunBeforeConsoleCommands() throws Exception {
            rewardKit(Arrays.asList("warp vip", "spawn"), Arrays.asList("say hi", "say bye"));
            List<String> ran = new ArrayList<>();
            when(player.performCommand(anyString())).thenAnswer(inv -> ran.add("player:" + inv.getArgument(0)));
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                TaskContext scheduler = consoleScheduler(bukkit);
                bukkit.when(() -> Bukkit.dispatchCommand(any(), anyString()))
                        .thenAnswer(inv -> ran.add("console:" + inv.getArgument(1)));

                assertClaimedAndRecorded(spyService.claimKit(player, "reward"));
                assertThat(ran).as("nothing runs inside the claim").isEmpty();
                runDeferredTask(scheduler);
            }

            assertThat(ran).containsExactly("player:warp vip", "player:spawn", "console:say hi", "console:say bye");
        }

        @Test
        @DisplayName("a player who has left by the next tick: their reward commands are not run and are logged as not run")
        void playerWhoLeftBeforeTheTickIsLogged() throws Exception {
            rewardKit(Arrays.asList("warp vip", "spawn"), null);
            when(player.performCommand(anyString())).thenReturn(true);
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                TaskContext scheduler = consoleScheduler(bukkit);
                assertClaimedAndRecorded(spyService.claimKit(player, "reward"));
                when(player.isOnline()).thenReturn(false); // the client disconnected before the next tick

                runDeferredTask(scheduler);
            }

            verify(player, never()).performCommand(anyString());
            verify(mockLogger).warn(String.format(zh("kits.log.player_reward_command_failed"),
                    "reward", "warp vip", "TestPlayer"));
            verify(mockLogger).warn(String.format(zh("kits.log.player_reward_command_failed"),
                    "reward", "spawn", "TestPlayer"));
        }

        @Test
        @DisplayName("player commands that cannot be scheduled are reported to the player and logged, not dropped silently")
        void unscheduledPlayerCommandsAreReported() throws Exception {
            rewardKit(Arrays.asList("warp vip", "spawn"), null);
            var retired = new IllegalStateException("owner was retired before the next tick");
            when(handle.completion()).thenReturn(CompletableFuture.failedFuture(retired));
            assertClaimedAndRecorded(spyService.claimKit(player, "reward"));

            verify(player, never()).performCommand(anyString());
            verify(player).sendMessage(Component.text(String.format(zh("kits.claim.reward_command_failed"), "warp vip"), NamedTextColor.RED));
            verify(player).sendMessage(Component.text(String.format(zh("kits.claim.reward_command_failed"), "spawn"), NamedTextColor.RED));
            verify(mockLogger).warn(retired, String.format(zh("kits.log.player_reward_command_failed"),
                    "reward", "warp vip", "TestPlayer"));
            verify(mockLogger).warn(retired, String.format(zh("kits.log.player_reward_command_failed"),
                    "reward", "spawn", "TestPlayer"));
        }

        @Test
        @DisplayName("a player command whose scheduling itself throws is logged with the exception and a later command is still attempted")
        void unschedulablePlayerCommandDoesNotAbortLaterCommands() throws Exception {
            rewardKit(Arrays.asList("warp vip", "spawn"), null);
            RuntimeException schedulingFailure = new RuntimeException("scheduler rejected the task");
            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                TaskContext scheduler = consoleScheduler(bukkit);
                doThrow(schedulingFailure).when(scheduler).runLater(eq(Duration.ofMillis(50)), any(Runnable.class));

                assertClaimedAndRecorded(spyService.claimKit(player, "reward"));
            }

            verify(mockLogger).warn(schedulingFailure, String.format(zh("kits.log.player_reward_command_failed"),
                    "reward", "warp vip", "TestPlayer"));
            verify(mockLogger).warn(schedulingFailure, String.format(zh("kits.log.player_reward_command_failed"),
                    "reward", "spawn", "TestPlayer"));
        }

        private TaskContext consoleScheduler(MockedStatic<Bukkit> bukkit) {
            PluginManager pluginManager = mock(PluginManager.class);
            Plugin ultiTools = mock(Plugin.class);
            TaskContext scheduler = global;
            bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
            when(pluginManager.getPlugin("UltiTools")).thenReturn(ultiTools);
            return scheduler;
        }

        /** Runs every task scheduled so far, in the order it was scheduled, as the next tick does. */
        private void runDeferredTask(TaskContext scheduler) {
            ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
            verify(scheduler, atLeastOnce()).runLater(eq(Duration.ofMillis(50)), task.capture());
            for (Runnable r : task.getAllValues()) {
                r.run();
            }
        }
    }

    // =========================================================================
    // Command Execution Tests
    // =========================================================================
    @Nested
    @DisplayName("Command Execution Tests")
    class CommandExecutionTests {

        private Player player;

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();
            player = createMockPlayer();
        }

        @Test
        @DisplayName("claimKit executes player commands with {player} replacement")
        void executesPlayerCommands() throws Exception {
            KitDefinition kit = createTestKit("cmdkit");
            kit.setItems("someBase64Data");
            kit.setPlayerCommands(Arrays.asList("spawn", "msg {player} Welcome!"));
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());

            PlayerInventory inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
                PluginManager pluginManager = mock(PluginManager.class);
                TaskContext scheduler = global;
                bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
                when(pluginManager.getPlugin("UltiTools")).thenReturn(mock(Plugin.class));

                spyService.claimKit(player, "cmdkit");

                // Scheduled for the next tick (UltiKits/UltiKits#41), then run in list order.
                verify(player, never()).performCommand(anyString());
                ArgumentCaptor<Runnable> tasks = ArgumentCaptor.forClass(Runnable.class);
                verify(scheduler, times(2)).runLater(eq(Duration.ofMillis(50)), tasks.capture());
                tasks.getAllValues().forEach(Runnable::run);
            }

            verify(player).performCommand("spawn");
            verify(player).performCommand("msg TestPlayer Welcome!");
        }

        @Test
        @DisplayName("claimKit schedules console commands on the global scheduler for the next tick")
        void executesConsoleCommands() throws Exception {
            KitDefinition kit = createTestKit("consolekit");
            kit.setItems("someBase64Data");
            kit.setConsoleCommands(Arrays.asList("give {player} diamond 1"));
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());

            PlayerInventory inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            try (MockedStatic<Bukkit> mockedBukkit = mockStatic(Bukkit.class)) {
                PluginManager pluginManager = mock(PluginManager.class);
                Plugin ultiToolsPlugin = mock(Plugin.class);
                TaskContext scheduler = global;

                mockedBukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
                when(pluginManager.getPlugin("UltiTools")).thenReturn(ultiToolsPlugin);

                spyService.claimKit(player, "consolekit");

                verify(scheduler).runLater(eq(Duration.ofMillis(50)), any(Runnable.class));
            }
        }

        @Test
        @DisplayName("claimKit skips player commands when list is empty")
        void skipsEmptyPlayerCommands() throws Exception {
            KitDefinition kit = createTestKit("nocmd");
            kit.setItems("someBase64Data");
            kit.setPlayerCommands(Collections.emptyList());
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());

            PlayerInventory inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            spyService.claimKit(player, "nocmd");

            verify(player, never()).performCommand(anyString());
        }

        @Test
        @DisplayName("claimKit skips console commands when list is null")
        void skipsNullConsoleCommands() throws Exception {
            KitDefinition kit = createTestKit("nullcmd");
            kit.setItems("someBase64Data");
            kit.setConsoleCommands(null);
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());

            PlayerInventory inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            // No static Bukkit mock needed -- should skip entirely without calling Bukkit
            spyService.claimKit(player, "nullcmd");
        }

        @Test
        @DisplayName("claimKit skips player commands when list is null")
        void skipsNullPlayerCommands() throws Exception {
            KitDefinition kit = createTestKit("nullplayercmd");
            kit.setItems("someBase64Data");
            kit.setPlayerCommands(null);
            kit.setConsoleCommands(null);
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());

            PlayerInventory inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            spyService.claimKit(player, "nullplayercmd");

            verify(player, never()).performCommand(anyString());
        }

        @Test
        @DisplayName("console commands skip when UltiTools plugin not found")
        void consoleCommandsSkipWhenNoPlugin() throws Exception {
            KitDefinition kit = createTestKit("noplugin");
            kit.setItems("someBase64Data");
            kit.setConsoleCommands(Arrays.asList("say hello"));
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());

            PlayerInventory inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            try (MockedStatic<Bukkit> mockedBukkit = mockStatic(Bukkit.class)) {
                PluginManager pluginManager = mock(PluginManager.class);
                mockedBukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
                when(ownedScheduler.global()).thenReturn(null);

                spyService.claimKit(player, "noplugin");

                verifyNoInteractions(global);
            }
        }

        @Test
        @DisplayName("console commands replace {player} with player name for each command")
        void consoleCommandsReplacePlayerMultiple() throws Exception {
            KitDefinition kit = createTestKit("conrep");
            kit.setItems("someBase64Data");
            kit.setConsoleCommands(Arrays.asList(
                    "give {player} diamond 1",
                    "broadcast {player} claimed a kit"
            ));
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            ItemStack mockItem = mock(ItemStack.class);
            when(mockItem.clone()).thenReturn(mockItem);
            doReturn(new ItemStack[]{mockItem}).when(spyService).readItems(any());

            PlayerInventory inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);

            try (MockedStatic<Bukkit> mockedBukkit = mockStatic(Bukkit.class)) {
                PluginManager pluginManager = mock(PluginManager.class);
                Plugin ultiToolsPlugin = mock(Plugin.class);
                TaskContext scheduler = global;

                mockedBukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
                when(pluginManager.getPlugin("UltiTools")).thenReturn(ultiToolsPlugin);

                spyService.claimKit(player, "conrep");

                verify(scheduler, times(2)).runLater(eq(Duration.ofMillis(50)), any(Runnable.class));
            }
        }
    }

    // =========================================================================
    // Internal Method Tests
    // =========================================================================
    @Nested
    @DisplayName("Internal Method Tests")
    class InternalMethodTests {

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();
        }

        @Test
        @DisplayName("getClaimData returns null when no claims exist")
        void getClaimDataReturnsNull() {
            when(mockQuery.list()).thenReturn(Collections.emptyList());

            KitClaimData result = service.getClaimData(
                    UUID.fromString("00000000-0000-0000-0000-000000000001"), "starter");
            assertThat(result).isNull();
        }

        @Test
        @DisplayName("getClaimData finds claim by kit name (case insensitive)")
        void getClaimDataFindsByName() {
            KitClaimData claim = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid("00000000-0000-0000-0000-000000000001")
                    .kitName("Starter")
                    .lastClaim(clock.millis())
                    .claimCount(1)
                    .build();

            when(mockQuery.list()).thenReturn(Collections.singletonList(claim));

            KitClaimData result = service.getClaimData(
                    UUID.fromString("00000000-0000-0000-0000-000000000001"), "starter");
            assertThat(result).isSameAs(claim);
        }

        @Test
        @DisplayName("getClaimData ignores claims for different kits")
        void getClaimDataIgnoresDifferentKits() {
            KitClaimData claim = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid("00000000-0000-0000-0000-000000000001")
                    .kitName("vip")
                    .lastClaim(clock.millis())
                    .claimCount(1)
                    .build();

            when(mockQuery.list()).thenReturn(Collections.singletonList(claim));

            KitClaimData result = service.getClaimData(
                    UUID.fromString("00000000-0000-0000-0000-000000000001"), "starter");
            assertThat(result).isNull();
        }

        @Test
        @DisplayName("getClaimData finds correct claim among multiple")
        void getClaimDataFindsAmongMultiple() {
            KitClaimData starterClaim = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid("00000000-0000-0000-0000-000000000001")
                    .kitName("starter")
                    .lastClaim(1000L)
                    .claimCount(1)
                    .build();

            KitClaimData vipClaim = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid("00000000-0000-0000-0000-000000000001")
                    .kitName("vip")
                    .lastClaim(2000L)
                    .claimCount(2)
                    .build();

            when(mockQuery.list()).thenReturn(Arrays.asList(starterClaim, vipClaim));

            KitClaimData result = service.getClaimData(
                    UUID.fromString("00000000-0000-0000-0000-000000000001"), "vip");
            assertThat(result).isSameAs(vipClaim);
        }

        @Test
        void snapshotUsesOneQueryAndKeepsFirstCaseInsensitiveMatchDetached() {
            var id = UUID.randomUUID();
            var first = KitClaimData.builder().kitName("KİT").lastClaim(100).build();
            var second = KitClaimData.builder().kitName("kit").lastClaim(300).build();
            when(mockQuery.list()).thenReturn(List.of(first, second));
            var claims = service.loadClaims(id);
            first.setLastClaim(400);
            var kit = new KitDefinition();
            kit.setName("kit");
            kit.setReBuyable(true);
            kit.setCooldown(1);
            assertThat(claims.remaining(kit, 500)).isEqualTo(600);
            assertThat(claims.remaining(kit, 1100)).isZero();
            verify(mockQuery).eq(id.toString());
            verify(mockQuery).list();
        }

        @Test
        @DisplayName("getClaimData queries with player UUID string")
        void getClaimDataQueriesCorrectly() {
            UUID playerUuid = UUID.fromString("00000000-0000-0000-0000-000000000042");
            when(mockQuery.list()).thenReturn(Collections.emptyList());

            service.getClaimData(playerUuid, "somekit");

            verify(mockQuery).where("player_uuid");
            verify(mockQuery).eq(playerUuid.toString());
        }

        @Test
        @DisplayName("updateClaimData inserts new record when no existing claim")
        void updateClaimDataInserts() {
            when(mockQuery.list()).thenReturn(Collections.emptyList());

            service.updateClaimData(UUID.fromString("00000000-0000-0000-0000-000000000001"), "starter");

            ArgumentCaptor<KitClaimData> captor = ArgumentCaptor.forClass(KitClaimData.class);
            verify(mockClaimOperator).insert(captor.capture());

            KitClaimData inserted = captor.getValue();
            assertThat(inserted.getPlayerUuid()).isEqualTo("00000000-0000-0000-0000-000000000001");
            assertThat(inserted.getKitName()).isEqualTo("starter");
            assertThat(inserted.getClaimCount()).isEqualTo(1);
            assertThat(inserted.getUuid()).isNotNull();
        }

        @Test
        @DisplayName("updateClaimData updates existing record incrementing claim count")
        void updateClaimDataUpdates() throws Exception {
            KitClaimData existing = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid("00000000-0000-0000-0000-000000000001")
                    .kitName("starter")
                    .lastClaim(1000L)
                    .claimCount(3)
                    .build();

            when(mockQuery.list()).thenReturn(Collections.singletonList(existing));

            service.updateClaimData(UUID.fromString("00000000-0000-0000-0000-000000000001"), "starter");

            verify(mockClaimOperator).update(existing);
            assertThat(existing.getClaimCount()).isEqualTo(4);
            assertThat(existing.getLastClaim()).isGreaterThan(1000L);
        }

        @Test
        @DisplayName("updateClaimData logs error on update failure")
        void updateClaimDataLogsError() throws Exception {
            KitClaimData existing = KitClaimData.builder()
                    .uuid(UUID.randomUUID().toString())
                    .playerUuid("00000000-0000-0000-0000-000000000001")
                    .kitName("starter")
                    .lastClaim(1000L)
                    .claimCount(1)
                    .build();

            when(mockQuery.list()).thenReturn(Collections.singletonList(existing));
            doThrow(new IllegalAccessException("test error")).when(mockClaimOperator).update(existing);

            service.updateClaimData(UUID.fromString("00000000-0000-0000-0000-000000000001"), "starter");

            verify(mockLogger).error(contains("更新礼包领取记录失败"));
        }

        @Test
        @DisplayName("updateClaimData sets lastClaim to approximately current time")
        void updateClaimDataSetsCurrentTime() {
            when(mockQuery.list()).thenReturn(Collections.emptyList());

            long before = clock.millis();
            service.updateClaimData(UUID.fromString("00000000-0000-0000-0000-000000000001"), "test");
            long after = clock.millis();

            ArgumentCaptor<KitClaimData> captor = ArgumentCaptor.forClass(KitClaimData.class);
            verify(mockClaimOperator).insert(captor.capture());

            long lastClaim = captor.getValue().getLastClaim();
            assertThat(lastClaim).isBetween(before, after);
        }

        @Test
        @DisplayName("parseKitFile returns kit with defaults for minimal YAML")
        void parseKitFileMinimalYaml() throws IOException {
            File kitsFolder = new File(tempDir, "kits");
            kitsFolder.mkdirs();
            File kitFile = new File(kitsFolder, "minimal.yml");

            FileWriter writer = new FileWriter(kitFile);
            writer.write("# empty kit\n");
            writer.close();

            KitDefinition result = service.parseKitFile(kitFile);
            assertThat(result).isNotNull();
            // The fallback name is the catalogue's, in the server's language (zh here).
            assertThat(result.getDisplayName()).isEqualTo("&7礼包");
            assertThat(result.getIcon()).isEqualTo("CHEST");
            assertThat(result.getPrice()).isEqualTo(0.0);
            assertThat(result.getLevelRequired()).isEqualTo(0);
            assertThat(result.isReBuyable()).isFalse();
            assertThat(result.getCooldown()).isEqualTo(0);
        }

        @Test
        @DisplayName("saving a kit whose file has no displayName leaves it out, so the name keeps following the language")
        void fallbackDisplayNameIsNotSaved() throws IOException {
            File kitsFolder = new File(tempDir, "kits");
            kitsFolder.mkdirs();
            File kitFile = new File(kitsFolder, "unnamed.yml");
            FileWriter writer = new FileWriter(kitFile);
            writer.write("icon: CHEST\n");
            writer.close();

            // An item-only save, as the kit editor's save button does.
            KitServiceImpl spyService = spy(createService());
            doReturn("items-from-the-editor").when(spyService).serializeItems(any(ItemStack[].class));
            assertThat(spyService.saveKitItems("unnamed", new ItemStack[]{mockItemStack(Material.STONE)}))
                    .isEqualTo(KitService.SaveResult.SUCCESS);

            assertThat(YamlConfiguration.loadConfiguration(kitFile).contains("displayName")).isFalse();
            catalogue.language("en");
            assertThat(service.parseKitFile(kitFile).getDisplayName())
                    .isEqualTo("&7" + CatalogueText.entries("en").get("kits.kit.default_display_name"));
        }

        /**
         * Superseded by the maintainer's table of 2026-10-04 ("what code may write, by file type"): the kit
         * editor writes only the kit's items, so a display name the module holds in memory is never written
         * by it - the file keeps what the operator wrote there, here no display name at all (UltiKits#43).
         * Earlier this test asserted the whole-file save wrote the in-memory name.
         */
        @Test
        @DisplayName("the editor's save never writes a display name held in memory, only the items")
        void displayNameSetInMemoryIsNotWrittenByTheEditor() throws Exception {
            File kitsFolder = new File(tempDir, "kits");
            kitsFolder.mkdirs();
            File kitFile = new File(kitsFolder, "renamed.yml");
            FileWriter writer = new FileWriter(kitFile);
            writer.write("icon: CHEST\n");
            writer.close();

            KitServiceImpl spyService = spy(createService());
            spyService.getKit("renamed").setDisplayName("&aNamed");
            doReturn("items-from-the-editor").when(spyService).serializeItems(any(ItemStack[].class));
            assertThat(spyService.saveKitItems("renamed", new ItemStack[]{mockItemStack(Material.STONE)}))
                    .isEqualTo(KitService.SaveResult.SUCCESS);

            YamlConfiguration onDisk = YamlConfiguration.loadConfiguration(kitFile);
            assertThat(onDisk.contains("displayName")).isFalse();
            assertThat(onDisk.getKeys(false)).containsExactly("icon", "items");
            assertThat(onDisk.getString("items")).isEqualTo("items-from-the-editor");
        }

        @Test
        @DisplayName("parseKitFile handles valid icon material")
        void parseKitFileValidIcon() throws IOException {
            File kitsFolder = new File(tempDir, "kits");
            kitsFolder.mkdirs();
            File kitFile = new File(kitsFolder, "goodicon.yml");

            FileWriter writer = new FileWriter(kitFile);
            writer.write("icon: DIAMOND_SWORD\n");
            writer.close();

            KitDefinition result = service.parseKitFile(kitFile);
            assertThat(result).isNotNull();
            assertThat(result.getIcon()).isEqualTo("DIAMOND_SWORD");
        }

        @Test
        @DisplayName("parseKitFile uppercases icon material string")
        void parseKitFileUppercasesIcon() throws IOException {
            File kitsFolder = new File(tempDir, "kits");
            kitsFolder.mkdirs();
            File kitFile = new File(kitsFolder, "lowericon.yml");

            FileWriter writer = new FileWriter(kitFile);
            writer.write("icon: diamond\n");
            writer.close();

            KitDefinition result = service.parseKitFile(kitFile);
            assertThat(result).isNotNull();
            assertThat(result.getIcon()).isEqualTo("DIAMOND");
        }

        @Test
        @DisplayName("parseKitFile with all fields populated")
        void parseKitFileAllFields() throws IOException {
            File kitsFolder = new File(tempDir, "kits");
            kitsFolder.mkdirs();
            File kitFile = new File(kitsFolder, "allfields.yml");

            StringBuilder yaml = new StringBuilder();
            yaml.append("displayName: \"&6Complete Kit\"\n");
            yaml.append("icon: DIAMOND_CHESTPLATE\n");
            yaml.append("price: 99.99\n");
            yaml.append("levelRequired: 15\n");
            yaml.append("permission: \"kit.complete\"\n");
            yaml.append("reBuyable: true\n");
            yaml.append("cooldown: 3600\n");
            yaml.append("items: \"somedata\"\n");
            yaml.append("description:\n  - \"Line 1\"\n  - \"Line 2\"\n");
            yaml.append("playerCommands:\n  - \"spawn\"\n");
            yaml.append("consoleCommands:\n  - \"give {player} diamond 1\"\n");

            FileWriter writer = new FileWriter(kitFile);
            writer.write(yaml.toString());
            writer.close();

            KitDefinition result = service.parseKitFile(kitFile);
            assertThat(result).isNotNull();
            assertThat(result.getDisplayName()).isEqualTo("&6Complete Kit");
            assertThat(result.getIcon()).isEqualTo("DIAMOND_CHESTPLATE");
            assertThat(result.getPrice()).isEqualTo(99.99);
            assertThat(result.getLevelRequired()).isEqualTo(15);
            assertThat(result.getPermission()).isEqualTo("kit.complete");
            assertThat(result.isReBuyable()).isTrue();
            assertThat(result.getCooldown()).isEqualTo(3600);
            assertThat(result.getItems()).isEqualTo("somedata");
            assertThat(result.getDescription()).containsExactly("Line 1", "Line 2");
            assertThat(result.getPlayerCommands()).containsExactly("spawn");
            assertThat(result.getConsoleCommands()).containsExactly("give {player} diamond 1");
        }
    }

    // =========================================================================
    // A negative number in a kit file is refused and named (UltiKits#40)
    // =========================================================================
    @Nested
    @DisplayName("A negative price, cooldown or levelRequired in a kit file")
    class NegativeKitValueTests {

        private File kitFileWith(String name, String body) throws IOException {
            File kitsFolder = new File(tempDir, "kits");
            kitsFolder.mkdirs();
            File kitFile = new File(kitsFolder, name + ".yml");
            Files.write(kitFile.toPath(), body.getBytes(StandardCharsets.UTF_8));
            return kitFile;
        }

        @BeforeEach
        void setUp() {
            catalogue.language("en");
            new File(tempDir, "kits").mkdirs();
            service = createService();
            // Constructing the service logged its own "no kit files" lines; the tests read only what follows.
            clearInvocations(mockLogger);
        }

        @Test
        @DisplayName("a negative price is refused: the default price is used and one warning names the kit, the key and the value")
        void negativePriceIsRefusedAndNamed() throws IOException {
            File file = kitFileWith("Paidkit", "price: -5\nlevelRequired: 3\ncooldown: 60\n");

            KitDefinition kit = service.parseKitFile(file);

            assertThat(kit).isNotNull();
            assertThat(kit.getPrice()).isEqualTo(0.0);
            // The other keys of the same file are untouched.
            assertThat(kit.getLevelRequired()).isEqualTo(3);
            assertThat(kit.getCooldown()).isEqualTo(60L);
            ArgumentCaptor<String> warned = ArgumentCaptor.forClass(String.class);
            verify(mockLogger).warn(warned.capture());
            assertThat(warned.getValue()).contains("paidkit").contains("price").contains("-5").contains("0");
            verifyNoMoreInteractions(mockLogger);
        }

        @Test
        @DisplayName("a negative levelRequired is refused: no level requirement is not what the file said, so the warning names it")
        void negativeLevelRequiredIsRefusedAndNamed() throws IOException {
            File file = kitFileWith("lvl", "price: 10\nlevelRequired: -1\n");

            KitDefinition kit = service.parseKitFile(file);

            assertThat(kit).isNotNull();
            assertThat(kit.getLevelRequired()).isEqualTo(0);
            assertThat(kit.getPrice()).isEqualTo(10.0);
            ArgumentCaptor<String> warned = ArgumentCaptor.forClass(String.class);
            verify(mockLogger).warn(warned.capture());
            assertThat(warned.getValue()).contains("lvl").contains("levelRequired").contains("-1");
            verifyNoMoreInteractions(mockLogger);
        }

        @Test
        @DisplayName("a negative cooldown is refused: the default cooldown is used and the warning names the value")
        void negativeCooldownIsRefusedAndNamed() throws IOException {
            File file = kitFileWith("cd", "cooldown: -3600\nreBuyable: true\n");

            KitDefinition kit = service.parseKitFile(file);

            assertThat(kit).isNotNull();
            assertThat(kit.getCooldown()).isEqualTo(0L);
            assertThat(kit.isReBuyable()).isTrue();
            ArgumentCaptor<String> warned = ArgumentCaptor.forClass(String.class);
            verify(mockLogger).warn(warned.capture());
            assertThat(warned.getValue()).contains("cd").contains("cooldown").contains("-3600");
            verifyNoMoreInteractions(mockLogger);
        }

        @Test
        @DisplayName("each refused key is named on its own line, so a file with three negatives yields three warnings")
        void everyNegativeKeyIsNamed() throws IOException {
            File file = kitFileWith("allbad", "price: -1.5\nlevelRequired: -2\ncooldown: -3\n");

            KitDefinition kit = service.parseKitFile(file);

            assertThat(kit).isNotNull();
            ArgumentCaptor<String> warned = ArgumentCaptor.forClass(String.class);
            verify(mockLogger, times(3)).warn(warned.capture());
            assertThat(warned.getAllValues()).anySatisfy(w -> assertThat(w).contains("price").contains("-1.5"));
            assertThat(warned.getAllValues()).anySatisfy(w -> assertThat(w).contains("levelRequired").contains("-2"));
            assertThat(warned.getAllValues()).anySatisfy(w -> assertThat(w).contains("cooldown").contains("-3"));
        }

        @org.junit.jupiter.params.ParameterizedTest
        @org.junit.jupiter.params.provider.CsvSource({".nan,NaN", ".inf,Infinity", "-.inf,-Infinity"})
        void nonFiniteValuesAreRefusedAndNamed(String yaml, String value) throws IOException {
            File file = kitFileWith("invalid", "price: " + yaml + "\nlevelRequired: " + yaml + "\ncooldown: " + yaml + "\n");

            KitDefinition kit = service.parseKitFile(file);

            assertThat(kit.getPrice()).isZero();
            assertThat(kit.getLevelRequired()).isZero();
            assertThat(kit.getCooldown()).isZero();
            ArgumentCaptor<String> warned = ArgumentCaptor.forClass(String.class);
            verify(mockLogger, times(3)).warn(warned.capture());
            for (String key : new String[]{"price", "levelRequired", "cooldown"}) {
                assertThat(warned.getAllValues()).anySatisfy(w -> assertThat(w).contains("invalid", key, value));
            }
        }

        @Test
        @DisplayName("a value that is not a number is refused the same way: quoted \"250\", words, a boolean - the default is used and the warning names the value")
        void nonNumericValuesAreRefusedAndNamed() throws IOException {
            KitDefinition quoted = service.parseKitFile(kitFileWith("quoted", "price: \"250\"\n"));
            KitDefinition words = service.parseKitFile(kitFileWith("words", "cooldown: 1h\nlevelRequired: ten\n"));
            KitDefinition flag = service.parseKitFile(kitFileWith("flag", "price: yes\n"));

            assertThat(quoted.getPrice()).isEqualTo(0.0);
            assertThat(words.getCooldown()).isEqualTo(0L);
            assertThat(words.getLevelRequired()).isEqualTo(0);
            assertThat(flag.getPrice()).isEqualTo(0.0);
            ArgumentCaptor<String> warned = ArgumentCaptor.forClass(String.class);
            verify(mockLogger, times(4)).warn(warned.capture());
            assertThat(warned.getAllValues()).anySatisfy(w -> assertThat(w).contains("quoted").contains("price").contains("250"));
            assertThat(warned.getAllValues()).anySatisfy(w -> assertThat(w).contains("words").contains("cooldown").contains("1h"));
            assertThat(warned.getAllValues()).anySatisfy(w -> assertThat(w).contains("words").contains("levelRequired").contains("ten"));
            assertThat(warned.getAllValues()).anySatisfy(w -> assertThat(w).contains("flag").contains("price").contains("true"));
        }

        @Test
        @DisplayName("control: a key that is absent or empty is the default without a warning")
        void absentKeysAreTheDefaultSilently() throws IOException {
            KitDefinition absent = service.parseKitFile(kitFileWith("absent", "icon: CHEST\n"));
            KitDefinition empty = service.parseKitFile(kitFileWith("empty", "price:\ncooldown:\n"));

            assertThat(absent.getPrice()).isEqualTo(0.0);
            assertThat(empty.getPrice()).isEqualTo(0.0);
            assertThat(empty.getCooldown()).isEqualTo(0L);
            verifyNoInteractions(mockLogger);
        }

        @Test
        @DisplayName("control: zero and positive values load as written, with no warning")
        void zeroAndPositiveValuesAreKept() throws IOException {
            KitDefinition zero = service.parseKitFile(kitFileWith("zero", "price: 0\nlevelRequired: 0\ncooldown: 0\n"));
            KitDefinition positive = service.parseKitFile(
                    kitFileWith("positive", "price: 12.5\nlevelRequired: 4\ncooldown: 90\n"));

            assertThat(zero.getPrice()).isEqualTo(0.0);
            assertThat(zero.getLevelRequired()).isEqualTo(0);
            assertThat(zero.getCooldown()).isEqualTo(0L);
            assertThat(positive.getPrice()).isEqualTo(12.5);
            assertThat(positive.getLevelRequired()).isEqualTo(4);
            assertThat(positive.getCooldown()).isEqualTo(90L);
            verifyNoInteractions(mockLogger);
        }

        @Test
        @DisplayName("the warning reaches the console when the kit is loaded by loadKits() as well")
        void loadKitsWarns() throws IOException {
            kitFileWith("viaload", "price: -9\n");

            service.loadKits();

            assertThat(service.getKit("viaload")).isNotNull();
            verify(mockLogger).warn(contains("viaload"));
        }
    }

    // =========================================================================
    // SaveKitItems Filter Tests
    // =========================================================================
    @Nested
    @DisplayName("SaveKitItems Filter Tests")
    class SaveKitItemsFilterTests {

        /** A kit loaded from its own file, as the kit editor always edits one. */
        private KitServiceImpl spyServiceWithKitFile(String name) throws IOException {
            createKitFileWithItems(name, "old");
            return spy(createService());
        }

        private String itemsOnDisk(String name) {
            return YamlConfiguration.loadConfiguration(new File(tempDir, "kits/" + name + ".yml")).getString("items");
        }

        @Test
        @DisplayName("saveKitItems filters out null items before serializing")
        void filtersNullItems() throws Exception {
            KitServiceImpl spyService = spyServiceWithKitFile("filtertest");

            ItemStack stone = mock(ItemStack.class);
            when(stone.getType()).thenReturn(Material.STONE);

            // Pass array with null items
            ItemStack[] items = new ItemStack[]{null, stone, null};

            doReturn("serialized").when(spyService).serializeItems(argThat(arr -> arr.length == 1));
            KitService.SaveResult result = spyService.saveKitItems("filtertest", items);

            assertThat(result).isEqualTo(KitService.SaveResult.SUCCESS);
            assertThat(itemsOnDisk("filtertest")).isEqualTo("serialized");
        }

        @Test
        @DisplayName("saveKitItems filters out AIR items before serializing")
        void filtersAirItems() throws Exception {
            KitServiceImpl spyService = spyServiceWithKitFile("filterair");

            ItemStack air = mock(ItemStack.class);
            when(air.getType()).thenReturn(Material.AIR);
            ItemStack diamond = mock(ItemStack.class);
            when(diamond.getType()).thenReturn(Material.DIAMOND);

            ItemStack[] items = new ItemStack[]{air, diamond, air};

            doReturn("serialized").when(spyService).serializeItems(argThat(arr -> arr.length == 1));
            KitService.SaveResult result = spyService.saveKitItems("filterair", items);

            assertThat(result).isEqualTo(KitService.SaveResult.SUCCESS);
            assertThat(itemsOnDisk("filterair")).isEqualTo("serialized");
        }

        @Test
        @DisplayName("saveKitItems returns FAILED and writes nothing when serialization returns null")
        void returnsFalseWhenSerializeFails() throws Exception {
            KitServiceImpl spyService = spyServiceWithKitFile("serfail");
            byte[] before = Files.readAllBytes(new File(tempDir, "kits/serfail.yml").toPath());

            ItemStack stone = mock(ItemStack.class);
            when(stone.getType()).thenReturn(Material.STONE);

            ItemStack[] items = new ItemStack[]{stone};

            doReturn(null).when(spyService).serializeItems(any(ItemStack[].class));
            KitService.SaveResult result = spyService.saveKitItems("serfail", items);

            assertThat(result).isEqualTo(KitService.SaveResult.FAILED);
            assertThat(Files.readAllBytes(new File(tempDir, "kits/serfail.yml").toPath())).isEqualTo(before);
            assertThat(spyService.getKit("serfail").getItems()).isEqualTo("old");
        }

        @Test
        @DisplayName("saveKitItems updates kit items field on success")
        void updatesKitItemsField() throws Exception {
            KitServiceImpl spyService = spyServiceWithKitFile("updatefield");
            KitDefinition kit = spyService.getKit("updatefield");
            assertThat(kit.getItems()).isEqualTo("old");

            ItemStack stone = mock(ItemStack.class);
            when(stone.getType()).thenReturn(Material.STONE);

            doReturn("newbase64").when(spyService).serializeItems(any(ItemStack[].class));

            spyService.saveKitItems("updatefield", new ItemStack[]{stone});

            assertThat(kit.getItems()).isEqualTo("newbase64");
            assertThat(itemsOnDisk("updatefield")).isEqualTo("newbase64");
        }

        @Test
        @DisplayName("saveKitItems writes the serialized items into the kit's own file")
        void writesTheItemsIntoTheKitsFile() throws Exception {
            KitServiceImpl spyService = spyServiceWithKitFile("delegate");

            ItemStack stone = mock(ItemStack.class);
            when(stone.getType()).thenReturn(Material.STONE);

            doReturn("data").when(spyService).serializeItems(any(ItemStack[].class));

            KitService.SaveResult result = spyService.saveKitItems("delegate", new ItemStack[]{stone});

            assertThat(result).isEqualTo(KitService.SaveResult.SUCCESS);
            assertThat(new File(tempDir, "kits").list()).containsExactly("delegate.yml");
            assertThat(itemsOnDisk("delegate")).isEqualTo("data");
        }

        @Test
        @DisplayName("saveKitItems with all null/air items passes empty array to serialize")
        void allNullAirItems() throws Exception {
            KitServiceImpl spyService = spyServiceWithKitFile("allnull");

            ItemStack air = mock(ItemStack.class);
            when(air.getType()).thenReturn(Material.AIR);

            ItemStack[] items = new ItemStack[]{null, air, null};

            doReturn("emptyser").when(spyService).serializeItems(argThat(arr -> arr.length == 0));

            KitService.SaveResult result = spyService.saveKitItems("allnull", items);

            assertThat(result).isEqualTo(KitService.SaveResult.SUCCESS);
            assertThat(itemsOnDisk("allnull")).isEqualTo("emptyser");
        }
    }

    // =========================================================================
    // CopyExampleKit Tests
    // =========================================================================
    @Nested
    @DisplayName("CopyExampleKit Tests")
    class CopyExampleKitTests {

        @Test
        @DisplayName("copyExampleKit is called when kits folder does not exist")
        void calledWhenFolderCreated() {
            // When kits folder doesn't exist, loadKits() creates it and calls copyExampleKit
            // The resource won't exist in test context, but the method should handle null gracefully
            service = createService();

            File kitsFolder = new File(tempDir, "kits");
            assertThat(kitsFolder).exists();
        }

        @Test
        @DisplayName("a failed copy of the example kit is logged in the server's language (zh)")
        void copyFailureIsLoggedInTheServersLanguage() throws Exception {
            service = createService();
            File notAFolder = new File(tempDir, "not-a-folder");
            assertThat(notAFolder.createNewFile()).isTrue();
            java.lang.reflect.Method copy = KitServiceImpl.class.getDeclaredMethod("copyExampleKit", File.class);
            copy.setAccessible(true); // NOPMD - private helper, reached to drive its failure branch

            copy.invoke(service, notAFolder);

            ArgumentCaptor<String> line = ArgumentCaptor.forClass(String.class);
            verify(mockLogger, atLeastOnce()).warn(line.capture());
            assertThat(line.getAllValues()).anyMatch(l -> l.startsWith(String.format(zh("kits.log.example_copy_failed"), "")));
        }

        @Test
        @DisplayName("copyExampleKit handles missing resource stream gracefully")
        void handlesMissingResource() {
            // loadKits -> kits folder doesn't exist -> mkdirs + copyExampleKit
            // The test classloader won't have kits/starter.yml, so InputStream is null
            // Should not throw exception
            service = createService();

            File starterFile = new File(tempDir, "kits/starter.yml");
            // Should not crash -- either the file exists or it doesn't depending on resources
        }
    }

    // =========================================================================
    // The example kit follows the server's language (UltiKits/UltiKits#33)
    // =========================================================================
    /**
     * The example kit is copied once, when the kits folder does not exist yet. It used to be one file
     * with a Chinese name and lore whatever {@code language} said; the maintainer's decision
     * (2026-09-25) is one example per language, the one matching {@code language} copied at first
     * start, and existing installs left as they are.
     */
    @Nested
    @DisplayName("Example kit language tests")
    class ExampleKitLanguageTests {

        private YamlConfiguration firstStartExample(String language) {
            catalogue.language(language);
            service = createService();
            File example = new File(tempDir, "kits/starter.yml");
            assertThat(example).as("the example kit was copied at first start").exists();
            return YamlConfiguration.loadConfiguration(example);
        }

        private boolean hasCjk(String text) {
            return text.codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN);
        }

        @Test
        @DisplayName("language: en copies an English example kit")
        void englishServerGetsTheEnglishExample() {
            YamlConfiguration example = firstStartExample("en");

            assertThat(example.getString("displayName")).isEqualTo("&aStarter Kit");
            assertThat(example.getStringList("description")).isNotEmpty().noneMatch(this::hasCjk);
        }

        @Test
        @DisplayName("language: zh copies the Chinese example kit")
        void chineseServerGetsTheChineseExample() {
            YamlConfiguration example = firstStartExample("zh");

            assertThat(example.getString("displayName")).isEqualTo("&a新手礼包");
            assertThat(example.getStringList("description")).isNotEmpty().allMatch(this::hasCjk);
        }

        @Test
        @DisplayName("a language this module does not ship falls back to the English example, as its messages do")
        void unsupportedLanguageFallsBackToEnglish() {
            YamlConfiguration example = firstStartExample("fr");

            assertThat(example.getString("displayName")).isEqualTo("&aStarter Kit");
        }

        @Test
        @DisplayName("an existing kits folder is left as it is: nothing is copied")
        void existingInstallIsUntouched() throws Exception {
            File kitsFolder = new File(tempDir, "kits");
            assertThat(kitsFolder.mkdirs()).isTrue();
            File own = new File(kitsFolder, "own.yml");
            Files.write(own.toPath(), "displayName: \"&fOwn\"\n".getBytes(StandardCharsets.UTF_8));
            catalogue.language("en");

            service = createService();

            assertThat(kitsFolder.list()).containsExactly("own.yml");
        }
    }

    // =========================================================================
    // ClaimKit Deserialization Edge Cases
    // =========================================================================
    @Nested
    @DisplayName("ClaimKit Deserialization Edge Cases")
    class ClaimKitDeserializationTests {

        private Player player;
        private PlayerInventory inventory;

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();

            player = createMockPlayer();
            inventory = player.getInventory();
            when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);
        }

        @Test
        @DisplayName("claimKit returns EMPTY_KIT when deserialization returns empty array")
        void emptyArrayFromDeserialize() throws Exception {
            KitDefinition kit = createTestKit("emptyresult");
            kit.setItems("someBase64Data");
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            doReturn(new ItemStack[0]).when(spyService).readItems(any());

            KitService.ClaimResult result = spyService.claimKit(player, "emptyresult");
            assertThat(result).isEqualTo(KitService.ClaimResult.EMPTY_KIT);
        }

        @Test
        @DisplayName("claimKit returns EMPTY_KIT when deserialization returns null")
        void nullFromDeserialize() throws Exception {
            KitDefinition kit = createTestKit("nullresult");
            kit.setItems("someBase64Data");
            injectKit(service, kit);

            KitServiceImpl spyService = spy(service);
            injectKit(spyService, kit);

            doReturn(null).when(spyService).readItems(any());

            KitService.ClaimResult result = spyService.claimKit(player, "nullresult");
            assertThat(result).isEqualTo(KitService.ClaimResult.EMPTY_KIT);
        }
    }

    // =========================================================================
    // CreateKit Serialization Error Tests
    // =========================================================================
    @Nested
    @DisplayName("CreateKit Serialization Error Tests")
    class CreateKitSerializationTests {

        private Player player;
        private PlayerInventory inventory;

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();

            player = createMockPlayer();
            inventory = player.getInventory();
        }

        @Test
        @DisplayName("createKit returns ERROR when serialization fails")
        void serializationFails() throws Exception {
            ItemStack stone = mock(ItemStack.class);
            when(stone.getType()).thenReturn(Material.STONE);
            ItemStack[] contents = new ItemStack[]{stone};
            when(inventory.getStorageContents()).thenReturn(contents);

            KitServiceImpl spyService = spy(service);
            doReturn(null).when(spyService).serializeItems(any(ItemStack[].class));

            KitService.CreateResult result = spyService.createKit(player, "failser");
            assertThat(result).isEqualTo(KitService.CreateResult.ERROR);
        }

        @Test
        @DisplayName("createKit returns ERROR when createKitFile fails")
        void saveToFileFails() throws Exception {
            ItemStack stone = mock(ItemStack.class);
            when(stone.getType()).thenReturn(Material.STONE);
            ItemStack[] contents = new ItemStack[]{stone};
            when(inventory.getStorageContents()).thenReturn(contents);

            KitServiceImpl spyService = spy(service);
            doReturn("data").when(spyService).serializeItems(any(ItemStack[].class));
            doReturn(false).when(spyService).createKitFile(anyString(), any(KitDefinition.class));

            KitService.CreateResult result = spyService.createKit(player, "savefail");
            assertThat(result).isEqualTo(KitService.CreateResult.ERROR);
        }

        @Test
        @DisplayName("createKit sets icon from first valid item material")
        void setsIconFromFirstItem() throws Exception {
            ItemStack diamond = mock(ItemStack.class);
            when(diamond.getType()).thenReturn(Material.DIAMOND_SWORD);
            ItemStack stone = mock(ItemStack.class);
            when(stone.getType()).thenReturn(Material.STONE);
            ItemStack[] contents = new ItemStack[]{diamond, stone};
            when(inventory.getStorageContents()).thenReturn(contents);

            KitServiceImpl spyService = spy(service);
            doReturn("serialized").when(spyService).serializeItems(any(ItemStack[].class));
            doReturn(true).when(spyService).createKitFile(anyString(), any(KitDefinition.class));

            KitService.CreateResult result = spyService.createKit(player, "icontest");
            assertThat(result).isEqualTo(KitService.CreateResult.SUCCESS);

            ArgumentCaptor<KitDefinition> captor = ArgumentCaptor.forClass(KitDefinition.class);
            verify(spyService).createKitFile(eq("icontest"), captor.capture());
            assertThat(captor.getValue().getIcon()).isEqualTo("DIAMOND_SWORD");
        }

        @Test
        @DisplayName("createKit sets displayName with original casing")
        void setsDisplayNameWithOriginalCase() throws Exception {
            ItemStack stone = mock(ItemStack.class);
            when(stone.getType()).thenReturn(Material.STONE);
            ItemStack[] contents = new ItemStack[]{stone};
            when(inventory.getStorageContents()).thenReturn(contents);

            KitServiceImpl spyService = spy(service);
            doReturn("serialized").when(spyService).serializeItems(any(ItemStack[].class));
            doReturn(true).when(spyService).createKitFile(anyString(), any(KitDefinition.class));

            spyService.createKit(player, "MyNewKit");

            ArgumentCaptor<KitDefinition> captor = ArgumentCaptor.forClass(KitDefinition.class);
            verify(spyService).createKitFile(eq("mynewkit"), captor.capture());
            assertThat(captor.getValue().getDisplayName()).isEqualTo("&fMyNewKit");
        }

        @Test
        @DisplayName("createKit adds kit to internal map on success")
        void addsToInternalMap() throws Exception {
            ItemStack stone = mock(ItemStack.class);
            when(stone.getType()).thenReturn(Material.STONE);
            ItemStack[] contents = new ItemStack[]{stone};
            when(inventory.getStorageContents()).thenReturn(contents);

            KitServiceImpl spyService = spy(service);
            doReturn("serialized").when(spyService).serializeItems(any(ItemStack[].class));
            doReturn(true).when(spyService).createKitFile(anyString(), any(KitDefinition.class));

            KitService.CreateResult result = spyService.createKit(player, "added");
            assertThat(result).isEqualTo(KitService.CreateResult.SUCCESS);
            assertThat(spyService.getKit("added")).isNotNull();
        }

        @Test
        @DisplayName("createKit filters out air and null from inventory before serializing")
        void filtersInventoryContents() throws Exception {
            ItemStack air = mock(ItemStack.class);
            when(air.getType()).thenReturn(Material.AIR);
            ItemStack stone = mock(ItemStack.class);
            when(stone.getType()).thenReturn(Material.STONE);
            ItemStack[] contents = new ItemStack[]{null, air, stone, null};
            when(inventory.getStorageContents()).thenReturn(contents);

            KitServiceImpl spyService = spy(service);
            doReturn("data").when(spyService).serializeItems(argThat(arr -> arr.length == 1));
            doReturn(true).when(spyService).createKitFile(anyString(), any(KitDefinition.class));

            KitService.CreateResult result = spyService.createKit(player, "filtered");
            assertThat(result).isEqualTo(KitService.CreateResult.SUCCESS);
        }
    }

    // =========================================================================
    // ParseKitFile Exception Tests
    // =========================================================================
    @Nested
    @DisplayName("ParseKitFile Exception Tests")
    class ParseKitFileExceptionTests {

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();
        }

        @Test
        @DisplayName("parseKitFile returns null for corrupted YAML file")
        void returnsNullForCorruptedFile() throws IOException {
            File kitsFolder = new File(tempDir, "kits");
            File kitFile = new File(kitsFolder, "corrupt.yml");

            FileWriter writer = new FileWriter(kitFile);
            writer.write("invalid: yaml: [\n  bad: [[\n");
            writer.close();

            KitDefinition result = service.parseKitFile(kitFile);
            // May return a kit with defaults or null depending on snakeyaml parsing
            // The key is it should not throw
        }

        @Test
        @DisplayName("a kit file that fails to load is logged in the server's language (zh)")
        void loadFailureIsLoggedInTheServersLanguage() throws IOException {
            File kitFile = new File(new File(tempDir, "kits"), "broken.yml");
            FileWriter writer = new FileWriter(kitFile);
            writer.write("icon: CHEST\n");
            writer.close();
            // Any exception inside the parse lands in the same catch; this one is the cheapest to cause.
            messages = spy(messages);
            doThrow(new IllegalStateException("boom")).when(messages).key("kits.kit.default_display_name");
            service = createService();
            clearInvocations(mockLogger);

            assertThat(service.parseKitFile(kitFile)).isNull();

            verify(mockLogger).warn(String.format(zh("kits.log.load_failed"), "broken.yml", "boom"));
        }

        @Test
        @DisplayName("parseKitFile returns kit with default permission when not specified")
        void defaultPermission() throws IOException {
            File kitsFolder = new File(tempDir, "kits");
            File kitFile = new File(kitsFolder, "noperm.yml");

            FileWriter writer = new FileWriter(kitFile);
            writer.write("displayName: \"&aTest\"\nicon: CHEST\n");
            writer.close();

            KitDefinition result = service.parseKitFile(kitFile);
            assertThat(result).isNotNull();
            assertThat(result.getPermission()).isEqualTo("");
        }

        @Test
        @DisplayName("parseKitFile returns kit with empty description when not specified")
        void defaultDescription() throws IOException {
            File kitsFolder = new File(tempDir, "kits");
            File kitFile = new File(kitsFolder, "nodesc.yml");

            FileWriter writer = new FileWriter(kitFile);
            writer.write("displayName: \"&aTest\"\nicon: CHEST\n");
            writer.close();

            KitDefinition result = service.parseKitFile(kitFile);
            assertThat(result).isNotNull();
            assertThat(result.getDescription()).isEmpty();
        }

        @Test
        @DisplayName("parseKitFile returns kit with empty player commands when not specified")
        void defaultPlayerCommands() throws IOException {
            File kitsFolder = new File(tempDir, "kits");
            File kitFile = new File(kitsFolder, "nocmds.yml");

            FileWriter writer = new FileWriter(kitFile);
            writer.write("displayName: \"&aTest\"\n");
            writer.close();

            KitDefinition result = service.parseKitFile(kitFile);
            assertThat(result).isNotNull();
            assertThat(result.getPlayerCommands()).isEmpty();
            assertThat(result.getConsoleCommands()).isEmpty();
        }
    }

    // =========================================================================
    // ValidateClaim Detail Tests
    // =========================================================================
    @Nested
    @DisplayName("ValidateClaim Detail Tests")
    class ValidateClaimDetailTests {

        private Player player;

        @BeforeEach
        void setUp() {
            new File(tempDir, "kits").mkdirs();
            service = createService();
            player = createMockPlayer();
        }

        @Test
        @DisplayName("validateClaim returns null when all checks pass and kit has items")
        void allChecksPassWithItems() throws Exception {
            KitDefinition kit = createTestKit("valid");
            kit.setItems("someBase64Data");
            kit.setPermission("");
            kit.setLevelRequired(0);
            kit.setPrice(0);
            injectKit(service, kit);

            KitService.ClaimResult result = service.validateClaim(player, kit);
            assertThat(result).isNull();
        }

        @Test
        @DisplayName("validateClaim returns EMPTY_KIT when kit has no items but passes other checks")
        void emptyKitAfterChecks() throws Exception {
            KitDefinition kit = createTestKit("noitems");
            kit.setItems("");
            kit.setPermission("");
            kit.setLevelRequired(0);
            kit.setPrice(0);
            injectKit(service, kit);

            KitService.ClaimResult result = service.validateClaim(player, kit);
            assertThat(result).isEqualTo(KitService.ClaimResult.EMPTY_KIT);
        }

        @Test
        @DisplayName("validateClaim returns EMPTY_KIT when items is null")
        void nullItemsAfterChecks() throws Exception {
            KitDefinition kit = createTestKit("nullitems");
            kit.setItems(null);
            kit.setPermission("");
            kit.setLevelRequired(0);
            kit.setPrice(0);
            injectKit(service, kit);

            KitService.ClaimResult result = service.validateClaim(player, kit);
            assertThat(result).isEqualTo(KitService.ClaimResult.EMPTY_KIT);
        }

        @Test
        @DisplayName("validateClaim returns NO_PERMISSION before checking level or economy")
        void permissionBeforeLevel() throws Exception {
            KitDefinition kit = createTestKit("permprio");
            kit.setPermission("kit.special");
            kit.setLevelRequired(100);
            kit.setPrice(9999);
            injectKit(service, kit);

            when(player.hasPermission("kit.special")).thenReturn(false);

            KitService.ClaimResult result = service.validateClaim(player, kit);
            assertThat(result).isEqualTo(KitService.ClaimResult.NO_PERMISSION);
        }
    }

    // =========================================================================
    // Enum Value Tests
    // =========================================================================
    @Nested
    @DisplayName("Enum Value Tests")
    class EnumValueTests {

        @Test
        @DisplayName("ClaimResult has all expected values")
        void claimResultValues() {
            assertThat(KitService.ClaimResult.values()).containsExactlyInAnyOrder(
                    KitService.ClaimResult.SUCCESS,
                    KitService.ClaimResult.NOT_FOUND,
                    KitService.ClaimResult.NO_PERMISSION,
                    KitService.ClaimResult.INSUFFICIENT_LEVEL,
                    KitService.ClaimResult.INSUFFICIENT_FUNDS,
                    KitService.ClaimResult.ALREADY_CLAIMED,
                    KitService.ClaimResult.ON_COOLDOWN,
                    KitService.ClaimResult.INVENTORY_FULL,
                    KitService.ClaimResult.EMPTY_KIT,
                    KitService.ClaimResult.PAYMENT_FAILED,
                    KitService.ClaimResult.SYSTEM_DISABLED,
                    KitService.ClaimResult.NOT_RECORDED,
                    KitService.ClaimResult.NOT_RECORDED_REFUND_FAILED,
                    KitService.ClaimResult.ECONOMY_UNAVAILABLE
            );
        }

        @Test
        @DisplayName("CreateResult has all expected values")
        void createResultValues() {
            assertThat(KitService.CreateResult.values()).containsExactlyInAnyOrder(
                    KitService.CreateResult.SUCCESS,
                    KitService.CreateResult.ALREADY_EXISTS,
                    KitService.CreateResult.INVALID_NAME,
                    KitService.CreateResult.EMPTY_INVENTORY,
                    KitService.CreateResult.ERROR,
                    KitService.CreateResult.FILE_CONFLICT,
                    KitService.CreateResult.NAME_HAS_PATH,
                    KitService.CreateResult.FILE_EXISTS
            );
        }
    }

    /** The zh text for {@code key}, or a marker naming the missing key so a failure shows the logged line. */
    private static String zh(String key) {
        String text = CatalogueText.entries("zh").get(key);
        return text == null ? "<lang/zh.json has no " + key + ">" : text;
    }
}
