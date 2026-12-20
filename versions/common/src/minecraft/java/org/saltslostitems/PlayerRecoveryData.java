package org.saltslostitems;

import java.util.ArrayList;
import java.util.List;

/**
 * A player's private storage. Entries are immutable by convention inside storage,
 * so a transaction can copy the lists and replace only the stacks that change.
 * Callers outside storage only receive detached copies.
 */
final class PlayerRecoveryData {
    final List<LostItemEntry> lost = new ArrayList<>();
    final List<LostItemEntry> purchased = new ArrayList<>();
    final List<LostItemEntry> burned = new ArrayList<>();
    final List<LostItemEntry> fallen = new ArrayList<>();
    final List<LostItemEntry> pending = new ArrayList<>();
    final List<TrackedDeathChunk> tracked = new ArrayList<>();
    long returnTime = -1L;
    FetchPlan plan = FetchPlan.EMPTY;

    PlayerRecoveryData copy() {
        PlayerRecoveryData copy = new PlayerRecoveryData();
        copy.lost.addAll(lost);
        copy.purchased.addAll(purchased);
        copy.burned.addAll(burned);
        copy.fallen.addAll(fallen);
        copy.pending.addAll(pending);
        copy.tracked.addAll(tracked);
        copy.returnTime = returnTime;
        copy.plan = plan;
        return copy;
    }

    int totalStacks() {
        return lost.size() + purchased.size() + burned.size() + fallen.size() + pending.size();
    }
}
