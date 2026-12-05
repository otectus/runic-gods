# Original artwork prompt record

Tool: built-in `image_gen` (2026-09-06). Mode: `precise-object-edit`; each original project PNG was inspected first and supplied as the edit target. Unchanged full-resolution RGBA source images are adjacent to this file. The original generation prompts below remain historical records; the final game sprites now use Minecraft's native 16×16 item resolution.

Final conversion: `tools/import_weapon_art.ps1` uses high-quality bicubic downsampling to place each of the nine weapons and two use states inside a 14×14 region, leaving a one-pixel transparent margin. Alpha values of at least 64/255 become 255; lower values become zero. This retains narrow shafts and strings while producing binary cutout edges. This is a mechanical source conversion, not new artwork generation or a change to the original prompts. The six block textures use a separate, unchanged 64×64 nearest-neighbor conversion. Run `python tools/preview_weapons.py` to reproduce the weapon review sheet and `powershell -File tools/import_weapon_art.ps1 -Check` to verify dimensions and source/output hashes.

The prompt set requested original Minecraft inventory pixel art, a strong recognizable silhouette, clean metal/material separation, one centered weapon filling approximately 85% of a square canvas, discrete 64×64-style pixels, no text, labels, borders, watermarks, development stamps, detached particles, external glow or floor shadows. Each transparent request explicitly required a genuinely transparent zero-alpha RGBA PNG, not a rendered checkerboard or colored background. Generated backgrounds were inspected, and incorrect backgrounds were removed using targeted ImageGen extraction requests before import.

Per-asset prompts:

| Asset | Subject and visual specification |
|---|---|
| `worldshaper_hammer.png` | Aurex's Worldshaper Hammer: brown leather handle from lower left to broad geometric gold-and-bronze hammerhead at upper right; ivory-gold bright bevel; inset amber creation rune; dark copper metal separation. |
| `chrono_rapier.png` | Chronyx's Chrono Rapier: extremely slender ivory-silver cyan-edged blade; dark teal narrow grip; antique bronze circular clockwork swept guard and hour-hand details; cyan crystal pommel. |
| `warblade_of_khelr.png` | Khelr's Warblade: heavy broad fullered greatsword, dark steel core, sharp ivory iron bevel, red-hot angular inset runes, blackened steel guard with red gems, red leather grip and strong stepped silhouette. |
| `gavel_of_order.png` | Meridian's Gavel of Order: compact symmetrical silver-white squared hammerhead, gold angular bands, aligned blue lapis square, dark navy grip with gold separators and precise ordered geometric ornament. |
| `soul_scythe.png` | Mortyss's Soul Scythe: dark ashwood shaft, sweeping hooked bone-silver crescent blade, muted seafoam spectral inlay, wrapped dark grip, restrained skull-shaped metal collar and recognizable negative space. |
| `staff_of_the_veil.png` | Nyxara's Staff of the Veil: dark violet shaft, open circular gold-and-indigo arcane head enclosing a faceted lavender crystal, geometric collar bands and indigo-gold runic engraving. |
| `entropy_blade.png` | Umbriel's Entropy Blade: asymmetrical jagged obsidian sword, fractured black-purple blade, bounded magenta/violet seams, three offset facets attached to a solid core, hooked steel guard, plum grip and pale violet bevel. |
| `lifewood_bow.png` | Viren's Lifewood Bow in undrawn standby: recurved living oak, brown grain, fresh green leaf inlays, gold fastenings, emerald grip and taut ivory string; no arrow. |
| `lifewood_crossbow.png` | Viren's unloaded Lifewood Crossbow: living oak stock, perpendicular curved symmetrical limbs, dark wood and fresh leaf inlays, gold mechanical fastenings, emerald grip and ivory bowstring; no bolt. |
| `lifewood_bow_drawn.png` | Edit the same bow into its drawn state, keep the grip and materials, add one wooden arrow across the grip with steel head and white feathers, pull the string into a continuous V attached to both tips. Targeted correction moved the incorrectly disconnected lower segment to the lower bow tip; final background-extraction pass preserved the corrected silhouette. |
| `lifewood_crossbow_loaded.png` | Preserve the same crossbow and add one wooden bolt along the central rail, white fletching at stock end and steel point beyond upper-right muzzle; pull string back toward the tail with both limb attachments preserved. |

Final alpha-extraction prompt used for corrected sources: “Background extraction only. Keep the weapon exactly unchanged. Remove the backdrop entirely. Deliver genuinely transparent RGBA PNG with zero-alpha pixels in the background. Never render a white or black background or checkerboard. Preserve only the weapon silhouette, including narrow string segments and the nocked arrow where present. No stylistic or object changes.”

Discarded variants are not part of the asset inventory. In particular, initial bow-state variants with a disconnected string or baked background were rejected.
