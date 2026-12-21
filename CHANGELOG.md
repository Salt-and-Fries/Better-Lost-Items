# Changelog

## 1.4 recovery, market and version support

- Dynamic Recovery pricing now defaults to 5–64 emeralds for all current Lost Loot. The screen displays one server-calculated cost. Fixed pricing remains available.
- Public trade quantities now depend on the item and stay locked to the trader. After a sale the remaining stock is available to other traders.
- Public prices account for equipment, useful enchantments, wear and contents. Premium trades can require a second payment. Added registry ID and tag overrides, modded item support and a public blacklist.
- Adjusted pack metadata so both resource and data packs load cleanly on 1.21.11.
- Added a Recovery tab switch, enabled by default. Turning off both Recovery and Public market restores vanilla wandering trader interactions.
- With only Public market enabled, death drops that time out become public offers and appear before ordinary stock. Existing private loot stays private and public prices are unchanged.
- Added Fabric and NeoForge for Minecraft 26.2, 26.3, 26.4 and 26.4.1. The two 26.4 releases share one 26.4.x JAR per loader.
- Updated the build to Prism 0.7.1 and Gradle 9.9.4. The mod remains at version 1.4.
- Recovery files use the running Minecraft patch’s data version, so the shared JAR can upgrade saved items from 26.4 to 26.4.1.
- Restricted cache commands and the configuration editor to administrators (level 3 or 4). Losing access closes the editor. Trading and recovering personal items remain available to all players.
- Fixed the 26.4.x inventory overlay swallowing Redeem clicks and kept trader tabs aligned when the screen changes size. Scrolling the 26.x editor keeps controls out of the status bar.
- Made recovery claims and public sales check the live stack and available space before delivery. Fixed duplicate change, interrupted payments and lost remainders.
- Separated public offers from normal trader saves and bound tab changes to the active customer.
- Added versioned snapshots, migration backups, a capture journal and recovery for interrupted paid journeys. Keep the whole world and player data together when restoring.
- Corrected death-drop tracking, container spills on 1.20.1, mob pickup, fake drops and simultaneous expiry and void removal.
- Added a return deadline for frozen daylight, refunds for empty journeys and safe spawn checks for traders and llamas.
- Synced recovery rules per menu and validated costs and save results in the settings screen. Update clients and servers together.
- Added [dedicated server regression checks](FIXES.md) for all 14 builds.

## 1.3 multi-loader port

- Added Fabric builds for Minecraft 1.20.1, 1.21.1, 1.21.11 and 26.1.2.
- Added Forge for 1.20.1 and NeoForge for 1.21.11 and 26.1.2.
- Renamed the mod to Salt's Lost Items with the ID `salts_lost_items`. Existing settings, world caches, item ownership and trader selections carry over on upgrade.
- Added the Fabric client command `/saltslostitems` to open the configuration screen.
- Added a shared Prism build that collects the eight installable JARs in `build/mods/`.
