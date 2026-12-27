# FAQ and Troubleshooting

## Getting started and binding

**How do I open the Divine Status screen?**
Bind the **Divine Status** key in Options → Controls → Runic Gods (unbound by default), run `/runic_gods status`, or **Sneak + Right-click** your own monument with an empty hand.

**I lost my Divine Codex. How do I get another?**
Craft a replacement shapelessly from `1` Book and `1` Gold Nugget, or run `/runic_gods codex`.

**My rune won't bind or won't create a monument.**
- First bind an **Unbound Rune** at a crafting table with your god's Locator (returned after crafting), `1` Gold Ingot, and the god's domain item. An already-bound rune cannot be re-bound.
- Place an **Armor Stand** on dry, solid ground where you have build permission. Make sure it has **no armor or held items** and is not a marker/invulnerable decorative stand.
- If you are already bound to another god, you must leave them first (or wait out your post-apostasy cooldown).

## Prayer, offerings, and blessings

**My prayer keeps cancelling.**
Stay within `4` blocks of your monument until the bar finishes (`8–15s`). Taking any damage, dying, changing dimensions, moving out of range, or breaking the monument cancels the prayer without granting favor or starting a cooldown. If nothing starts at all, check your cooldown on the status screen.

**Why was my offering rejected?**
- **Not accepted:** Check `/runic_gods offerings` or the god's patron page in the Divine Codex.
- **Protected valuable:** Named, enchanted, written/enchanted books, filled containers, divine weapons, and `#runic_gods:offering_protected` items cannot be quick-offered with a plain click. Use **Sneak + Right-click** to preview and confirm deliberately.
- **Missing proof:** **Aurex** requires gear you crafted or smelted yourself (crafting table, furnace, or supported Immersive Smithing / Tanning / Jewelry stations; `#runic_gods:smithed_upgrades` / netherite smithing upgrades are excluded because Forge 1.20.1 fires no craft event on smithing tables). **Khelr** requires trophies from hostiles you killed yourself (no spawners/summons). **Mortyss** requires deathbound drops from undead you killed yourself.
- **Diminished to minimum:** Repeated offerings of one category drop in worth; give that category time to recover (`60m` play time under Adventurer, `12h` real time under Classic).

**My blessings stopped working even though I am still bound.**
Check the **Summary** tab of `/runic_gods status`. Common causes:
- Your favor fell below the `Initiate` threshold (`10`).
- Your **Grace** expired (`Halted` state) — pray (Adventurer), make an offering, or finish a devotion objective to restore `Active` state immediately.
- A departure trial is underway.
- Your god's datapack was removed (`Missing deity`).

## Devotion and rituals

**My devotion objective isn't progressing.**
- **Contract objectives** (`commission`, `civic_tithe`, `route_runner`, `shield_bearer`, `hold_the_line`, `umbriels_wager`, `marked_hunt`) must be started first with `/runic_gods devotion begin <objective>`.
- Mob kills from **spawners**, player-owned **summons**, or **fake players/machines** never count.
- **Viren's** *Harvest and Replant* tracks each crop plot once per `30` minutes; **Tend the Wounded** only counts healing other allies (`per_target_cap = 10`).
- Objectives pause on cooldown or repeat limits (`repeat_limit` per `4h` play) — check the **Devotion** tab.

**My ritual won't activate.**
Hold your patron's **Deity Sigil** or **Locator** at your monument. Use (Right-click) to choose an unlocked ritual, then **Sneak + Right-click twice** within `10` seconds (once to preview, once to confirm). Keep required workpieces (`Temper`, `Arcane Study`) in your **offhand**, and ensure you have the required emeralds (`Civic Tithe`), favor (`Rewind Tax`, `Rite of Passing`, `Ritual Rewrite`, `The Gamble`), or XP levels (`Arcane Study`).

## Avatars, Battletowers, and rewards

**My God Locator says no arena is found.**
Locators only track **recorded** arenas (Battletowers someone has approached, or active Challenge Rite sites). Without BrassAmber Battletowers installed, summon avatars directly with the **Challenge Rite**.

**The Challenge Rite refuses my monument site.**
The site `10` blocks in front of your monument needs a solid, level `17×17` floor, `6` blocks of vertical air in the center (`radius 3`), `3` blocks of air over the rest, and `48` blocks of clearance from other arenas. Look at the red world-space outline markers and the coordinates printed in chat to fix blocked cells or floor gaps. Also confirm you are at least **Devout** (`35` favor) and not on **Peaceful** difficulty.

**A Battletower's top golem chest stayed locked (pre-0.3.1 world).**
Walk back up to the top room where the avatar fell in Survival or Adventure mode (`bossSpawnTriggerRange = 8` blocks): Runic Gods automatically unlocks the chest, grants the guardian eye, and applies `babtIntegration.collapseConqueredTowers`.

**My boss victory rewards didn't appear.**
If your inventory was full—or you disconnected shortly before victory—your rewards are waiting safely in the world ledger. Run `/runic_gods rewards` and `/runic_gods rewards claim`, or use your monument.

## Departure, upgrades, and datapacks

**My trial is stuck or my god's datapack was removed.**
Run `/runic_gods trials status`. If a god or trial phase is no longer defined, `/runic_gods trials recover` ends the stuck trial without harming your binding or favor. If the patron god itself was removed from datapacks, `/runic_gods faith release` frees you cleanly with zero scars, curses, or cooldowns.

**How do I return to a god I abandoned?**
While unbound, **Sneak + Right-click** your own **Ruined Idol** with an empty hand and confirm. This restores the monument with no wait, ends that god's curse, and stops its scars from hurting.

**My 0.2.x world upgraded and uses real-time decay / longer cooldowns.**
By design, `progression.profile = AUTO` resolves to `CLASSIC` for upgraded 0.2.x worlds so existing rules do not change unexpectedly. To switch an upgraded world to the play-time `ADVENTURER` profile, set `progression.profile = "ADVENTURER"` in `<world>/serverconfig/runic_gods/runic_gods-server.toml` (check with `/runic_gods admin config effective`).

**Repair kits or broken items (e.g., Iron Repair Kits, Afterwear) aren't repairing properly, or automated machines are inheriting durability modifiers.**
Update to Runic Gods **0.3.4**. In `0.3.4`, `ItemStackDurabilityMixin` runs inside vanilla `ItemStack.hurt`'s positive-damage branch (`if (pAmount > 0)`), passes non-positive repair deltas through untouched, avoids spurious breakage returns when Aurex scales wear to `0`, and excludes `FakePlayer` machines from divine durability scaling.

**Custom datapack gods vanished after `/reload`.**
With `data.strictDataValidation = true` (default), **any** JSON syntax or validation error rejects the reload atomically and keeps the previous snapshot live. Run `/runic_gods validate` or check `logs/latest.log` for `runic_gods data: [ERROR]` lines naming the god, field, and error.

## Reporting a bug

Before reporting an issue, gather:
1. Minecraft, Forge, and Runic Gods version (`gradle.properties` / mod list), plus installed optional mods (`/runic_gods admin integrations`).
2. Output of `/runic_gods admin config effective` and `/runic_gods validate` (if using datapacks).
3. Output of `/runic_gods admin inspect <player>` or `/runic_gods admin diagnose <player>` for player-state bugs.
4. Full `logs/latest.log` (and crash report if applicable).
