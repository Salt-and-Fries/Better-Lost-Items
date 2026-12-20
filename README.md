# Salt's Lost Items

Salt's Lost Items turns Minecraft's saddest little moment, watching your gear vanish forever, into a strange and delightful wandering-trader recovery system.

Instead of every despawned item simply disappearing into the void of forgotten pixels, this mod tracks lost loot, saves it to the world, and lets wandering traders become mysterious item-recovery merchants.

## What It Does

Salt's Lost Items adds two big ideas:

- Unclaimed despawned items become wandering trader stock.
- Player death loot can be recovered later through a custom wandering trader tab.

That means random world drops can reappear in trader markets, while items you personally lost after dying are kept in your own recovery cache.

## Features

- Tracks unlabeled despawned items and saves them to a server/world file.
- Adds up to 8 lost-world-item trades to wandering traders.
- Removes public lost-item trades permanently after purchase.
- Keeps each wandering trader's market offers stable after they spawn.
- Prevents duplicate item offers in the same trader market.
- Merges stackable unclaimed items so one item type does not flood the trade menu.
- Tags items dropped from player deaths with that player's UUID.
- Saves despawned player death drops to that player's personal lost-loot cache.
- Adds a custom wandering trader recovery tab for player death loot.
- Lets players pay one flat configured cost to move all lost death loot into retrieved loot.
- Provides a retrieved-loot inventory where players can take items back normally.
- Supports shift-clicking retrieved loot into the player inventory.
- Keeps death-loot stacks separate so multiple stacks of the same item are all recoverable.
- Prevents mobs from picking up player death drops.
- Handles cactus-deleted death loot by sending it directly to recoverable lost loot.
- Tracks death drops in unloaded chunks and lets traders fetch them later.
- Supports special hidden burned loot and void/fallen loot pools.
- Lets players provide extra configured supplies to recover burned or void-lost items.
- Makes fetching immersive: the trader walks away, despawns, and returns the next morning with the loot.
- Spawns a nearby wandering trader after a player respawns if none are close enough.
- Includes admin commands for testing or managing player death-loot caches.
- Includes a configuration screen in Forge and NeoForge’s mod list and through the Fabric client command `/saltslostitems`.
- Saves config changes live without needing a game restart.

## Wandering Trader Market

When normal, unlabeled items despawn, they are saved into the public unclaimed pool.

Wandering traders can then offer those items as trades. These are priced based on the item's rough value, including things like rarity, enchantments, durability, custom names, and stack size.

Once a player buys one of these items, it is removed from the public pool. No item duplication shenanigans here. The trader is not a magician, just a very suspicious businessperson.

## Death Loot Recovery

When a player dies, the items dropped from that death are tagged as belonging to that player.

If those items despawn, they are saved to that player's personal lost-loot cache. When the player opens the wandering trader recovery tab, they can see:

- Lost Loot: items waiting to be purchased back.
- Retrieved Loot: items already paid for and ready to collect.

The player pays one configured cost to redeem all currently lost death loot at once. By default, this is 10 emeralds.

## Fetch Journeys

Sometimes death loot is not gone yet. It is just sitting far away in unloaded chunks, frozen in time like tiny item ghosts.

The Fetch system lets a wandering trader go retrieve that loot:

1. The player places the required journey supplies in the fetch slots.
2. The player presses Fetch.
3. The wandering trader walks away and despawns.
4. The mod scans tracked death-loot chunks and gathers matching items.
5. The next Minecraft morning, a wandering trader returns nearby.
6. The fetched loot becomes available in the player's Lost Loot list.

Optional fetch supplies can also recover:

- Burned Loot: death items destroyed by fire or lava.
- Void Loot: death items deleted by falling into the void.

Both of these systems can be enabled, disabled, and customized.

## Config

Salt's Lost Items creates a config file:

```text
config/salts_lost_items.json
```

In Forge or NeoForge, open the mod list and select Salt's Lost Items to edit the config. In Fabric, run `/saltslostitems` in a world. Changes apply locally. On a dedicated server, configure the server’s own file and use matching settings on clients.

Configurable options include:

- The item used to pay for death-loot recovery.
- The amount required for death-loot recovery.
- Whether idle despawned items without a player tag can become wandering trader market offers.
- Whether the fetch system is enabled.
- Whether fetch uses food or a custom item for journey supplies.
- The custom journey item, potion type, and amount.
- Whether burned loot can be recovered.
- The burned-loot fetch item, potion type, and amount.
- Whether void loot can be recovered.
- The void-loot fetch item, potion type, and amount.

Changes made through the config screen are saved immediately and take effect without restarting the game.

## Commands

Players with cheats/operator permissions can use:

```text
/deathlootcache <player> clear
/deathlootcache <player> add
/deathlootcache <player> list
```

Command behavior:

- `clear` removes all cached death loot for the selected player.
- `add` moves the selected player's current inventory into their death-loot cache.
- `list` prints the player's cached lost, retrieved, burned, fallen, and pending fetch loot.

These are especially useful for testing the recovery UI.

## Installation

Install the JAR for your exact Minecraft version and loader in the `mods` folder on both the client and server. Fabric also requires Fabric API. Remove the previous JAR before upgrading. Install the same version of Salt's Lost Items on the client and server.

| Minecraft | Java | Fabric Loader | Fabric API | Forge | NeoForge |
| --- | --- | --- | --- | --- | --- |
| 1.20.1 | 17 | 0.16.10 | 0.92.6+1.20.1 | 47.4.0 | — |
| 1.21.1 | 21 | 0.16.10 | 0.116.1+1.21.1 | — | 21.1.95 |
| 1.21.11 | 21 | 0.19.2 | 0.141.4+1.21.11 | — | 21.11.42 |
| 26.1.2 | 25 | 0.19.2 | 0.149.0+26.1.2 | — | 26.1.2.59-beta |

The table lists the dependencies used to build the mod. For example, the NeoForge build for Minecraft 1.21.1 is `salts_lost_items-1.21.1-NeoForge-1.3.jar`.

## Building from source

Install JDK 25 for Gradle and Prism. The wrapper selects a Java 25 daemon, and the individual modules use Gradle toolchains for the versions listed above. Gradle can provision missing toolchains through Foojay. Run these commands from the repository root in PowerShell.

```powershell
.\gradlew.bat build
```

The eight installable JARs are collected in `build/mods/`. The build runs `verifyModJars` to check the loader metadata, common code, screens, textures and mixins in those archives. To work on one target, use its Gradle path. Its JAR is written to `versions/<minecraft>/<loader>/build/libs/` alongside a separate sources archive.

```powershell
.\gradlew.bat :1.21.1:neoforge:build
.\gradlew.bat :1.20.1:forge:runClient
.\gradlew.bat :26.1.2:fabric:runServer
```

### Repository layout

- `settings.gradle.kts` declares the Prism projects. `build.gradle.kts` sets dependency versions, metadata, shared source directories and packaging.
- `versions/common/src/main/` holds loader-free Java types, translations, textures and the mod icon.
- `versions/common/src/minecraft/` holds the storage, trading, recovery menu, fetch and network dispatch code compiled against each Minecraft target.
- `versions/common/src/classic/` covers 1.20.1 and 1.21.1. `modern/` covers 1.21.11 and 26.1.2. `components/` contains the data component and packet codec code used from 1.21.1 onward.
- `versions/common/src/fabric/` and `versions/common/src/neoforge/` hold the entry points shared by those loaders.
- `versions/<minecraft>/common/` contains the version-specific screens, API adapters, pack metadata and mixin configuration.
- `versions/<minecraft>/<loader>/` contains each loader’s metadata, network bindings and remaining platform hooks.

## Notes

The public market uses `salts_lost_items/unclaimed_items.json` inside the world save. Personal caches are in `salts_lost_items/players/<uuid>.json`. On the first launch after upgrading, the mod copies the previous configuration and lost-item records if the new files and directories are absent. Existing settings and loot under the new name take priority. Minecraft item serialization varies by game version, so back up the world before changing versions.

The mod is designed around server-side authority for storage, trades, recovery, and fetch behavior. Clients mostly handle rendering screens and sending button/scroll requests.

## Why?

Because losing items forever is painful.

Because wandering traders needed a better job.

Because the idea of some weird llama merchant finding your lava-burned shulker box remains and selling them back to you is exactly the kind of Minecraft nonsense we deserve.

