package com.ultikits.plugins.kits.service;

import com.ultikits.plugins.kits.config.KitsConfig;
import com.ultikits.plugins.kits.entity.KitClaimData;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.Service;
import com.ultikits.ultitools.config.CrashSafeYamlFiles;
import com.ultikits.ultitools.config.OperatorFiles;
import com.ultikits.ultitools.exceptions.DataAccessException;
import com.ultikits.ultitools.interfaces.DataOperator;
import com.ultikits.ultitools.interfaces.impl.logger.PluginLogger;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.LocaleResolver;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.utils.EconomyUtils;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;
import org.yaml.snakeyaml.external.biz.base64Coder.Base64Coder;

import org.jetbrains.annotations.Nullable;
import java.io.*;
import java.math.BigInteger;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Clock;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * Implementation of KitService.
 * 礼包服务实现。
 */
@Service
public class KitServiceImpl implements KitService {

    /** The example kit copied when the jar ships none for the server's language. */
    private static final String EXAMPLE_KIT_FALLBACK = "kits/en/starter.yml";

    private final UltiToolsPlugin plugin;
    /**
     * The module's live configuration object, not a snapshot of its values. {@code ConfigManager}
     * re-reads the file into this same instance on {@code /ul reload}, so {@link #claimKit} reads
     * {@code enabled} at the moment a claim is attempted and a flip applies to the very next one.
     * <p>
     * 模块的实时配置对象（而非取值快照）；{@code /ul reload} 会把文件重新读入同一个实例。
     */
    private final KitsConfig config;
    private final Clock clock;
    private final Messages messages;
    private final LocaleResolver locales;
    private final Scheduler scheduler;
    private final PluginLogger logger;
    private final Map<String, KitDefinition> kits = new LinkedHashMap<>();
    /**
     * Kits whose refused-withdrawal warning has already been written this session, so the console
     * gets one line per kit rather than one per attempt. Claiming is player-triggered behind only
     * the browser's 200ms debounce, and {@code /kits claim} has no cooldown at all, so during an
     * economy outage the unthrottled form buries the log in the window an operator most needs to
     * read it. This follows the framework's own precedent - {@code EconomyUtils} emits exactly one
     * line per calling module per server session for the adjacent condition. Bounded by the size
     * of the kit catalogue, and cleared by {@link #loadKits()} so a reload re-arms it.
     * <p>
     * 每个礼包每个会话只记录一次扣款被拒的警告，避免经济系统故障时刷屏；重新加载礼包会重置。
     */
    private final Set<String> refusalWarnedKits = Collections.synchronizedSet(new LinkedHashSet<>());
    private DataOperator<KitClaimData> claimOperator;
    /**
     * How {@code addItem} fills an empty slot with an over-sized stack on this server, probed once at
     * construction (see {@link #probeEmptySlotCapacity}); {@link #fitsInStorage} counts empty slots by it.
     */
    private EmptySlotCapacity emptySlotCapacity;

    /**
     * How many of an over-sized stack the server's {@code addItem} puts into one empty slot.
     * <p>
     * 服务器 {@code addItem} 向空格放入超量物品堆时，每格最多放多少。
     */
    enum EmptySlotCapacity {
        /** The stack's own maximum, capped by the inventory's. */
        ITEM_MAX,
        /** The inventory's maximum, whatever the stack's own is. */
        INVENTORY_MAX
    }

    public KitServiceImpl(UltiToolsPlugin plugin, KitsConfig config, Clock clock, Messages messages,
                          LocaleResolver locales, Scheduler scheduler) {
        this.plugin = plugin;
        this.config = config;
        this.clock = clock;
        this.messages = messages;
        this.locales = locales;
        this.scheduler = scheduler;
        this.logger = plugin.getLogger();
        this.claimOperator = plugin.getDataOperator(KitClaimData.class);
        this.emptySlotCapacity = probeRunningServer();
        loadKits();
    }

    private String logText(String key, Arg... args) {
        return PlainTextComponentSerializer.plainText().serialize(messages.render(messages.key(key), Audience.empty(), args));
    }

    @Override
    public void loadKits() {
        kits.clear();
        refusalWarnedKits.clear();

        File kitsFolder = new File(plugin.getResourceFolderPath(), "kits");
        if (!kitsFolder.exists()) {
            kitsFolder.mkdirs();
            copyExampleKit(kitsFolder);
        }

        File[] files = kitsFolder.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files == null || files.length == 0) {
            logger.warn(logText("kits.log.no_kit_files"));
            return;
        }

        int loadedCount = 0;
        Map<String, List<File>> filesByKit = new LinkedHashMap<>();
        Map<String, File> loadedFrom = new HashMap<>();
        for (File file : files) {
            String kitName = kitNameOf(file);
            filesByKit.computeIfAbsent(kitName, name -> new ArrayList<>()).add(file);
            KitDefinition kit = parseKitFile(file);
            if (kit != null) {
                kit.setName(kitName);
                kits.put(kitName, kit);
                loadedFrom.put(kitName, file);
                loadedCount++;
            }
        }
        // Loading is unchanged when several files define one kit (the last one listed wins, as
        // before), but that kit is no longer saved or deleted, so the console names the files.
        for (Map.Entry<String, List<File>> entry : filesByKit.entrySet()) {
            File loaded = loadedFrom.get(entry.getKey());
            if (entry.getValue().size() > 1 && loaded != null) {
                logger.warn(logText("kits.log.kit_file_conflict", Arg.string("folder", String.valueOf(kitsFolder.getAbsolutePath())), Arg.string("kit", String.valueOf(entry.getKey())), Arg.string("files", String.valueOf(String.join(", ", fileNames(entry.getValue())))), Arg.string("loaded", String.valueOf(loaded.getName()))));
            }
        }

        logger.info(logText("kits.log.loaded_count", Arg.number("count", loadedCount)));
    }

    @Override
    public void reload() {
        loadKits();
    }

    @Nullable
    @Override
    public KitDefinition getKit(String name) {
        return kits.get(name.toLowerCase());
    }

    @Override
    public Collection<KitDefinition> getAllKits() {
        return Collections.unmodifiableCollection(kits.values());
    }

    @Override
    public List<KitDefinition> getAvailableKits(Player player) {
        return kits.values().stream()
                .filter(kit -> !kit.hasPermission() || player.hasPermission(kit.getPermission()))
                .collect(Collectors.toList());
    }

    @Override
    public List<String> getKitNames() {
        return new ArrayList<>(kits.keySet());
    }

    @Override
    public CreateResult createKit(Player player, String name) {
        String normalizedName = name.toLowerCase().trim();
        if (normalizedName.isEmpty() || normalizedName.length() > 32) {
            return CreateResult.INVALID_NAME;
        }
        // The name becomes kits/<name>.yml; a path in it would write outside the kits folder.
        if (nameHasPath(normalizedName)) {
            return CreateResult.NAME_HAS_PATH;
        }

        if (kits.get(normalizedName) != null) {
            return CreateResult.ALREADY_EXISTS;
        }
        // Files that load as this name but did not parse still decide which one the next reload
        // reads, so a name several of them share is refused like a save.
        if (!conflictingFiles(normalizedName).isEmpty()) {
            return CreateResult.FILE_CONFLICT;
        }
        // A create only ever creates: a file that already loads as this name (placed by hand without a
        // reload, or unreadable) is left as it is.
        if (!kitFileNames(normalizedName).isEmpty()) {
            return CreateResult.FILE_EXISTS;
        }

        // Filter out air and null items from player inventory
        ItemStack[] validItems = Arrays.stream(player.getInventory().getStorageContents())
                .filter(item -> item != null && item.getType() != Material.AIR)
                .toArray(ItemStack[]::new);

        if (validItems.length == 0) {
            return CreateResult.EMPTY_INVENTORY;
        }

        String serializedItems = serializeItems(validItems);
        if (serializedItems == null) {
            return CreateResult.ERROR;
        }

        // Create kit definition
        KitDefinition kit = new KitDefinition();
        kit.setName(normalizedName);
        kit.setDisplayName("&f" + name);
        kit.setIcon(validItems[0].getType().name());
        kit.setItems(serializedItems);

        // Save to YAML; the writer refuses a file that appeared after the checks above.
        if (!createKitFile(normalizedName, kit)) {
            if (!conflictingFiles(normalizedName).isEmpty()) {
                return CreateResult.FILE_CONFLICT;
            }
            return kitFileNames(normalizedName).isEmpty() ? CreateResult.ERROR : CreateResult.FILE_EXISTS;
        }

        kits.put(normalizedName, kit);
        return CreateResult.SUCCESS;
    }

    /**
     * Deletes a kit: its file first, then its catalogue entry, and the catalogue entry only when the
     * file is really gone.
     * <p>
     * {@link #loadKits()} rebuilds the catalogue from the files in the kits folder, so a kit whose
     * file survived a delete comes back on the next {@code /kits reload} or restart. Removing it from
     * the catalogue anyway - which this method used to do, discarding {@link File#delete()}'s result -
     * told the admin a kit was gone that would return, and a kit deleted because it was mispriced or
     * handed out something it should not was claimable again after the reload (UltiKits/UltiKits#23).
     * When the file cannot be removed the kit therefore stays loaded, the result says so, and a
     * console warning names the path so the operator can see which file and fix its permissions.
     * <p>
     * 先删文件，文件确实不在了才从目录中移除礼包；删除失败时保留礼包、返回失败并记录包含路径的警告。
     *
     * @param name the kit's name / 礼包名
     * @return the outcome, never null / 结果，不为 null
     */
    @Override
    public DeleteResult deleteKit(String name) {
        String normalizedName = name.toLowerCase().trim();
        if (kits.get(normalizedName) == null) {
            return DeleteResult.NOT_FOUND;
        }

        // Every file that loads as this kit, found the way loadKits maps files to names - not a
        // rebuilt "<name>.yml", which misses a hand-placed "VIP.yml" on a case-sensitive file system.
        List<File> kitFiles = kitFilesOf(normalizedName);
        if (kitFiles == null) {
            // The folder could not be listed, which is not the same as "no file": the kit's file may
            // still be there and load again on the next reload.
            logger.warn(logText("kits.log.kits_folder_unreadable", Arg.string("folder", String.valueOf(kitsFolder().getAbsolutePath())), Arg.string("kit", String.valueOf(normalizedName))));
            return DeleteResult.FILE_NOT_DELETED;
        }
        if (kitFiles.size() > 1) {
            // Deleting them one by one can stop part-way and leave a different file to load next
            // time, so none is removed until only one file defines the kit.
            return DeleteResult.FILE_CONFLICT;
        }
        boolean survived = false;
        for (File kitFile : kitFiles) {
            try {
                deleteKitFile(kitFile);
            } catch (NoSuchFileException gone) {
                // Another process removed it first: it is gone, which is what the admin asked for.
            } catch (IOException e) {
                // Any other reason is a failure. The delete reports it; no existence check is asked
                // afterwards, because in a folder the server may list but not search File#exists
                // answers false for a file that is still there.
                logger.warn(logText("kits.log.delete_file_failed", Arg.string("file", String.valueOf(kitFile.getAbsolutePath()))));
                survived = true;
            }
        }
        if (survived) {
            return DeleteResult.FILE_NOT_DELETED;
        }

        kits.remove(normalizedName);
        return DeleteResult.DELETED;
    }

    /**
     * The kit name a file in the kits folder loads as. The one mapping {@link #loadKits()},
     * {@link #deleteKit}, {@link #saveKitItems} and {@link #createKitFile} share, so "the kit's file" is decided in one place:
     * rebuilding a path from the kit's name missed a file whose name has capitals.
     * <p>
     * 文件对应的礼包名；加载、删除和保存共用这一映射。
     */
    static String kitNameOf(File file) {
        return file.getName().replace(".yml", "").toLowerCase();
    }

    /**
     * Every {@code .yml} file in the kits folder that loads as {@code kitName}: empty when none does, and
     * {@code null} when the folder could not be listed - a caller must not read a failed scan as "no file".
     */
    @Nullable
    private List<File> kitFilesOf(String kitName) {
        File[] files = listKitFiles(kitsFolder());
        if (files == null) {
            return null;
        }
        List<File> matches = new ArrayList<>();
        for (File file : files) {
            if (kitNameOf(file).equals(kitName)) {
                matches.add(file);
            }
        }
        return matches;
    }

    private File kitsFolder() {
        return new File(plugin.getResourceFolderPath(), "kits");
    }

    /**
     * Whether a kit name holds a path: a separator ({@code /} or {@code \\}) or {@code ..} anywhere. The
     * rule a sender is told; the file writer's own check ({@link #kitFileFor}) is the authoritative one.
     * <p>
     * 礼包名是否包含路径（分隔符或 {@code ..}）。
     */
    static boolean nameHasPath(String name) {
        return name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.contains("..");
    }

    /**
     * The file a new kit named {@code name} is written to - {@code <name>.yml} directly in the kits
     * folder - or {@code null} when that file would be anywhere else. This is the one place a kit name
     * becomes a path; every other file this module opens comes from listing the kits folder.
     */
    @Nullable
    private File kitFileFor(String name) {
        Path folder = kitsFolder().getAbsoluteFile().toPath().normalize();
        Path file;
        try {
            file = folder.resolve(name + ".yml").normalize();
        } catch (InvalidPathException notAPath) {
            // A name the platform cannot make a path of (a NUL; * or ? on Windows).
            return null;
        }
        if (!folder.equals(file.getParent())) {
            return null;
        }
        return file.toFile();
    }

    /**
     * Lists the kit files in a folder: empty when the folder does not exist, {@code null} when it exists
     * but cannot be listed. Read through {@link Files#newDirectoryStream}, which says why a listing
     * failed, because {@link File#listFiles} answers {@code null} for both - and a missing folder holds
     * no file, while an unreadable one may. A seam, package-private so a test can make the listing fail
     * without depending on file permissions.
     * <p>
     * 列出文件夹中的礼包文件：文件夹不存在时为空，存在但无法读取时为 {@code null}。包级可见，供测试模拟读取失败。
     */
    @Nullable
    File[] listKitFiles(File folder) {
        List<File> files = new ArrayList<>();
        try (DirectoryStream<Path> stream =
                     Files.newDirectoryStream(folder.toPath(), path -> path.getFileName().toString().endsWith(".yml"))) {
            for (Path path : stream) {
                files.add(path.toFile());
            }
        } catch (NoSuchFileException missing) {
            return new File[0];
        } catch (IOException | DirectoryIteratorException e) {
            return null;
        }
        return files.toArray(new File[0]);
    }

    /**
     * Deletes one kit file through {@link Files#delete}, which says why it failed instead of answering
     * {@code false}: {@link NoSuchFileException} when the file is already gone, another
     * {@link IOException} when it could not be removed. A seam, package-private so a test can make the
     * deletion fail: a permission-based test is not one, because a build running as root deletes a
     * read-only file.
     * <p>
     * 通过 {@link Files#delete} 删除单个礼包文件，失败时给出原因；包级可见，供测试模拟删除失败。
     *
     * @param kitFile the file to delete / 要删除的文件
     * @throws IOException when the file could not be deleted / 无法删除时抛出
     */
    void deleteKitFile(File kitFile) throws IOException {
        Files.delete(kitFile.toPath());
    }

    /**
     * Writes a kit's item contents, and the only place in this module that does - the kit editor's
     * Save button is its single caller.
     * <p>
     * The master switch is enforced here for the same reason it is enforced in {@link #claimKit}:
     * the editor GUI outlives the {@code /kits edit} command that opened it, so a check at that
     * command has already passed by the time Save is pressed and cannot stop a write while the
     * system is off. Guarding the gateway covers the editor and any writer added later.
     * <p>
     * <b>Why it cannot overwrite operator content.</b> A kit file is created by the operator, and an
     * explicit edit writes only the part it edits (maintainer decision of 2026-10-04, "what code may
     * write, by file type"): this writes the kit's {@code items} key and nothing else, through the
     * framework's {@link CrashSafeYamlFiles#write}, or {@link OperatorFiles#write} only for unsupported ACL/POSIX
     * filesystems, against the file exactly as the kit was loaded from it.
     * The framework publishes the file only when every other line - comments, other keys, unknown keys,
     * values this module replaced in memory when it loaded them - is byte-identical to that snapshot and
     * the file still holds the snapshot's bytes. A file edited, replaced or deleted since the load
     * answers {@link SaveResult#FILE_CHANGED_ON_DISK}; one the framework cannot write that way (YAML
     * anchors, a layout it cannot keep) answers {@link SaveResult#REFUSED}. Either way nothing is
     * written and the live kit keeps the items the file holds (UltiKits/UltiKits#43).
     * <p>
     * 保存入口处执行总开关。只写该礼包的 {@code items}，并且只在文件仍是加载时的内容时写入；文件中的注释、
     * 其他键和加载时被替换的值保持原样；文件在加载后被改过或无法安全写入时什么也不写。
     *
     * @param kitName the kit to write / 目标礼包名
     * @param items   its new contents / 新的物品内容
     * @return the outcome, never null / 结果，不为 null
     */
    @Override
    public SaveResult saveKitItems(String kitName, ItemStack[] items) {
        return saveKitItems(kitName, items, null, false);
    }

    @Override
    public SaveResult saveKitItems(String kitName, ItemStack[] items, @Nullable OperatorFiles.Snapshot source) {
        return saveKitItems(kitName, items, source, true);
    }

    private SaveResult saveKitItems(String kitName, ItemStack[] items, @Nullable OperatorFiles.Snapshot source,
                                    boolean againstEditorSnapshot) {
        if (!config.isEnabled()) {
            return SaveResult.SYSTEM_DISABLED;
        }

        KitDefinition kit = getKit(kitName);
        if (kit == null) {
            return againstEditorSnapshot ? SaveResult.FILE_CHANGED_ON_DISK : SaveResult.FAILED;
        }

        // Filter out null/air items
        ItemStack[] validItems = Arrays.stream(items)
                .filter(item -> item != null && item.getType() != Material.AIR)
                .toArray(ItemStack[]::new);

        String serialized = serializeItems(validItems);
        if (serialized == null) {
            return SaveResult.FAILED;
        }
        // Two files loading as one kit: writing one leaves the other to win or lose in directory
        // order, and writing both can stop half-way, so nothing is written until one file remains.
        if (!conflictingFiles(kit.getName()).isEmpty()) {
            return SaveResult.FILE_CONFLICT;
        }
        OperatorFiles.Snapshot current = kit.getLoadedFrom();
        if (againstEditorSnapshot && !sameSource(source, current)) {
            return SaveResult.FILE_CHANGED_ON_DISK;
        }
        return writeItems(kit, serialized, againstEditorSnapshot ? source : current);
    }

    private static boolean sameSource(@Nullable OperatorFiles.Snapshot source, @Nullable OperatorFiles.Snapshot current) {
        return source == current || (source != null && current != null && source.getFile().equals(current.getFile())
                && source.getFingerprint().equals(current.getFingerprint()));
    }

    /**
     * Writes {@code serialized} as the kit's {@code items} into the file the kit was loaded from, and
     * nothing else (see {@link #saveKitItems}). The live kit takes the new items only when the file did:
     * after any other outcome the editor reports it, so a claim must still hand out what the file holds.
     */
    private SaveResult writeItems(KitDefinition kit, String serialized, @Nullable OperatorFiles.Snapshot loadedFrom) {
        String name = kit.getName();
        if (loadedFrom == null) {
            // Keep the load-time reason: a later read cannot tell why the original snapshot was missing.
            if (kit instanceof LoadedKitDefinition && ((LoadedKitDefinition) kit).invalidUtf8) {
                logger.warn(logText("kits.log.save_invalid_utf8", Arg.string("kit", String.valueOf(name)), Arg.string("folder", String.valueOf(kitsFolder().getAbsolutePath()))));
            } else {
                logger.warn(logText("kits.log.save_unread_file", Arg.string("kit", String.valueOf(name)), Arg.string("folder", String.valueOf(kitsFolder().getAbsolutePath()))));
            }
            return SaveResult.REFUSED;
        }
        // A folder that cannot be listed gives no way to know whether a second file now loads as this
        // kit, and one that several files define has no single file to write.
        List<File> files = kitFilesOf(name);
        if (files == null) {
            logger.error(logText("kits.log.kits_folder_unreadable_save", Arg.string("folder", String.valueOf(kitsFolder().getAbsolutePath())), Arg.string("kit", String.valueOf(name))));
            return SaveResult.FAILED;
        }
        if (files.size() > 1) {
            return SaveResult.FILE_CONFLICT;
        }
        OperatorFiles.WriteResult result;
        String unsupported;
        try {
            unsupported = crashSafeUnsupportedReason(loadedFrom.getFile(), false);
            Map<List<String>, Object> edit = Collections.singletonMap(Collections.singletonList("items"), serialized);
            result = unsupported == null ? CrashSafeYamlFiles.write(loadedFrom, edit)
                    : OperatorFiles.write(loadedFrom, edit);
        } catch (IOException e) {
            logger.error(logText("kits.log.save_file_failed", Arg.string("kit", String.valueOf(name)), Arg.string("reason", String.valueOf(e.getClass().getSimpleName() + ": " + e.getMessage()))));
            return SaveResult.FAILED;
        }
        switch (result) {
            case WRITTEN:
            case UNCHANGED:
                if (unsupported != null) {
                    warnUnprotectedWrite(loadedFrom.getFile(), unsupported);
                }
                kit.setItems(serialized);
                // The next save is checked against the file as this one left it - but only a re-read that is this
                // save's own result is adopted. An operator's edit that landed between the write and this read would
                // otherwise become "the file as loaded" and the next save would write over it (local Codex run 2 on
                // PR #42). A read that fails or is not this save's result keeps the old snapshot, which no longer
                // matches the file, so the next save is refused (FILE_CHANGED_ON_DISK) and asks for a reload.
                OperatorFiles.Snapshot written = readSnapshot(loadedFrom.getFile());
                if (written != null && isOwnWrite(loadedFrom, written, serialized)) {
                    kit.setLoadedFrom(written);
                }
                return SaveResult.SUCCESS;
            case FILE_CHANGED:
                return SaveResult.FILE_CHANGED_ON_DISK;
            default:
                // The framework's WARNING names the file, the key and the reason.
                return SaveResult.REFUSED;
        }
    }

    /**
     * Selects the legacy writer only for the ACL/POSIX capability checks used by 6.4.0's strict publisher.
     * Its public REFUSED result has no reason code, so no refusal or publication exception is retried.
     * Attribute read errors propagate; absent/special/existing-create/read-only targets stay with the strict gate.
     * File-based APIs always use the default filesystem. Stage-only and native rename/link failures still fail closed.
     */
    @Nullable
    private String crashSafeUnsupportedReason(File file, boolean creating) throws IOException {
        Path target = file.toPath().toAbsolutePath();
        if (creating ? Files.exists(target, LinkOption.NOFOLLOW_LINKS)
                : !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS) || !Files.isWritable(target)) {
            return null;
        }
        if (!creating) {
            PosixFileAttributeView view = Files.getFileAttributeView(target,
                    PosixFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
            if (view != null && Collections.disjoint(view.readAttributes().permissions(), EnumSet.of(
                    PosixFilePermission.OWNER_WRITE, PosixFilePermission.GROUP_WRITE, PosixFilePermission.OTHERS_WRITE))) {
                return null;
            }
        }
        Path parent = target.getParent().toRealPath();
        String unsupported = unsupportedAttributes(parent);
        return unsupported != null || creating ? unsupported : unsupportedAttributes(parent.resolve(target.getFileName()));
    }

    @Nullable
    private String unsupportedAttributes(Path path) throws IOException {
        if (Files.getFileAttributeView(path, AclFileAttributeView.class, LinkOption.NOFOLLOW_LINKS) != null) {
            return logText("kits.log.crash_safe_acl_unsupported");
        }
        PosixFileAttributeView view = Files.getFileAttributeView(path,
                PosixFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
        if (view == null) {
            return logText("kits.log.crash_safe_posix_unsupported");
        }
        view.readAttributes(); // A permission or I/O failure is not evidence of unsupported attributes.
        return null;
    }

    private void warnUnprotectedWrite(File file, String reason) {
        logger.warn(logText("kits.log.write_without_crash_safety", Arg.string("file", String.valueOf(file.getAbsolutePath())), Arg.string("reason", String.valueOf(reason))));
    }

    /**
     * Whether {@code after} - the file re-read after a write of {@code items} against {@code before} - is that write's
     * own result: its {@code items} is {@code serialized} and every other value equals {@code before}'s. Compared as
     * values, because the write gate already keeps every byte outside {@code items}; what a later save must not do is
     * build on a value the kit in memory does not hold. An edit that changes only comments or layout in the window is
     * adopted, which is harmless: no save writes outside {@code items}.
     */
    private static boolean isOwnWrite(OperatorFiles.Snapshot before, OperatorFiles.Snapshot after, String serialized) {
        YamlConfiguration was = new YamlConfiguration();
        YamlConfiguration now = new YamlConfiguration();
        try {
            was.loadFromString(before.getText());
            now.loadFromString(after.getText());
        } catch (InvalidConfigurationException unparseable) {
            return false;
        }
        if (!serialized.equals(now.getString("items"))) {
            return false;
        }
        Set<String> keys = new HashSet<>(was.getKeys(true));
        keys.addAll(now.getKeys(true));
        keys.remove("items");
        for (String key : keys) {
            boolean section = was.isConfigurationSection(key) || now.isConfigurationSection(key);
            if (section ? was.isConfigurationSection(key) != now.isConfigurationSection(key)
                    : !Objects.equals(was.get(key), now.get(key))) {
                return false;
            }
        }
        return true;
    }

    /**
     * The file's text and fingerprint, or {@code null} when it cannot be read as UTF-8 text. A seam, package-private so
     * a test can put an operator's edit between the editor's write and the read that follows it.
     */
    @Nullable
    OperatorFiles.Snapshot readSnapshot(File file) {
        try {
            return OperatorFiles.read(file);
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    public List<String> conflictingFiles(String kitName) {
        List<File> files = kitFilesOf(kitName.toLowerCase().trim());
        if (files == null || files.size() < 2) {
            return Collections.emptyList();
        }
        return fileNames(files);
    }

    @Override
    public List<String> kitFileNames(String kitName) {
        List<File> files = kitFilesOf(kitName.toLowerCase().trim());
        return files == null ? Collections.emptyList() : fileNames(files);
    }

    private static List<String> fileNames(List<File> files) {
        List<String> names = new ArrayList<>();
        for (File file : files) {
            names.add(file.getName());
        }
        Collections.sort(names);
        return names;
    }

    /**
     * Claims a kit for a player. This method is the module's only gateway to a kit: {@code
     * deliverKit} is private with this as its single caller, and the item, command and claim-row
     * effects are reachable only from there.
     * <p>
     * The master switch ({@code config.yml: enabled}) is therefore enforced HERE and nowhere else
     * on the claim path. The two entry points that reach this method - {@code KitCommands} and the
     * browser's click handler - do not repeat the check; they render the {@link
     * ClaimResult#SYSTEM_DISABLED} this returns. That placement is deliberate and was chosen over
     * checking at each caller, because a guard repeated at N callers is only as good as whoever
     * remembers to add the N+1st: this module's own history has that enumeration coming up short
     * twice. Placed at the gateway, a caller added later cannot bypass the switch even by accident
     * (UltiKits/UltiKits#13).
     * <p>
     * 总开关只在这里执行一次。调用方不再各自检查，而是渲染本方法返回的 {@code SYSTEM_DISABLED}，
     * 这样将来新增的调用方无法绕过开关。
     *
     * @param player  the claiming player / 领取的玩家
     * @param kitName the kit's name / 礼包名
     * @return the outcome, never null / 领取结果，不为 null
     */
    @Override
    public ClaimResult claimKit(Player player, String kitName) {
        if (!config.isEnabled()) {
            return ClaimResult.SYSTEM_DISABLED;
        }

        KitDefinition kit = getKit(kitName);
        if (kit == null) {
            return ClaimResult.NOT_FOUND;
        }

        ClaimResult validationResult = validateClaim(player, kit);
        if (validationResult != null) {
            return validationResult;
        }

        ItemStack[] items = readItems(kit);
        if (items == null || items.length == 0) {
            return ClaimResult.EMPTY_KIT;
        }

        if (!fitsInStorage(player, items)) {
            return ClaimResult.INVENTORY_FULL;
        }

        return deliverKit(player, kit, items);
    }

    /**
     * Validates player eligibility to claim a kit.
     * Returns null if all checks pass, or the failure result.
     */
    @Nullable
    ClaimResult validateClaim(Player player, KitDefinition kit) {
        ClaimResult prereq = checkPrerequisites(player, kit);
        if (prereq != null) {
            return prereq;
        }
        ClaimResult cooldown = checkCooldown(player, kit);
        if (cooldown != null) {
            return cooldown;
        }
        return kit.hasItems() ? null : ClaimResult.EMPTY_KIT;
    }

    @Nullable
    private ClaimResult checkPrerequisites(Player player, KitDefinition kit) {
        if (kit.hasPermission() && !player.hasPermission(kit.getPermission())) {
            return ClaimResult.NO_PERMISSION;
        }
        if (kit.hasLevelRequirement() && player.getLevel() < kit.getLevelRequired()) {
            return ClaimResult.INSUFFICIENT_LEVEL;
        }
        if (!kit.isFree()) {
            // No provider means no balance to compare: saying "insufficient balance" would be untrue
            // and hide the missing economy from the player and the operator (UltiKits/UltiKits#32).
            if (!EconomyUtils.isAvailable()) {
                return ClaimResult.ECONOMY_UNAVAILABLE;
            }
            if (!EconomyUtils.has(player, kit.getPrice())) {
                return ClaimResult.INSUFFICIENT_FUNDS;
            }
        }
        return null;
    }

    @Nullable
    private ClaimResult checkCooldown(Player player, KitDefinition kit) {
        KitClaimData claim = getClaimData(player.getUniqueId(), kit.getName());
        if (claim == null) {
            return null;
        }
        if (kit.isOneTime()) {
            return ClaimResult.ALREADY_CLAIMED;
        }
        return getRemainingCooldown(player, kit) > 0 ? ClaimResult.ON_COOLDOWN : null;
    }

    /**
     * Whether the kit's stacks fit the player's storage slots, worked out the way {@code addItem} fills
     * them: each stack first tops up matching partial stacks ({@link ItemStack#isSimilar}) - those the
     * player holds and those an earlier stack of this kit started - and then takes empty slots, every
     * slot holding at most the stack's <b>own</b> maximum stack size ({@link ItemStack#getMaxStackSize()},
     * which reads a {@code max_stack_size} component), capped by the inventory's maximum when that is
     * lower - except that an EMPTY slot holds what this server's {@code addItem} puts there, which on Paper
     * 1.21.1 and earlier is the inventory's maximum whatever the stack's own is; {@link
     * #emptySlotCapacity}, probed at construction, says which (UltiKits/UltiKits#38).
     * <p>
     * One slot per stack was not the answer: a stack larger than its maximum - which another plugin, or
     * a component, can put into an inventory that {@code /kits create} then captures - is split across
     * several slots, so 128 cobblestone needs two; counting one let the claim pass, and {@code addItem}'s
     * leftovers were then discarded after the player had paid (UltiKits/UltiKits#24). Counting only
     * empty slots over-reserved instead, refusing a claim that fits into room left in a partial stack.
     * Anything this still gets wrong is dropped at the player's feet by {@link #giveOrDrop}, never
     * destroyed.
     * <p>
     * 按背包实际的放置方式判断能否放下：先补满相同物品的未满堆，再占用空格，每格上限为物品堆自身的最大堆叠数。
     */
    /** Sets how empty slots are counted; a seam for tests. */
    void useEmptySlotCapacity(EmptySlotCapacity capacity) {
        this.emptySlotCapacity = capacity;
    }

    /** The empty-slot capacity in use. */
    EmptySlotCapacity emptySlotCapacity() {
        return emptySlotCapacity;
    }

    /**
     * Works out how this server's {@code addItem} fills an empty slot with an over-sized stack: adds one
     * stack a single item larger than its maximum to an empty scratch inventory and reads how many landed
     * in the first slot. Paper 1.21.1 and earlier fill an empty slot up to the inventory's maximum (99 by
     * default since 1.20.5); Paper 1.21.4 up to the smaller of the item's and the inventory's
     * (UltiKits/UltiKits#38). An inventory maximum no larger than the item's makes the two the same, so
     * nothing is added.
     * <p>
     * 用临时背包探测服务器 {@code addItem} 向空格放入超量物品堆时每格的上限。
     *
     * @param scratch an empty inventory the probe may fill / 可供探测填充的空背包
     * @return the capacity {@code addItem} uses / 服务器使用的空格容量
     */
    static EmptySlotCapacity probeEmptySlotCapacity(org.bukkit.inventory.Inventory scratch) {
        ItemStack probe = new ItemStack(Material.COBBLESTONE);
        int itemMax = probe.getMaxStackSize();
        if (scratch.getMaxStackSize() <= itemMax) {
            return EmptySlotCapacity.ITEM_MAX;
        }
        probe.setAmount(itemMax + 1);
        scratch.addItem(probe);
        ItemStack first = scratch.getItem(0);
        return first != null && first.getAmount() > itemMax
                ? EmptySlotCapacity.INVENTORY_MAX : EmptySlotCapacity.ITEM_MAX;
    }

    /**
     * Probes the running server, or keeps {@link EmptySlotCapacity#ITEM_MAX} when there is none to probe
     * (a unit test) or the probe fails: that model can only refuse a claim that would fit, never pass one
     * that does not, and whatever it gets wrong is dropped at the player's feet rather than lost.
     */
    private static EmptySlotCapacity probeRunningServer() {
        if (Bukkit.getServer() == null) {
            return EmptySlotCapacity.ITEM_MAX;
        }
        try {
            return probeEmptySlotCapacity(Bukkit.createInventory(null, 9));
        } catch (RuntimeException e) {
            return EmptySlotCapacity.ITEM_MAX;
        }
    }

    private boolean fitsInStorage(Player player, ItemStack[] items) {
        ItemStack[] contents = player.getInventory().getStorageContents();
        int inventoryMax = player.getInventory().getMaxStackSize();
        ItemStack[] slots = new ItemStack[contents.length];
        int[] amounts = new int[contents.length];
        for (int i = 0; i < contents.length; i++) {
            ItemStack stack = contents[i];
            if (stack != null && stack.getType() != Material.AIR) {
                slots[i] = stack;
                amounts[i] = stack.getAmount();
            }
        }
        for (ItemStack item : items) {
            if (item == null) {
                continue;
            }
            int perSlot = Math.max(1, item.getMaxStackSize());
            if (inventoryMax > 0) {
                perSlot = Math.min(perSlot, inventoryMax);
            }
            // An empty slot holds what this server's addItem puts there: the capped item maximum, or on
            // Paper 1.21.1 and earlier the inventory's maximum (UltiKits/UltiKits#38).
            int perEmptySlot = emptySlotCapacity == EmptySlotCapacity.INVENTORY_MAX && inventoryMax > 0
                    ? inventoryMax : perSlot;
            int remaining = Math.max(1, item.getAmount());
            for (int i = 0; i < slots.length && remaining > 0; i++) {
                if (slots[i] != null && amounts[i] < perSlot && slots[i].isSimilar(item)) {
                    int moved = Math.min(perSlot - amounts[i], remaining);
                    amounts[i] += moved;
                    remaining -= moved;
                }
            }
            for (int i = 0; i < slots.length && remaining > 0; i++) {
                if (slots[i] == null) {
                    slots[i] = item;
                    amounts[i] = Math.min(perEmptySlot, remaining);
                    remaining -= amounts[i];
                }
            }
            if (remaining > 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Charges for the kit, records the claim, then delivers it. The order is the load-bearing part.
     * <p>
     * The price is taken <b>first</b> and its result checked, so a refused payment leaves nothing
     * half-applied - no claim record, no items, no reward commands. Paying after delivery was
     * rejected: undoing a delivery means reclaiming items the player may already have moved,
     * equipped or traded, which is not a compensation anyone can trust (UltiKits/UltiKits#20).
     * <p>
     * The claim record is written <b>second</b>, before anything is handed over, and a record that
     * cannot be written refuses the claim: the price is refunded, nothing is given, no command runs,
     * and the player is told to try again. This is the maintainer's decision of 2026-09-24 for a
     * one-time claim whose record cannot be written - write the record first, refuse on a failed
     * write, and for a paid kit keep the charge-first order and refund (UltiKits/UltiKits#26). The
     * previous order handed the items over first, and because {@link #getClaimData} re-reads the
     * table on every claim, a write that failed made a one-time kit claimable again at once. Both
     * write failures are caught: the checked {@code IllegalAccessException} {@code update} declares
     * and the unchecked {@code DataAccessException} the relational backends throw on any SQL error.
     * <p>
     * Then the items: every stack lands in the inventory or is dropped at the player's feet, never
     * discarded - {@link #claimKit} refuses before charging unless the slots each stack really needs
     * are free ({@link #fitsInStorage}), and {@code addItem}'s leftovers are dropped
     * (UltiKits/UltiKits#24). The reward commands are scheduled last, after the record, and run on the
     * next tick, because they are the step most likely to throw ({@code player.performCommand}
     * propagates a third-party executor's {@code CommandException}) and one may open or close an
     * inventory, which the click that started this claim must be finished with first. A reward command that does not run is reported, not undone - the
     * maintainer's decision of 2026-09-27 (UltiKits/UltiKits#25): the claim keeps its record and its
     * price. A warning names the player, the kit and the failed command so an operator can make it
     * good by hand. The player is also told which command failed if it was to run as the player.
     * Failures of commands run as the console are only logged.
     * <p>
     * What this order costs, as the decision accepted it: while the claim table cannot be written,
     * nobody can claim a kit; and if the refund fails too, the player has paid for nothing until an
     * operator refunds them by hand - the result says so to the player, never "nothing was charged",
     * and an ERROR names the player, the kit and the amount. A reward command that fails after the
     * record is not retried. On the JSON storage backend a write only reaches an in-memory cache that
     * a timer flushes to disk, so a disk failure there cannot be seen at claim time; that is the
     * framework's storage contract and is not changed here.
     * <p>
     * 顺序：先扣款并检查结果，再写入领取记录（写入失败则退款并拒绝领取），然后发放物品，最后执行奖励命令。
     * 命令失败时保留领取记录和扣款，并记录包含玩家、礼包和失败命令的警告，供管理员手动处理。
     * 以玩家身份运行的命令失败时，还会告知玩家哪条命令失败。以控制台身份运行的命令失败时只记录警告。
     *
     * @return {@link ClaimResult#PAYMENT_FAILED} when the price could not be withdrawn,
     *         {@link ClaimResult#NOT_RECORDED} or {@link ClaimResult#NOT_RECORDED_REFUND_FAILED} when
     *         the claim record could not be written, otherwise {@link ClaimResult#SUCCESS}
     */
    private ClaimResult deliverKit(Player player, KitDefinition kit, ItemStack[] items) {
        // No isAvailable() term here on purpose: it would short-circuit this whole condition to
        // false if the Vault provider were deregistered after checkPrerequisites ran, delivering
        // the paid kit free - the very outcome this guard exists to stop (UltiKits/UltiKits#20).
        // The framework's bridge already returns false when no provider is registered, so the
        // term bought nothing and could only turn a refusal into a giveaway.
        if (!kit.isFree() && !EconomyUtils.withdraw(player, kit.getPrice())) {
            // checkPrerequisites saw the player could afford this, so reaching here means the
            // balance moved in between, the economy rejected the transaction, or the provider went
            // away.
            warnRefusedWithdrawalOnce(player, kit);
            return ClaimResult.PAYMENT_FAILED;
        }
        if (!updateClaimData(player.getUniqueId(), kit.getName())) {
            return refuseUnrecordedClaim(player, kit);
        }
        giveOrDrop(player, items);
        executePlayerCommands(player, kit);
        executeConsoleCommands(player, kit);
        return ClaimResult.SUCCESS;
    }

    /**
     * Refuses a claim whose record could not be written, after the price - if any - was taken:
     * refunds it, and when the refund fails as well, logs an ERROR naming the player, the kit and
     * the amount so an operator can refund by hand, and returns a result whose reply does not claim
     * the money came back (UltiKits/UltiKits#26).
     * <p>
     * 领取记录写入失败时拒绝领取：退款；退款也失败时记录包含玩家、礼包和金额的错误日志。
     */
    private ClaimResult refuseUnrecordedClaim(Player player, KitDefinition kit) {
        if (kit.isFree() || refund(player, kit.getPrice())) {
            return ClaimResult.NOT_RECORDED;
        }
        logger.error(logText("kits.log.refund_failed", Arg.string("player", String.valueOf(player.getName())), Arg.string("kit", String.valueOf(kit.getName())), Arg.string("price", String.valueOf(kit.getPrice()))));
        return ClaimResult.NOT_RECORDED_REFUND_FAILED;
    }

    /** Returns the price to the player; an economy that throws counts as a failed refund. */
    private boolean refund(Player player, double amount) {
        try {
            return EconomyUtils.deposit(player, amount);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Adds each item to the player's inventory and drops whatever {@code addItem} hands back at the
     * player's location - each leftover exactly once, and only that player can pick it up - telling the
     * player when anything was dropped.
     * The module-wide precedent for items owed to a player: UltiMail's {@code ItemReturns#giveOrDrop}
     * and UltiTrade's {@code TradeService#giveOrDrop} (UltiKits/UltiKits#24).
     * <p>
     * 逐个发放物品；放不下的部分掉落在玩家脚下（每份只掉落一次，只有该玩家能捡起），并提示玩家。
     */
    private void giveOrDrop(Player player, ItemStack[] items) {
        boolean dropped = false;
        for (ItemStack item : items) {
            if (item == null) {
                // The claim is already recorded, so nothing here may throw half-way through.
                continue;
            }
            Map<Integer, ItemStack> leftovers = player.getInventory().addItem(item.clone());
            if (leftovers == null) {
                continue;
            }
            for (ItemStack leftover : leftovers.values()) {
                OwnedDrops.drop(player, leftover);
                dropped = true;
            }
        }
        if (dropped) {
            messages.send(player, messages.key("kits.claim.leftovers_dropped"));
        }
    }

    /**
     * Writes one console warning per kit per server session for a refused withdrawal. See
     * {@link #refusalWarnedKits} for why it is throttled and how an operator re-arms it.
     */
    private void warnRefusedWithdrawalOnce(Player player, KitDefinition kit) {
        if (!refusalWarnedKits.add(kit.getName())) {
            return;
        }
        logger.warn(logText("kits.log.payment_refused", Arg.string("kit", String.valueOf(kit.getName())), Arg.string("player", String.valueOf(player.getName())), Arg.string("price", String.valueOf(kit.getPrice()))));
    }

    @Override
    public long getRemainingCooldown(Player player, KitDefinition kit) {
        return remainingCooldown(kit, getClaimData(player.getUniqueId(), kit.getName()));
    }

    @Override
    public Map<String, KitClaimData> claimSnapshot(UUID playerUuid) {
        List<KitClaimData> claims = claimOperator.query()
                .where("player_uuid").eq(playerUuid.toString())
                .list();
        Map<String, KitClaimData> byKit = new HashMap<>();
        for (KitClaimData claim : claims) {
            if (claim.getKitName() != null) {
                byKit.putIfAbsent(claim.getKitName().toLowerCase(Locale.ROOT), claim);
            }
        }
        return byKit;
    }

    @Override
    public long remainingCooldown(KitDefinition kit, @Nullable KitClaimData claim) {
        if (kit.isOneTime()) {
            return claim != null ? -1 : 0;
        }
        if (claim == null) {
            return 0;
        }

        // Only the final result must fit in a long. Both the duration and expiry can exceed it.
        BigInteger remaining = BigInteger.valueOf(kit.getCooldown()).multiply(BigInteger.valueOf(1000))
                .add(BigInteger.valueOf(claim.getLastClaim()))
                .subtract(BigInteger.valueOf(clock.millis()));
        return remaining.max(BigInteger.ZERO).min(BigInteger.valueOf(Long.MAX_VALUE)).longValue();
    }

    @Override
    public String formatCooldown(long millis) {
        return PlainTextComponentSerializer.plainText().serialize(formatCooldown(millis, Audience.empty()));
    }

    @Override
    public Component formatCooldown(long millis, Audience viewer) {
        if (millis <= 0) {
            return messages.render(messages.key("kits.status.available"), viewer);
        }

        long hours = TimeUnit.MILLISECONDS.toHours(millis);
        long minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60;
        long seconds = TimeUnit.MILLISECONDS.toSeconds(millis) % 60;

        List<Component> parts = new ArrayList<>();
        if (hours > 0) {
            parts.add(messages.render(messages.key("kits.cooldown.hours"), viewer, Arg.number("count", hours)));
        }
        if (minutes > 0) {
            parts.add(messages.render(messages.key("kits.cooldown.minutes"), viewer, Arg.number("count", minutes)));
        }
        if (seconds > 0 || parts.isEmpty()) {
            parts.add(messages.render(messages.key("kits.cooldown.seconds"), viewer, Arg.number("count", seconds)));
        }
        return Component.join(net.kyori.adventure.text.JoinConfiguration.separator(Component.space()), parts);
    }

    @Override
    public String serializeItems(ItemStack[] items) {
        try {
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            BukkitObjectOutputStream dataOutput = new BukkitObjectOutputStream(outputStream);

            dataOutput.writeInt(items.length);
            for (ItemStack item : items) {
                dataOutput.writeObject(item);
            }

            dataOutput.close();
            return Base64Coder.encodeLines(outputStream.toByteArray());
        } catch (IOException e) {
            logger.error(logText("kits.log.serialize_failed", Arg.string("reason", String.valueOf(e.getMessage()))));
            return null;
        }
    }

    @Nullable
    @Override
    public ItemStack[] readItems(KitDefinition kit) {
        return decodeItems(kit.getItems(), reason -> logText("kits.log.kit_items_unreadable",
                Arg.string("kit", String.valueOf(kit.getName())), Arg.string("file", kitFileLabel(kit)), Arg.string("reason", reason)));
    }

    /** The file the kit was loaded from, or the files that load as it when the kit keeps no snapshot. */
    private String kitFileLabel(KitDefinition kit) {
        return kit.getLoadedFrom() != null ? kit.getLoadedFrom().getFile().getName()
                : String.join(", ", kitFileNames(kit.getName()));
    }

    @Nullable
    @Override
    public ItemStack[] deserializeItems(String data) {
        return decodeItems(data, reason -> logText("kits.log.deserialize_failed", Arg.string("reason", reason)));
    }

    @Nullable
    private ItemStack[] decodeItems(String data, UnaryOperator<String> failureLine) {
        if (data == null || data.isEmpty()) {
            return null;
        }
        try {
            ByteArrayInputStream inputStream = new ByteArrayInputStream(Base64Coder.decodeLines(data));
            BukkitObjectInputStream dataInput = new BukkitObjectInputStream(inputStream);

            int size = dataInput.readInt();
            if (size < 0) {
                throw new StreamCorruptedException("item count " + size);
            }
            // Grown as items arrive: a damaged count must not decide how much memory is allocated.
            List<ItemStack> items = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                items.add((ItemStack) dataInput.readObject());
            }

            dataInput.close();
            return items.toArray(new ItemStack[0]);
        } catch (IOException | ClassNotFoundException | RuntimeException e) {
            // Damaged text also fails as IllegalArgumentException (not Base64) or ClassCastException (not an item).
            logger.error(failureLine.apply(e.getClass().getSimpleName() + ": " + e.getMessage()));
            return null;
        }
    }

    // --- Internal methods ---

    @Nullable
    KitClaimData getClaimData(UUID playerUuid, String kitName) {
        List<KitClaimData> claims = claimOperator.query()
                .where("player_uuid").eq(playerUuid.toString())
                .list();

        return claims.stream()
                .filter(c -> c.getKitName().equalsIgnoreCase(kitName))
                .findFirst()
                .orElse(null);
    }

    /**
     * Writes a claim: a new row on the first claim, the existing row's time and count after that.
     * <p>
     * Returns whether the write happened, and never throws for a storage failure: the relational
     * backends throw the unchecked {@link DataAccessException} on any SQL error - from {@code insert},
     * {@code update} or the read before them - and {@code update} also declares
     * {@code IllegalAccessException}. The caller refuses the claim on {@code false}
     * (UltiKits/UltiKits#26); before, the {@code insert} was unguarded and only the checked exception
     * was caught, so a database error escaped after the kit had been handed over.
     * <p>
     * 写入领取记录；返回是否写入成功，存储失败时不抛出异常。
     *
     * @return {@code true} when the row was written / 写入成功时为 {@code true}
     */
    boolean updateClaimData(UUID playerUuid, String kitName) {
        try {
            KitClaimData existing = getClaimData(playerUuid, kitName);

            if (existing != null) {
                existing.setLastClaim(clock.millis());
                existing.setClaimCount(existing.getClaimCount() + 1);
                claimOperator.update(existing);
            } else {
                KitClaimData claim = KitClaimData.builder()
                        .uuid(UUID.randomUUID().toString())
                        .playerUuid(playerUuid.toString())
                        .kitName(kitName)
                        .lastClaim(clock.millis())
                        .claimCount(1)
                        .build();
                claimOperator.insert(claim);
            }
            return true;
        } catch (IllegalAccessException | DataAccessException e) {
            logger.error(logText("kits.log.claim_update_failed", Arg.string("reason", String.valueOf(e.getMessage()))));
            return false;
        }
    }

    /**
     * A finite, non-negative number read from the kit file. A value the module cannot use is
     * refused: one warning names the kit, the key and the value (the YAML parser's text for it, which is
     * the file's own for the usual spellings), and the key's default, {@code 0}, is used - so a typo such
     * as {@code price: -5} or {@code price: "250"} (a quoted number is text to YAML) is told to the
     * operator instead of silently making the kit free. A key that is absent or empty is the default
     * without a warning. Bukkit's {@code getDouble}/{@code getInt}/{@code getLong} cannot tell the two
     * apart, which is why the raw value is read here.
     * <p>
     * 礼包文件里不能为负的数值；负数和非数字都会被拒绝：警告点名礼包、键和原值，并改用默认值 0；未填写则静默使用默认值。
     */
    private double nonNegativeNumber(String kitName, String key, YamlConfiguration config) {
        Object written = config.get(key);
        if (written == null) {
            return 0;
        }
        double value = written instanceof Number number ? number.doubleValue() : Double.NaN;
        if (!Double.isFinite(value)) {
            logger.warn(logText("kits.log.not_a_number", Arg.string("kit", String.valueOf(kitName)), Arg.string("field", String.valueOf(key)), Arg.string("value", String.valueOf(written)), Arg.string("default_value", String.valueOf(0))));
            return 0;
        }
        if (value < 0) {
            logger.warn(logText("kits.log.negative_value", Arg.string("kit", String.valueOf(kitName)), Arg.string("field", String.valueOf(key)), Arg.string("value", String.valueOf(written)), Arg.string("default_value", String.valueOf(0))));
            return 0;
        }
        return value;
    }

    /**
     * Reads one kit file. The file is read once, as a snapshot the kit keeps for the editor's save
     * ({@link #saveKitItems}), and parsed from that text, so the values and the snapshot are the same
     * bytes. A file that cannot be read as UTF-8 text, or does not parse, is read the way it always was -
     * by Bukkit's reader - and loads exactly as before; only the editor's save then refuses it.
     */
    @Nullable
    KitDefinition parseKitFile(File file) {
        try {
            LoadedKitDefinition kit = new LoadedKitDefinition();
            OperatorFiles.Snapshot snapshot;
            try {
                snapshot = OperatorFiles.read(file);
            } catch (IOException failure) {
                kit.invalidUtf8 = failure instanceof java.nio.charset.CharacterCodingException;
                snapshot = null;
            }
            YamlConfiguration config = snapshot == null ? YamlConfiguration.loadConfiguration(file) : parse(snapshot, file);

            kit.setLoadedFrom(snapshot);
            String displayName = config.getString("displayName");
            if (displayName == null) {
                kit.useCatalogueDisplayName("&7" + logText("kits.kit.default_display_name"));
            } else {
                kit.setDisplayName(displayName);
            }
            kit.setDescription(config.getStringList("description"));
            kit.setDescriptionMissing(!config.contains("description"));
            String kitName = kitNameOf(file);
            kit.setPrice(nonNegativeNumber(kitName, "price", config));
            kit.setLevelRequired((int) nonNegativeNumber(kitName, "levelRequired", config));
            kit.setPermission(config.getString("permission", ""));
            kit.setReBuyable(config.getBoolean("reBuyable", false));
            kit.setCooldown((long) nonNegativeNumber(kitName, "cooldown", config));
            kit.setPlayerCommands(config.getStringList("playerCommands"));
            kit.setConsoleCommands(config.getStringList("consoleCommands"));
            kit.setItems(config.getString("items", ""));

            // Validate icon material
            String iconStr = config.getString("icon", "CHEST");
            try {
                Material.valueOf(iconStr.toUpperCase());
                kit.setIcon(iconStr.toUpperCase());
            } catch (IllegalArgumentException e) {
                logger.warn(logText("kits.log.invalid_icon", Arg.string("file", String.valueOf(file.getName())), Arg.string("icon", String.valueOf(iconStr))));
                kit.setIcon("CHEST");
            }

            return kit;
        } catch (Exception e) {
            logger.warn(logText("kits.log.load_failed", Arg.string("file", String.valueOf(file.getName())), Arg.string("reason", String.valueOf(e.getMessage()))));
            return null;
        }
    }

    /** Private load metadata, owned by the catalogue entry and discarded with it on reload; not a public API. */
    private static final class LoadedKitDefinition extends KitDefinition {
        private boolean invalidUtf8;
    }

    /** The snapshot's text as YAML; text that does not parse goes through Bukkit's own reader, as before. */
    private static YamlConfiguration parse(OperatorFiles.Snapshot snapshot, File file) {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(snapshot.getText());
            return config;
        } catch (InvalidConfigurationException e) {
            return YamlConfiguration.loadConfiguration(file);
        }
    }

    /**
     * Creates a new kit's file, {@code <name>.yml}, holding every key of the kit - the operator's explicit create
     * action ({@code /kits create}), the only time this module writes a whole kit file.
     * <p>
     * <b>Why it cannot overwrite operator content.</b> A file that already loads as the name is never written.
     * Supported filesystems use {@link CrashSafeYamlFiles#create} to publish complete content exclusively, without
     * claiming an empty final file. Only an unsupported ACL/POSIX layout selects the legacy exclusive-claim/save path.
     * A genuine refusal or publication failure never selects that path. Only a successful create adopts a snapshot.
     */
    boolean createKitFile(String name, KitDefinition kit) {
        try {
            // A folder that cannot be listed gives no way to know whether a file already loads as the name.
            List<File> existing = kitFilesOf(name);
            if (existing == null) {
                logger.error(logText("kits.log.kits_folder_unreadable_save", Arg.string("folder", String.valueOf(kitsFolder().getAbsolutePath())), Arg.string("kit", String.valueOf(name))));
                return false;
            }
            if (!existing.isEmpty()) {
                return false;
            }
            File created = kitFileFor(name);
            if (created == null) {
                logger.error(logText("kits.log.kit_name_outside_folder", Arg.string("kit", String.valueOf(name)), Arg.string("folder", String.valueOf(kitsFolder().getAbsolutePath()))));
                return false;
            }
            Files.createDirectories(created.getAbsoluteFile().toPath().getParent());
            String unsupported = crashSafeUnsupportedReason(created, true);
            YamlConfiguration yaml = kitYaml(kit);
            if (unsupported == null) {
                if (CrashSafeYamlFiles.create(created, yaml.getValues(false)) != OperatorFiles.WriteResult.WRITTEN) {
                    return false;
                }
            } else {
                // Legacy creation still claims exclusively; a late existing entry is never overwritten or deleted.
                try {
                    claimNewFile(created.toPath());
                } catch (FileAlreadyExistsException appeared) {
                    return false;
                }
                boolean written = false;
                try {
                    yaml.save(created);
                    written = true;
                } finally {
                    if (!written) {
                        Files.deleteIfExists(created.toPath());
                    }
                }
                warnUnprotectedWrite(created, unsupported);
            }
            kit.setLoadedFrom(readSnapshot(created));
            return true;
        } catch (IOException e) {
            logger.error(logText("kits.log.save_file_failed", Arg.string("kit", String.valueOf(name)), Arg.string("reason", String.valueOf(e.getClass().getSimpleName() + ": " + e.getMessage()))));
            return false;
        }
    }

    /** Claims only the legacy create target; a seam for a file appearing after the capability preflight. */
    void claimNewFile(Path file) throws IOException {
        Files.createFile(file);
    }

    /** Every key of a kit, as a kit file holds it; a catalogue fallback display name is left out. */
    private static YamlConfiguration kitYaml(KitDefinition kit) {
        YamlConfiguration config = new YamlConfiguration();
        // A fallback name is left out, so it keeps following the language (null writes nothing).
        config.set("displayName", kit.isDisplayNameFromCatalogue() ? null : kit.getDisplayName());
        config.set("description", kit.getDescription());
        config.set("icon", kit.getIcon());
        config.set("price", kit.getPrice());
        config.set("levelRequired", kit.getLevelRequired());
        config.set("permission", kit.getPermission());
        config.set("reBuyable", kit.isReBuyable());
        config.set("cooldown", kit.getCooldown());
        config.set("playerCommands", kit.getPlayerCommands());
        config.set("consoleCommands", kit.getConsoleCommands());
        config.set("items", kit.getItems());
        return config;
    }

    /**
     * Copies the example kit into a kits folder this start just created - the jar's example for the
     * server's {@code language}, or the English one when the module ships none for it, which is the
     * fallback its messages use too. One example per language is the maintainer's decision of
     * 2026-09-25: the single shipped file had a Chinese name and lore under {@code language: en}
     * (UltiKits/UltiKits#33). A folder that already exists is never touched, so existing installs keep
     * the kit they have.
     * <p>
     * 首次启动时按服务器语言复制示例礼包；没有对应语言时使用英文版；已有的礼包文件夹不受影响。
     */
    private void copyExampleKit(File folder) {
        ClassLoader loader = KitServiceImpl.class.getClassLoader();
        String language = locales.forced().orElseGet(locales::fallback).getLanguage();
        String resource = EXAMPLE_KIT_FALLBACK;
        if (language != null && loader.getResource("kits/" + language + "/starter.yml") != null) {
            resource = "kits/" + language + "/starter.yml";
        }
        try (InputStream is = loader.getResourceAsStream(resource)) {
            File exampleFile = new File(folder, "starter.yml");
            if (is != null && !exampleFile.exists()) {
                Files.copy(is, exampleFile.toPath());
            }
        } catch (IOException e) {
            logger.warn(logText("kits.log.example_copy_failed", Arg.string("reason", String.valueOf(e.getMessage()))));
        }
    }

    /**
     * Runs the kit's player commands as the player, one tick later like the console commands, and checks
     * each result when the deferred task runs it. {@code claimKit} is called from the kit browser's click
     * handler, and a reward command that is itself a module command now runs its body at dispatch
     * (UltiTools-Reborn#541): run inline, a command that opens another GUI would open it inside the
     * {@code InventoryClickEvent} that Paper does not allow to open or close an inventory. After a
     * successful claim, the browser closes its session with {@code session.close()} (UltiKits/UltiKits#41).
     * Deferred, the claim has returned and the click has finished by the time the commands run, and the
     * commands still run in list order, before the console commands.
     * <p>
     * {@code performCommand} answers {@code false} for an unknown command or one whose executor refused
     * it, and a third-party executor can throw; either way the reward did not run, so the player is told
     * which one and the console gets a warning naming the player, the kit and the command. The claim
     * stands - no refund, no undo (UltiKits/UltiKits#25). {@code true} only means an executor accepted
     * the command, so that is all a pass claims. A command that cannot be scheduled at all is reported
     * the same way instead of being dropped, and does not stop the commands after it.
     * <p>
     * 延后一刻以玩家身份执行奖励命令，执行时检查结果：礼包界面的点击处理里不能直接运行会开关界面的命令；
     * 未执行的命令会告知玩家并记录警告，领取不撤销、不退款。
     */
    private void executePlayerCommands(Player player, KitDefinition kit) {
        List<String> commands = kit.getPlayerCommands();
        if (commands == null || commands.isEmpty()) {
            return;
        }
        for (String cmd : commands) {
            String processed = cmd.replace("{player}", player.getName());
            try {
                scheduler.global().runLater(Duration.ofMillis(50), () -> {
                    // A player who disconnected since the claim cannot run a command: the executor would
                    // still accept it, so it would pass as run while nothing happened. Report it as not run.
                    if (!player.isOnline()) {
                        reportPlayerCommandNotRun(player, kit, processed, null);
                        return;
                    }
                    RewardRun run = RewardRun.of(() -> player.performCommand(processed));
                    if (!run.ran) {
                        reportPlayerCommandNotRun(player, kit, processed, run.thrown);
                    }
                }).completion().exceptionally(failure -> {
                    reportPlayerCommandNotRun(player, kit, processed,
                            failure instanceof RuntimeException runtime ? runtime : new IllegalStateException(failure));
                    return null;
                });
            } catch (RuntimeException e) {
                reportPlayerCommandNotRun(player, kit, processed, e);
            }
        }
    }

    private void reportPlayerCommandNotRun(Player player, KitDefinition kit, String processed,
                                           @Nullable RuntimeException thrown) {
        messages.send(player, messages.key("kits.claim.reward_command_failed"), Arg.string("command", processed));
        String message = logText("kits.log.player_reward_command_failed", Arg.string("kit", String.valueOf(kit.getName())), Arg.string("command", String.valueOf(processed)), Arg.string("player", String.valueOf(player.getName())));
        if (thrown == null) {
            logger.warn(message);
        } else {
            logger.warn(thrown, message);
        }
    }

    /**
     * Schedules each kit reward command to run as the console using the framework's global
     * scheduler ({@code scheduler.global().runLater}) with a delay of one tick (50 ms).
     * If dispatch returns false or throws, scheduling throws, or the task completes
     * exceptionally, a warning names the player, kit and command (UltiKits/UltiKits#25).
     * A scheduling exception does not stop the remaining commands from being scheduled.
     * <p>
     * 使用框架的全局调度器延后一刻（50 毫秒）以控制台身份执行每条奖励命令。
     * 命令返回 false 或抛出异常、调度抛出异常或任务异常结束时，记录包含玩家、礼包和命令的警告。
     * 调度抛出异常时，仍会继续调度其余命令。
     */
    private void executeConsoleCommands(Player player, KitDefinition kit) {
        List<String> commands = kit.getConsoleCommands();
        if (commands == null || commands.isEmpty()) {
            return;
        }
        String playerName = player.getName();
        for (String cmd : commands) {
            String processed = cmd.replace("{player}", playerName);
            try {
                scheduler.global().runLater(Duration.ofMillis(50), () -> {
                    RewardRun run = RewardRun.of(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), processed));
                    if (!run.ran) {
                        run.log(logger, consoleCommandFailure(kit, processed, playerName));
                    }
                }).completion().exceptionally(failure -> {
                    logger.warn(failure, consoleCommandFailure(kit, processed, playerName));
                    return null;
                });
            } catch (RuntimeException e) {
                logger.warn(e, consoleCommandFailure(kit, processed, playerName));
            }
        }
    }

    private String consoleCommandFailure(KitDefinition kit, String command, String playerName) {
        return logText("kits.log.console_reward_command_failed", Arg.string("kit", String.valueOf(kit.getName())), Arg.string("command", String.valueOf(command)), Arg.string("player", String.valueOf(playerName)));
    }

    /**
     * The outcome of dispatching one reward command: whether it was accepted, and the exception it threw
     * if it threw one, so the warning carries the reason an executor gave (a third-party plugin's own
     * error) rather than only the fact.
     */
    private static final class RewardRun {
        private final boolean ran;
        private final RuntimeException thrown;

        private RewardRun(boolean ran, RuntimeException thrown) {
            this.ran = ran;
            this.thrown = thrown;
        }

        static RewardRun of(java.util.function.BooleanSupplier dispatch) {
            try {
                return new RewardRun(dispatch.getAsBoolean(), null);
            } catch (RuntimeException e) {
                return new RewardRun(false, e);
            }
        }

        void log(PluginLogger logger, String message) {
            if (thrown == null) {
                logger.warn(message);
            } else {
                logger.warn(thrown, message);
            }
        }
    }
}
