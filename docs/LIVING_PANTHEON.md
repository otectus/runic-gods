# The Living Pantheon (0.4.0)

Runic Gods **0.4.0** weaves all eight deities directly into the world through **Sacred Sites**, **Staged Ceremonies**, **Divine Quests**, **Omens**, **Religious Orders**, **Temple Acolytes**, **Settlement Patronage**, and **Weapon Attunement**—with full feature parity across **Forge 1.20.1** and **NeoForge 1.21.1**.

Remaining unaffiliated is always respected: travellers can explore shrines, read steles, accept pilgrim quests, and receive peaceful visitor respite without ever being forced to bind to a patron god.

---

## Sacred Sites: Shrines and Temple Sanctuaries

Each of the eight deities generates two tiers of biome-matched, data-driven structures across the world:

| Site type | Footprint | Purpose |
|---|---|---|
| **Roadside Shrine** (`shrine_<god>`) | `7×7` | Open-canopy sanctuary with a **Sacred Altar**, **Sanctuary Pillars**, flanking **Sacred Braziers**, and an **Inscribed Stele**. Grants site discovery, visitor respite (for unaffiliated travellers) or pilgrimage favor and Order standing (for aligned devotees), and advances pilgrimage quests. |
| **Temple Sanctuary** (`temple_<god>`) | `19×19` | Full religious complex with a `17×17` colonnaded courtyard, four **Sacred Braziers**, two **Inscribed Steles**, a central **Sacred Altar**, a hidden underground reliquary chamber containing deity-themed loot (`chests/sanctuary_<god>`), and a **Temple Priest** (`DivineAcolyteEntity`). Supports **standalone Avatar summoning** with a matching Challenge Token—no BrassAmber Battletowers required. |

### Finding Sacred Sites in New or Existing Worlds

- **Pilgrim's Lantern (`runic_gods:pilgrim_lantern`):** Crafted from a Lantern, Amethyst Shard, and Gold Ingots. Right-click to point toward the nearest Sacred Site (prioritizing your patron god when bound).
- **Sanctuary Scroll (`runic_gods:sanctuary_scroll`):** Found in temple reliquaries, earned from quests, or shared by Temple Acolytes. Right-click to chart a distant Shrine or Temple Sanctuary.
- **God Locators:** Now guide you to your deity's nearest Temple Sanctuary or Shrine whenever no Battletower or Challenge Rite arena is recorded.
- **Commands:** `/runic_gods site list` and `/runic_gods site locate [god]` inspect registered sites; operators can register custom builds in existing worlds via `/runic_gods site register <god> <shrine|temple|sanctuary|custom>`.

---

## Staged Ceremonies and Ceremonial Items

Worship at Sacred Altars and Monuments uses the server-authoritative **Staged Ceremony Engine** (`CeremonyManager`), synchronizing progress via Protocol 8 (`CeremonySyncPacket`):

- Beginning a ceremony locks that altar to the celebrant (`multiplayer-safe`), ignites nearby **Sacred Braziers**, channels domain particles and sounds over the ceremony duration (`livingPantheon.ceremonyDurationTicks = 60` by default), and resolves atomically on completion.
- Walking out of range, taking damage, disconnecting, or breaking the altar cancels the ceremony cleanly with no consumed cooldown or reward exploit.
- **Ceremonial Incense (`runic_gods:ceremonial_incense`):** Right-click a Sacred Altar or Monument (or hold while beginning a ceremony) to empower the rite with bonus favor (`+3.0`), Order standing, and aromatic incense clouds.
- **Order Insignia (`runic_gods:order_insignia`):** Earned from your Religious Order at **Acolyte** rank or higher (`/runic_gods order insignia`). Carrying your Order's insignia reinforces Order standing gains and marks your rank to Temple Priests.

---

## Divine Quests and Omens

### Multi-Stage Divine Quests

Each deity offers a dedicated multi-stage pilgrimage quest chain (plus atonement and rivalry quests), all driven by JSON under `data/<ns>/runic_gods/quests/`:

- Talk to a **Temple Acolyte** or run `/runic_gods quest list` and `/runic_gods quest accept <quest>` to begin.
- Track active quest stages directly on the **Divine HUD**, in `/runic_gods quest`, and under the **Devotion** tab of `/runic_gods status`.
- Stage types include `visit_site`, `read_stele`, `offer`, `perform_ritual`, `defeat_mobs`, `defeat_avatar`, and `atone`.
- All quest rewards (favor, Order standing, and items) are recorded through the persistent world `RewardLedger` (`QUEST_REWARD`) so inventory-full claims are never lost or duplicated.

### Divine Omens

Data-driven omens (`data/<ns>/runic_gods/omens/`) periodically foreshadow manifestations, grant temporary patron blessings, or herald rivalry unrest—never spamming players or breaking Peaceful worlds:

- Governed by `livingPantheon.enableOmens` (`true`) and `livingPantheon.omenCooldownTicks` (`48000` ticks = 40 minutes default).
- Active omens display cleanly on the **Divine HUD** and in the **Afflictions** status tab.
- Operators can trigger any loaded omen for testing or events via `/runic_gods admin omen trigger <omen>`.

---

## Religious Orders, Temple Acolytes, and Settlement Patronage

Eight **Religious Orders** represent the organized faiths of the pantheon (`data/<ns>/runic_gods/orders/`):

| Deity | Order |
|---|---|
| Aurex | Guild of the Golden Anvil |
| Chronyx | Keepers of the Hourglass |
| Khelr | Vanguard of the Warblade |
| Meridian | Magistrates of the Civic Seal |
| Mortyss | Wardens of the Quiet Ledger |
| Nyxara | Scholars of the Veil |
| Umbriel | Fools of the Shifting Die |
| Viren | Circle of the Verdant Root |

- **Standing & Ranks:** Pilgrimages, ceremonies, divine quests, and domain service raise standing from **Outsider** → **Supplicant** (`10`) → **Acolyte** (`35`) → **Warden** (`75`) → **Representative** (`140`). Rival orders lose a smaller share of standing when you serve their opposition.
- **Temple Acolytes (`runic_gods:divine_acolyte`):** Spawn in Temple Sanctuaries wearing deity-specific ceremonial robes. Interact with them to receive deity teachings, accept or review Divine Quests, learn about their Order, and claim Order Insignias.
- **Settlement Patronage:** Settlements near recognized shrines or temples record a persistent patron deity and Order affiliation in `GodWorldState` (Schema 6). When **MCA: Kingdoms** or **Townstead** is installed, settlement identity and village boundaries bind cleanly to their authoritative systems instead of duplicating them.

---

## Weapon Attunement (3 Tiers)

Any divine signature weapon can be attuned to its wielder's devotion via `/runic_gods attune` while holding the weapon (or through your patron's altar):

| Attunement Tier | Requirement | Bonus Damage | Ability Cooldown Multiplier | Special Synergy |
|---|---|---|---|---|
| **Tier I — Devoted** | Devout standing with weapon's deity | `+1.0` | `0.90×` | Active while bound and aligned |
| **Tier II — Exalted** | Exalted standing with weapon's deity | `+2.0` | `0.82×` | Enhances weapon passives (Aurex Resistance proc & doubled armor mend, Chronyx longer Temporal Stagger, Khelr Fire Resistance + longer burn, Meridian `+4`-block scan radius, Nyxara stronger Veil Echo, Viren stronger ally heal) |
| **Tier III — Ascendant** | Ascendant standing + Avatar victory | `+3.0` | `0.75×` | Peak attunement bonuses |

Attunement tiers are stored permanently per player and deity (`AttunementState`) and automatically pause without disappearing if you unbind or change patrons.
