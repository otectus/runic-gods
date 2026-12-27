# Configuration

Generated from `RunicGodsConfig.java`; run `python tools/config_reference.py --check` to detect drift. Keys include their TOML section; the description is the comment written into the TOML file.

## Files and reload timing

| Scope | Path | Synced | Takes effect |
| --- | --- | --- | --- |
| Common | `config/runic_gods/runic_gods-common.toml` | Keep identical across client and server | Restart after changing common values (except live-read checks where noted) |
| Client | `config/runic_gods/runic_gods-client.toml` | Client only (each player chooses their own) | Immediately when saved or changed in-game via Display Settings / Mod Config |
| Server | `<world>/serverconfig/runic_gods/runic_gods-server.toml` | Server authoritative; Forge syncs to connecting clients | When saved / reloaded (`ConfigReloadHandler` re-derives online players' scars and effects) |

To apply the same server configuration to every new world automatically, place your customized `runic_gods-server.toml` inside `defaultconfigs/runic_gods/runic_gods-server.toml` in the instance or server root.

## Progression profiles

`progression.profile` expands into concrete rules (`FaithPolicy`). Run `/runic_gods admin config effective` in-game to print the active resolved rules. Switching profiles converts each player's remaining deadlines to the new clock on their next settlement without resetting favor, tiers, or scars.

| Rule | `ADVENTURER` (new worlds) | `CLASSIC` (upgraded 0.2.x worlds) | `CUSTOM` |
| --- | --- | --- | --- |
| Maintenance clock | `ONLINE` (play time) | `REAL_TIME` (wall clock) | `progression.custom.maintenanceClock` |
| Offline favor decay | `false` | `true` (capped by `worship.favorOfflineCatchUpHours`) | `progression.custom.offlineDecay` |
| Prayer renews grace | `true` | `false` (offerings and devotion only) | `progression.custom.prayerMaintains` |
| Faith-change cooldown | `30` minutes of play | `divinity.apostasyCooldownDays` (`21` real days) | `progression.custom.faithCooldownMinutes` |
| Latent curse duration | `20` minutes of play | Each god's `duration_hours` (`72h` built-in) | `progression.custom.curseMinutes` (`0` = god's own) |
| Curse severity & trial finale | Softened (nonlethal) + god's own finale | Full god curse + `legacy` pursuer finale | `progression.custom.classicDepartures` |
| Ritual cooldowns | Session-scale (`adventurer_cooldown`) | Daily/weekly (`cooldown`) | `progression.custom.classicRitualCooldowns` |

Client VFX controls further restrict the common presentation switches. Minecraft's particle setting and distance/emission budgets also apply. Essential danger outlines remain visible at every tier and with cosmetic Lodestone emission disabled (Lodestone itself remains a required dependency on Forge 1.20.1; NeoForge 1.21.1 uses native vanilla VFX emitters and does not require Lodestone). Screen shake and flashes default off. See [Pack Authors](PACK_AUTHORS.md#vfx-profiles) for VFX profile authoring and fallback rules, and [Commands](COMMANDS.md) for `/runic_gods admin config effective`.

Boss difficulty explicitly scales base health and damage; the default remains `1.0`. `data.strictDataValidation = true` retains the entire previous snapshot on any definition error. Anonymous encounter telemetry (`debug.telemetryCsvEnabled`) is opt-in and written off the server thread to `runic_gods/telemetry/encounters.csv`.

## Common

| TOML key | Default | Accepted values | Description |
| --- | --- | --- | --- |
| `divinity.allowApostasy` | `true` | true, false |  |
| `divinity.apostasyCooldownDays` | `21` | 0 to 3650 |  |
| `worship.favorDecayPausedWhilePraying` | `true` | true, false |  |
| `worship.prayerReconcileIntervalTicks` | `20` | 1 to 200 | How often the server sends a prayer progress reconcile packet. The client interpolates the bar between reconciles, so 20 (one per second) is plenty. |
| `worship.favorOfflineCatchUpHours` | `72` | 0 to 8760 | Most decay a single settlement may charge, in hours. Caps the catch-up a player takes after a long absence; time beyond the cap is forgiven. |
| `rivalry.rivalPressureEnabled` | `true` | true, false | Master toggle for rival pressure. When false all gods report zero pressure. |
| `rivalry.primaryRivalPressureMultiplier` | `1.0` | 0.0 to 100.0 | Multipliers applied to the primary and secondary rival pressure derived from god JSON. |
| `rivalry.secondaryRivalPressureMultiplier` | `0.5` | 0.0 to 100.0 |  |
| `monument.allowMonumentBreaking` | `false` | true, false | When false, monument blocks cannot be broken except by creative or operator players. |
| `difficulty.bossDifficultyMultiplier` | `1.0` | 0.1 to 5.0 | Global multiplier applied to boss HP and damage on top of per-god JSON values. 0.5 = Easy, 1.0 = Normal, 1.5 = Hard, 2.0 = Nightmare. |
| `difficulty.bossSpawnTriggerRange` | `8.0` | 4.0 to 32.0 | Distance in blocks a player must be from the altar center to trigger boss spawn. |
| `difficulty.bossSpawnAnimationEnabled` | `true` | true, false | Whether to play the dramatic rising-from-ground spawn animation. Disable for faster spawns or if experiencing performance issues. |
| `vfx.bossScreenEffectsEnabled` | `true` | true, false | Enable camera shake and screen vignette effects during boss fights. Disable if these effects cause discomfort. |
| `vfx.worshipVfxEnabled` | `true` | true, false | Enable particle effects for worship actions (prayer, offerings, binding, tier-ups). Disable for reduced visual noise or performance. |
| `vfx.monumentAmbientParticles` | `true` | true, false | Enable ambient particles around monument blocks. Monuments emit gentle domain-themed particles when placed. |
| `vfx.playerAnimationsEnabled` | `true` | true, false | Enable player body animations during rituals (requires playerAnimator mod). Disable if animations conflict with other mods or cause issues. |
| `vfx.bossAmbientParticlesEnabled` | `true` | true, false | Enable ambient floating particles around god bosses. Each school of magic has unique particle effects. |
| `boss.enabled` | `true` | true, false | Master toggle for the boss encounter system. |
| `boss.respawnDelayMultiplier` | `1.0` | 0.0 to 100.0 | Multiplies each god's JSON respawn_delay_ticks. 0.5 = twice as fast, 2.0 = twice as slow. |
| `boss.sigilSummonEnabled` | `true` | true, false | Allow a deity sigil to call a rematch at that god's tower once the boss is dead. |
| `boss.maxArenasPerGod` | `1` | 0 to 64 | How many Battletowers one god may claim. 1 keeps the 0.2 one-tower-per-god world; 0 lets every tower a god is rolled for host that god. Challenge Rite arenas never count. |
| `boss.resetAfterSeconds` | `120` | 10 to 3600 | After every player has left or fallen, an avatar waits this many seconds and then resets: full health, first phase, contributions forgotten. A Challenge Rite avatar departs instead and its token is returned to the summoner. |
| `babtIntegration.enabled` | `true` | true, false | Master switch for BrassAmber Battletowers integration. When true, god bosses replace BABT golems at tower tops. When false, BABT runs unmodified. |
| `babtIntegration.wildcardChance` | `0.10` | 0.0 to 1.0 | Probability (0.0-1.0) of bypassing the biome mapping and rolling uniformly from the gods still able to claim a tower. Higher = more variety per tower. |
| `babtIntegration.collapseConqueredTowers` | `true` | true, false | Defeating the avatar that holds a tower tells the tower its guardian is dead, as the golem's death would: its golem chest unlocks and fills, and the golem's own drop (the guardian eye the next tower's monolith asks for) is rolled. When true, BABT then brings the tower down as usual and the god gives the tower up, free to claim another. When false the tower stands and its avatar returns there after its respawn delay, as in 0.3.0. |
| `loot.ironsSpellsScrollDropChance` | `0.15` | 0.0 to 1.0 | Drop chances for compat mod items. Only used if the respective mod is loaded. |
| `locator.cooldownTicks` | `100` | 0 to 72000 |  |
| `locator.craftingEnabled` | `true` | true, false | When false, the eight locator recipes are removed from the recipe book. |
| `scaling.multiplayerScalingEnabled` | `true` | true, false | Party scaling for boss encounters: H_n = H_1 * (1 + coefficient * (n-1)^exponent). Health grows faster than damage on purpose, so a party lengthens the fight far more than it sharpens it. |
| `scaling.healthCoefficient` | `0.55` | 0.0 to 5.0 |  |
| `scaling.exponent` | `0.75` | 0.1 to 2.0 |  |
| `scaling.damageCoefficient` | `0.15` | 0.0 to 5.0 |  |
| `debug.debugBossSpawning` | `false` | true, false |  |
| `debug.telemetryCsvEnabled` | `false` | true, false | Append one CSV row per boss encounter to runic_gods/telemetry/encounters.csv. Rows are anonymous - no player names or UUIDs are recorded. |
| `debug.debugModCompat` | `false` | true, false | Log mod compatibility detection results at INFO instead of DEBUG. |
| `data.strictDataValidation` | `true` | true, false | When true, god definitions that fail load-time validation are rejected rather than loaded in a degraded state. |
| `integrations.mcaIntegrationEnabled` | `true` | true, false | Optional MCA ecosystem add-on integrations (Conversations, Quests, Reputation, Kingdoms, Crime, Activities). |
| `integrations.townsteadIntegrationEnabled` | `true` | true, false | Optional Townstead village patronage and chronicle integration. |
| `integrations.ecosystemIntegrationEnabled` | `true` | true, false | Optional Runic Suite, RPGLore, MagicNPCs, Ars 'n Spells, and Immersive integrations. |

## Client

| TOML key | Default | Accepted values | Description |
| --- | --- | --- | --- |
| `ui.enableHud` | `true` | true, false | Draw this mod's HUD overlays at all. Read only by the client that draws them. |
| `ui.hudFavor` | `true` | true, false | The divine panel's patron, tier and favor bar. |
| `ui.hudPrayer` | `true` | true, false | Prayer readiness in the divine panel and the prayer progress bar; independent of hudFavor. |
| `ui.hudCurse` | `true` | true, false | The curse timer, and scars with their atonement progress. |
| `ui.hudTrial` | `true` | true, false | The departure trial's phase and timer. |
| `ui.hudBoss` | `true` | true, false | This mod's boss-fight screen effects: the edge tint at phase changes. Vanilla boss health bars and world-space danger outlines are not affected. |
| `ui.hudAnchor` | `TOP_LEFT` | TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT | Where the divine panel sits, and how far from that corner (in scaled pixels). |
| `ui.hudOffsetX` | `4` | 0 to 2000 |  |
| `ui.hudOffsetY` | `4` | 0 to 2000 |  |
| `ui.hudScale` | `1.0` | 0.5 to 2.0 | Size of the divine panel relative to the GUI scale. A panel too tall for the screen is drawn smaller. |
| `ui.hudBackgroundOpacity` | `0.8` | 0.0 to 1.0 | Opacity of the dark backing behind the divine panel, the monument hint and the prayer label. At the default 0.8 every line keeps 4.5:1 contrast even over snow; lower values show more of the world. |
| `ui.prayerOffsetX` | `0` | -2000 to 2000 | How far the prayer bar sits sideways from the centre of the screen (in scaled pixels). |
| `ui.prayerOffsetY` | `32` | 0 to 2000 | How far the prayer bar sits above the bottom edge of the screen (in scaled pixels). |
| `ui.hintOffsetX` | `0` | -2000 to 2000 | How far the monument hint sits sideways from the crosshair (in scaled pixels). |
| `ui.hintOffsetY` | `12` | -2000 to 2000 | How far the monument hint sits below the crosshair; negative values put it above. |
| `ui.monumentHints` | `true` | true, false | A short hint near the crosshair saying what using and sneak-using a monument will do with the item in hand. |
| `ui.tutorialToasts` | `true` | true, false | One-time tutorial toasts for the first rune, the first binding and the first time the codex opens. |
| `ui.shownTutorials` | `[]` | list of strings | Tutorials already shown; clear the list to see them again. |
| `ui.monumentHalo` | `true` | true, false | Draw the halo above monuments whose owner has completed that god's Ascendant feat. |
| `ui.codexAutoCycle` | `true` | true, false | Let codex illustrations - several recipes, alternative ingredients, featured items - change on their own. When false they change only when stepped with their controls or the arrow keys. |
| `ui.codexLayout` | `SPREAD` | SPREAD, SINGLE | How the codex sets its pages: SPREAD shows two pages side by side where they fit, SINGLE always one. |
| `ui.codexLargeText` | `false` | true, false | Larger codex text: one more screen pixel per font pixel, so it stays crisp at every GUI scale. |
| `ui.codexLineSpacing` | `0` | 0 to 4 | Extra space between lines of codex text, in scaled pixels. |
| `vfx.particleTier` | `FULL` | FULL, REDUCED, MINIMAL | Budget for client-side cosmetic particles. FULL = full budget, REDUCED = about 45%, MINIMAL = no cosmetic particles. Minecraft's particle setting also applies. Danger outlines remain visible at every tier. |
| `vfx.trailsEnabled` | `true` | true, false | Short attack paths, impact sigils, vanilla combat accents and avatar transition flourishes. |
| `vfx.distortionEnabled` | `false` | true, false | Subtle spatial ribbon undulation; never distorts the screen or danger outlines. |
| `vfx.flashesEnabled` | `false` | true, false | Brief brightness accents; disabled by default for comfort. |
| `vfx.screenShakeEnabled` | `false` | true, false | Gentle camera movement, independent of particle tier. |
| `vfx.vignetteEnabled` | `true` | true, false | Subtle edge tint at phase changes. |
| `vfx.ambientEffectsEnabled` | `true` | true, false | Ambience: avatars' idle motes and aura, monument and ruined-idol ambience, the Ascendant halo. |
| `vfx.persistentArenaEffectsEnabled` | `true` | true, false | Persistent area decoration: hazard fields, effect-cloud motes and ritual aura rings. Danger outlines always remain, and a ritual aura keeps a dashed outline of its area. |
| `vfx.lodestoneParticlesEnabled` | `true` | true, false | Disable Lodestone cosmetic particles while retaining danger geometry. |
| `vfx.maxParticlesPerTick` | `192` | 16 to 512 |  |
| `vfx.maxEncounterParticlesPerTick` | `48` | 4 to 128 |  |
| `vfx.vfxDistance` | `64` | 16 to 96 | Cosmetic VFX culling distance. Essential tells remain visible up to 96 blocks. |
| `vfx.emissiveIntensity` | `1.0` | 0.0 to 1.0 | Brightness of avatars' glowing eyes, runes and trim: 0 turns the glow pass off, 1 is full. Independent of particles, danger outlines, sounds and camera effects. |
| `vfx.playerAnimations` | `true` | true, false | Body animations on players while they pray or perform rites (needs playerAnimator). Turning this off clears any such pose at once; the common playerAnimationsEnabled switch also applies. |

## Server

| TOML key | Default | Accepted values | Description |
| --- | --- | --- | --- |
| `apostasy.enableApostasyTrials` | `true` | true, false | Whether leaving a god runs the three-phase departure trial. Off, a departure completes at once with its scar and curse. Owner: server. Applies to new departures. |
| `apostasy.trialLogoutPolicy` | `PAUSE` | PAUSE, FAIL | What a logout does to a running trial. PAUSE removes the trial's summons and restarts the phase after a telegraph on return; FAIL ends the trial as failed (a hardcore policy, shown in the departure preview). Owner: server. |
| `apostasy.atonementEnabled` | `true` | true, false | Atonement: completed devotion objectives and kept vows count toward ending a latent curse or cleansing the most recent scar's penalties. Owner: server. |
| `apostasy.atonementCompletions` | `3` | 1 to 100 | How many completions one atonement takes. |
| `apostasy.returnEnabled` | `true` | true, false | Return: a former worshipper may restore their ruined idol and rebind to that god with no new cooldown; that god's curse ends and its scars stop hurting. Owner: server. |
| `apostasy.faithReleaseEnabled` | `true` | true, false | Let a player whose god was removed from the datapacks release the binding themselves, with no scar, curse or cooldown (/runic_gods faith release). Operators can always do it for them, even with apostasy disabled. Owner: server. |
| `apostasy.curseRespawnGraceSeconds` | `60` | 0 to 600 | Seconds after a respawn during which a latent curse applies no effects and no extra damage, so a curse can never kill the same player twice in a row. 0 disables. |
| `guide.giveCodexOnFirstJoin` | `true` | true, false | Give each player the Divine Codex the first time they join. Owner: server. |
| `rivalry.mode` | `AUTO` | AUTO, OFF, CONTESTS, LEGACY | How the pantheon's rivalries show up in play. AUTO = CONTESTS. OFF: lore only, nothing runs. CONTESTS: voluntary rival contests (a rival god's challenge token at your own monument) and reconciliation (rival worshippers praying together); no scheduler and no debuffs. LEGACY: the 0.2 follower-count pressure scheduler and its debuffs, for packs that want harsher conflict (also needs common rivalPressureEnabled). Owner: server. Applies immediately. |
| `rivalry.contestFavor` | `5.0` | 0.0 to 50.0 | Favor a contest rite's summoner gains from their patron for defeating the rival avatar. |
| `rivalry.reconciliationFavor` | `2.0` | 0.0 to 50.0 | Favor each of two rival worshippers gains from reconciling (once per pair per in-game day). |
| `rivalry.reconciliationRadius` | `8` | 2 to 64 | How close, in blocks, two rival worshippers must pray to reconcile. |
| `rivalry.legacyRaidOmen` | `false` | true, false | LEGACY only: whether a Rival's Curse may inflict Bad Omen, which starts a raid at the next village. Off by default: no rivalry event may trigger a raid unless a pack opts in. |
| `binding.enabled` | `true` | true, false | Whether a bound rune may turn an empty armor stand into a monument. Owner: server. Applies immediately. |
| `binding.allowReplacementMonuments` | `true` | true, false | Let a player already bound to a god raise another monument to that same god with a matching rune, e.g. after their first one was destroyed. No favor or scar changes. |
| `binding.allowOwnerRelocation` | `true` | true, false | Let a monument's owner pick it up whole by sneaking while breaking it. The dropped item keeps the monument's identity, owner and access list; cooldowns stay with the player. |
| `progression.profile` | `AUTO` | AUTO, ADVENTURER, CLASSIC, CUSTOM | Balance profile. AUTO = ADVENTURER on a new world, CLASSIC on a world upgraded from 0.2.x. ADVENTURER: online-play clocks, no offline favor loss, prayer keeps blessings active, 30 minutes of play between faith changes, short nonlethal curses, session-length ritual cooldowns. CLASSIC: the 0.2 policy - real-time grace and decay (capped by favorOfflineCatchUpHours), apostasyCooldownDays, each god's curse duration, daily/weekly ritual cooldowns. CUSTOM: every value below in [progression.custom] is read individually. Run /runic_gods admin config effective to see the values in force. Changing profile converts each player's remaining deadlines to the new clock on their next settlement; nothing is reset. |
| `progression.favorGainMultiplier` | `1.0` | 0.0 to 10.0 | Multiplies favor gained from prayers, offerings and devotion objectives (not operator commands). |
| `progression.custom.maintenanceClock` | `ONLINE` | ONLINE, REAL_TIME | CUSTOM only. ONLINE measures grace and deadlines in time played; REAL_TIME in wall-clock time. |
| `progression.custom.offlineDecay` | `false` | true, false | CUSTOM only. Whether favor decays for time spent offline (REAL_TIME clock). |
| `progression.custom.prayerMaintains` | `true` | true, false | CUSTOM only. Whether a completed prayer renews the offering grace window like an offering. |
| `progression.custom.faithCooldownMinutes` | `30` | 0 to 525600 | CUSTOM only. Faith-change cooldown in minutes of the chosen clock. |
| `progression.custom.curseMinutes` | `20` | 0 to 525600 | CUSTOM only. Latent curse length in minutes of the chosen clock (0 = each god's own duration). |
| `progression.custom.classicRitualCooldowns` | `false` | true, false | CUSTOM only. Use each ritual's classic (daily/weekly) cooldown instead of its adventurer one. |
| `progression.custom.classicDepartures` | `false` | true, false | CUSTOM only. Classic departures: full curse effects (including lethal ones) and the god's own trial finale. |
| `rituals.enabled` | `true` | true, false | Master switch for monument rituals (sneak-use with a deity sigil). |
| `rituals.cooldownMultiplier` | `1.0` | 0.0 to 10.0 | Multiplies every ritual cooldown after the profile picked its adventurer or classic value. |
| `rituals.ceremonyDurationTicks` | `60` | 0 to 200 | Duration in ticks of staged in-world ceremonies at Sacred Altars (60 = 3s, 0 = instant). |
| `livingPantheon.sacredSitesEnabled` | `true` | true, false | Enable interactive Sacred Sites, pilgrimages, and Temple Sanctuary summoning. |
| `livingPantheon.acolyteSpawnsEnabled` | `true` | true, false | Allow Temple Sanctuaries to spawn a peaceful caretaker acolyte (at most one per temple). |
| `livingPantheon.divineQuestsEnabled` | `true` | true, false | Enable data-driven Divine Quests and pilgrimage chains. |
| `livingPantheon.omensEnabled` | `true` | true, false | Enable atmospheric Divine Omens and world manifestations. |
| `livingPantheon.omenMinIntervalMinutes` | `25` | 1 to 240 | Minimum play minutes between personal divine omens for one player. |
| `livingPantheon.worldOmenMinIntervalMinutes` | `60` | 5 to 480 | Minimum server minutes between server-wide divine manifestations. |
| `livingPantheon.settlementPatronageEnabled` | `true` | true, false | Allow villages and settlements near Sacred Sites to register optional religious patronage. |
| `devotion.enabled` | `true` | true, false | Master switch for devotion objectives and contracts (each god's three tenet objectives). |
| `devotion.vowsEnabled` | `true` | true, false | Whether players may swear their patron's optional vow. |
| `devotion.timingLeniency` | `1.0` | 1.0 to 3.0 | Accessibility: multiplies every contract's time limit and widens the Chronyx rhythm window. 1.0 is the authored timing; 2.0 doubles the time allowed. |
| `devotion.disabledObjectives` | `[]` | list of strings | Objectives that never progress on this server, by key, e.g. "runic_gods:viren/harvest_and_replant". Automation (fake players from machines) never earns devotion; disable an objective here when a pack's machines or settlements make it meaningless. |
| `challenge.enabled` | `true` | true, false | Whether a challenge token at a matching monument may call that god's avatar. This is the standalone route to every avatar: no Battletowers needed. |
| `challenge.minimumTier` | `2` | 1 to 4 | The tier a worshipper must reach first: 1 Initiate, 2 Devout, 3 Exalted, 4 Ascendant. |
| `challenge.maxConcurrent` | `4` | 1 to 64 | Most Challenge Rite encounters live on the server at once. |
| `rewards.mode` | `PERSONAL` | PERSONAL, SHARED | PERSONAL: every eligible victor receives their own first-victory sigil and weapon and rolls their own later weapon with their own pity. SHARED: one weapon roll per victory, by the killer (or the top contributor), and only that roll's miss counts against its roller. |
| `rewards.damageFraction` | `0.01` | 0.0 to 0.5 | Share of the avatar's health a player must deal to be eligible (support players qualify with meaningful healing or protection of the fighters instead). |
| `rewards.presenceSeconds` | `10` | 0 to 600 | Seconds a participant must have spent in the arena during the fight. |
| `rewards.reconnectGraceSeconds` | `120` | 0 to 3600 | An established participant who disconnected this many seconds before the victory still receives their rewards as a claim on their next login. |
| `offerings.bulkOfferMaxUnits` | `64` | 1 to 64 | Most units one sneak-use bulk offering may give, after its preview is confirmed. A plain use always offers exactly one unit. |
| `offerings.protectValuables` | `true` | true, false | Refuse a plain-use offering of protected items: named or enchanted gear, functional books, filled containers, divine weapons and anything in #runic_gods:offering_protected. They can still be offered deliberately with a sneak-use preview and confirmation. |
| `offerings.adventurerHalfLifeMinutes` | `60` | 1 to 10080 | How quickly a god forgets repeated offerings of one category, as a half-life. Online clock (ADVENTURER and CUSTOM/ONLINE): minutes of play. |
| `offerings.classicHalfLifeHours` | `12` | 1 to 720 | Real-time clock (CLASSIC and CUSTOM/REAL_TIME): wall-clock hours. |
| `blessings.cooldownReducibleItems` | `[minecraft:ender_pearl=20, minecraft:chorus_fruit=20]` | list of strings | Vanilla items whose cooldown a cooldown_reduction blessing shortens, as "item_id=base_ticks". Only listed items are touched; every other item and mod keeps its own cooldown. Runic Gods' own weapon abilities always honour the blessing. |
