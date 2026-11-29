"""The buddy logo (direction A), refined: variants to choose from, the final files, and the Android icon.

Run from anywhere:  python design/logo/make_buddy.py
Writes next to itself (buddy-*.svg, buddy.html) and into android/app/src/main/res (launcher icon).
The shape is an uneven pebble (team decision 2026-11-29): more irregular than the blob in the app,
with no axis of symmetry, and eyes that are not level. See edge() and eye_centres().
"""
import math
import pathlib

HERE = pathlib.Path(__file__).resolve().parent
RES = HERE.parents[1] / "android/app/src/main/res"

INK = "#2E3150"
MINT = "#A8E6D7"
PAGE, T_MINT, T_SKY, T_LAV, T_BUTTER = "#F7F9FD", "#D9F7F0", "#D7EEFF", "#ECEAFD", "#FFF0C4"

# The chosen mark. Tuned for a launcher icon: a heavier outline and slightly larger eyes than the
# blob in the app, so both survive at 24 px.
CX, CY, R = 54.0, 54.0, 24.5
OUTLINE = 3.2
EYE = 0.105          # eye radius, in blob radii
# Left and right eye: (x, y, size factor), in blob radii from the shape's own origin. Not level,
# not the same size, looking a little to one side.
EYES = ((-0.229, -0.106, 1.08), (0.224, -0.168, 0.92))
BACKGROUND = T_SKY


def _raw(steps=180):
    """Unit outline: low harmonics with unrelated phases, so no axis of symmetry is left.
    Heavier at the lower left, a soft shoulder at the top right, a slight lean."""
    pts = []
    for i in range(steps):
        a = 2 * math.pi * i / steps
        k = (1.0 + 0.085 * math.sin(a + 2.3) + 0.070 * math.sin(2 * a + 0.5) + 0.055 * math.sin(3 * a - 0.9)
             + 0.030 * math.sin(4 * a + 1.7) + 0.018 * math.sin(5 * a - 0.2))
        pts.append((k * math.cos(a), k * math.sin(a)))
    return pts


# The uneven shape is not centred on its origin: shift it so its bounding box is.
_xs, _ys = [p[0] for p in _raw()], [p[1] for p in _raw()]
OFF_X, OFF_Y = -(min(_xs) + max(_xs)) / 2, -(min(_ys) + max(_ys)) / 2
REACH = max(math.hypot(x + OFF_X, y + OFF_Y) for x, y in _raw())  # farthest point, in blob radii


def edge(cx, cy, r):
    return [(cx + r * (x + OFF_X), cy + r * (y + OFF_Y)) for x, y in _raw()]


def path(pts):
    return "M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in pts) + " Z"


def eye_centres(cx, cy, r):
    """(x, y, size factor) of each eye."""
    return [(cx + (ex + OFF_X) * r, cy + (ey + OFF_Y) * r, f) for ex, ey, f in EYES]


def mark(cx=CX, cy=CY, r=R, fill=MINT, outline=OUTLINE, eye=EYE, ink=INK):
    eyes = "".join(f'<circle cx="{x:.2f}" cy="{y:.2f}" r="{eye * r * f:.2f}" fill="{ink}"/>' for x, y, f in eye_centres(cx, cy, r))
    return f'<path d="{path(edge(cx, cy, r))}" fill="{fill}" stroke="{ink}" stroke-width="{outline}" stroke-linejoin="round"/>' + eyes


def circle_path(x, y, e):
    return f" M{x - e:.2f},{y:.2f} a{e:.2f},{e:.2f} 0 1,0 {2 * e:.2f},0 a{e:.2f},{e:.2f} 0 1,0 {-2 * e:.2f},0 Z"


def mono_path(cx=CX, cy=CY, r=R + OUTLINE / 2, eye=EYE + 0.02):
    """One colour, eyes cut out."""
    holes = "".join(circle_path(x, y, eye * r * f) for x, y, f in eye_centres(cx, cy, r))
    return path(edge(cx, cy, r)) + holes


def svg(body, size, bg=None, mask=None, uid="m", style=""):
    clip = {"circle": '<circle cx="54" cy="54" r="54"/>', "squircle": '<rect width="108" height="108" rx="30"/>',
            "rounded": '<rect width="108" height="108" rx="20"/>'}.get(mask)
    defs = f'<defs><clipPath id="{uid}">{clip}</clipPath></defs>' if clip else ""
    g = f'<g clip-path="url(#{uid})">' if clip else "<g>"
    rect = f'<rect width="108" height="108" fill="{bg}"/>' if bg else ""
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="{size}" height="{size}" {style}>{defs}{g}{rect}{body}</g></svg>'


# ------------------------------------------------------------------ final files
final = mark()
(HERE / "buddy-icon.svg").write_text(svg(final, 512, BACKGROUND), encoding="utf-8")
(HERE / "buddy-mark.svg").write_text(svg(final, 512), encoding="utf-8")
(HERE / "buddy-mono.svg").write_text(
    svg(f'<path d="{mono_path()}" fill="{INK}" fill-rule="evenodd"/>', 512), encoding="utf-8")

# ------------------------------------------------------------------ the sheet
n = [0]


def cell(body, size, bg, mask, label=""):
    n[0] += 1
    cap = f"<span>{label}</span>" if label else ""
    return f'<div class="cell">{svg(body, size, bg, mask, uid=f"m{n[0]}")}{cap}</div>'


def strip(body, bg):
    return "".join(cell(body, s, bg, m, lab) for s, m, lab in
                   ((96, "squircle", "squircle"), (96, "circle", "circle"), (48, "squircle", "48"), (32, "squircle", "32"), (24, "squircle", "24")))


backgrounds = [("Sky", T_SKY, "chosen: the \"still water\" blue; the mint stands out, the tile has an identity of its own"),
               ("Near white", PAGE, "cleanest, but the tile nearly disappears on light launchers"),
               ("Mint", T_MINT, "calm and uniform; the blob and tile merge at small sizes"),
               ("Lavender", T_LAV, "the evening tint; softer, a little less fresh"),
               ("Butter", T_BUTTER, "warmest; reads more playful than calm")]
bg_rows = "".join(f'<div class="opt"><div class="row">{strip(final, c)}</div><p><b>{name}.</b> {why}</p></div>' for name, c, why in backgrounds)

weights = [("As in the app", mark(outline=1.9, eye=0.085), "outline 2 dp, small eyes: thin and faint at 24 px"),
           ("Chosen", final, "heavier outline, eyes a quarter larger: holds at 24 px"),
           ("Bold", mark(outline=4.4, eye=0.12), "strongest at tiny sizes, but starts to look like a sticker when large")]
weight_rows = "".join(f'<div class="opt"><div class="row">{strip(body, BACKGROUND)}</div><p><b>{name}.</b> {why}</p></div>' for name, body, why in weights)

mono = f'<path d="{mono_path()}" fill="currentColor" fill-rule="evenodd"/>'
mono_cells = (
    f'<div class="cell"><svg viewBox="0 0 108 108" width="72" height="72" style="color:{INK};background:#E3E8F2;border-radius:50%">{mono}</svg><span>themed icon, light</span></div>'
    f'<div class="cell"><svg viewBox="0 0 108 108" width="72" height="72" style="color:#DDE3F5;background:#30364A;border-radius:50%">{mono}</svg><span>themed icon, dark</span></div>'
    f'<div class="cell"><svg viewBox="0 0 108 108" width="72" height="72" style="color:#1F5F4A;background:#CDEFE4;border-radius:50%">{mono}</svg><span>themed icon, green</span></div>'
    f'<div class="cell"><svg viewBox="0 0 108 108" width="28" height="28" style="color:{INK}">{mono}</svg><span>status bar</span></div>'
)
safe = (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="220" height="220">'
        f'<rect width="108" height="108" fill="{BACKGROUND}"/>{final}'
        f'<circle cx="54" cy="54" r="33" fill="none" stroke="#C2410C" stroke-width="0.6" stroke-dasharray="2 2"/>'
        f'<rect x="18" y="18" width="72" height="72" fill="none" stroke="{INK}" stroke-opacity=".35" stroke-width="0.5" stroke-dasharray="1.5 2.5"/></svg>')

html = f'''<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>The buddy logo</title>
<style>
  :root {{ --ink:{INK}; --ink2:#4B4E6D; --rule:rgba(46,49,80,.14); }}
  body {{ margin:0; padding:24px 16px 48px; background:{PAGE}; color:var(--ink); font:16px/1.5 system-ui, -apple-system, "Segoe UI", sans-serif; }}
  main {{ max-width:880px; margin:0 auto; }}
  h1 {{ font-size:26px; margin:0 0 6px; }} h2 {{ font-size:20px; margin:0 0 4px; }}
  p {{ margin:6px 0 0; color:var(--ink2); max-width:64ch; }}
  section {{ background:#fff; border:1px solid var(--rule); border-radius:24px; padding:20px; margin:20px 0 0; }}
  .hero {{ display:flex; gap:24px; align-items:center; flex-wrap:wrap; }}
  .row {{ display:flex; gap:16px; align-items:flex-end; flex-wrap:wrap; margin-top:14px; }}
  .cell {{ display:flex; flex-direction:column; align-items:center; gap:6px; }}
  .cell span {{ font-size:12px; color:var(--ink2); }}
  .opt {{ padding:10px 0 14px; border-bottom:1px solid var(--rule); }} .opt:last-child {{ border-bottom:0; }}
  .wall {{ background:#1C1F2E; border-radius:16px; padding:16px; margin-top:14px; display:flex; gap:16px; flex-wrap:wrap; }}
  .photo {{ background:linear-gradient(135deg,#5B7C99,#C9A27E 60%,#7A5C6E); }}
</style></head>
<body><main>
<h1>The buddy</h1>
<p>Direction A, refined. The mark is the buddy as an uneven pebble, in mint, with the ink outline and its two eyes. Nothing else: no name, no symbol of what the app is for.</p>

<section><div class="hero">{svg(final, 200, BACKGROUND, "squircle", uid="hero")}
  <div><h2>The icon</h2><p>Mint blob on the sky tint. Outline and eyes are slightly heavier than in the app so they survive at small sizes.</p>
  <div class="row">{strip(final, BACKGROUND)}</div></div></div>
  <div class="wall">{cell(final, 64, BACKGROUND, "circle")}{cell(final, 64, BACKGROUND, "squircle")}{cell(final, 64, BACKGROUND, "rounded")}</div>
  <div class="wall photo">{cell(final, 64, BACKGROUND, "circle")}{cell(final, 64, BACKGROUND, "squircle")}{cell(final, 64, BACKGROUND, "rounded")}</div>
  <p>On a dark wallpaper and on a photo, in the three shapes Android launchers use.</p>
</section>

<section><h2>Background</h2><p>Same mark, five tiles from the app's palette.</p>{bg_rows}</section>
<section><h2>Weight</h2><p>How heavy the outline and eyes are.</p>{weight_rows}</section>
<section><h2>One colour</h2><p>For Android's themed icons, the status bar and anywhere colour is not available: the silhouette with the eyes cut out.</p><div class="row">{mono_cells}</div></section>
<section><div class="hero">{safe}<div><h2>Fit</h2><p>Android may crop the icon to any shape inside the dashed circle (66 of 108 units). The blob with its outline stays inside it, so no launcher cuts it.</p></div></div></section>
</main></body></html>'''
(HERE / "buddy.html").write_text(html, encoding="utf-8")


# ------------------------------------------------------------------ Android adaptive icon
def vector(paths):
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            "<!-- Generated by design/logo/make_buddy.py: the buddy, an uneven pebble. Do not edit by hand. -->\n"
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="108dp" android:height="108dp"\n'
            '    android:viewportWidth="108" android:viewportHeight="108">\n' + paths + "</vector>\n")


body = path(edge(CX, CY, R))
eyes_d = "".join(circle_path(x, y, EYE * R * f) for x, y, f in eye_centres(CX, CY, R)).strip()
(RES / "drawable").mkdir(parents=True, exist_ok=True)
(RES / "drawable/ic_launcher_foreground.xml").write_text(vector(
    f'    <path android:pathData="{body}" android:fillColor="{MINT}" android:strokeColor="{INK}" android:strokeWidth="{OUTLINE}" android:strokeLineJoin="round" />\n'
    f'    <path android:pathData="{eyes_d}" android:fillColor="{INK}" />\n'), encoding="utf-8")
(RES / "drawable/ic_launcher_monochrome.xml").write_text(vector(
    f'    <path android:pathData="{mono_path()}" android:fillColor="#FF000000" android:fillType="evenOdd" />\n'), encoding="utf-8")
(RES / "drawable/ic_launcher_background.xml").write_text(
    '<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by design/logo/make_buddy.py: the sky tint. -->\n'
    f'<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">\n    <solid android:color="{BACKGROUND}" />\n</shape>\n', encoding="utf-8")
(RES / "mipmap-anydpi-v26").mkdir(parents=True, exist_ok=True)
(RES / "mipmap-anydpi-v26/ic_launcher.xml").write_text(
    '<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by design/logo/make_buddy.py. -->\n'
    '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
    '    <background android:drawable="@drawable/ic_launcher_background" />\n'
    '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
    '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n'
    '</adaptive-icon>\n', encoding="utf-8")
# Android may crop to a circle of radius 33 around the centre: the outline must stay inside it.
assert R * REACH + OUTLINE / 2 <= 33, f"blob reaches {R * REACH + OUTLINE / 2:.1f}, safe zone is 33"
print(f"wrote the sheet, 3 SVGs and the Android icon (reach {R * REACH + OUTLINE / 2:.1f} of 33)")
