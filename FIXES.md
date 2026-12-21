# Salt's Lost Items 1.4 fixes and verification

This is the follow-up to the [31 findings in the 1.3 review](REVIEW.md). Install the matching 1.4 build on both sides. The recovery protocol and cache format changed. Before upgrading, stop the server and back up the world, player data and config together. See [upgrades and backups](README.md#upgrades-and-backups).

## What changed

The numbers below match the original review. The last column distinguishes checks run in the development servers from paths examined in source.

| Finding | Change | Verification |
| --- | --- | --- |
| 01 | Only a successful debit of the displayed entry can move a retrieved stack. Swaps require an empty destination. | Hotbar, offhand, occupied slot, split stack, refresh and rejected clicks. |
| 02 | Both grids intercept direct clicks. Bundle contents can only be edited after taking the container. | Whole-bundle withdrawal, blocked cursor deposits and shift-click. Component builds use a filled bundle. |
| 03 | Every market sale checks the live ID, stack and count on the server before charging. Other open offers for that entry are invalidated. | Two synthetic buyers, two different traders, both purchase orders and a stale offer. |
| 04 | Excess payment stays in the input until normal menu cleanup. | Counted change in inventory, on the ground and in the input before and after close with a full inventory. |
| 05 | Loader-specific 1.20.1 hooks keep a recoverable container intact and suppress its spill. | Cactus destruction of a shulker containing seven diamonds on Fabric and Forge. Counted the box and loose drops. |
| 06 | Market shift-click plans space for the entire result before settlement. | Available capacity of 0, 1, 15 and 16 for a 16-item sale. |
| 07 | Snapshots carry schema and Minecraft data versions. The reader backs up older data and checks item counts after Minecraft conversion. | Reloaded a named stack of 32 and a box containing seven diamonds from 1.20.1 data. Checked the preserved backup. |
| 08 | Session revisions detect changes during redemption or withdrawal. Admin changes refresh affected menus. | Cleared or changed the cache between viewing, paying and taking a stack. |
| 09 | Invalid records are preserved and locked. A failed rename import can be retried from the original directory. | Truncated, incompatible and unknown item records, blocked import, retry and reload. |
| 10 | Writers publish complete snapshots with backups. Entity captures have journal entries and receipts. Claims, sales and the admin inventory transfer require storage success. | Rejected writes, duplicate capture, replay before and after snapshots, partial claim and clear. See durability limits below. |
| 11 | Paid scans store pending loot, supplies, remaining chunks and deadlines. A later death stays separate. | Loaded a fresh storage instance, simulated logout and worker restart, then checked ownership and delivery. |
| 12 | Clear cancels the worker, releases the ticket and returns saved supplies after a successful clear. Old pending loot without a deadline moves to Lost Loot. | Cancelled and cleared during loading, then checked the live item and queue. Reviewed legacy repair and command paths. |
| 13 | Scans use expiring temporary tickets shared by dimension and chunk. A timeout gets one retry and then retains the location. | Two concurrent readers, cancellation, logout and shutdown. Timeout handling reviewed in source. |
| 14 | The real removal reason and capture receipt prevent another collection on the same tick. | Void and expiry on one tick, plus ordinary owned expiry. |
| 15 | Each public market has its own offer list. Vanilla trades and uses remain on the entity. | Verified offer identity, use counts, sellout and the legacy offer repair rule. |
| 16 | A tab switch closes the old session before assigning the new customer. | Switched both ways and completed a purchase in the new menu. |
| 17 | Vanilla container cleanup returns or drops the four real inputs. It never returns the mirrored grids. | Normal close with all inputs filled. Death and disconnect handling reviewed in source. |
| 18 | Terminal removal reconciles the last owner marker. A scan with no yield refunds its saved supplies into Retrieved Loot. | Player pickup, remaining owner, empty scan, exact refund. Hopper removal uses the same terminal hook. |
| 19 | Cosmetic drops are marked and excluded from capture and merging. Expiry follows the game's actual discard decision. | Compared a fake item with an ordinary expired drop. |
| 20 | The mob pickup scan skips owned drops before dispatch to species-specific pickup logic. | A villager took ordinary bread and left the adjacent owned bread. |
| 21 | Completed scans deliver at morning or after 24,000 elapsed game ticks. Delivery works even if a trader cannot spawn. | Frozen daylight, normal morning and live recovery menu refresh. |
| 22 | The Market button resolves the trader from the active server menu. Other large counters use two 16-bit values. | Switched tabs with trader IDs 32,767, 32,768, 65,536 and 65,537. |
| 23 | Requests require a current menu and customer. Obsolete standalone actions and screens were removed. | Second customer, wrong trader and closed menu rejected. |
| 24 | Costs respect the selected item's stack size. The editor checks item IDs and potion requirements. | Invalid payment, air, double potion and unknown potion rejected. |
| 25 | Each recovery menu receives server rules. Applying new local settings invalidates an old server session. | Created menus with different prices and flags. Checked local settings remained intact. |
| 26 | Damaged config stays on disk. Edits become active only after saving succeeds. | Invalid JSON, a blocked save and unchanged live settings. |
| 27 | Stock uses indexed variants and partial stacks. Captures share one disk flush per tick. The menu copies only visible entries. | Stock merging, unique variants, replay and partial withdrawal. Full stock snapshots still run on the server thread. |
| 28 | Respawn checks use the death flag. Traders and llamas require allowed spawning, support, headroom and a clear space. | Checked supported, blocked and unsupported sites for both species. Reviewed respawn and game rule hooks. |
| 29 | Unknown rarity values use a neutral price multiplier. | Reviewed both pricing implementations. No third-party rarity extension was installed. |
| 30 | Exact autofill is confined to the public market menu. | Exact payment for a custom sale and restoration of ordinary vanilla trading. |
| 31 | Routine trade, player and item traces and their formatting were removed. | Reviewed production logging and server test output. Expected errors remain visible for damaged files. |

## Verification results

Dedicated server regression checks passed on all 14 build targets using fresh worlds. Minecraft 26.4 and 26.4.1 use identical JARs for each loader. Additional isolated servers loaded the production JARs for 26.2, 26.3, 26.4 and 26.4.1. The checks verified command and menu registration, constructed the 64-slot recovery menu and captured a stack of four paper items. On both loaders, the 26.4.1 server redeemed the stack from a 26.4 player file, saved it with data version 5141 and kept a byte-for-byte backup of the original file.

The clean production build includes `verifyModJars`. Archive checks cover loader metadata, entry points, textures, declared mixins and the absence of test classes and obsolete messages. JVM verification also checks the compiled classes against the development classpaths and the merchant screen mixin targets.

| Minecraft | Fabric | Second loader | Production JARs |
| --- | --- | --- | --- |
| 1.20.1 | Passed | Forge passed | Both verified |
| 1.21.1 | Passed | NeoForge passed | Both verified |
| 1.21.11 | Passed | NeoForge passed | Both verified |
| 26.1.2 | Passed | NeoForge passed | Both verified |
| 26.2 | Passed | NeoForge passed | Both loaded |
| 26.3 | Passed | NeoForge passed | Both loaded |
| 26.4 | Passed | NeoForge passed | Both 26.4.x JARs loaded |
| 26.4.1 | Packaged JAR passed | NeoForge packaged JAR passed | Same two 26.4.x JARs |

### In-game checks on 26.2 through 26.4.1

All eight combinations of Fabric and NeoForge with 26.2, 26.3, 26.4 and 26.4.1 passed. Each graphical client connected to a dedicated server on loopback. Both sides loaded the packaged JAR. Each loader used the same 26.4.x binary for both 26.4 releases.

The test used a temporary helper mod to seed a trader, drive screen input and change permissions on a test player. It captured the rendered screens at 1000 × 640 with GUI scale 2. The following steps reproduce the checks on a disposable world.

1. Join without operator permissions. Try all three cache subcommands, then use the Fabric config command or the NeoForge config entry. Check that the inventory, caches and settings are unchanged.
2. Open a trader with two market offers. Select one and quick-move its output. Verify the correct debit, the exact goods received and the removal of only the purchased offer.
3. Switch to Recovery, return to Market and open Recovery again. Start with three lost stacks and ten emeralds. Pay the ten emeralds and click the center of Redeem. Verify that the three stacks move to Retrieved Loot. Quick-move three diamonds into the inventory and verify that exactly two stacks remain.
4. Repeat the permission checks at level 2. At level 3 use the add, list and clear commands on the test account. Apply a local payment cost of 11 and verify the dedicated server still charges 10. Enter 12 without saving, revoke admin access and check that the editor closes, the saved value stays 11 and the player cannot reopen the editor.

On 26.4.x, the inventory input group covered the Redeem button and consumed clicks. The recovery screen now checks its buttons first. The 26.x config editor also keeps partially visible rows out of its header and footer. The server suite separately checks the command root for all five permission levels.

### Recovery and market switches

The server suite checks all four switch combinations through the trader interaction and item expiry hooks. It also checks late arrivals on an existing trader, stable open trades, disabled tab requests, private cache retention, paid journey suspension and resumption, duplicate stack handling, and priority after journal replay and a saved snapshot.

On Fabric 26.4.1 and NeoForge 26.3 and 26.4.1, a graphical client bought a priority diamond pickaxe from an existing trader. The market-only screen had no tabs before or after a resize and purchase. Turning off both features restored vanilla offers. Re-enabling Recovery exposed the original private loot. The administrator editor disabled payment controls when Recovery was off and saved both switch positions.

## Running the checks

The [Gradle test script](tests/server.gradle) runs actual development servers with disposable worlds, real game inventories, codecs and mixins. The simulated players discard outgoing packets. The script guards the launch directory, sets loopback and an ephemeral port, and stops the server after the checks. Use an empty Prism server directory for each target. The script refuses to reuse a directory containing anything beyond the launcher's EULA file.

With the [build prerequisites](README.md#building-from-source) installed, run these commands from the repository root. Add `--offline` when dependencies are already cached.

```powershell
.\gradlew.bat -I tests/server.gradle :1.20.1:fabric:runServer :1.20.1:forge:runServer
.\gradlew.bat -I tests/server.gradle :1.21.1:fabric:runServer :1.21.1:neoforge:runServer
.\gradlew.bat -I tests/server.gradle :1.21.11:fabric:runServer :1.21.11:neoforge:runServer
.\gradlew.bat -I tests/server.gradle :26.1.2:fabric:runServer :26.1.2:neoforge:runServer
.\gradlew.bat -I tests/server.gradle :26.2:fabric:runServer :26.2:neoforge:runServer
.\gradlew.bat -I tests/server.gradle :26.3:fabric:runServer :26.3:neoforge:runServer
.\gradlew.bat -I tests/server.gradle :26.4:fabric:runServer :26.4:neoforge:runServer
.\gradlew.bat build
```

Each successful server prints `SLI SERVER CHECKS PASSED`. The malformed data, failed import and blocked writes intentionally produce error logs. Completed runs are archived under `.gradle/regression/<game>-<loader>/`. The final regular build restores production classes and runs `verifyModJars` to check all 14 installable JARs and reject test fixtures.

The Gradle tasks use 26.4 as the compilation target. To check patch compatibility after a change, install the same build in fresh 26.4 and 26.4.1 server instances with the corresponding [loader dependencies](README.md#installation). Check the recovery menu, command registration and item capture on each. Save a captured stack on 26.4, copy the player cache into a disposable 26.4.1 world, then redeem it. Check that the new JSON has data version 5141 and that the `.v5136.bak` file matches the 26.4 original.

## Limits and remaining release checks

- Minecraft saves player inventories and chunks separately from mod data. The journal flushes at tick end and orderly shutdown. Receipts are retained for 48,000 game ticks and checked on restored item entities. A hard crash between saves can still leave mismatched state. Restore a consistent backup.
- Older trader saves did not mark custom offers explicitly. Repair uses the previous one-use offer signature on legacy tagged traders. Review unusual offers in heavily customized worlds. Test unversioned component data and modded items on a world copy before upgrading.
- The graphical checks used one automated player per server. Multiple live clients, high latency, abrupt disconnects, death with occupied inputs, physical power loss and third-party mob pickup paths still warrant separate testing. Measure large markets with the intended modpack and disk.
