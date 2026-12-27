# Commands

All commands live under `/runic_gods`. The root command is open to every player, while `/runic_gods admin …` and the legacy `0.2` operator subcommands enforce permission level `2` individually.

God arguments accept either a bare path (`aurex`, resolved under `runic_gods:`) or a full namespaced resource location (`runic_gods:aurex`, `runic_example:halvane`).

## Player commands

| Command | Permission | What it does |
|---|---|---|
| `/runic_gods help` | Everyone | Lists all player subcommands with short descriptions. |
| `/runic_gods status` | Everyone | Opens the 8-tab Divine Status GUI screen (useful if the status key is unbound). |
| `/runic_gods getstatus` | Everyone | Prints your patron, favor, tier, blessing state, and hours since last prayer/offering in chat. |
| `/runic_gods gods` | Everyone | Lists every god currently loaded on the server with its domain and ID. |
| `/runic_gods god <god>` | Everyone | Prints a god's domain, tier thresholds, rivals, and accepted offerings. |
| `/runic_gods offerings [god]` | Everyone | Shows your Worship tab (or another god's accepted offering rules and evidence requirements). |
| `/runic_gods prayer cancel` | Everyone | Cancels your active prayer early (no favor gained, no cooldown started). |
| `/runic_gods trials status` | Everyone | Displays your Afflictions tab: active trial phase, curse timer, scars, and atonement progress. |
| `/runic_gods trials cancel` | Everyone | Cancels a departure trial during Phase 1 or Phase 2 (you keep your god; the Runic Fragment remains spent). |
| `/runic_gods trials recover` | Everyone | Safely clears a trial stuck in recovery because its god or phase was removed from datapacks (keeps god, favor, and scars). |
| `/runic_gods rewards` | Everyone | Lists pending victory rewards waiting in the world's `RewardLedger`. |
| `/runic_gods rewards claim` | Everyone | Delivers waiting rewards that fit in your inventory. |
| `/runic_gods codex` | Everyone | Gives you a **Divine Codex** if you do not already carry one in your inventory. |
| `/runic_gods ritual select <ritual>` | Everyone | Selects one of your unlocked monument rituals by ID (e.g., `temper_item`, `edict`) or tier name (`initiate`, `devout`, `exalted`, `ascendant`). |
| `/runic_gods ritual option <ritual> <value>` | Everyone | Configures parameterized rituals: `edict` (`shelter`, `vigil`, `sanctuary`) or `wild_pact` (`5`, `10`, `15`). |
| `/runic_gods devotion` | Everyone | Shows your Devotion tab: objectives, active contract, vow, Ascendant feat roads, and mastery. |
| `/runic_gods devotion begin <objective>` | Everyone | Starts a contract objective (such as `commission`, `civic_tithe`, `route_runner`, `shield_bearer`, `hold_the_line`, `umbriels_wager`, `marked_hunt`). |
| `/runic_gods devotion abandon` | Everyone | Abandons your currently active contract objective (forfeits wager stakes). |
| `/runic_gods vow swear` | Everyone | Swears your patron god's optional vow. |
| `/runic_gods vow renounce` | Everyone | Ends an active vow early without penalty or reward. |
| `/runic_gods title` | Everyone | Lists all mastery titles you have earned across gods. |
| `/runic_gods title set <title>` | Everyone | Displays an earned title on your status screen (e.g., `runic_gods:aurex/ascendant`). |
| `/runic_gods title clear` | Everyone | Hides your active title. |
| `/runic_gods atone` | Everyone | Reports your atonement progress toward lifting a latent curse or cleansing a scar. |
| `/runic_gods faith release` | Everyone | Frees you from a god whose datapack is no longer loaded without a trial, scar, curse, or cooldown (requires `apostasy.faithReleaseEnabled = true`). |
| `/runic_gods monument access <private\|faith\|party>` | Everyone | Sets who may pray, offer, and perform rituals at your targeted monument (within `6` blocks) or your loaded home monument. |
| `/runic_gods monument party add <player>` | Everyone | Adds a player to your monument's party access list (max `16` members). |
| `/runic_gods monument party remove <player>` | Everyone | Removes a player from your monument's party access list. |
| `/runic_gods site list` | Everyone | Lists up to `16` registered Sacred Sites in the world (`shrine`, `temple`, `sanctuary`, `custom`) with coordinates and dimensions. |
| `/runic_gods site locate [god]` | Everyone | Points toward the nearest Shrine or Temple Sanctuary (optionally filtered to `<god>`). |
| `/runic_gods site register <god> <kind>` | OP (`2`) | Registers your current position as a persistent Sacred Site (`shrine`, `temple`, `sanctuary`, or `custom`) in existing worlds. |
| `/runic_gods quest` | Everyone | Displays your active Divine Quest stage, description, and progress. |
| `/runic_gods quest list` | Everyone | Lists Divine Quests currently available for your standing and patron. |
| `/runic_gods quest accept <quest>` | Everyone | Accepts a data-driven Divine Quest (e.g., `runic_gods:pilgrimage_aurex`). |
| `/runic_gods quest abandon` | Everyone | Abandons your currently active Divine Quest cleanly. |
| `/runic_gods order` | Everyone | Displays your Religious Order standings and local settlement patronage (Rivalry & Orders status tab). |
| `/runic_gods order list` | Everyone | Lists all loaded Religious Orders. |
| `/runic_gods order join <order>` | Everyone | Joins a Religious Order as your active Order. |
| `/runic_gods order insignia` | Everyone | Claims your Religious Order's **Order Insignia** once you reach **Acolyte** rank (`35+` standing). |
| `/runic_gods attune` | Everyone | Attunes the held Divine Weapon to your patron devotion tier (Tier I Devoted, Tier II Exalted, Tier III Ascendant). |

---

## Operator commands (`/runic_gods admin …`)

All `/runic_gods admin` subcommands require permission level `2`, route mutations through `WorshipService` or the owning subsystem, and write an audit log line. Destructive resets require an explicit `confirm` suffix.

| Command | Permission | What it does |
|---|---|---|
| `/runic_gods admin inspect <player>` | OP (`2`) | Prints all eight status tabs for the target player. |
| `/runic_gods admin favor set <player> <amount> [reason]` | OP (`2`) | Sets a player's favor through the worship transaction and logs the optional reason. |
| `/runic_gods admin favor add <player> <amount> [reason]` | OP (`2`) | Adds or subtracts favor (`-1000` to `1000`) through the worship transaction and logs the optional reason. |
| `/runic_gods admin repair <player>` | OP (`2`) | Clears broken/orphan trial state, settles decay, re-derives tier and blessings, recomputes scars, and resyncs the client without taking anything. |
| `/runic_gods admin trial recover <player>` | OP (`2`) | Drops any active or stuck trial for a player while preserving their binding, favor, and scars. |
| `/runic_gods admin faith release <player>` | OP (`2`) | Releases a player from a missing datapack deity regardless of `apostasy.faithReleaseEnabled`. |
| `/runic_gods admin migration <player>` | OP (`2`) | Reports the save schema the player record was loaded at and its preserved `MigrationRecord`. |
| `/runic_gods admin migration world` | OP (`2`) | Reports `GodWorldState` schema (`5`), `LegacyWorld` flag, preserved `0.2` tower count, and current arena count. |
| `/runic_gods admin rewards <player>` | OP (`2`) | Lists all pending reward claims in the world ledger for `<player>`. |
| `/runic_gods admin rewards <player> deliver` | OP (`2`) | Immediately delivers all pending rewards that fit in `<player>`'s inventory. |
| `/runic_gods admin rewards <player> recover <id>` | OP (`2`) | Grants a single pending reward claim by ID (refuses already-delivered claims so nothing can be duplicated). |
| `/runic_gods admin reset <player> <scope>` | OP (`2`) | Previews resetting `<scope>` (`all`, `scars`, `curse`, `devotion`, `rituals`, or `boss_progress`) without making changes. |
| `/runic_gods admin reset <player> <scope> confirm` | OP (`2`) | Executes the confirmed reset for that player and scope. |
| `/runic_gods admin diagnose <player>` | OP (`2`) | Checks every binding prerequisite (mod config, player state, nearby armor stand within `6` blocks, ground clearance, protection) and explains failures. |
| `/runic_gods admin arenas` | OP (`2`) | Lists all recorded tower and Challenge Rite arenas (ID, god, source, dimension, position, status). |
| `/runic_gods admin arenas reconcile` | OP (`2`) | Scans arena records whose live avatar entity is missing and schedules respawns cleanly. |
| `/runic_gods admin encounter reset <god>` | OP (`2`) | Resets all live avatars of `<god>` back to encounter start, cleaning up casts, summons, hazards, and temporary blocks. |
| `/runic_gods admin dump <god>` | OP (`2`) | Prints a god's compiled blessings (with resolved numbers), rituals, devotion objectives, vow, and feat roads. |
| `/runic_gods admin config effective` | OP (`2`) | Prints the concrete `FaithPolicy` rules expanded from the active `progression.profile` and server config. |
| `/runic_gods admin integrations` | OP (`2`) | Reports `IntegrationRegistry` states (`ACTIVE`, `PARTIAL`, `AVAILABLE`, `UNSUPPORTED_VERSION`, `DISABLED`, `FAILED`) for all detected dependencies and adapters. |
| `/runic_gods admin omen trigger <omen>` | OP (`2`) | Triggers any loaded Divine Omen definition on yourself (bypassing normal cooldowns for server events or testing). |

---

## Client Diagnostic Command

| Command | Permission | What it does |
|---|---|---|
| `/runic_vfx_stats` | Client-side (local player) | Registered by `DivineVfxEngine` on the client command dispatcher; prints active/accepted/rejected semantic VFX descriptor counts, emitted count, cached styles, vanilla accent count, `ParticleBudget` sprites admitted/refused and busiest tick, plus `CosmeticParticleHandler` bursts/asked/made/dashed marker counts. |

---

## Legacy 0.2 operator debug commands

Retained for server administration and testing (all require permission level `2` except `getstatus` above):

| Command | What it does |
|---|---|
| `/runic_gods listgods` | Lists every loaded god ID and display name. |
| `/runic_gods setrune <god_id>` | Gives you a rune bound to `<god_id>`. |
| `/runic_gods setfavor <amount>` | Sets your own favor (`≥ 0`) through `WorshipService` (no audit reason). Prefer `/runic_gods admin favor` for logged changes. |
| `/runic_gods unbind` | Unbinds you from your current god immediately. |
| `/runic_gods setstate <state>` | Forces your `BlessingState` (`UNBOUND`, `ACTIVE`, `HALTED`, `UNBOUND_COOLDOWN`, `MISSING_DEITY`). |
| `/runic_gods refreshoffering` | Refreshes your offering grace timestamp without adding favor. |
| `/runic_gods apostasy` | Forces immediate apostasy completion on yourself without running the trial. |
| `/runic_gods clearcurse` / `clearscars` / `scarstatus` | Clears your active curse, clears your scars, or prints your current scar penalties and curse timer. |
| `/runic_gods fullreset` | Resets all of your own divine capability data including scars. |
| `/runic_gods boss spawn <god_id>` | Spawns `<god_id>`'s avatar at your position. |
| `/runic_gods boss kill <god_id>` | Kills live avatars (or retires unloaded arena records) for `<god_id>`. |
| `/runic_gods boss locate <god_id>` / `info <god_id>` | Prints arena coordinates, dimensions, alive status, and respawn ticks for `<god_id>`. |
| `/runic_gods boss state <god_id>` | Prints live `BossEncounterController` state, ticks in state, phase index, and scaled player count. |
| `/runic_gods boss progress <player> [reset]` | Shows (or resets) `<player>`'s kill counts and weapon pity counters per god. |
| `/runic_gods boss respawnall` | Arms all defeated respawning tower arenas to spawn their avatar when a player approaches. |
| `/runic_gods testspawn` | Spawns an unconfigured bare `GodBossEntity` to verify entity creation. |
| `/runic_gods validate` | Re-runs `GodDefinitionValidator` and replays diagnostics from the most recent reload. |
| `/runic_gods debug` | Dumps loaded gods, arena records, and integration flags. |

Use `/runic_gods admin …` whenever you want logged operator actions or player-safe confirmations.
