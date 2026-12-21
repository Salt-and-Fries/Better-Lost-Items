package org.saltslostitems;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** Shared 1.20.1 wire format. Decoders are selected by packet direction. */
public interface LostItemsPacket {
    ResourceLocation CLIENTBOUND = GameVersion.id("clientbound_v2");
    ResourceLocation SERVERBOUND = GameVersion.id("serverbound_v2");

    static void write(LostItemsPacket packet, FriendlyByteBuf buf) {
        if (packet instanceof TraderTabStatePayload p) {
            buf.writeVarInt(0);
            buf.writeVarInt(p.containerId());
            buf.writeBoolean(p.recoveryHidden());
            buf.writeVarInt(p.marketCount());
            buf.writeVarInt(p.recoveryCount());
        } else if (packet instanceof RecoveryRulesPayload p) {
            buf.writeVarInt(1);
            buf.writeUtf(p.json());
        } else if (packet instanceof RecoveryScrollPayload p) {
            buf.writeVarInt(2);
            buf.writeVarInt(p.containerId());
            buf.writeVarInt(p.leftScrollRow());
            buf.writeVarInt(p.rightScrollRow());
        } else if (packet instanceof SwitchTraderTabPayload p) {
            buf.writeVarInt(3);
            buf.writeVarInt(p.containerId());
            buf.writeBoolean(p.recoveryTab());
        } else {
            throw new IllegalArgumentException("Unknown lost item packet");
        }
    }

    static LostItemsPacket readClientbound(FriendlyByteBuf buf) {
        return switch (buf.readVarInt()) {
            case 0 -> new TraderTabStatePayload(buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt());
            case 1 -> new RecoveryRulesPayload(buf.readUtf());
            default -> throw new IllegalArgumentException("Invalid clientbound lost item packet");
        };
    }

    static LostItemsPacket readServerbound(FriendlyByteBuf buf) {
        return switch (buf.readVarInt()) {
            case 2 -> new RecoveryScrollPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
            case 3 -> new SwitchTraderTabPayload(buf.readVarInt(), buf.readBoolean());
            default -> throw new IllegalArgumentException("Invalid serverbound lost item packet");
        };
    }
}
