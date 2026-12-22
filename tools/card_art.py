"""Asks Codex for the illustrations of the share cards, one per stretch of days.

python tools/card_art.py [name ...]

Writes design/art-src/card_<name>.png (Codex's own size) and app/src/main/assets/cards/<name>.webp, cut to the
card's picture shape (960×620) for the app. The cards of the stretches of days are autumn; each is redrawn from that
picture for the other times of the year (day_winter, day_newyear, day_spring, day_summer…). The postman is drawn small and from behind, so any of the postmen
and postwomen one can pick is the one in the picture.
"""
import sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
from art_gen import ROOT, SRC, STYLE, STYLE_REF, draw  # noqa: E402

OUT = ROOT / "app/src/main/assets/cards"
SIZE = (960, 620)

SCENE = (
    "A single wide landscape illustration (about 3:2), full-bleed, no border, no text, no letters, no UI, no "
    "magenta. The village postman appears only as a small figure seen from behind, in a navy uniform and peaked "
    "cap with a leather mail bag, with a small ginger dog with a curled tail. Scene: "
)
CARDS = {
    "letter": "a cosy still life on a wooden desk by a window in the evening: an opened letter with a red wax seal and its envelope, a glass of tea in a metal holder, a warm green table lamp, a pen, a few stamps; through the window the snowy-roofed village Lipovka with lit windows; no people",
    "day": "a sunny morning at a garden gate in Lipovka: a log izba with carved blue window frames, a picket fence with a little gate, a kind old granny in a headscarf at the gate taking a letter from the postman (seen from behind), the ginger dog sitting beside him, hollyhocks, a cat on the fence, birches",
    "week": "Lipovka seen from a low hill: the little river Lipka with a wooden footbridge, the old watermill, rows of log houses with red, green and blue roofs, a dirt road winding between them, the tiny postman and dog on the road",
    "month": "the end of a long round at sunset: the postman (seen from behind) and the ginger dog sitting together on a wooden bench on the river bank, the empty mail bag beside them, the little river Lipka glowing, the village with smoking chimneys and lit windows across the water",
    "all": "a wide panorama of the whole Lipovka district at golden sunset: the village by the river, the mill, a small railway halt with a train, a forest of birches and firs, a lake, a far town, a long road with the tiny postman and dog walking it",
}

# The other times of the year, each redrawn from the autumn card.
SEASONS = {
    "winter": "deep Russian winter: snow on the ground, roofs, fences and branches, bare birches, snowy firs, the river and lake frozen "
              "and white, no flowers, no leaves, no haystacks; everyone in warm winter clothes (padded navy coat and fur hat with ear flaps "
              "for the postman), smoke from the chimneys, a pale cold sky",
    "newyear": "the days before New Year: deep snow everywhere, bare birches, snowy firs, the river and lake frozen, everyone in warm winter "
               "clothes (padded navy coat and fur hat with ear flaps for the postman), a decorated fir tree with a red star and coloured lights, "
               "small garlands of coloured lights along the eaves of the houses touching the roofs, lit warm windows, early blue evening, soft falling snow",
    "spring": "a Russian May: fresh light-green young leaves on the birches, apple and cherry trees in white blossom, bright green grass with "
              "dandelions, full blue water, a clear mild sky; no yellow leaves, no snow",
    "summer": "high Russian summer in July: full deep-green birches, green meadows with daisies and cornflowers, haystacks, warm bright sky; "
              "no yellow leaves, no snow",
}
REDRAW = (
    "The second attached picture is an illustration from this game. Redraw exactly the same picture: the same composition, houses, road, "
    "figures, poses and pixel size, with no text and no border, only at another time of the year: "
)


def fit(src: Path, out: Path):
    im = Image.open(src).convert("RGB")
    tw, th = SIZE
    k = max(tw / im.width, th / im.height)
    im = im.resize((round(im.width * k), round(im.height * k)), Image.LANCZOS)
    x, y = (im.width - tw) // 2, (im.height - th) // 2
    out.parent.mkdir(parents=True, exist_ok=True)
    im.crop((x, y, x + tw, y + th)).save(out, "WEBP", quality=90, method=6)


def make(name):
    base, _, season = name.partition("_")
    if season:
        prompt, refs = STYLE + REDRAW + SEASONS[season], [STYLE_REF, SRC / f"card_{base}.png"]
    else:
        prompt, refs = STYLE + SCENE + CARDS[base], [STYLE_REF]
    if not (SRC / f"card_{name}.png").exists() and not draw(f"card_{name}", prompt, refs):
        return
    fit(SRC / f"card_{name}.png", OUT / f"{name}.webp")


if __name__ == "__main__":
    every = list(CARDS) + [f"{c}_{s}" for c in CARDS if c != "letter" for s in SEASONS]
    with ThreadPoolExecutor(4) as ex:
        list(ex.map(make, sys.argv[1:] or every))
