# Runic Gods (Forge 1.20.1)

Runic Gods is a datapack-first divine framework for the Runecraft modpack.

- **Faith.** Players bind themselves to one of eight patron gods at a monument they raise. Prayer, offerings and devotion earn favor, and favor raises them through four tiers of blessings and rituals.
- **Leaving.** Leaving a god is a deliberate, previewed trial with lasting consequences. There is a way back.
- **Avatars.** Every god has an animated avatar to defeat for personal rewards. Avatars hold BrassAmber Battletower tops when that mod is installed, and any Devout worshipper can call one with the Challenge Rite.
- **Datapacks.** Gods, devotion and offering rules are JSON, and a datapack god is a full member of the pantheon.

The in-game **Divine Codex** teaches all of this in thirteen searchable chapters. The server writes a page for each god and a page of the world's rules from its own definitions, so datapack gods and changed settings are always described correctly. Players get one on first join, or craft it from a book and a gold nugget.

## Documentation

Full guides for players, server owners, and modpack authors live in [the documentation index](docs/README.md):

- [Getting Started](docs/GETTING_STARTED.md) — installation, dependencies, controls, and your first ten minutes
- [The Pantheon](docs/THE_PANTHEON.md) — all eight patron gods, alignment bonuses, curses, and offerings
- [Monuments & Worship](docs/MONUMENTS_AND_WORSHIP.md) — building monuments, prayer, devotion tiers, and the Divine Codex
- [Rituals](docs/RITUALS.md) — all 33 tier rituals across every patron god
- [Avatars & Weapons](docs/AVATARS_AND_WEAPONS.md) — avatar encounters, Battletowers, and divine weapons
- [Departure & Rivalry](docs/DEPARTURE_AND_RIVALRY.md) — apostasy trials, scars, atonement, and patron rivalries
- [Commands](docs/COMMANDS.md), [Configuration](docs/CONFIGURATION.md), [Compatibility](docs/COMPATIBILITY.md), [Pack Authors](docs/PACK_AUTHORS.md), and [FAQ & Troubleshooting](docs/FAQ.md)

## The pantheon

| God | Domain | Rivals (primary / secondary) | Trial finale |
|-----|--------|------------------------------|--------------|
| Aurex | Creation | Umbriel / Chronyx | Mend the broken construct |
| Chronyx | Time | Aurex / Meridian | Run the seeded route |
| Khelr | War | Viren / Meridian | Duel the champion |
| Meridian | Order | Umbriel / Nyxara | Keep the edict |
| Mortyss | Death | Viren / Nyxara | Escort the lost soul |
| Nyxara | Arcana | Meridian / Mortyss | Speak the arcane sequence |
| Umbriel | Chaos | Meridian / Aurex | The coin flip |
| Viren | Life | Mortyss / Aurex | Replant the withered grove |

Definitions live in `src/main/resources/data/runic_gods/runic_gods/gods/*.json` (schema 3), with devotion files beside them in `devotion/`. They load at world start and on `/reload`.

## Playing

1. **Bind.**
   - Craft a rune: four amethyst shards around a smooth stone.
   - Bind it at a crafting table with the god's locator, a gold ingot and the god's domain item. The locator is returned.
   - Use the bound rune on an empty armor stand. It becomes your monument, and you are bound.
2. **Worship.**
   - At your monument: an empty hand prays; an accepted item offers one unit; sneak-use previews offering the whole stack; sneak-use with an empty hand opens your status.
   - Each god has three devotion objectives, a vow and an Ascendant feat with both a peaceful and a combat road (`/runic_gods devotion`, `/runic_gods vow swear`).
3. **Tiers and blessings.**
   - Initiate, Devout, Exalted and Ascendant each replace the previous tier's blessings, with real values shown on the status screen.
   - Each tier unlocks a ritual. Hold the god's sigil or locator at the monument to choose, preview and perform one. All 33 rituals do what their descriptions say ([rituals reference](docs/RITUALS.md)).
4. **Avatars.**
   - With BrassAmber Battletowers installed, avatars replace tower golems. Otherwise, at Devout, sneak-use your monument with that god's challenge token to run the Challenge Rite.
   - Rewards are personal. Everyone who fought or supported earns a first-victory sigil and a pity-backed chance at the god's weapon. Rewards that do not fit wait at your monument.
5. **Rivalry.** Optional, never forced. Bring a rival god's token to your own monument to contest its avatar. Rival worshippers who pray side by side reconcile.
6. **Departure.**
   - Sneak-use with a Runic Fragment to preview leaving your god.
   - The trial has three phases. It counts only while you are online, warns before each phase and can be cancelled early. The god's own finale ends it.
   - A curse and a scar follow. Devotion atones for them, and your ruined idol lets you return at no new cost.

Two progression profiles set the pace: **Adventurer** (online-play clocks, nonlethal curses, session-length ritual cooldowns) and **Classic** (the 0.2 real-time rules). `progression.profile = AUTO` picks Adventurer for new worlds and Classic for worlds upgraded from 0.2.

More detail: [Getting Started](docs/GETTING_STARTED.md), [FAQ & Troubleshooting](docs/FAQ.md), and [Command Reference](docs/COMMANDS.md).

### Divine weapons

Each avatar can drop its god's weapon. Each weapon has a right-click ability and passive effects. Ability cooldowns persist on the wielder and the stack, so relogging, cloning or trading cannot reset them. Abilities never strike the wielder, allies, pets or protected players. They refuse and explain instead of spending a cooldown when nothing can be done.

| God | Weapon | Ability |
|-----|--------|---------|
| Aurex | `runic_gods:worldshaper_hammer` | Divine Mandate |
| Chronyx | `runic_gods:chrono_rapier` | Rift Walk |
| Khelr | `runic_gods:warblade_of_khelr` | Inferno Charge |
| Meridian | `runic_gods:gavel_of_order` | Prophet's Judgment |
| Mortyss | `runic_gods:soul_scythe` | Sanguine Pact |
| Nyxara | `runic_gods:staff_of_the_veil` | Eldritch Barrage |
| Umbriel | `runic_gods:entropy_blade` | Entropy |
| Viren | `runic_gods:lifewood_bow` / `runic_gods:lifewood_crossbow` | Stormstrike / Ensnaring Shot |

## Requirements

- Minecraft 1.20.1 and Forge 47.2.0–47.x, Java 17. Dedicated servers are supported.
- **GeckoLib** 4.8.3–4.x (required).
- **Lodestone** 1.20.1-1.6.4.1, Forge release [file 6213794](https://www.curseforge.com/minecraft/mc-mods/lodestone/files/6213794) (required).
- **Curios** 5.9.1+1.20.1 or a compatible 5.x (required by Lodestone; Runic Gods adds no slots).
- Client and server must run the same Runic Gods version: network protocol 7.

Everything else is optional. Every optional integration reports its real state with `/runic_gods admin integrations`:

- BrassAmber Battletowers: tower avatars.
- Iron's Spells 'n Spellbooks: avatar spellcasting (with vanilla fallbacks) and player summon ally awareness.
- Simply Swords: avatar weapons and optional sword tag matching.
- Immersive Brewing, Enchanting, Tanning & Jewelry: direct progression and craft-evidence bridges alongside Immersive Smithing craft events.
- Corpse, FTB Teams, Petting, Recruits, Ars Nouveau & Numismatic Overhaul/Runecraft Core: Rite of Passing corpse recovery, party/team sharing, pet/familiar/recruit protection & kill credit, and coin/currency protection.
- Jade and JEI: dedicated-server-safe monument/idol tooltips, binding recipes, and per-god subtypes.
- playerAnimator: prayer and ritual animations.

Mods that are detected but have no adapter are listed as such. See the [compatibility guide](docs/COMPATIBILITY.md).

## Configuration

| File | Location | Scope |
|---|---|---|
| Common | `config/runic_gods/runic_gods-common.toml` | Read on both sides; keep it identical across a pack. |
| Client | `config/runic_gods/runic_gods-client.toml` | Presentation and accessibility: HUD layout, backing and toggles, hints, codex reading layout, particle tier, budgets, avatar glow, body animations, flashes, shake. Also editable in game: the mod list's Config button or the status screen's Display button. |
| Server | `<world>/serverconfig/runic_gods/runic_gods-server.toml` | Gameplay policy: progression profile, binding, blessings, offerings, devotion, rituals, challenge, rewards, apostasy, rivalry, guide. Forge sends it to clients. |

The [configuration reference](docs/CONFIGURATION.md) is generated from the declarations and lists every key with its default, range and description. `/runic_gods admin config effective` prints the rules the running profile expands into.

## Datapacks

A custom god is a datapack: a god file, a devotion file, an offering validator and a few recipes. Optionally, a resource pack adds a rig, a skin and lang keys. The [pack authors guide](docs/PACK_AUTHORS.md) documents every schema, and [`docs/examples/halvane-datapack`](docs/examples/halvane-datapack) is a complete working example that the test suite compiles on every build.

- Reload is atomic and fail-closed. With `data.strictDataValidation = true` (the default), any error keeps the whole previous snapshot live.
- Diagnostics name the god, the field and the problem, and `/runic_gods validate` replays them.
- [Pack Authors](docs/PACK_AUTHORS.md) covers weapon abilities, encounter bounds, visual profiles, and accessibility.

Scripts and other mods can listen to the Runic Gods Forge events (binding, prayer, tier, offering, devotion, boss, departure and rivalry) and query `compat/RunicGodsAPI` ([compatibility guide](docs/COMPATIBILITY.md)).

## Upgrading

Worlds from 0.2.x upgrade in place: player records migrate from schema 2 to 3, and the world state from 4 to 5. Each migration keeps a record of the data it replaced. An upgraded world stays on the Classic profile unless you change it. See [Compatibility](docs/COMPATIBILITY.md) and [FAQ & Troubleshooting](docs/FAQ.md). Back up the world before upgrading.

## Building and verifying

```
./gradlew build                     # jar: build/libs/runic_gods-<version>.jar
./gradlew test                      # JUnit suite
./gradlew runGameTestServer         # Forge GameTests on a dedicated server
./gradlew runGameTestServer -PwithoutPlayerAnimator   # the optional-library absence lane
python tools/validate_resources.py  # resource semantic audit
python tools/config_reference.py --check
python tools/gen_dev_art.py --check # needs: python -m pip install -r tools/requirements-art.txt
```

CI (`.github/workflows/build.yml`) does the following:

- builds on Ubuntu, Windows and macOS;
- runs the JUnit suite and the resource, art and configuration checks;
- runs both GameTest lanes and checks their `All N required tests passed` summary;
- uploads the jar, and the reports and logs on failure.

Automated unit tests, resource checks, and GameTest profiling fixtures (`-PprofileShort`, `-PprofileJfr`, `-PwithoutPlayerAnimator`) verify combat, custom datapack loading, and 0.2.x-to-0.3.x upgrades for each release.

## Artwork

Nine divine weapons and two bow/crossbow use-state sprites are original 16×16 art (five with recorded pixel touch-ups for small-size recognition), and six world blocks are 64×64. The Lifewood bow and crossbow add intermediate draw and charge states and a firework-loaded crossbow, derived from that art. The devotional and crafting icons, the rune, sigil and challenge-token bases with a patron mark for each god, the Death Mark icon, the monument fronts and the glyph particle masks are finished procedural art from `tools/finished_art.py`. Boss skins are procedural 64×128 sheets from `tools/god_skins.py`. An optional built-in resource pack, *Runic Gods: Classic Density*, draws the world blocks at 16×16; the 64×64 originals stay the default. Remaining development placeholders are tracked as such and are not claimed as finished. See `tools/preview_weapons.py` and the [provenance manifest](src/main/resources/assets/runic_gods/textures/asset_provenance.json). `tools/gen_dev_art.py --check` verifies the tracked texture manifest and the pack's own.

## Notes

- The mod id is `runic_gods`. `spells_n_gods` references in older docs or wikis come from the pre-rename codebase.
- `mods.toml` currently declares `All Rights Reserved`, while the published project page lists GPLv3. The owner has not yet confirmed which license is authoritative.
