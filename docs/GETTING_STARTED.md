# Getting Started

Runic Gods **0.4.0: The Living Pantheon** is a datapack-first divine progression and religious worldbuilding mod supporting both **Minecraft 1.20.1 (Forge)** and **Minecraft 1.21.1 (NeoForge)** with full core feature parity. You can explore biome-specific shrines and temples, interact with Temple Acolytes, bind yourself to a patron god at a monument you consecrate, earn favor through prayer, offerings, ceremonies, quests, and devotion objectives, unlock four tiers of blessings and monument rituals, and confront divine avatars for signature weapons and deity sigils.

Everything in the pantheon is data-driven, and the built-in **Divine Codex** book updates its patron and world-rules pages directly from the server's loaded definitions and configuration.

## Requirements

Install Runic Gods (`0.4.0`) and its required libraries on both the client and the server. Client and server must run the same Runic Gods version (network protocol `8`).

| Mod / Dependency | Forge 1.20.1 | NeoForge 1.21.1 | Requirement | Side | Notes |
|---|---|---|---|---|---|
| Minecraft | `1.20.1` (`[1.20.1,1.20.2)`) | `1.21.1` (`[1.21.1,1.22)`) | Required | Client & Server | Java `17` (1.20.1) / Java `21` (1.21.1) |
| Mod Loader | Forge `47.2.0` – `47.x` | NeoForge `21.1.150` – `21.1.x` | Required | Client & Server | Tested on Forge `47.4.23` and NeoForge `21.1.250` / `21.1.268` |
| GeckoLib | `4.8.3` – `4.x` (`4.8.6` tested) | `4.8.3` – `4.x` (`4.9.6` tested) | Required | Client & Server | Boss entity models and animations |
| Lodestone | `1.20.1-1.6.4.1` (file `6213794`) | Optional (`1.8.2` tested absent & present; native VFX) | Required (Forge only) | Client & Server | Client semantic VFX ribbons on Forge; NeoForge uses native vanilla VFX emitters |
| Curios API | `5.9.1+1.20.1` (`5.14.1` tested) | Optional (`9.6.1+1.21.1` tested absent & present) | Required by Lodestone (Forge only) | Client & Server | Runic Gods adds no Curios slots |
| BrassAmber Battletowers (`ba_bt`) | `1.0`+ (`3.0.0-beta3.2.1` tested) | Not available on 1.21.1 (standalone Temples & Challenge Rite active) | Optional | Client & Server | Replaces tower golems with god avatars on Forge 1.20.1 |
| Iron's Spells 'n Spellbooks | `1.20.1` (`3.16.5` tested) | `1.21.1` (`3.16.4` tested) | Optional | Client & Server | Avatars cast spells and drop scrolls; built-in fallbacks run if absent |
| Simply Swords | `1.20.1` | `1.21.1` | Optional | Client & Server | Datapacks/gods may reference Simply Swords weapon IDs |
| JEI (`jei`) | `15.x` (`15.20+`) | `19.x` (`19.44+`) | Optional | Client | Recipe previews, bind-rune handling, and per-god item subtypes |
| Jade (`jade`) | `11.x` (`11.13+`) | `15.x` | Optional | Client (discovered on server) | Monument and ruined idol inspection tooltips |
| playerAnimator | `1.0.2-rc1+1.20` | `2.0.0+` | Optional | Client | Player kneeling and ritual body animations |
| MCA Reborn & Add-ons / Townstead | Optional (reflection) | Optional (reflection) | Optional | Client & Server | Contextual dialogue, quests, reputation, kingdoms, crime, activities, and Townstead settlement patronage |

## Keybinds and controls

### General and UI controls

| Control | Default | Where it works | What it does |
|---|---|---|---|
| **Divine Status** (`key.runic_gods.status`) | Unbound | In-game | Opens the 8-tab Divine Status screen (bind under Options → Controls → Runic Gods, or use `/runic_gods status`) |
| **1–8** | Number keys | Status screen | Switches between Summary, Blessings, Worship, Devotion, Rituals, Afflictions, Avatars, and Rivalry |
| **Tab / Up / Down / PgUp / PgDn** | Standard keys | Status screen | Moves focus to the text pane and reads lines aloud with the narrator |
| **Arrow keys / PgUp / PgDn / Wheel** | Standard keys | Divine Codex | Turns pages in the codex; `Backspace` returns to the previous view |
| **Tab / Left / Right / Up / Down / Space** | Standard keys | Divine Codex | Cycles recipe previews, switches ingredient alternatives, or pauses auto-cycling |
| **Right-click** | Use Item | Holding Divine Codex | Opens the Divine Codex |
| **Right-click** | Use Item | Holding a melee Divine Weapon | Activates the weapon's divine ability |
| **Sneak + Right-click** | Sneak + Use Item | Holding Lifewood Bow or loaded Lifewood Crossbow | Fires **Stormstrike** (bow) or **Ensnaring Shot** (crossbow) |
| **Right-click** | Use Item | Holding a God Locator (in air) | Points toward the nearest recorded arena of that god, or falls back to that deity's nearest **Temple Sanctuary** or **Roadside Shrine** |
| **Right-click** | Use Item | Holding a **Pilgrim's Lantern** or **Sanctuary Scroll** | Guides you toward the nearest Sacred Site (or charts a shrine/temple location) |
| **Right-click** | Use Item | At a **Sacred Altar** or **Inscribed Stele** | Performs a staged pilgrimage/ceremony (or reads deity lore & advances pilgrimage quests); sneak-use a Temple Sanctuary Altar with a Challenge Token to summon that god's Avatar |
| **Sneak + Right-click** | Sneak + Use Item | Holding a Deity Sigil or Locator (in air) | Completes a pending **Timeline Swap** / **Ledger Mark** return, or ends an active **Wild Pact** early |
| **Right-click** | Use Item | Holding a Deity Sigil near a dead respawning tower arena | Summons a rematch at that tower (`48`-block range or inside arena bounds) |

### Monument interactions

Look at your monument to see a live crosshair hint showing what Use and Sneak-Use will do with your currently held item.

| Held item | Use (Right-click) | Sneak-Use (Sneak + Right-click) |
|---|---|---|
| Empty hand | Start praying (stay within `4` blocks; use again to cancel) | Open your Divine Status screen (or public owner/access summary on someone else's monument) |
| Accepted offering | Offer `1` unit immediately (protected valuables refuse quick-offering) | Preview offering up to a stack (`64` max); sneak-use again within `10s` to confirm |
| Matching Deity Sigil or Locator | Cycle/select among your unlocked rituals | Preview the selected ritual; sneak-use again within `10s` to perform it |
| Matching Challenge Token (Devout+) | Prompts you to sneak | Check `17×17` arena clearance and preview Challenge Rite; sneak-use again within `10s` to summon |
| Rival god's Challenge Token | Prompts you to sneak | Preview a **Rival Contest** at your own altar; sneak-use again within `10s` to summon |
| Runic Fragment | Prompts you to sneak | Preview leaving your patron god; sneak-use again within `10s` to begin the 3-phase trial |
| Empty hand (Ruined Idol) | Shows which god the idol remembers | As the former keeper (and currently unbound), preview and confirm **Return** to that god |

To move a monument you own, **sneak while breaking it** to pick it up whole (keeping its god, owner, and access list).

## Core crafting recipes

### Divine Codex and Unbound Rune

Players receive a **Divine Codex** on first join (`guide.giveCodexOnFirstJoin = true`). You can craft a replacement anytime, or run `/runic_gods codex`.

```text
Divine Codex (shapeless):
  [Book] + [Gold Nugget] -> 1x Divine Codex

Unbound Rune:
  [ ] [Amethyst Shard] [ ]
  [Amethyst Shard] [Smooth Stone] [Amethyst Shard]  -> 1x Unbound Rune
  [ ] [Amethyst Shard] [ ]
```

### Locators, Bound Runes, Challenge Tokens, and Sigils

Every built-in god uses a **Locator** crafted from four Gold Ingots around one core material, plus a **Bind Rune** recipe (shapeless in any crafting grid), a **Challenge Token**, and a **Deity Sigil**:

```text
Locator (when locator.craftingEnabled = true):
  [ ] [Gold Ingot] [ ]
  [Gold Ingot] [Core] [Gold Ingot]  -> 1x God Locator
  [ ] [Gold Ingot] [ ]

Bind Rune (shapeless, returns the Locator):
  [Unbound Rune] + [God Locator] + [Gold Ingot] + [Domain Item] -> 1x Bound Rune

Challenge Token:
  [ ] [Gold Ingot] [ ]
  [Token Mat] [Locator] [Token Mat] -> 1x Challenge Token
  [ ] [Gold Ingot] [ ]

Deity Sigil:
  [Runic Fragment] [Runic Fragment] [Runic Fragment]
  [Runic Fragment] [God Locator]    [Runic Fragment] -> 1x Deity Sigil
  [Runic Fragment] [Runic Fragment] [Runic Fragment]
```

| God | Locator (`Core`) | Bind Rune Domain Item | Challenge Token (`Token Mat`) |
|---|---|---|---|
| **Aurex** | Forge Compass (`Iron Block`) | `Iron Block` | `Iron Ingot` |
| **Chronyx** | Temporal Dial (`Clock`) | `Clock` | `Amethyst Shard` |
| **Khelr** | War Horn Shard (`Blaze Powder`) | `Iron Sword` | `Bone` |
| **Meridian** | Civic Seal (`Emerald`) | `Bell` | `Emerald` |
| **Mortyss** | Death Bell (`Soul Sand`) | `Soul Soil` | `Rotten Flesh` |
| **Nyxara** | Arcane Prism (`Amethyst Shard`) | `Lapis Block` | `Lapis Lazuli` |
| **Umbriel** | Chaos Die (`Ender Pearl`) | `Ender Pearl` | `Ender Pearl` |
| **Viren** | Verdant Seed (`Oak Sapling`) | `Oak Sapling` | `Wheat` |

Only an **unbound** Rune can be used in a Bind Rune recipe. The Locator is never consumed when binding a rune, because it also serves as your god's ritual relic before you defeat an avatar.

## First 10 minutes

![Confronting Aurex the Golden Guardian inside a sandstone monument temple arena](/screenshots/docs/runic-gods/aurex-temple-arena-battle.webp "Challenge physical Avatar Manifestations across consecrated arena monuments.")

1. **Read the Divine Codex.** Open the book you joined with (or craft one from a Book and a Gold Nugget) and check **The Pantheon** chapter to pick a patron whose playstyle fits you (mining/crafting for Aurex, farming/healing for Viren, combat for Khelr, villagers/trading for Meridian, enchanting/brewing for Nyxara, undead/death recovery for Mortyss, speed/timed challenges for Chronyx, or high-risk luck for Umbriel).
2. **Craft an Unbound Rune and your god's Locator.** Surround a Smooth Stone with four Amethyst Shards for the Rune, and surround your god's core material with four Gold Ingots for the Locator.
3. **Bind the Rune.** Put the Unbound Rune, your Locator, one Gold Ingot, and the god's domain item into a crafting table. Take the Bound Rune and keep the returned Locator.
4. **Raise your Monument.** Place an **Armor Stand** on dry, solid ground where you can build, ensure its hands and armor slots are empty, and **right-click it with the Bound Rune**. The Armor Stand transforms into your Monument, and you are bound to that god.
5. **Pray and make your first offering.** Right-click the monument with an empty hand and stand within `4` blocks until the prayer bar finishes (`8–15s`). Then right-click (or sneak-right-click to preview a stack) with an item your god accepts (`/runic_gods offerings`).
6. **Reach Initiate (`10` favor).** As soon as you hit `10` favor, your first tier of passive blessings activates automatically and your first monument ritual unlocks. Hold your Locator (or later, Deity Sigil) and right-click your monument to select the ritual, then sneak-right-click twice within `10` seconds to cast it.
7. **Track Devotion and prepare for your Avatar.** Open your status screen (sneak-right-click the monument with an empty hand or run `/runic_gods status`) to watch your three devotion objectives, optional vow (`/runic_gods vow swear`), and grace timer. Once you reach **Devout** (`35` favor), craft a Challenge Token (or find a claimed Battletower) to face your god's avatar!
