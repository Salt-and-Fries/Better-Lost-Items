# Salt's Lost Items

Salt's Lost Items turns Minecraft's saddest little moment, watching your gear vanish forever, into a strange and delightful wandering-trader recovery system.

Instead of every despawned item simply disappearing into the void of forgotten pixels, this mod tracks lost loot, saves it to the world, and lets wandering traders become mysterious item-recovery merchants.

## What It Does

Salt's Lost Items adds two big ideas:

- Unclaimed despawned items become wandering trader stock.
- Player death loot can be recovered later through a custom wandering trader tab.

By default, random world drops can reappear in trader markets and your own death drops stay private. Administrators can [configure the two features independently](#trader-settings).

## Features

- Tracks unlabeled despawned items and saves them to a server/world file.
- Adds up to 8 lost-world-item trades to wandering traders.
- Removes public lost-item trades permanently after purchase.
- Keeps a trader's selection stable during a trade. New priority stock can appear when you reopen the market.
- Prevents duplicate item offers in the same trader market.
- Merges stackable unclaimed items so one item type does not flood the trade menu.
- Tags items dropped from player deaths with that player's UUID.
- Saves despawned player death drops to that player's personal lost-loot cache.
- Adds a custom wandering trader recovery tab for player death loot.
- Charges one price for all current Lost Loot. Dynamic pricing is on by default, with an optional fixed fee.
- Lets players pick up retrieved stacks, split them or swap them into an empty hotbar or offhand slot.
- Supports shift-clicking retrieved loot into the player inventory.
- Keeps death-loot stacks separate so multiple stacks of the same item are all recoverable.
- Protects owned drops during normal mob item pickup.
- Handles cactus-deleted death loot by sending it directly to recoverable lost loot.
- Tracks death drops in unloaded chunks and lets traders fetch them later.
- Supports special hidden burned loot and void/fallen loot pools.
- Lets players provide extra configured supplies to recover burned or void-lost items.
- Saves paid journeys and delivers collected loot the next morning, with a fallback if daylight stops.
- Looks for a safe trader spawn after death when world rules allow it and no trader is nearby.
- Includes admin commands for testing or managing player death-loot caches.
- Includes a configuration screen in Forge and NeoForge’s mod list and through the Fabric client command `/saltslostitems`.
- Saves config changes live without needing a game restart.

## Wandering Trader Market

With **Public market** enabled, ordinary items that despawn enter a shared pool. If **Recovery tab** is off, death drops that time out also enter this pool. Anyone can buy them at normal market prices.

Traders list up to eight distinct offers. Death drops take the first slots, even on an existing trader the next time you open the market. If there are more than eight distinct death drops, each trader picks a sample. An ordinary stack of the same item stays separate and can be offered once the priority stock sells out.

A trader sells each item variant once. The quantity stays **locked to the trader** across closing the window, switching tabs and saving the world. For example, a trader offering 4 bones from a stack of 64 sells just those 4. The remaining 60 stay available to other traders. Restocking the same item does not reset a purchase.

| Example | Usual quantity per offer |
| --- | --- |
| Cobblestone | 16–32 |
| Logs, coal | 8–12 |
| Rotten flesh | 6–8 |
| Bones, string, gunpowder | 2–4 |
| Iron or gold ingots | 3–6 |
| Diamonds, ender pearls | 1–2 |
| Tools, armor, enchanted books | 1 |

The trader charges for the quantity actually available. Material, equipment attributes, condition, useful enchantments and standard container contents affect prices. Names and curses add no premium. At 24 and 32 points of value, one and then two diamonds replace 8 emeralds each in the second slot. A new diamond pickaxe costs 12 emeralds. With Efficiency V, Unbreaking III and Mending it costs 18 emeralds and 1 diamond. Automatic prices top out at 64 emeralds and 2 diamonds.

Click or shift-click to buy. The server checks both payments, current stock and room for the whole result before completing the sale. Change stays in the payment slots until you take it or close the window. Ordinary wandering trader offers keep their own uses and autofill behavior.

## Death Loot Recovery

With **Recovery tab** enabled, items dropped on death belong to that player.

If those items despawn, they go to **Lost Loot**. Cactus damage also goes directly to Lost Loot. On 1.20.1, a recoverable shulker box or bundle retains its contents inside the recovered container.

Pay the displayed cost once to move all current Lost Loot to **Retrieved Loot**. The server shows one total, normally **5–64 emeralds**. It includes every page of Lost Loot. You never pay again for items in Retrieved Loot. If more loot arrives, review the updated price before clicking again. Click to take a stack, right-click with an empty cursor for half, shift-click to move what fits, or swap into an empty hotbar or offhand slot. Take bundles into your inventory before editing their contents.

## Fetch Journeys

Put journey supplies into the recovery menu and press **Fetch**. Extra supplies let you include items lost to fire, lava or the void. The trader walks away while the server checks your tracked death locations in both loaded and unloaded chunks.

- Paid scans resume when you return after a logout or restart. Drops tagged after the purchase stay for a later trip.
- After the scan, collected items enter Lost Loot at the next morning or after 24,000 elapsed game ticks from purchase, whichever comes first. A trader can return when a safe location is available. You can collect the items from any wandering trader.
- If nothing is collected, the exact supplies return to Retrieved Loot. A partial trip delivers what it found. Locations that timed out remain tracked for a later fetch.
- A recovery trader and up to two llamas can spawn near you after a death or completed trip. The server respects mob and trader spawning rules, checks for safe ground and skips the spawn if a trader is already nearby.

## Config

Salt's Lost Items creates a config file:

```text
config/salts_lost_items.json
```

Join a world with administrator permission (level 3 or 4) to edit settings. On Forge or NeoForge, open the mod list in game and select Salt's Lost Items. On Fabric, run `/saltslostitems`. The editor closes if you lose administrator permission. Changes apply locally. For multiplayer, edit the dedicated server’s file and restart the server. Each recovery menu uses the server’s prices, supplies and enabled features. Your client’s settings stay local.

### Trader settings

Both switches default to on. **Recovery tab** uses `recovery_enabled` in the JSON file. **Public market** was called **Idle loot table** and keeps the existing key `idle_dropped_items_loot_table_enabled`.

| Public market | Recovery tab | What the trader offers | Where timed-out death drops go |
| --- | --- | --- | --- |
| On | On | Public trades and private Recovery. An empty market opens Recovery first. | The owner's Lost Loot |
| On | Off | Public trades without tabs, or vanilla trades when the selection is empty | Public stock, listed first |
| Off | On | Vanilla trades with a Recovery tab | The owner's Lost Loot |
| Off | Off | Vanilla trading without mod tabs or extra recovery spawns | They disappear as in vanilla |

The settings in effect when an item despawns determine where it goes. Disabling Recovery preserves existing private loot and pauses paid fetches until Recovery is enabled again. Fire, lava, cactus and void destruction follow vanilla behavior while Recovery is off. Disabling the market preserves existing public stock and stops new public captures.

### Recovery pricing

In `config/salts_lost_items.json`, `dynamic_recovery_cost` defaults to `true`, including for older configs without this key. Switch it off to use the saved `death_loot_payment_amount` (default 10). Both modes use `death_loot_payment_item` (default emeralds). The payment must fit one slot.

The minimum is also the base fee. Add the value of each unredeemed item, multiply once, round to the nearest whole item and clamp to the configured range. Ordinary building blocks contribute at most 3 emeralds combined. A shulker box costs 1 plus its contents. Dropped resources count by quantity, including compressed blocks.

| Server setting | Default | Effect |
| --- | --- | --- |
| `minimum_recovery_cost` | 5 | Base fee and lower limit |
| `maximum_recovery_cost` | 64 | Upper limit |
| `recovery_cost_multiplier` | 1.0 | Scale the total before rounding and limits |
| `include_container_contents` | true | Include standard shulkers, bundles and compatible modded storage |
| `account_for_durability` | true | Worn gear gets up to a 25% discount |
| `account_for_enchantments` | true | Useful enchantments add at most 1 per item |

With defaults, 36 stacks of cobblestone cost 8 emeralds. Four pieces of iron armor, four iron tools and 24 stacks of cobblestone cost 14. Eight fresh netherite pieces cost 33, or 50 with an empty shulker and 64 diamonds.

### Modded items and custom prices

The server reads `config/salts_lost_items/item_prices.json` at startup. The file starts with empty `items`, `tags` and `blacklist` sections. Exact registry IDs override the first matching tag rule in file order. Each winning entry supplies the entire rule. Automatic pricing handles unspecified fields using recognized materials, common `c:` and `forge:` tags, combat and tool attributes, then rarity.

```json
{
  "items": {
    "minecraft:bone": { "min_trade_amount": 2, "max_trade_amount": 4 },
    "examplemod:alloy": { "emeralds": 6, "quantity": 2, "recovery_cost": 1 },
    "examplemod:staff": {
      "emeralds": 24,
      "secondary_item": "minecraft:diamond",
      "secondary_amount": 2
    }
  },
  "tags": {
    "c:ingots/steel": { "emeralds": 4, "quantity": 8 }
  },
  "blacklist": ["examplemod:creative_cell", "#examplemod:unobtainable"]
}
```

- `quantity` is the reference quantity for `emeralds` and `recovery_cost` (default 1). An explicit quantity fixes the lot size unless a trade range is supplied. Short lots scale the primary price up to the next whole emerald.
- `emeralds` sets the public price directly. `secondary_item` and `secondary_amount` specify an additional payment per offer. The secondary item must be registered, fit one slot and differ from both emeralds and the result. A missing optional mod currency disables that offer.
- `recovery_cost` sets a separate contribution to the private fee. Container contents are counted independently. Public blacklists do not prevent private recovery.
- Emeralds, emerald blocks and certain creative-only blocks are excluded from public trading. Blacklisted public drops expire normally. Previously stored stacks are filtered at selection time.
- Standard container components, bundles and legacy inventory tags are readable. Proprietary storage and energy systems need mod-specific support or a manual price. Inspections stop after four levels, 256 contained stacks per offer or 4,096 across a recovery. Exceeding the budget prices the contents at the cap.

### Fetch settings

- Whether the fetch system is enabled.
- Whether fetch uses food or a custom item for journey supplies.
- The custom journey item, potion type, and amount.
- Whether burned loot can be recovered.
- The burned-loot fetch item, potion type, and amount.
- Whether void loot can be recovered.
- The void-loot fetch item, potion type, and amount.

A successful screen edit applies immediately. Reopen a recovery menu after changing settings. Costs must fit in one slot for the selected item. The editor rejects invalid settings and reports failed saves. If the JSON cannot be read, the mod uses defaults and preserves the file. Repair it before saving new settings.

## Commands

The following commands require administrator permission (level 3 or 4) or the server console. Regular players can use the trading and recovery features enabled by the server.

```text
/deathlootcache <player> clear
/deathlootcache <player> add
/deathlootcache <player> list
```

Command behavior:

- `clear` permanently removes the selected player’s cached loot, including pending deliveries and tracked locations. It cancels a paid scan and returns its saved supplies to the player.
- `add` moves the selected player's current inventory into their death-loot cache.
- `list` prints the player's cached lost, retrieved, burned, fallen, and pending fetch loot.

These are especially useful for testing the recovery UI.

## Installation

Install the JAR for your Minecraft version and loader in the `mods` folder on both the client and server. Fabric also requires Fabric API. Remove the previous JAR before upgrading. Install the same version of Salt's Lost Items on the client and server.

| Minecraft | Java | Fabric Loader | Fabric API | Forge | NeoForge |
| --- | --- | --- | --- | --- | --- |
| 1.20.1 | 17 | 0.16.10 | 0.92.6+1.20.1 | 47.4.0 | — |
| 1.21.1 | 21 | 0.16.10 | 0.116.1+1.21.1 | — | 21.1.95 |
| 1.21.11 | 21 | 0.19.2 | 0.141.4+1.21.11 | — | 21.11.42 |
| 26.1.2 | 25 | 0.19.2 | 0.149.0+26.1.2 | — | 26.1.2.59-beta |
| 26.2 | 25 | 0.20.1 | 0.161.0+26.2 | — | 26.2.0.93 |
| 26.3 | 25 | 0.20.1 | 0.166.2+26.3 | — | 26.3.0.119 |
| 26.4 | 25 | 0.20.1 | 0.169.4+26.4 | — | 26.4.0.34-beta |
| 26.4.1 | 25 | 0.20.1 | 0.170.0+26.4.1 | — | 26.4.1.3-beta |

**For Minecraft 26.4 and 26.4.1, use the same 26.4.x file for your loader.** Choose `salts_lost_items-26.4.x-Fabric-1.4.jar` or `salts_lost_items-26.4.x-NeoForge-1.4.jar`. Use the Fabric API or NeoForge release for your installed Minecraft version. The table lists the combinations tested. Future 26.4 patches have not been tested.

## Building from source

Install JDK 25 for Gradle and Prism. The wrapper selects a Java 25 daemon, and the individual modules use Gradle toolchains for the versions listed above. Gradle can provision missing toolchains through Foojay. Run these commands from the repository root in PowerShell.

```powershell
.\gradlew.bat build
```

The 14 installable JARs are collected in `build/mods/`. The build runs `verifyModJars` to check the loader metadata, common code, screens, textures and mixins in those archives. To work on one target, use its Gradle path. Both 26.4 releases use the `:26.4` project. Its JAR is written to `versions/<minecraft>/<loader>/build/libs/` alongside a separate sources archive.

```powershell
.\gradlew.bat :1.21.1:neoforge:build
.\gradlew.bat :1.20.1:forge:runClient
.\gradlew.bat :26.1.2:fabric:runServer
.\gradlew.bat :26.4:fabric:build :26.4:neoforge:build
```

### Repository layout

- `settings.gradle.kts` declares the Prism projects. `build.gradle.kts` sets dependency versions, metadata, shared source directories and packaging.
- `versions/common/src/main/` holds loader-free Java types, translations, textures and the mod icon.
- `versions/common/src/minecraft/` holds the storage, trading, recovery menu, fetch and network dispatch code compiled against each Minecraft target.
- `versions/common/src/classic/` covers 1.20.1 and 1.21.1. `modern/` covers 1.21.11 and all supported 26.x releases. `components/` contains the data component and packet codec code used from 1.21.1 onward.
- `versions/common/src/26/` shares the 26.x screens and loader bindings. The `26_2`, `26_3` and `pre26_*` source directories isolate changes to registries, cursor handling, inventory returns and slot sections.
- `versions/common/src/fabric/` and `versions/common/src/neoforge/` hold the entry points shared by those loaders.
- `versions/<minecraft>/common/` contains the version-specific screens, API adapters, pack metadata and mixin configuration.
- `versions/<minecraft>/<loader>/` contains each loader’s metadata, network bindings and remaining platform hooks.

## Upgrades and backups

**Update both the client and server together.** Version 1.4 changes the menu messages and save format. Stop the server and back up the whole world, player data and config before updating. Test world upgrades on a copy, especially with modded items. Keep the original backup for a downgrade.

The shared 26.4.x JAR reads the data version from the running game. Upgrading from 26.4 to 26.4.1 can update saved items. To return to 26.4, restore a backup from before the upgrade.

The world’s `salts_lost_items/` directory includes public stock in `unclaimed_items.json`, personal caches under `players/` and the capture journal `captures.jsonl`. Keep these together with the same world and player saves when restoring. A previous snapshot may be available as `.bak`. During upgrades, `.unversioned.bak` or `.v<version>.bak` preserves the earlier file.

The first launch after a rename copies old records and settings when the new paths are absent. Current files take priority. The mod uses Minecraft’s data fixes for older versioned stacks and recognizes legacy `Count` and `tag` records. Unversioned component records are read with the running game’s codec. Missing modded items, newer schemas or damaged records can block a cache. A damaged journal blocks the storage system. Keep the files, check the server log, restore a consistent backup or repair the recorded problem, then restart.

See the [fix list and server check instructions](FIXES.md) for coverage and remaining test limits.

## Why?

Because losing items forever is painful.

Because wandering traders needed a better job.

Because the idea of some weird llama merchant finding your lava-burned shulker box remains and selling them back to you is exactly the kind of Minecraft nonsense we deserve.

