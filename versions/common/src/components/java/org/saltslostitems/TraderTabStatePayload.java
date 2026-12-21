package org.saltslostitems;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Server-to-client state used to render Salt's Lost Items tabs on trader screens.
 *
 * @param containerId active menu ID
 * @param recoveryHidden whether to suppress the tabs on a market-only screen
 * @param marketCount count shown on the market tab
 * @param recoveryCount count shown on the recovery tab
 */
public record TraderTabStatePayload(int containerId, boolean recoveryHidden, int marketCount, int recoveryCount) implements LostItemsPacket {
    public static final Type<TraderTabStatePayload> TYPE = new Type<>(GameVersion.id("trader_tab_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TraderTabStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            TraderTabStatePayload::containerId,
            ByteBufCodecs.BOOL,
            TraderTabStatePayload::recoveryHidden,
            ByteBufCodecs.VAR_INT,
            TraderTabStatePayload::marketCount,
            ByteBufCodecs.VAR_INT,
            TraderTabStatePayload::recoveryCount,
            TraderTabStatePayload::new
    );

    /**
     * @return custom payload type for this packet
     */
    @Override
    public Type<TraderTabStatePayload> type() {
        return TYPE;
    }
}
