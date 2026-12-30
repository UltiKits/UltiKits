package com.ultikits.plugins.kits.service;

import com.ultikits.plugins.kits.entity.KitClaimData;
import com.ultikits.plugins.kits.model.KitDefinition;
import com.ultikits.ultitools.config.OperatorFiles;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import org.jetbrains.annotations.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Service for managing gift package (kit) system.
 * 管理礼包系统的服务接口。
 */
public interface KitService {

    enum ClaimResult {
        SUCCESS, NOT_FOUND, NO_PERMISSION, INSUFFICIENT_LEVEL,
        INSUFFICIENT_FUNDS, ALREADY_CLAIMED, ON_COOLDOWN,
        INVENTORY_FULL, EMPTY_KIT,
        /**
         * The kit's price could not be withdrawn even though the earlier affordability check
         * passed - the balance was spent between the two calls, or the economy rejected the
         * transaction. Distinct from {@link #INSUFFICIENT_FUNDS}, which is that earlier check
         * failing, because telling a player "insufficient balance" when the economy refused a
         * transaction they could afford would be a false statement (UltiKits/UltiKits#20).
         * 扣款失败：余额检查通过后扣款仍未成功。
         */
        PAYMENT_FAILED,
        /**
         * The kit system's master switch ({@code config.yml: enabled}) is off, so no kit may be
         * handed out. Returned by {@link #claimKit(Player, String)} itself rather than checked by
         * each caller: {@code claimKit} is the only gateway to a kit, so a guard there holds for
         * every caller that exists now and every one added later, while a guard repeated at the
         * callers holds only for the callers someone remembered (UltiKits/UltiKits#13).
         * 礼包系统总开关已关闭。该结果由 claimKit 自身返回，而不是由每个调用方各自检查。
         */
        SYSTEM_DISABLED,
        /**
         * The claim record could not be written, so the claim was refused: nothing was handed over,
         * no command ran, and a paid kit's price was refunded. Without this refusal a one-time kit
         * whose record failed was claimable again at once, because the record is re-read from
         * storage on every claim (UltiKits/UltiKits#26).
         * 领取记录无法写入，领取被拒绝：未发放任何物品，付费礼包已退款。
         */
        NOT_RECORDED,
        /**
         * As {@link #NOT_RECORDED}, but the refund of a paid kit's price failed too: the player has
         * paid and received nothing, and the console carries an ERROR naming the player, the kit and
         * the amount for an operator to refund by hand. Separate so the player is never told the
         * money came back when it did not.
         * 同上，但退款也失败了：玩家已付款且未收到物品，控制台记录了需要手动退款的错误。
         */
        NOT_RECORDED_REFUND_FAILED,
        /**
         * The kit has a price and the server has no economy provider (no Vault, or Vault with no
         * economy plugin), so no balance would do: nothing was charged, recorded or given. Separate
         * from {@link #INSUFFICIENT_FUNDS}, which says the player's balance is too low - a balance this
         * case never reads (UltiKits/UltiKits#32).
         * 礼包需要付费但服务器没有可用的经济系统：未扣款、未记录、未发放。
         */
        ECONOMY_UNAVAILABLE
    }

    enum CreateResult {
        SUCCESS, ALREADY_EXISTS, INVALID_NAME, EMPTY_INVENTORY, ERROR,
        /**
         * More than one file in the kits folder already loads as this name (none of them parsed, or
         * the kit would exist); nothing was written. {@link #conflictingFiles(String)} names them.
         */
        FILE_CONFLICT,
        /**
         * The name holds a path separator ({@code /} or {@code \\}) or {@code ..}, or would resolve outside
         * the kits folder; nothing was written.
         */
        NAME_HAS_PATH,
        /**
         * A file in the kits folder already loads as this name, loaded or not (placed by hand without a
         * reload, or unreadable); it was not touched. {@link #kitFileNames(String)} names it.
         */
        FILE_EXISTS
    }

    /**
     * Outcome of writing a kit's item contents.
     * <p>
     * Typed rather than a boolean for the same reason {@link ClaimResult#SYSTEM_DISABLED} exists:
     * {@link #saveKitItems(String, ItemStack[])} is the only way kit contents are written, so the
     * master switch is enforced there and not at its caller - and a caller cannot tell a refused
     * save from a failed one, nor answer the player correctly, unless the result says which it was.
     * 保存礼包内容的结果。总开关在保存入口处执行，因此调用方需要知道是被拒绝还是真的失败了。
     */
    enum SaveResult {
        /** The kit's {@code items} were written into its file; nothing else in the file changed. */
        SUCCESS,
        /**
         * The kit does not exist, its items could not be serialized, the kits folder could not be listed, or
         * publishing the file failed; nothing was written.
         */
        FAILED,
        /** The kit system's master switch ({@code config.yml: enabled}) is off. */
        SYSTEM_DISABLED,
        /**
         * More than one file in the kits folder loads as this kit (for example {@code VIP.yml} and
         * {@code vip.yml}); nothing was written. {@link #conflictingFiles(String)} names them.
         */
        FILE_CONFLICT,
        /**
         * The kit's file changed on disk since the kit was loaded (edited, replaced or deleted); nothing was
         * written and the live kit keeps its items. A {@code /kits reload} reads the edit, after which the
         * editor can save again (UltiKits/UltiKits#43).
         * 加载后礼包文件在磁盘上被修改过：未写入任何内容，请先重新加载。
         */
        FILE_CHANGED_ON_DISK,
        /**
         * Writing only the kit's {@code items} would have changed something else in its file - YAML anchors, a
         * layout the configuration write gate cannot keep byte for byte - or the file could not be read as
         * UTF-8 text when the kit was loaded; nothing was written, the live kit keeps its items, and the server
         * log names the reason (UltiKits/UltiKits#43).
         * 只写物品会改动文件中的其他内容（或加载时无法按 UTF-8 读取）：未写入，原因见服务器日志。
         */
        REFUSED
    }

    /**
     * Outcome of deleting a kit.
     * <p>
     * Typed rather than a boolean because a boolean folded "the kit does not exist" and "the kit's
     * file could not be removed" into one value, and the command then reported a deletion that had
     * not happened on disk: the surviving file came back on the next {@code /kits reload} or restart
     * (UltiKits/UltiKits#23).
     * 删除礼包的结果：区分「礼包不存在」和「礼包文件无法删除」。
     */
    enum DeleteResult {
        /** The kit's file is gone (or was already absent) and the kit is no longer loaded. */
        DELETED,
        /** No kit with this name is loaded. */
        NOT_FOUND,
        /**
         * The kit's file exists and could not be deleted, so the kit stays loaded - the catalogue
         * keeps matching what {@code /kits reload} would read back from disk.
         */
        FILE_NOT_DELETED,
        /**
         * More than one file in the kits folder loads as this kit; none was deleted and the kit stays
         * loaded. {@link #conflictingFiles(String)} names them.
         */
        FILE_CONFLICT
    }

    void loadKits();

    void reload();

    @Nullable
    KitDefinition getKit(String name);

    Collection<KitDefinition> getAllKits();

    List<KitDefinition> getAvailableKits(Player player);

    List<String> getKitNames();

    CreateResult createKit(Player player, String name);

    DeleteResult deleteKit(String name);

    SaveResult saveKitItems(String kitName, ItemStack[] items);

    SaveResult saveKitItems(String kitName, ItemStack[] items, @Nullable OperatorFiles.Snapshot source);

    /**
     * The names of the files in the kits folder that load as {@code kitName}, sorted, when there is
     * more than one; empty when there is at most one or the folder cannot be listed. A kit in this
     * state is neither saved nor deleted until only one file remains.
     * <p>
     * 当礼包文件夹中有多个文件加载为同一礼包时，返回这些文件名（已排序）；否则为空。
     *
     * @param kitName the kit / 礼包名
     * @return the conflicting file names, never null / 冲突的文件名，不为 null
     */
    List<String> conflictingFiles(String kitName);

    /**
     * The names of every file in the kits folder that loads as {@code kitName}, sorted; empty when
     * there is none or the folder cannot be listed.
     * <p>
     * 礼包文件夹中加载为该礼包的全部文件名（已排序）。
     *
     * @param kitName the kit / 礼包名
     * @return the file names, never null / 文件名，不为 null
     */
    List<String> kitFileNames(String kitName);

    ClaimResult claimKit(Player player, String kitName);

    long getRemainingCooldown(Player player, KitDefinition kit);

    /**
     * This player's claim rows, keyed by lower-case kit name, from one read. The kit list uses
     * this so a page does not query once per kit. The read uses only the player id, so it can run
     * off the player thread. Claim-time checks still read the claim again.
     * <p>
     * 该玩家的领取记录，按小写礼包名索引，只读取一次。列表用它，避免每一页对每个礼包各查一次。
     * 这次读取只用玩家 id，因此可以在玩家线程之外执行。领取时的检查仍会再读一次记录。
     *
     * @param playerUuid the player / 玩家
     * @return the claims, never null / 领取记录，不为 null
     */
    Map<String, KitClaimData> claimSnapshot(UUID playerUuid);

    /**
     * The remaining cooldown from a claim already read. Does not query.
     * <p>
     * 根据已经读到的领取记录计算剩余冷却，不再查询。
     *
     * @param kit the kit / 礼包
     * @param claim the claim, or null when the player has not claimed this kit / 领取记录；未领取时为 null
     * @return remaining milliseconds, 0 when the kit can be claimed, -1 when a one-time kit is already claimed
     */
    long remainingCooldown(KitDefinition kit, @Nullable KitClaimData claim);

    String formatCooldown(long millis);

    Component formatCooldown(long millis, Audience viewer);

    String serializeItems(ItemStack[] items);

    /**
     * Reads a kit's stored items. When they cannot be read, one console error names the kit, its file and the reason.
     * <p>
     * 读取礼包保存的物品；无法读取时记录一条包含礼包名、文件名和原因的错误日志。
     *
     * @param kit the kit / 礼包
     * @return the items, or {@code null} when the kit has none or they cannot be read / 物品；没有或无法读取时为 {@code null}
     */
    @Nullable
    ItemStack[] readItems(KitDefinition kit);

    /**
     * Reads serialized items that are not tied to a kit; {@link #readItems} is the one that can name the kit.
     * <p>
     * 读取与具体礼包无关的序列化物品；需要在日志中写明礼包时使用 {@link #readItems}。
     */
    @Nullable
    ItemStack[] deserializeItems(String data);
}
