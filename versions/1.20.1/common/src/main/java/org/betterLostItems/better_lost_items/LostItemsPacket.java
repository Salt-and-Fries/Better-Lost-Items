package org.betterLostItems.better_lost_items;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** Shared 1.20.1 wire format. Decoders are selected by packet direction. */
public interface LostItemsPacket {
    ResourceLocation CLIENTBOUND = GameVersion.id("clientbound");
    ResourceLocation SERVERBOUND = GameVersion.id("serverbound");

    static void write(LostItemsPacket packet, FriendlyByteBuf buf) {
        if (packet instanceof TraderTabStatePayload p) {
            buf.writeVarInt(0);
            buf.writeVarInt(p.containerId());
            buf.writeBoolean(p.recoveryTab());
            buf.writeVarInt(p.marketCount());
            buf.writeVarInt(p.recoveryCount());
        } else if (packet instanceof RecoveryScreenPayload p) {
            buf.writeVarInt(1);
            buf.writeVarInt(p.traderEntityId());
            buf.writeVarInt(p.marketCount());
            buf.writeCollection(p.lostItems(), LostItemsPacket::writeEntry);
            buf.writeCollection(p.purchasedItems(), LostItemsPacket::writeEntry);
        } else if (packet instanceof RecoveryScrollPayload p) {
            buf.writeVarInt(2);
            buf.writeVarInt(p.containerId());
            buf.writeVarInt(p.leftScrollRow());
            buf.writeVarInt(p.rightScrollRow());
        } else if (packet instanceof SwitchTraderTabPayload p) {
            buf.writeVarInt(3);
            buf.writeVarInt(p.containerId());
            buf.writeBoolean(p.recoveryTab());
        } else if (packet instanceof OpenTraderMarketPayload p) {
            buf.writeVarInt(4);
            buf.writeVarInt(p.traderEntityId());
        } else if (packet instanceof PurchaseRecoveryItemsPayload p) {
            buf.writeVarInt(5);
            buf.writeVarInt(p.traderEntityId());
            buf.writeVarInt(p.emeraldOffer());
        } else if (packet instanceof CollectRecoveryItemPayload p) {
            buf.writeVarInt(6);
            buf.writeVarInt(p.traderEntityId());
            buf.writeUUID(p.entryId());
        } else {
            throw new IllegalArgumentException("Unknown lost item packet");
        }
    }

    static LostItemsPacket readClientbound(FriendlyByteBuf buf) {
        return switch (buf.readVarInt()) {
            case 0 -> new TraderTabStatePayload(buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt());
            case 1 -> new RecoveryScreenPayload(buf.readVarInt(), buf.readVarInt(),
                    buf.readList(LostItemsPacket::readEntry), buf.readList(LostItemsPacket::readEntry));
            default -> throw new IllegalArgumentException("Invalid clientbound lost item packet");
        };
    }

    static LostItemsPacket readServerbound(FriendlyByteBuf buf) {
        return switch (buf.readVarInt()) {
            case 2 -> new RecoveryScrollPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
            case 3 -> new SwitchTraderTabPayload(buf.readVarInt(), buf.readBoolean());
            case 4 -> new OpenTraderMarketPayload(buf.readVarInt());
            case 5 -> new PurchaseRecoveryItemsPayload(buf.readVarInt(), buf.readVarInt());
            case 6 -> new CollectRecoveryItemPayload(buf.readVarInt(), buf.readUUID());
            default -> throw new IllegalArgumentException("Invalid serverbound lost item packet");
        };
    }

    private static LostItemEntry readEntry(FriendlyByteBuf buf) {
        return new LostItemEntry(buf.readUUID(), buf.readItem());
    }

    private static void writeEntry(FriendlyByteBuf buf, LostItemEntry entry) {
        buf.writeUUID(entry.id());
        buf.writeItem(entry.stack());
    }
}
