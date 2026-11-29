"""Logo concepts built from the app's own blob (the pebble of BlobMotion at rest). Writes SVGs and a comparison sheet."""
import math
import pathlib

OUT = pathlib.Path(__file__).resolve().parent
OUT.mkdir(parents=True, exist_ok=True)

INK = "#2E3150"
PAGE = "#F7F9FD"
MINT, SKY, LAV, BUTTER = "#A8E6D7", "#B9DDF7", "#CEC9F7", "#FFE8A3"
T_MINT, T_SKY, T_LAV, T_BUTTER = "#D9F7F0", "#D7EEFF", "#ECEAFD", "#FFF0C4"
ACCENT = "#2F6690"


def blob_path(cx, cy, r, wobble=0.045, rot=0.0, steps=96):
    """The app's pebble: 1 + w*sin(3a) + 0.6w*sin(5a), the still frame of the blob."""
    pts = []
    for i in range(steps):
        a = 2 * math.pi * i / steps
        k = 1 + wobble * math.sin(3 * a) + 0.6 * wobble * math.sin(5 * a)
        x, y = r * k * math.cos(a), r * k * math.sin(a)
        xr = x * math.cos(rot) - y * math.sin(rot)
        yr = x * math.sin(rot) + y * math.cos(rot)
        pts.append((cx + xr, cy + yr))
    return "M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in pts) + " Z"


def eyes(cx, cy, r, look=0.0, rot=0.0, colour=INK, happy=False):
    out = []
    for side in (-1, 1):
        x, y = side * 0.28 * r + look * 0.15 * r, -0.10 * r
        xr = x * math.cos(rot) - y * math.sin(rot)
        yr = x * math.sin(rot) + y * math.cos(rot)
        ex, ey = cx + xr, cy + yr
        if happy:
            w = 0.13 * r
            out.append(f'<path d="M{ex - w:.2f},{ey:.2f} Q{ex:.2f},{ey + w * 1.1:.2f} {ex + w:.2f},{ey:.2f}" fill="none" stroke="{colour}" stroke-width="{0.07 * r:.2f}" stroke-linecap="round"/>')
        else:
            out.append(f'<circle cx="{ex:.2f}" cy="{ey:.2f}" r="{0.085 * r:.2f}" fill="{colour}"/>')
    return "".join(out)


def blob(cx, cy, r, fill, look=0.0, rot=0.0, outline=True, happy=False, stroke_w=None):
    sw = stroke_w if stroke_w is not None else max(1.6, r * 0.075)
    stroke = f' stroke="{INK}" stroke-width="{sw:.2f}" stroke-linejoin="round"' if outline else ""
    return f'<path d="{blob_path(cx, cy, r, rot=rot)}" fill="{fill}"{stroke}/>' + eyes(cx, cy, r, look, rot, happy=happy)


def mono_blob(cx, cy, r, look=0.0, rot=0.0):
    """One colour, eyes cut out: for Android's themed icons, a notification icon, a watermark."""
    holes = ""
    for side in (-1, 1):
        x, y = side * 0.28 * r + look * 0.15 * r, -0.10 * r
        ex = cx + x * math.cos(rot) - y * math.sin(rot)
        ey = cy + x * math.sin(rot) + y * math.cos(rot)
        e = 0.1 * r
        holes += f" M{ex - e:.2f},{ey:.2f} a{e:.2f},{e:.2f} 0 1,0 {2 * e:.2f},0 a{e:.2f},{e:.2f} 0 1,0 {-2 * e:.2f},0 Z"
    return f'<path d="{blob_path(cx, cy, r, rot=rot)}{holes}" fill="currentColor" fill-rule="evenodd"/>'


# Each concept: (id, name, idea, background, body of a 108x108 icon, mono body)
CONCEPTS = []

# A. The buddy, plain.
CONCEPTS.append(("a-buddy", "The buddy", "The blob itself, at rest, looking at you. The most direct: the icon is the character the child will meet.",
                 PAGE, blob(54, 55, 25, MINT), mono_blob(54, 55, 27)))

# B. Peeking in from the corner, as it does in a chat.
rot = math.radians(-8)
CONCEPTS.append(("b-peek", "Peeking in", "The blob leans in from the lower right, the way it appears beside a chat. Tells the product's one gesture: it shows up quietly at the edge.",
                 T_SKY, blob(69, 72, 31, MINT, look=-1, rot=rot), mono_blob(69, 72, 32, look=-1, rot=rot)))

# C. The tail: the blob with its speech bubble, the app's signature.
bubble = (
    f'<path d="M50,31 h26 a8,8 0 0 1 8,8 v10 a8,8 0 0 1 -8,8 h-14 l-9,8 l2,-8 h-5 a8,8 0 0 1 -8,-8 v-10 a8,8 0 0 1 8,-8 Z" '
    f'fill="#FFFFFF" stroke="{INK}" stroke-width="1.8" stroke-linejoin="round"/>'
    f'<path d="M52,40 h22 M52,47 h14" stroke="{INK}" stroke-width="1.8" stroke-linecap="round" opacity="0.35"/>'
)
CONCEPTS.append(("c-tail", "The tail", "The blob and the speech bubble that grows out of it. This is the app's signature shape: help that visibly comes from the buddy.",
                 T_LAV, bubble + blob(38, 70, 16, LAV, look=1),
                 f'<path d="M50,31 h26 a8,8 0 0 1 8,8 v10 a8,8 0 0 1 -8,8 h-14 l-9,8 l2,-8 h-5 a8,8 0 0 1 -8,-8 v-10 a8,8 0 0 1 8,-8 Z" fill="currentColor" opacity="0.55"/>' + mono_blob(38, 70, 17, look=1)))

# D. Still water: one warm light on evening water. The most discreet.
ripples = (
    '<ellipse cx="54" cy="77" rx="30" ry="6.5" fill="none" stroke="#FFFFFF" stroke-opacity="0.28" stroke-width="1.6"/>'
    '<ellipse cx="54" cy="77" rx="19" ry="4" fill="none" stroke="#FFFFFF" stroke-opacity="0.45" stroke-width="1.6"/>'
)
CONCEPTS.append(("d-still-water", "Still water", "A warm light resting on evening water, from the design's own picture (\"one warm yellow light\"). Reads as a calm, friendly app and says nothing about what it is for.",
                 ACCENT, ripples + blob(54, 50, 21, BUTTER, outline=False, happy=True),
                 '<ellipse cx="54" cy="79" rx="30" ry="6.5" fill="none" stroke="currentColor" stroke-opacity="0.5" stroke-width="2"/>' + mono_blob(54, 50, 23)))


def icon_svg(bg, body, size=108, mask=None, extra=""):
    clip = ""
    if mask == "circle":
        clip = '<clipPath id="m"><circle cx="54" cy="54" r="54"/></clipPath>'
    elif mask == "squircle":
        clip = '<clipPath id="m"><rect x="0" y="0" width="108" height="108" rx="30" ry="30"/></clipPath>'
    elif mask == "rounded":
        clip = '<clipPath id="m"><rect x="0" y="0" width="108" height="108" rx="20" ry="20"/></clipPath>'
    g_open = '<g clip-path="url(#m)">' if clip else "<g>"
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="{size}" height="{size}" {extra}>'
            f'<defs>{clip}</defs>{g_open}<rect width="108" height="108" fill="{bg}"/>{body}</g></svg>')


def uid(svg, n):
    return svg.replace('id="m"', f'id="m{n}"').replace("url(#m)", f"url(#m{n})")


counter = [0]


def inline(bg, body, size, mask):
    counter[0] += 1
    return uid(icon_svg(bg, body, size, mask), counter[0])


# --- files
for cid, name, idea, bg, body, mono in CONCEPTS:
    (OUT / f"{cid}.svg").write_text(icon_svg(bg, body, 512), encoding="utf-8")
    (OUT / f"{cid}-mark.svg").write_text(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="512" height="512">{body}</svg>', encoding="utf-8")
    (OUT / f"{cid}-mono.svg").write_text(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="512" height="512" style="color:{INK}">{mono}</svg>', encoding="utf-8")

# --- comparison sheet
cards = []
for cid, name, idea, bg, body, mono in CONCEPTS:
    letter = cid[0].upper()
    sizes = "".join(
        f'<div class="cell">{inline(bg, body, s, m)}<span>{label}</span></div>'
        for s, m, label in ((72, "circle", "circle"), (72, "squircle", "squircle"), (48, "squircle", "48"), (32, "squircle", "32"), (24, "squircle", "24"))
    )
    dark = "".join(f'<div class="cell">{inline(bg, body, 56, m)}</div>' for m in ("circle", "squircle"))
    mono_cells = (
        f'<div class="cell"><svg viewBox="0 0 108 108" width="56" height="56" style="color:{INK};background:#E3E8F2;border-radius:50%">{mono}</svg><span>themed, light</span></div>'
        f'<div class="cell"><svg viewBox="0 0 108 108" width="56" height="56" style="color:#DDE3F5;background:#30364A;border-radius:50%">{mono}</svg><span>themed, dark</span></div>'
        f'<div class="cell"><svg viewBox="0 0 108 108" width="28" height="28" style="color:{INK}">{mono}</svg><span>status bar</span></div>'
    )
    cards.append(f'''
<section>
  <div class="head"><div class="big">{inline(bg, body, 168, "squircle")}</div>
    <div><h2>{letter}. {name}</h2><p>{idea}</p></div></div>
  <div class="row">{sizes}</div>
  <div class="row wall">{dark}<span class="note">on a dark wallpaper</span></div>
  <div class="row">{mono_cells}</div>
</section>''')

html = f'''<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Logo concepts</title>
<style>
  :root {{ --ink:{INK}; --ink2:#4B4E6D; --page:{PAGE}; --rule:rgba(46,49,80,.14); }}
  body {{ margin:0; padding:24px 16px 48px; background:var(--page); color:var(--ink); font:16px/1.5 system-ui, -apple-system, "Segoe UI", sans-serif; }}
  main {{ max-width:880px; margin:0 auto; }}
  h1 {{ font-size:26px; margin:0 0 6px; }}
  .lead {{ color:var(--ink2); margin:0 0 24px; max-width:64ch; }}
  section {{ background:#fff; border:1px solid var(--rule); border-radius:24px; padding:20px; margin:0 0 20px; }}
  .head {{ display:flex; gap:20px; align-items:center; flex-wrap:wrap; }}
  .head h2 {{ font-size:20px; margin:0 0 6px; }}
  .head p {{ margin:0; color:var(--ink2); max-width:48ch; }}
  .big svg {{ display:block; box-shadow:0 1px 0 var(--rule); }}
  .row {{ display:flex; gap:18px; align-items:flex-end; flex-wrap:wrap; margin-top:18px; }}
  .cell {{ display:flex; flex-direction:column; align-items:center; gap:6px; }}
  .cell span, .note {{ font-size:12px; color:var(--ink2); }}
  .wall {{ background:#1C1F2E; border-radius:16px; padding:14px 16px; align-items:center; }}
  .wall .note {{ color:#B9BDD6; }}
  table {{ border-collapse:collapse; width:100%; margin-top:8px; }}
  th, td {{ text-align:left; padding:8px 10px; border-bottom:1px solid var(--rule); vertical-align:top; font-size:15px; }}
  th {{ font-weight:600; }}
</style></head>
<body><main>
<h1>Logo concepts</h1>
<p class="lead">Four directions, all built from the app's own blob (the exact shape the app draws at rest) and its colours. No name is used anywhere, so any of them works whatever the app ends up being called. Each is shown as a launcher icon in the shapes phones use, at small sizes, on a dark wallpaper, and in one colour.</p>
{"".join(cards)}
<section>
  <h2 style="font-size:20px;margin:0 0 6px">How they compare</h2>
  <table>
    <tr><th></th><th>Recognisable as the buddy</th><th>Readable at 24 px</th><th>Discreet on someone's phone</th></tr>
    <tr><td>A. The buddy</td><td>Fully</td><td>Good</td><td>Good: a friendly face, nothing about safety</td></tr>
    <tr><td>B. Peeking in</td><td>Fully, and shows how it behaves</td><td>Good; the cut-off shape needs care in a circle</td><td>Good</td></tr>
    <tr><td>C. The tail</td><td>Yes, plus the dialog</td><td>Weakest: two shapes and thin lines</td><td>Reads as a chat app, which is neutral</td></tr>
    <tr><td>D. Still water</td><td>Loosely: same shape, no outline</td><td>Good: strong contrast</td><td>Best: looks like a calm or wellbeing app</td></tr>
  </table>
</section>
</main></body></html>'''
(OUT / "concepts.html").write_text(html, encoding="utf-8")
print("wrote", sorted(p.name for p in OUT.iterdir()))
