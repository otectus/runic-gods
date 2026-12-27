# Departure, Atonement, and Rivalry

Leaving a god in Runic Gods is a deliberate, previewed ordeal with lasting consequences—and built-in roads to mend them.

## Leaving a god (Apostasy)

### Starting and canceling the trial

1. Hold a **Runic Fragment** (dropped by avatars) and **Sneak + Right-click** your own monument.
2. Read the preview: it lists your lost blessings and favor, the `3` phase durations, the god's finale, whether death/logout fails or pauses, the exact curse and scar weights, and the binding cooldown.
3. **Sneak + Right-click** again within `10` seconds to begin (consuming `1` Runic Fragment).

- **Online clock:** Trial phase timers count **only time spent online**.
- **Cancel early:** During Phase 1 or Phase 2, run `/runic_gods trials cancel` to call off the departure. You keep your god, favor, and clean record (the Runic Fragment stays spent). Once Phase 3 (the finale) starts, cancellation is locked.
- **Logout & death:** Under **Adventurer**, logging out pauses the trial (`trialLogoutPolicy = PAUSE`) and dying restarts the current phase after a longer telegraph warning. Under **Classic** (or `trialLogoutPolicy = FAIL`), dying or logging out fails the trial—leaving you still bound with a harsher `1.5×` severity scar and longer curse. Changing dimensions restarts the current phase.
- **Removed datapack gods:** If your god was removed from datapacks (`Missing deity`), run `/runic_gods faith release` (when `apostasy.faithReleaseEnabled = true`) to unbind cleanly with **zero** trial, curse, scar, or cooldown. For a stuck trial whose god or phase disappeared, use `/runic_gods trials recover`.

### The 3 phases and 9 trial finales

- **Phase 1 (Marked for Wrath):** You glow and move slowly while the countdown runs.
- **Phase 2 (Divine Pursuit):** Your god's chosen pursuers hunt you (e.g., Iron Golems, Endermen, Ravagers, Vindicators, Wither Skeletons, Evokers, Witches, or Wolves).
- **Phase 3 (Trial Finale):** Under **Adventurer** (and `CUSTOM` with `classicDepartures = false`), Phase 3 runs **only** your god's signature finale below (no Warden spawns alongside themed finales). Under **Classic** (or `CUSTOM` with `classicDepartures = true`, or a custom god that declares no recognized `finale`), Phase 3 instead runs the `legacy` finale, spawning the god's `phase_3.pursuer_type` (a **Warden** for all eight built-in gods):

| Finale ID | Gods | Objective |
|---|---|---|
| `mend` | Aurex, Halvane (example) | Mend your god's broken iron construct (`Iron Golem` starting at `25/100` HP) with `3` Iron Ingots. |
| `route` | Chronyx | Reach `3` seeded coordinate waypoints (`28`-block legs) before the timer runs out. |
| `duel` | Khelr | Defeat your god's champion (`Vindicator`) or endure the phase inside the `24`-block dueling ring without fleeing. |
| `edict` | Meridian | Strike nothing that has not struck or targeted you first for the phase duration. |
| `escort` | Mortyss | Lead a Lost Soul (`Allay`) safely to its resting coordinates (`36` blocks away). |
| `sequence` | Nyxara | Face each of `5` announced directions (`north`, `east`, `south`, `west`, `up`, `down`) in order and crouch. |
| `gamble` | Umbriel | A seeded coin flip: Heads frees you immediately; Tails inflicts Weakness I and Hunger I until the phase ends. |
| `grove` | Viren | Plant `6` distinct saplings or flowers on `#minecraft:dirt` or `#runic_gods:natural_ground` (modded soils). |
| `legacy` | Classic / `classicDepartures = true` | Defeat or outlast your god's `phase_3.pursuer_type` (`Warden` for built-in gods; `0.2` behavior). |

If you miss an objective finale before time runs out, it retries once; enduring that second attempt completes the trial.

---

## Curses, scars, atonement, and Return

Passing the trial severs your binding, transforms your monument into a **Ruined Idol**, starts your binding cooldown (`30` minutes of play under Adventurer; `21` real days under Classic), and leaves a **Latent Curse** plus a **Scar**.

![Divine Codex patron sheet comparing Initiate, Devout, Exalted, and Ascendant tier blessings](/screenshots/docs/runic-gods/divine-codex-patron-benefits.webp "Compare every tier blessing, Apostasy penance, and patron vow inside the Codex.")

### Latent curses

- **Effects:** Applies your abandoned god's afflictions, extra incoming damage (`damage_multiplier`), and faster food exhaustion (`hunger_drain`).
- **Adventurer softening:** Lethal/nauseating effects are softened—Wither becomes Weakness I, Poison becomes Slowness I, Instant Damage and Nausea are removed, Hunger stays at level I, other effects cap at level II, damage multiplier caps at `1.15×`, hunger drain caps at `1.2×`, and duration is `20` minutes of play.
- **Classic:** Full authored effects, multipliers, and duration (`72h` real time for built-in gods).
- **Respawn grace:** After any non-End-portal respawn, curses pause for `apostasy.curseRespawnGraceSeconds` (`60s`) so a curse cannot kill you twice in a row.

### Scars

Each departure records a permanent scar (`ScarRecord`) tracking its source god and five penalties: max health reduction, XP penalty, increased death loss, luck reduction, and faster equipment durability wear.

- Cumulative totals across multiple active scars are hard-capped: max `-50%` health (and never below `10` HP / `5` hearts), `-90%` XP, `+90%` death penalty, `-4.0` luck, and `+100%` durability penalty.
- Failed trials inflict `1.5×` scar severity.

### Atonement

With `apostasy.atonementEnabled = true`, every completed devotion objective and kept vow (even under a new god) earns `1` step toward Atonement (`3` steps required by default; check `/runic_gods atone`):
1. If you have an active **Latent Curse**, completing Atonement lifts the curse immediately.
2. Otherwise, completing Atonement cleanses the gameplay penalties of your **most recent active scar** (the scar entry remains as historical lore).

### The Road Back (Ruined Idol Return)

When `apostasy.returnEnabled = true`, your desecrated monument becomes a **Ruined Idol** that remembers its former god and owner:
- While **unbound**, **Sneak + Right-click** your own Ruined Idol with an empty hand and confirm to **Return** to that god.
- The idol restores into your Monument immediately with **no faith-change cooldown**, lifts that god's latent curse, and silences all active scars from that god (your favor restarts at `0`).

---

## Rivalry

Every god declares a primary and secondary rival; rivalry is symmetric (if God A names God B, both count as rivals). How rivalry behaves depends on `rivalry.mode` in `runic_gods-server.toml`:

- **`AUTO` / `CONTESTS` (default):** Purely voluntary and social—never forces debuffs or raids:
  - **Rival Contests:** Bring a **rival god's Challenge Token** to **your own monument** and sneak-use it to summon the rival avatar to contest your altar. Defeating it awards the summoner `+5.0` patron favor (`rivalry.contestFavor`) and builds your god's regional standing. Losing costs nothing and refunds the token if the avatar departs without victory.
  - **Reconciliation:** If two worshippers of rival gods complete prayers within `8` blocks (`rivalry.reconciliationRadius`) and `30` seconds (`600` ticks) of each other, both reconcile for `+2.0` favor (`rivalry.reconciliationFavor`, once per pair per in-game day).
- **`OFF`:** Rivalry stays purely lore.
- **`LEGACY`:** Enables the `0.2` follower-count pressure scheduler (`rivalPressureEnabled`), periodically applying brief owned effects/omens/trials. Bad Omen from `Rival's Curse` remains disabled unless `rivalry.legacyRaidOmen = true`.

---

## Advancements

Runic Gods includes `24` advancements under the **Runic Gods** tab:

- **Progression path:** `Runic Gods` (root) → `Chosen` (bind to a god) → `Heard` (first prayer), `Tithe` (first offering), `Devout`, `Exalted`, `Ascendant`, `Devotion` (complete an objective) → `Word Kept` (keep a vow).
- **Departure & Rivalry:** `Chosen` → `Apostate` (complete apostasy) → `The Prodigal` (Return via Ruined Idol) and `Atonement` (lift a curse or cleanse a scar); plus `Contested Altar` (defeat a rival avatar) and `Common Ground` (reconcile in prayer).
- **Pantheon Slayers:** `Godslayer` (first avatar kill) and all `8` individual boss advancements (`Unmade the Maker`, `Curiosity Answered`, `Peace, Earned`, `Nothing Returned`, `Off the Ledger`, `Even Gods Move`, `Outlived the System`, `Certainty`) → `Empty Pantheon` (defeat all `8` built-in gods).
