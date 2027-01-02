package com.ultikits.plugins.kits.service;

import com.ultikits.plugins.kits.entity.KitClaimData;
import com.ultikits.plugins.kits.model.KitDefinition;

import java.math.BigInteger;
import java.util.List;
import java.util.TreeMap;

/** Detached display data only. Claims always consult storage again. */
public final class ClaimSnapshot {
    private final TreeMap<String, Long> times = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    public ClaimSnapshot(List<KitClaimData> rows) {
        // Match getClaimData's equalsIgnoreCase and first row, including Unicode names.
        for (var row : rows) times.putIfAbsent(row.getKitName(), row.getLastClaim());
    }

    public long remaining(KitDefinition kit, long now) {
        return remaining(kit, times.get(kit.getName()), now);
    }

    static long remaining(KitDefinition kit, Long lastClaim, long now) {
        if (lastClaim == null) return 0;
        if (kit.isOneTime()) return -1;
        // Only the final result must fit in a long. Both the duration and expiry can exceed it.
        BigInteger remaining = BigInteger.valueOf(kit.getCooldown()).multiply(BigInteger.valueOf(1000))
                .add(BigInteger.valueOf(lastClaim))
                .subtract(BigInteger.valueOf(now));
        return remaining.max(BigInteger.ZERO).min(BigInteger.valueOf(Long.MAX_VALUE)).longValue();
    }
}
