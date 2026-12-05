"""Build a contact sheet from the shipped sprites, without altering the artwork."""
import json
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont


ROOT = Path(__file__).resolve().parents[1]
TEXTURES = ROOT / "src/main/resources/assets/runic_gods/textures"
assets = json.loads((TEXTURES / "asset_provenance.json").read_text(encoding="utf-8"))["assets"]
weapons = [name for name in assets if name.startswith("item/")]
cell_width, cell_height = 224, 210
sheet = Image.new("RGB", (cell_width * 3, cell_height * ((len(weapons) + 2) // 3)), "#171c25")
draw = ImageDraw.Draw(sheet)
font = ImageFont.load_default(size=13)
small = ImageFont.load_default(size=11)
for index, name in enumerate(weapons):
    x, y = (index % 3) * cell_width, (index // 3) * cell_height
    with Image.open(TEXTURES / name) as source:
        sprite = source.convert("RGBA")
    assert sprite.size == (16, 16), f"{name}: expected native 16x16 sprite"
    zoom = sprite.resize((128, 128), Image.Resampling.NEAREST)
    sheet.paste(zoom, (x + 48, y + 10), zoom)
    label = Path(name).stem.replace("_", " ").title()
    draw.text((x + cell_width // 2, y + 146), label, font=font, fill="#f0eee4", anchor="mt")
    draw.rectangle((x + 38, y + 172, x + 186, y + 198), fill="#c6c6c6")
    sheet.paste(sprite, (x + 46, y + 177), sprite)
    draw.text((x + 73, y + 180), "16 x 16 / actual size", font=small, fill="#292c31")
sheet.save(ROOT / "docs/weapon-preview.png")
print(f"Previewed {len(weapons)} native 16x16 weapon textures")
