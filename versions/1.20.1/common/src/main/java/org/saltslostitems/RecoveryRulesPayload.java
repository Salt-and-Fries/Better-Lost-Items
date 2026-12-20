package org.saltslostitems;

/** Sent immediately before the matching menu opens. */
public record RecoveryRulesPayload(String json) implements LostItemsPacket {}
