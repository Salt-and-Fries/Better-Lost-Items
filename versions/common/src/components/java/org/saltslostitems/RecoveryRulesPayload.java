package org.saltslostitems;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Sent immediately before the matching menu opens. */
public record RecoveryRulesPayload(String json) implements LostItemsPacket {
    public static final Type<RecoveryRulesPayload> TYPE = new Type<>(GameVersion.id("recovery_rules"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RecoveryRulesPayload> STREAM_CODEC =
            ByteBufCodecs.STRING_UTF8.map(RecoveryRulesPayload::new, RecoveryRulesPayload::json).cast();

    @Override
    public Type<RecoveryRulesPayload> type() {
        return TYPE;
    }
}
