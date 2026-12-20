# Salt's Lost Items 1.3 code and gameplay review

> Historical review of the 1.3 implementation at `d8cfc58`. The line links refer to that revision. See [fixes and verification for 1.3.1](FIXES.md) for the current status.

**Recommendation — Hold the release.** The recovery menu can return a paid stack more than once. Two players can also buy the same final unit from different traders. Both happened on every Minecraft version tested. The mod can also delete legitimate items, including most of a stack when upgrading from 1.20.1.

Reviewed the local `multi-loader` branch at `d8cfc58eaa206b249d08909051a4b479106cc857` on 20 December 2026. The findings refer to that revision. This is a review only. No production code or user worlds were changed.

| Priority | Findings | Main concerns |
| --- | --- | --- |
| [Release blockers](#release-blockers) | 01–05 · 5 | Repeatable duplication of items, container contents and currency |
| [High](#lost-items-persistence-and-interrupted-journeys) | 06–13 · 8 | Lost purchases, unsafe upgrades, damaged files and interrupted paid jobs |
| [High](#entity-tracking-and-trader-state) | 14–17 · 4 | Double capture, trader stock, menu transitions and refunds |
| [Medium](#gameplay-compatibility-and-configuration) | 18–29 · 12 | Empty fetches, fake drops, session checks, client settings and server load |
| [Lower](#lower-priority-and-maintenance) | 30–31 · 2 | Vanilla trade behavior and verbose logs |

## Decisions for maintainers and server owners

- **Before release**, address findings 01–05 and the item loss paths in 06–13. A paid item must have one owner at every step, even when a menu refreshes, a second buyer acts or a server stops.
- **Before a world upgrade**, back up the entire world, player data and config together. Keep the original files off the live server. Upgrade a copy first and compare counts, names, enchantments and filled containers with the original. The rename importer copies files without converting Minecraft item formats.
- **On an existing server**, disabling `idle_dropped_items_loot_table_enabled` reduces exposure to new public offers. It leaves personal recovery active and may leave old offers on saved traders. No current config switch prevents all duplication. Avoid clearing a cache while its owner is trading or fetching.
- **When restoring**, use a consistent snapshot. Restoring just the mod's JSON after a claim can leave the player with both their inventory item and a claim for it.

## Coverage and confidence

Three parallel reviews covered trading and payments, death tracking and storage, and fetch journeys and chunk loading. I cross-checked their findings, reviewed client screens, configuration, commands, loader bindings and packaging, and ran focused server tests. The review used local Minecraft classes, loader patches, the [documented behavior](README.md) and temporary fixtures. The eight builds share much of their implementation.

| Minecraft | Fabric | Second loader |
| --- | --- | --- |
| 1.20.1 | Build and focused server tests | Forge build and code review |
| 1.21.1 | Build and focused server tests | NeoForge build and code review |
| 1.21.11 | Build and focused server tests | NeoForge build and code review |
| 26.1.2 | Build and focused server tests | NeoForge build and code review |

**Reproduced** means observed in an isolated Fabric development server. Temporary fixtures used synthetic players, real menus and mixins, local test worlds, and direct server calls. The fixtures discarded outgoing UI messages. The game tests did not require a connected client. **Traced** means supported by the code or local Minecraft implementation, with the remaining uncertainty identified. A shared code path makes other loaders relevant, but only the named targets have runtime evidence.

There was no graphical client run, live player test, public server interaction, crash injection or large modpack benchmark. Actual network scheduling, disconnects, persistence across abrupt exits and other mods' overrides need separate checks. The temporary tests are outside the shipped source tree.

## Release blockers

### 01 · A retrieved stack survives a hotbar swap

**Reproduced on all four Fabric versions.** A paid stack of four diamonds appeared in the player's inventory. The visible slot emptied, but storage still held all four. Refreshing displayed the four again. This is reachable through ordinary inventory controls.

[The grid](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L684-L690) holds copies. [PurchasedSlot](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L750-L774) persists withdrawals in `remove`. Minecraft's swap into an empty hotbar or offhand slot can transfer the stack and clear the slot directly. The [shift-click path](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L507-L525) has its own accounting, so testing that path alone misses this.

**Fix and check.** Require every withdrawal to commit against the live entry ID before delivering anything. Reject unsupported actions on these slots until they are handled. Test pickup, partial pickup, hotbar and offhand swaps, throw, double-click, shift-click, scroll, close and reload. The sum of inventory, cursor, world drops and remaining claims must stay at four.

### 02 · Editing a retrieved bundle can duplicate or erase its contents

**Reproduced on Fabric 1.21.11 and 26.1.2.** A bundle containing four redstone yielded four to the player and still contained four after refresh. A deposit of two emeralds disappeared from the cursor, while the stored bundle still contained the original redstone. Earlier versions with bundles enabled also warrant testing.

[PurchasedSlot.allowModification](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L755-L773) returns true. Minecraft's bundle interaction edits the visible stack in place and never calls the persistent withdrawal method. This survives a fix limited to hotbar swaps.

**Fix and check.** Prevent in-place edits to displayed stacks. Require taking the whole bundle into a real inventory slot before opening it, or commit the new contents and cursor together. Verify both deposit and withdrawal across refresh and reopening, including other mods' portable containers.

### 03 · Two traders sell one public item twice

**Reproduced on all four Fabric versions.** With exactly one gold ingot in public stock, two traders offered the same entry ID. Two simulated buyers each paid and received one ingot. Stock was already empty after the first purchase. Sequential purchases were sufficient.

The [selection logic](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L464-L495) makes independent choices for each trader. [Market offers](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L345-L360) contain copies. The [trade hook](versions/common/src/classic/java/org/saltslostitems/mixin/AbstractVillagerMixin.java#L15-L23) runs after the trade. [Completion](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L215-L250) ignores a failed [stock debit](versions/common/src/minecraft/java/org/saltslostitems/LostItemsStorage.java#L159-L183), which also accepts a quantity larger than the remaining count. The other open menu retains its offer.

**Fix and check.** Validate and reserve the exact stock and quantity before any result can leave its slot or payment can be taken. Commit once, release on cancellation and refresh every affected menu. Repeat with two traders, partial remaining stock, a cancelled trade and two buyers in both purchase orders. Only one buyer should pay for the final unit.

### 04 · A full inventory can receive change twice

**Reproduced on Fabric 1.21.11 and 26.1.2.** The correct change was five emeralds. After the sale, five were on the ground and five were still in the payment slot. Closing the menu produced two separate stacks of five on the ground. Both stacks were present as separate entities in the saved world files for both versions.

[The completion hook](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L239-L250) calls [returnPaymentRemainders](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L536-L559) while vanilla `MerchantResultSlot.onTake` still holds the payment stacks. With no free space the refund drops. Vanilla then writes the remaining payment back into the slot.

**Fix and check.** Give one code path sole responsibility for change. Prefer leaving the remainder for vanilla to return, or settle it only after vanilla has finished updating both slots. Verify exact payment and overpayment with empty, nearly full and full inventories. Include world drops in the balance after close and reload.

### 05 · Destroyed 1.20.1 shulker boxes can keep what they spill

**Reproduced on Fabric 1.20.1. Traced on Forge 1.20.1.** A tagged box holding seven diamonds took cactus damage. Seven diamonds spawned in the world and the recovery record still contained the box with all seven. The saved test world also contained the loose diamonds.

In 1.20.1, destruction reads the item's container NBT to emit drops without clearing that NBT. [The damage hook](versions/common/src/classic/java/org/saltslostitems/mixin/ItemEntityMixin.java#L151-L195) saves the parent after the spill and [the spawn hook](versions/common/src/minecraft/java/org/saltslostitems/mixin/ServerLevelMixin.java#L27-L36) passes ownership to the children. Newer component-based containers handle the spill differently.

**Fix and check.** Preserve either the intact parent or the emptied shell plus the individual drops. Apply the rule only when a spill really occurred. Test cactus, fire, lava, empty boxes, nested item metadata and bundles where enabled. Count contents inside recovered containers as well as loose entities.

## Lost items, persistence and interrupted journeys

**High priority**

### 06 · A partial shift-click consumes the entire public offer

**Reproduced on all four Fabric versions.** The offer contained 16 iron ingots. A full inventory with one matching stack at 63 ended at 64. Payment was consumed, public stock was empty, and no remainder was in the result slot. The buyer received one of the 16.

Vanilla can treat a partial insertion as a successful quick move. [Completion debits the original result count](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L241-L250) and [rebuilds the offers](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L269-L285). Private recovery already [measures what moved](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L507-L525).

**Fix and check.** For a flat-price market offer require capacity for the complete result before taking payment. Test room for zero, one, fifteen and sixteen items. Failed purchases must preserve both inputs and stock.

### 07 · A Minecraft version upgrade can silently strip counts and metadata

**Reproduced on all four Fabric versions using the same synthetic record.** A 1.20.1-format diamond stack with `Count` of 32 and a custom name in `tag` loaded with its name and all 32 on 1.20.1. It became one plain diamond on 1.21.1, 1.21.11 and 26.1.2. Filled containers, enchantments and other metadata are at risk. A downgrade is also unsafe without explicit conversion.

The [old codec](versions/1.20.1/common/src/main/java/org/saltslostitems/LostItemEntry.java#L20-L25) and [component codec](versions/common/src/components/java/org/saltslostitems/LostItemEntry.java#L22-L27) both delegate to the running game's `ItemStack.CODEC`. Newer games read `count` and `components`. The JSON has no source data version. [Shutdown](versions/common/src/minecraft/java/org/saltslostitems/LostItemsStorage.java#L67-L72) can write this reduced data back. [LegacyData](versions/common/src/minecraft/java/org/saltslostitems/LegacyData.java#L21-L51) migrates the directory name, a separate concern from converting item data.

**Fix and check.** Add file schema and Minecraft data versions. Detect existing unversioned formats, back up before conversion and refuse destructive writes on unknown formats. Migrate stacks with the appropriate Minecraft data fixes. Compare every bucket, public stock, vanilla names, enchants, contents and modded data through save, reload and a second migration.

### 08 · A stale recovery menu can defeat an admin clear or take payment for nothing

**Reproduced on all four Fabric versions.** After clearing the backing cache, a previously visible claim still moved into inventory. Separately, a menu showing a lost item accepted ten emeralds after a clear, returned success and produced no retrieved item.

[The command](versions/common/src/minecraft/java/org/saltslostitems/DeathLootCacheCommand.java#L56-L80) does not invalidate an open view. [Redeem](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L288-L302) charges before checking the [storage result](versions/common/src/minecraft/java/org/saltslostitems/LostItemsStorage.java#L212-L227). [Claim handling](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L507-L587) trusts copied entries and ignores failed removals or replacements.

**Fix and check.** Revalidate live entry IDs, quantities and the menu revision before committing. Only charge on a successful transition. Refresh or close affected views after admin changes. Test both add and clear during an open session, including a partial withdrawal.

### 09 · A damaged cache can interrupt loading or overwrite recoverable data

**Reproduced parsing failure on all four Fabric versions. Traced overwrite risk.** A truncated test player JSON raised `JsonSyntaxException` out of the storage API. The test harness caught it. A crash of the entire server was not tested. The [public file loads during construction](versions/common/src/minecraft/java/org/saltslostitems/LostItemsStorage.java#L56-L61) and [return processing reads player state on ticks](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTraderJourneyManager.java#L216-L224), so failures can occur outside a recovery screen.

[Both readers](versions/common/src/minecraft/java/org/saltslostitems/LostItemsStorage.java#L591-L641) catch only I/O exceptions and allow partial codec results. A failed read may therefore throw, return a subset or look like an empty cache. [Saving all loaded records](versions/common/src/minecraft/java/org/saltslostitems/LostItemsStorage.java#L67-L72) can then replace or [delete the original file](versions/common/src/minecraft/java/org/saltslostitems/LostItemsStorage.java#L523-L538).

**Fix and check.** Distinguish missing, valid, partially decoded and unreadable files. Preserve originals and block writes to affected records until repaired. Handle malformed JSON at the storage boundary. Test truncated JSON, wrong field types, missing item registries, an unknown modded item among valid ones and read errors, followed by shutdown and restart.

### 10 · Storage failures can lose loot or restore an earlier claim

**Traced on shared code.** [Writers](versions/common/src/minecraft/java/org/saltslostitems/LostItemsStorage.java#L542-L589) truncate live JSON and accept partial encodings. Save failures are logged without informing callers. [Fetch](versions/common/src/minecraft/java/org/saltslostitems/LostItemsFetchManager.java#L173-L192) discards the original entity after appending to memory. [The admin add command](versions/common/src/minecraft/java/org/saltslostitems/DeathLootCacheCommand.java#L91-L109) removes inventory before storage has confirmed success. Player saves, entity saves and the mod's JSON are on separate schedules. A failed write or interrupted save can restore an old claim or lose the only copy of an item.

**Fix and check.** Validate a complete encoding before writing, publish a temporary file atomically where supported and retain a last-known-good backup. Return success or failure to callers. Use durable transfer IDs and recovery logic for transactions spanning Minecraft and mod files. File replacement alone cannot make those saves atomic. Exercise rejected writes and restarts at each transfer boundary in a disposable world.

### 11 · Paid fetch scans do not resume after logout or restart

**Traced on shared code.** [The menu charges supplies](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L304-L325) when [a journey is scheduled](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTraderJourneyManager.java#L98-L129). The deadline survives, but [the work queue](versions/common/src/minecraft/java/org/saltslostitems/LostItemsFetchManager.java#L55-L88) lives only in memory. [An offline player ends the job](versions/common/src/minecraft/java/org/saltslostitems/LostItemsFetchManager.java#L113-L128). [At dawn](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTraderJourneyManager.java#L216-L236), the game can release only the collected subset or clear an empty return. Remaining markers can require a second payment.

**Fix and check.** Persist a paid job and its remaining chunks. Resume it once, or refund any unfulfilled work. Verify logout and restart before the first scan, partway through several dimensions and just before dawn. Check that later deaths do not join a previously paid job unintentionally.

### 12 · Clearing an active scan can strand loot and block all future fetches

**Traced on shared code.** [Clear](versions/common/src/minecraft/java/org/saltslostitems/LostItemsStorage.java#L492-L512) resets the deadline and markers without cancelling the queued scan. [The job](versions/common/src/minecraft/java/org/saltslostitems/LostItemsFetchManager.java#L173-L192) can still move a live item to pending and discard it. A negative deadline [prevents delivery](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTraderJourneyManager.java#L219-L229), while a nonempty pending list [disables Fetch](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L199-L205). The same orphaned state can occur between [saving hidden loot and scheduling its return](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTraderJourneyManager.java#L102-L118).

**Fix and check.** Cancel and invalidate the job, release its ticket and only then clear the record. Commit pending items and deadline together. Repair existing pending records with no job or deadline. Test clear while awaiting a chunk, clear during a mixed fetch and reload of an orphaned record. A second clear destroys the pending items.

### 13 · Chunk loading can outlive the job

**Traced, especially on 1.21.11 and 26.1.2.** The [modern adapter](versions/common/src/modern/java/org/saltslostitems/WorldAccess.java#L40-L46) uses `TicketType.FORCED`. In those local Minecraft implementations this ticket type is persistent and has no expiry. [Shutdown drops the job map](versions/common/src/minecraft/java/org/saltslostitems/LostItemsFetchManager.java#L83-L88) without [releasing active tickets](versions/common/src/minecraft/java/org/saltslostitems/LostItemsFetchManager.java#L228-L238). [Waiting for entities](versions/common/src/minecraft/java/org/saltslostitems/LostItemsFetchManager.java#L130-L144) has no deadline. A shutdown mid-scan can leave chunks loaded after a restart. Multiple jobs can also depend on the same ticket.

**Fix and check.** Use a distinct, expiring, nonpersistent ticket where supported. Track users per dimension and chunk, release in every exit path, bound waiting and retain unfinished work for retry. Compare live and saved tickets before, during and after a stop, a timeout and two simultaneous jobs sharing a chunk. Preserve independently forced chunks.

## Entity tracking and trader state

**High priority**

### 14 · An item can enter two recovery pools on its final tick

**Reproduced on all four Fabric versions.** One tagged lapis item that crossed the void threshold on its expiry tick produced one normal lost entry and one fallen entry, with different IDs. This is a narrow timing window. Both records can eventually become collectible when void fetch is enabled.

The [classic hooks](versions/common/src/classic/java/org/saltslostitems/mixin/ItemEntityMixin.java#L90-L145) and [modern hooks](versions/common/src/modern/java/org/saltslostitems/mixin/ItemEntityMixin.java#L92-L147) record the below-world removal after the base tick. The remainder of the item tick can still reach the expiry hook, which does not check whether the entity has already been removed or captured.

**Fix and check.** Record one terminal reason per entity and ignore later capture attempts. Test void removal just before, on and after the normal expiry threshold. Include environment damage and expiry on one tick.

### 15 · Regular trader offers can be lost or replaced by stale market goods

**Traced on shared code.** [Applying custom offers](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L385-L388) replaces the trader's vanilla offers. [Restoration](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L312-L320) depends on a nonempty snapshot. Both the [classic](versions/common/src/classic/java/org/saltslostitems/mixin/WanderingTraderMixin.java#L144-L185) and [modern](versions/common/src/modern/java/org/saltslostitems/mixin/WanderingTraderMixin.java#L144-L181) mixins take that snapshot during trade generation, but persist only selection IDs and the lock flag. Vanilla can generate its offers lazily or load an already populated list.

A fresh trader can sell out with an empty regular snapshot. In the partial-transfer tests the snapshot size was zero on all four versions. A trader saved with custom goods can also reload them as ordinary offers. [The per-offer tracking field](versions/common/src/minecraft/java/org/saltslostitems/mixin/MerchantOfferMixin.java#L20-L39) is transient, so those offers can bypass [stock accounting](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L215-L228) when the custom market is disabled or stale. That reload scenario needs an end-to-end test.

**Fix and check.** Keep vanilla offers and use counts intact. Present custom stock through a separate session or restore the original list before serialization. Exercise a fresh trader, sellout, partial sale, save with a menu open, restart with market disabled and re-enable.

### 16 · Switching back to Market can immediately invalidate the menu

**Reproduced in server-thread calls on all four Fabric versions. Actual client frequency depends on scheduling.** The controller opened a `MerchantMenu` whose trading player was already cleared and whose `stillValid` returned false. On the newer versions a second run explicitly verified a live nearby trader, a valid recovery menu and a small ID before the switch.

[The transition guard](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L130-L152) queues its own removal with `server.execute` before opening the market. That call can run inline on the server thread. [Opening the market](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L291-L320) sets the player before the old menu closes. [Closing recovery](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L651-L668) can then clear the same player. Execution from an already queued task may mask this.

**Fix and check.** Scope the guard around the actual menu change with `try/finally`, or close the old menu before assigning the new trading player. Test a connected client on each loader, with and without public offers, and check validity on the next tick.

### 17 · Recovery inputs are at risk on disconnect or death

**Traced, lifecycle-dependent.** [Menu removal](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L404-L424) unconditionally places leftover payment and up to three supply stacks into the player inventory. Minecraft can save the departing player before closing their active menu. A refund into that discarded inventory can miss the final save. Death with inventory loss has a similar ordering risk.

**Fix and check.** Use the version's disconnected/dead-player handling, such as vanilla `clearContainer`, for the real input containers only. Never drop the mirrored grids. Abruptly disconnect, reconnect and die with all four inputs occupied. Verify one copy per input across world drops and player data, with keep-inventory both on and off.

## Gameplay, compatibility and configuration

**Medium priority**

### 18 · Picking up the last drop leaves a billable fetch marker

**Marker reproduced on all four Fabric versions. Empty journey traced.** A player collected the only tagged paper. The entity was removed and the paper was in inventory, yet one chunk remained tracked. [Classic tracking](versions/common/src/classic/java/org/saltslostitems/mixin/ItemEntityMixin.java#L213-L253) and [modern tracking](versions/common/src/modern/java/org/saltslostitems/mixin/ItemEntityMixin.java#L215-L255) handle moves and selected loss events but miss normal pickup. [Fetch eligibility](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L199-L205) accepts the marker, [the scan](versions/common/src/minecraft/java/org/saltslostitems/LostItemsFetchManager.java#L173-L192) deletes it even with zero results and [the return](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTraderJourneyManager.java#L226-L229) clears the timer without compensation. The scan also includes currently loaded chunks, unlike the description focused on unloaded drops.

**Fix and check.** Reconcile the last owned entity on pickup, hopper collection and terminal removal while preserving markers on unload. Define the loaded-chunk policy and refund a zero-yield job. Test manual pickup, hopper pickup, shared chunks and unloading with real loot.

### 19 · Cosmetic drops can enter the public market

**Reproduced on all four Fabric versions.** A synthetic vanilla `makeFakeItem()` animation produced a real rabbit's foot in stock. Vanilla's successful `/give` path can create such an entity after the player already received the item. No actual lost item funds the extra offer.

[Classic expiry](versions/common/src/classic/java/org/saltslostitems/mixin/ItemEntityMixin.java#L90-L114) and [modern expiry](versions/common/src/modern/java/org/saltslostitems/mixin/ItemEntityMixin.java#L92-L116) rely on age and owner. The hard-coded 6,000-tick minimum can also miss legitimate modded items with shorter lifespans on Forge or NeoForge.

**Fix and check.** Explicitly exclude synthetic entities and use the actual expiry decision. Compare successful and inventory-overflow grants, a genuine drop and a modded short-lifetime item. Only genuine expired items should contribute.

### 20 · Some mobs can still take owned drops

**Traced on all four game versions.** The [classic](versions/common/src/classic/java/org/saltslostitems/mixin/MobMixin.java#L19-L24) and [modern](versions/common/src/modern/java/org/saltslostitems/mixin/MobMixin.java#L19-L24) hooks cancel only the base `Mob.pickUpItem` implementation. Foxes, piglins, villagers and allays have overrides that can skip it. The README promises broader protection.

**Fix and check.** Filter tagged candidates before virtual pickup dispatch and cover any independent pickup paths. Test each species using an item it normally accepts, with ordinary untagged items as controls.

### 21 · Slow or frozen daylight can hold paid loot indefinitely

**Traced.** [The next morning](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTraderJourneyManager.java#L373-L376) is a multiple of 24,000 on the overworld clock. [Return processing](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTraderJourneyManager.java#L216-L242) requires that time and a successful spawn. Frozen daylight or a clock reset can keep the journey active and prevent another fetch. Sleeping just before dawn can also bring a replacement while the original trader is still in its [2,400-tick grace period](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTraderJourneyManager.java#L173-L205). Open menus are not refreshed when pending loot becomes available.

**Fix and check.** Keep morning as the preferred return, add a persisted deadline based on elapsed server ticks and separate loot availability from a successful spawn. Refresh active views on delivery. Test sleep, time changes, paused daylight and an open menu at dawn.

### 22 · Large entity IDs can break the Market tab

**Traced on Fabric and 1.20.1 Forge.** [Menu data](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L95-L117) stores a full trader ID in one field. Vanilla `ClientboundContainerSetDataPacket` carries a signed 16-bit value. [The client](versions/1.21.1/common/src/main/java/org/saltslostitems/client/LostItemsRecoveryMenuScreen.java#L84-L92) echoes that value, and [the server](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L445-L455) resolves it. IDs above 32,767 can become negative, zero or another entity's ID. NeoForge's negotiated advanced data payload normally carries full integers. Large list counts share the narrow-field risk.

**Fix and check.** Resolve the trader from the active server menu and send only the matching menu action. Use full-width synchronization where large values are necessary. Test 32,767, 32,768, 65,536 and 65,537 over a real connection.

### 23 · Some trader actions bypass the current menu's session checks

**Traced.** [Scroll and tab requests](versions/common/src/minecraft/java/org/saltslostitems/LostItemsNetworking.java#L31-L46) check the active container ID. Market opening and [legacy recovery actions](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L130-L205) instead use [a nearby living trader](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L445-L455). They omit the active recovery menu, matching customer, departure and busy-state checks used in [normal interaction](versions/common/src/modern/java/org/saltslostitems/mixin/WanderingTraderMixin.java#L111-L135). [Menu validation](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L434-L449) can even reassign the customer. Old UI handlers remain registered although the current server does not send the old recovery screen.

**Impact and check.** A stale request may replace another session or act after closure. The reviewed claim code still uses the requesting player's UUID. I found no evidence here of reading another player's private cache. Remove obsolete actions if compatibility permits, or bind them to the current, valid session. Verify that closing, moving away, changing traders and a second customer invalidate stale actions without affecting balances.

### 24 · The config accepts costs that cannot fit in the menu

**Traced on all targets.** [Validation](versions/1.21.1/common/src/main/java/org/saltslostitems/client/SaltsLostItemsConfigScreen.java#L501-L510) and [the shared clamp](versions/common/src/minecraft/java/org/saltslostitems/LostItemsConfig.java#L342-L347) allow 1–99. The menu has [one slot per requirement](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L455-L470) and checks [one payment stack](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L238-L241) or [one supply stack](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L703-L726). Vanilla 65 emeralds, two regular potions or 17 pearls cannot fit in their respective slots. A registered but unusable item such as air can also pass ID validation.

**Fix and check.** Validate item, components and amount together on load and in the editor, or support payment from multiple stacks. Show a specific error for an impossible price. Test each item's actual limit and one above it.

### 25 · Client rules can disagree with what the server charges

**Traced.** The [active screen](versions/26.1.2/common/src/main/java/org/saltslostitems/client/LostItemsRecoveryMenuScreen.java#L267-L286) enables actions and draws [layout and requirements](versions/26.1.2/common/src/main/java/org/saltslostitems/client/LostItemsRecoveryMenuScreen.java#L433-L479) using local config. [Menu synchronization](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L45-L56) omits prices, required items and feature flags. A client expecting ten emeralds can disable redemption on a server charging five, or show the wrong supply slots. Server validation still applies. The README advises matching configs manually.

**Fix and check.** Send a server-authored snapshot of active rules when opening the menu and refresh or invalidate it on changes. Make the client editor's scope explicit. Connect with intentionally different items, costs and feature flags and verify display, insertion and charge agree.

### 26 · Invalid config is overwritten and failed saves can show success

**Reproduced overwrite on all four Fabric versions. Traced misleading status.** A truncated config containing a disabled fetch setting was replaced by defaults with fetch enabled. [Load](versions/common/src/minecraft/java/org/saltslostitems/LostItemsConfig.java#L55-L68) always writes after parsing. [Save](versions/common/src/minecraft/java/org/saltslostitems/LostItemsConfig.java#L331-L340) logs I/O errors without returning a result, and [the editor](versions/1.21.1/common/src/main/java/org/saltslostitems/client/SaltsLostItemsConfigScreen.java#L440-L448) reports success unconditionally.

**Fix and check.** Preserve unreadable files and clearly distinguish fallback, live changes and durable saves. Test invalid JSON, a missing file, read-only storage and a restart after a failed edit.

### 27 · Storage work grows with the entire market on the server thread

**Traced performance risk.** [Every public addition](versions/common/src/minecraft/java/org/saltslostitems/LostItemsStorage.java#L81-L85) merges an entry, [normalizes and writes the whole pool](versions/common/src/minecraft/java/org/saltslostitems/LostItemsStorage.java#L542-L558). [Normalization](versions/common/src/minecraft/java/org/saltslostitems/LostItemsStorage.java#L679-L689) repeatedly [scans prior entries](versions/common/src/minecraft/java/org/saltslostitems/LostItemsStorage.java#L747-L775), which can be quadratic per save for many distinct stackable items. Player data is also rewritten per captured stack. [Menu refresh](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L592-L616) copies full lists for a small visible page. Storage has no eviction for loaded player records and no explicit public retention limit. No tick-time measurement was made.

**Fix and check.** Index compatible stacks and entry IDs, use cheap counts and page reads, and batch durable changes without widening the loss window in 10. Evict clean offline records. Benchmark bursts of ordinary farm drops and many unique named stacks. Measure tick duration, memory and bytes written. Agree on a retention policy before expiring anyone's loot.

### 28 · Recovery traders can spawn in unsafe locations or after a non-death respawn

**Traced.** After ten attempts [the fallback](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTraderJourneyManager.java#L338-L367) samples height at the player's column but applies it at the chunk center. If that fails, it uses the player's position without checking the floor or clearance. [Llamas reuse the trader search](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTraderJourneyManager.java#L302-L333). The [respawn hook](versions/common/src/components/java/org/saltslostitems/mixin/PlayerMixin.java#L68-L72) ignores the supplied `alive` flag. Minecraft can remove the old player before copying it on an End return, making the old object appear dead. A recovery trader and two llamas can be generated even with no loot. The code does not consult the normal trader-spawning rule.

**Fix and check.** Use the respawn reason, validate the final position for each species and retry with a delay when no safe position exists. Decide whether free respawn traders should respect world rules or require outstanding loot. Test End credits, actual death, cliffs, water, caves and the Nether.

### 29 · Modded rarity values can break market pricing

**Traced on Forge and NeoForge.** Both the [1.20.1 price calculation](versions/1.20.1/common/src/main/java/org/saltslostitems/LostItemPrice.java#L38-L69) and [newer calculation](versions/common/src/components/java/org/saltslostitems/LostItemPrice.java#L41-L70) switch twice over only four vanilla rarities. These loaders support extended rarity enums. An extra enum value can cause a switch exception while [creating a market offer](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L356-L360).

**Fix and check.** Give both switches a conservative fallback. Test stackable and non-stackable modded items with an extra rarity alongside ordinary stock. Verify the remaining trades still open.

## Lower priority and maintenance

### 30 · The autofill change also alters ordinary trader trades

**Traced.** [The legacy mixin](versions/1.20.1/common/src/main/java/org/saltslostitems/mixin/MerchantMenuMixin.java#L28-L46) and [modern mixin](versions/common/src/modern/java/org/saltslostitems/mixin/MerchantMenuMixin.java#L28-L46) branch on trader type. They cap automated payment to the amount for one trade even when the lost-item market is disabled. This changes vanilla repeat-trade behavior. Check the selected offer's tracking metadata before overriding autofill. Compare vanilla repeat purchases with the feature enabled and disabled.

### 31 · Development logs expose routine player and inventory details

**Traced.** [Offer creation](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L356-L369), [trade completion](versions/common/src/minecraft/java/org/saltslostitems/LostItemsTradeController.java#L229-L239) and [despawn](versions/common/src/classic/java/org/saltslostitems/mixin/ItemEntityMixin.java#L102-L113) write verbose messages at INFO. These can include player UUIDs, item names, quantities and emerald totals. [Formatting](versions/common/src/components/java/org/saltslostitems/LostItemsDebug.java#L22-L32) runs even when the resulting details are unnecessary. Move routine traces to guarded debug logging, minimize identifiers and keep actionable failures visible. Check default logs during a burst of drops.

## What is working

- The offline Gradle build and [archive checks](build.gradle.kts#L130-L165) passed. All eight installable JARs had the expected Salt's Lost Items metadata, resources and classes. The test tasks reported `NO-SOURCE`. The build currently provides no automated gameplay regression coverage.
- [Administrative commands](versions/common/src/minecraft/java/org/saltslostitems/DeathLootCacheCommand.java#L33-L50) have a permission requirement. [The classic implementation](versions/common/src/classic/java/org/saltslostitems/WorldAccess.java#L20-L24) uses permission level two and [the modern implementation](versions/common/src/modern/java/org/saltslostitems/WorldAccess.java#L20-L24) uses the gamemaster predicate.
- The primary recovery path uses the server player as the cache owner. [Scroll requests](versions/common/src/minecraft/java/org/saltslostitems/LostItemsNetworking.java#L31-L39) check the active menu, and [refresh](versions/common/src/minecraft/java/org/saltslostitems/LostItemsRecoveryMenu.java#L597-L606) clamps offsets. [Mixed-owner merging](versions/common/src/classic/java/org/saltslostitems/mixin/ItemEntityMixin.java#L199-L208) is explicitly blocked.
- The rename importer stages copies and favors current data. Keep that behavior when adding item format conversion. The shared implementation makes most fixes applicable across loaders, while platform-specific tests remain essential.

## Recommended implementation order

| Order | Work | Acceptance condition |
| --- | --- | --- |
| 1 | Centralize recovery claims, market reservations and change handling. Cover 01–06 and 08. | No duplicate output or refund, no lost remainder and no charge after a failed transfer. |
| 2 | Protect stored data and handle terminal entity events once. Cover 07, 09–10, 14 and 19. | Valid saves round-trip without changes. Invalid saves remain intact. Every real drop reaches at most one destination. |
| 3 | Make paid jobs resumable and clean up tickets. Cover 11–13, 18 and 21. | Every accepted journey ends in delivery or a documented refund. Pending records have a path to completion and ticket counts return to baseline. |
| 4 | Separate vanilla offers, bind sessions to menus, handle disconnects and synchronize rules. Cover 15–17 and 22–26. | The correct trader stays open across tab changes. Inventory, customer identity and displayed costs agree after reconnect and reload. |
| 5 | Add compatibility and performance tests. Cover 20 and 27–31. | Normal mob and trader behavior remains intact outside intended changes. Large saves, extended rarities and edge-case spawns are tested on supported loaders. |

Start with permanent automated tests for the reproduced failures. Run the same suite on Fabric and the paired loader for each Minecraft version. Add connected-client checks for screen state, a two-player stock test, and stop/restart tests that inspect both world entities and the mod's JSON. Count nested contents, cursor stacks, change and ground drops alongside player inventory. A passing build alone would have missed every reproduced gameplay failure above.
