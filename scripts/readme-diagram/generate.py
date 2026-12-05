#!/usr/bin/env python3
"""Generates the animated "how it works" diagram in the README.

Writes docs/diagram/how-it-works.svg (light) and docs/diagram/how-it-works-dark.svg (dark).

The SVG files are self-contained: all text is converted to outlines, so they need no
font, and the animation is plain CSS, so it plays where GitHub shows the README
(GitHub removes scripts from SVG images). With "reduce motion" switched on, the
diagram shows a still picture.

Requirements: Python 3.8+, `pip install fonttools uharfbuzz`. The fonts (Space Grotesk
and JetBrains Mono, both SIL Open Font License 1.1) are downloaded from Google Fonts
into a cache folder on the first run.

Run from the repository root:  python3 scripts/readme-diagram/generate.py
"""
import os
import pathlib
import urllib.request

import uharfbuzz as hb
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont

ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT = ROOT / "docs" / "diagram"
CACHE = pathlib.Path(os.environ.get("FONT_CACHE", pathlib.Path.home() / ".cache" / "faktur4j-fonts"))

FONTS = {
    "regular": "https://fonts.gstatic.com/s/spacegrotesk/v22/V8mQoQDjQSkFtoMM3T6r8E7mF71Q-gOoraIAEj7oUUsj.ttf",
    "medium": "https://fonts.gstatic.com/s/spacegrotesk/v22/V8mQoQDjQSkFtoMM3T6r8E7mF71Q-gOoraIAEj7aUUsj.ttf",
    "bold": "https://fonts.gstatic.com/s/spacegrotesk/v22/V8mQoQDjQSkFtoMM3T6r8E7mF71Q-gOoraIAEj4PVksj.ttf",
    "mono": "https://fonts.gstatic.com/s/jetbrainsmono/v24/tDbY2o-flEEny0FZhsfKu5WU4zr3E_BX0PnT8RD8-qxjPQ.ttf",
}

W, H = 960, 420
CYCLE = 8  # seconds per loop

PALETTES = {
    "light": dict(
        bg1="#FFFFFF", bg2="#F0FDFA", panel_stroke="#E2E8F0", dots="#CBD5E1", halo="#2DD4BF", halo_op=0.18,
        card="#FFFFFF", card_stroke="#E2E8F0", shadow="#0F172A", shadow_op=0.07,
        text="#0F172A", muted="#64748B", accent="#0F766E", accent2="#14B8A6", soft="#F0FDFA", soft_stroke="#99F6E4",
        line="#CBD5E1", write="#0D9488", write_head="#2DD4BF", read="#38BDF8", read_head="#7DD3FC",
        sheet="#5EEAD4", page="#0F766E", brackets="#FFFFFF", on_accent="#FFFFFF", glow_op=0.35, chip="#F8FAFC",
    ),
    "dark": dict(
        bg1="#0B1416", bg2="#0D1117", panel_stroke="#1E2A30", dots="#1F2A33", halo="#2DD4BF", halo_op=0.16,
        card="#111A1F", card_stroke="#22313A", shadow="#000000", shadow_op=0.35,
        text="#F8FAFC", muted="#94A3B8", accent="#2DD4BF", accent2="#5EEAD4", soft="#0F2A2A", soft_stroke="#115E59",
        line="#2A3A44", write="#2DD4BF", write_head="#CCFBF1", read="#38BDF8", read_head="#E0F2FE",
        sheet="#0F766E", page="#2DD4BF", brackets="#042F2E", on_accent="#042F2E", glow_op=0.55, chip="#0F1A1F",
    ),
}


# ---------------------------------------------------------------- text to outlines

class Font:
    def __init__(self, path):
        self.tt = TTFont(path)
        self.glyphs = self.tt.getGlyphSet()
        self.upem = self.tt["head"].unitsPerEm
        self.order = self.tt.getGlyphOrder()
        blob = hb.Blob.from_file_path(str(path))
        self.hb_font = hb.Font(hb.Face(blob))

    def shape(self, text):
        buf = hb.Buffer()
        buf.add_str(text)
        buf.guess_segment_properties()
        hb.shape(self.hb_font, buf, {"kern": True, "liga": True})
        return buf.glyph_infos, buf.glyph_positions

    def width(self, text, size):
        _, pos = self.shape(text)
        return sum(p.x_advance for p in pos) * size / self.upem

    def uses(self, text, size, x, y, anchor, glyph_defs):
        """<use> elements for the glyphs of text; each glyph outline is defined once in glyph_defs."""
        infos, pos = self.shape(text)
        scale = size / self.upem
        if anchor != "start":
            w = self.width(text, size)
            x -= w / 2 if anchor == "middle" else w
        out, cursor = [], 0
        for info, p in zip(infos, pos):
            name = self.order[info.codepoint]
            gid = f"{self.key}-{info.codepoint}"
            if gid not in glyph_defs:
                pen = SVGPathPen(self.glyphs, ntos=lambda v: "%d" % round(v))
                self.glyphs[name].draw(TransformPen(pen, (1, 0, 0, -1, 0, 0)))
                glyph_defs[gid] = pen.getCommands()
            if glyph_defs[gid]:
                gx, gy = cursor + p.x_offset, -p.y_offset
                out.append(f'<use href="#{gid}" x="{gx}"' + (f' y="{gy}"' if gy else "") + "/>")
            cursor += p.x_advance
        return f'<g transform="translate({x:.1f} {y:.1f}) scale({scale:.5f})">' + "".join(out) + "</g>"


def load_fonts():
    CACHE.mkdir(parents=True, exist_ok=True)
    fonts = {}
    for key, url in FONTS.items():
        target = CACHE / url.rsplit("/", 1)[1]
        if not target.exists():
            urllib.request.urlretrieve(url, target)
        fonts[key] = Font(target)
        fonts[key].key = key[:2]
    return fonts


# ---------------------------------------------------------------- drawing helpers

GLYPHS = {}


def txt(f, s, size, x, y, fill, anchor="start"):
    return f'<g fill="{fill}">{f.uses(s, size, x, y, anchor, GLYPHS)}</g>'


def card(x, y, w, h, p, rx=16, cls=None, stroke=None):
    c = f' class="{cls}"' if cls else ""
    return (
        f'<rect x="{x}" y="{y + 6}" width="{w}" height="{h}" rx="{rx}" fill="{p["shadow"]}" '
        f'opacity="{p["shadow_op"]}" filter="url(#soft)"/>'
        f'<rect{c} x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{p["card"]}" '
        f'stroke="{stroke or p["card_stroke"]}" stroke-width="1.25"/>'
    )


def icon_tile(x, y, p, inner, size=40):
    """A rounded square in the soft accent colour with a line icon inside."""
    return (
        f'<rect x="{x}" y="{y}" width="{size}" height="{size}" rx="11" fill="{p["soft"]}" stroke="{p["soft_stroke"]}"/>'
        f'<g transform="translate({x + size / 2 - 12} {y + size / 2 - 12})" fill="none" stroke="{p["accent"]}" '
        f'stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">{inner}</g>'
    )


ICON_APP = '<rect x="2" y="4" width="20" height="16" rx="3"/><path d="M2 8.5h20"/><path d="M8 12.5l-2.5 2.5 2.5 2.5M16 12.5l2.5 2.5-2.5 2.5"/>'
ICON_XML = '<path d="M14 2.5H7a2 2 0 0 0-2 2v15a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7.5z"/><path d="M14 2.5v5h5"/><path d="M10 12l-2 2.5 2 2.5M14 12l2 2.5-2 2.5"/>'
ICON_CALC = '<path d="M17 5H7l6 7-6 7h10"/>'
ICON_CHECK = '<path d="M12 2.5l8 3v6c0 5-3.4 8.4-8 10-4.6-1.6-8-5-8-10v-6z"/><path class="tick" pathLength="1" d="M8.5 12.2l2.4 2.4 4.6-4.8"/>'
ICON_RENDER = '<path d="M14 2.5H7a2 2 0 0 0-2 2v15a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7.5z"/><path d="M14 2.5v5h5M8.5 13h7M8.5 16.5h4.5"/>'


def brand_icon(x, y, s, p, uid):
    """The faktur4j logo icon (64 x 64 artwork) at (x, y), scaled by s."""
    return (
        f'<g transform="translate({x} {y}) scale({s})">'
        f'<mask id="gap{uid}"><rect width="64" height="64" fill="#fff"/><rect x="3" y="11" width="44" height="52" rx="8" fill="#000"/></mask>'
        f'<rect x="20" y="4" width="38" height="46" rx="5" fill="{p["sheet"]}" mask="url(#gap{uid})"/>'
        f'<rect x="6" y="14" width="38" height="46" rx="5" fill="{p["page"]}"/>'
        f'<path d="M19 30l-6 7 6 7M31 30l6 7-6 7M27 28l-4 18" fill="none" stroke="{p["brackets"]}" stroke-width="4" '
        f'stroke-linecap="round" stroke-linejoin="round"/></g>'
    )


# ---------------------------------------------------------------- animation

def pct(seconds):
    return f"{seconds / CYCLE * 100:.2f}%"


EASE = "cubic-bezier(.55,0,.25,1)"


def comet(name, d, start, dur, color, head, layers=((26, 7, 0.22, True), (18, 3, 0.55, False), (5, 3.2, 1.0, False))):
    """A glowing streak that travels along d once per loop, from start to start + dur seconds.

    The path uses pathLength=100. Each layer is a single dash (length L) whose front moves
    from 0 to 100 + L; outside its window the dash sits beyond either end of the path (with
    room for the round caps), so
    it is invisible (also when animations are switched off).
    """
    svg, css = [], []
    for i, (length, width, opacity, blur) in enumerate(layers):
        cls = f"{name}-{i}"
        stroke = head if i == len(layers) - 1 else color
        f = ' filter="url(#glow)"' if blur else ""
        svg.append(
            f'<path class="{cls}" d="{d}" pathLength="100" fill="none" stroke="{stroke}" stroke-width="{width}" '
            f'stroke-linecap="round" opacity="{opacity}" stroke-dasharray="{length} 300" stroke-dashoffset="{length + 6}"{f}/>'
        )
        css.append(
            f"@keyframes {cls}{{0%,{pct(start)}{{stroke-dashoffset:{length + 6};animation-timing-function:{EASE}}}"
            f"{pct(start + dur)},100%{{stroke-dashoffset:-106}}}}"
            f".{cls}{{animation:{cls} {CYCLE}s infinite}}"
        )
    return "".join(svg), "".join(css)


def fade(cls, on, off, rise=0.35, still=1.0):
    """Opacity 0 outside [on, off] seconds, 1 inside; `still` is the opacity without animation."""
    return (
        f"@keyframes {cls}{{0%,{pct(on)}{{opacity:0}}{pct(on + rise)},{pct(off - rise)}{{opacity:1}}"
        f"{pct(off)},100%{{opacity:0}}}}"
        f".{cls}{{opacity:{still};animation:{cls} {CYCLE}s infinite}}"
    )


# ---------------------------------------------------------------- the diagram

def build(theme, fonts):
    p = PALETTES[theme]
    GLYPHS.clear()
    R, M, B, MONO = fonts["regular"], fonts["medium"], fonts["bold"], fonts["mono"]
    svg, css = [], []

    # Geometry
    app = (28, 146, 204, 128)
    core = (372, 70, 266, 252)
    xml = (744, 56, 180, 128)
    pdf = (744, 236, 180, 128)
    cy = app[1] + app[3] / 2  # 210, the horizontal axis
    ax = app[0] + app[2]
    cx0, cx1 = core[0], core[0] + core[2]
    xml_y = xml[1] + xml[3] / 2
    pdf_y = pdf[1] + pdf[3] / 2
    ox = xml[0]

    in_path = f"M{ax} {cy}H{cx0}"
    in_back = f"M{cx0} {cy}H{ax}"
    k = 52
    to_xml = f"M{cx1} {cy - 14}C{cx1 + k} {cy - 14} {ox - k} {xml_y} {ox} {xml_y}"
    to_pdf = f"M{cx1} {cy + 14}C{cx1 + k} {cy + 14} {ox - k} {pdf_y} {ox} {pdf_y}"
    from_xml = f"M{ox} {xml_y}C{ox - k} {xml_y} {cx1 + k} {cy - 14} {cx1} {cy - 14}"
    from_pdf = f"M{ox} {pdf_y}C{ox - k} {pdf_y} {cx1 + k} {cy + 14} {cx1} {cy + 14}"

    # Background panel
    svg.append(
        f'<rect x="0.5" y="0.5" width="{W - 1}" height="{H - 1}" rx="22" fill="url(#bg)" stroke="{p["panel_stroke"]}"/>'
        f'<rect x="0.5" y="0.5" width="{W - 1}" height="{H - 1}" rx="22" fill="url(#dots)"/>'
        f'<ellipse cx="{cx0 + core[2] / 2}" cy="{cy}" rx="330" ry="190" fill="url(#halo)"/>'
    )

    # Connectors (static rails)
    for d in (in_path, to_xml, to_pdf):
        svg.append(f'<path d="{d}" fill="none" stroke="{p["line"]}" stroke-width="1.5" stroke-dasharray="2 5" stroke-linecap="round"/>')
    for (x, y) in ((ax, cy), (cx0, cy), (cx1, cy - 14), (cx1, cy + 14), (ox, xml_y), (ox, pdf_y)):
        svg.append(f'<circle cx="{x}" cy="{y}" r="3.5" fill="{p["card"]}" stroke="{p["line"]}" stroke-width="1.5"/>')

    # Chip on the input rail
    chip_text = "Java model · JSON"
    cw = MONO.width(chip_text, 10.5) + 20
    chip_x = (ax + cx0) / 2 - cw / 2
    svg.append(
        f'<rect x="{chip_x:.1f}" y="{cy - 40}" width="{cw:.1f}" height="24" rx="12" fill="{p["chip"]}" stroke="{p["card_stroke"]}"/>'
        + txt(MONO, chip_text, 10.5, (ax + cx0) / 2, cy - 24.5, p["muted"], "middle")
    )

    # Your application
    x, y, w, h = app
    svg.append(card(x, y, w, h, p))
    svg.append(icon_tile(x + 18, y + 18, p, ICON_APP))
    svg.append(txt(B, "Your application", 17, x + 18, y + 84, p["text"]))
    svg.append(txt(R, "Java, or any other language", 12.5, x + 18, y + 103, p["muted"]))
    svg.append(txt(R, "via CLI, REST or Docker", 12.5, x + 18, y + 119, p["muted"]))

    # faktur4j core: glow, gradient border, header, three stages
    x, y, w, h = core
    svg.append(
        f'<rect class="core-glow" x="{x - 6}" y="{y - 6}" width="{w + 12}" height="{h + 12}" rx="24" '
        f'fill="none" stroke="{p["accent2"]}" stroke-width="10" opacity="0" filter="url(#glow)"/>'
    )
    css.append(
        f"@keyframes core-glow{{0%,{pct(1.0)}{{opacity:0}}{pct(1.35)}{{opacity:{p['glow_op']}}}{pct(3.5)}{{opacity:{p['glow_op'] * 0.6}}}"
        f"{pct(4.2)},100%{{opacity:0}}}}.core-glow{{animation:core-glow {CYCLE}s infinite}}"
    )
    svg.append(card(x, y, w, h, p, rx=20, stroke="url(#edge)"))
    svg.append(brand_icon(x + 20, y + 18, 0.56, p, theme))
    name_x = x + 64
    svg.append(txt(B, "faktur", 22, name_x, y + 44, p["text"]))
    svg.append(txt(B, "4j", 22, name_x + B.width("faktur", 22), y + 44, p["accent"]))
    svg.append(txt(MONO, "JAVA 8+", 9.5, x + w - 20, y + 42, p["muted"], "end"))

    stages = [
        ("calc", ICON_CALC, "Calculate", "totals and VAT breakdown"),
        ("check", ICON_CHECK, "Check", "EN16931 and XRechnung rules"),
        ("render", ICON_RENDER, "Render", "readable PDF/A-3, de · en"),
    ]
    row_h, gap = 46, 10
    for i, (key, icon, title, sub) in enumerate(stages):
        rx_, ry = x + 16, y + 74 + i * (row_h + gap)
        rw = w - 32
        on = 1.2 + i * 0.55
        svg.append(f'<rect x="{rx_}" y="{ry}" width="{rw}" height="{row_h}" rx="12" fill="{p["soft"]}" opacity="0.55"/>')
        # lit state: accent border + filled icon tile
        svg.append(
            f'<g class="lit-{key}"><rect x="{rx_}" y="{ry}" width="{rw}" height="{row_h}" rx="12" fill="{p["soft"]}" '
            f'stroke="{p["soft_stroke"]}"/>'
            f'<rect x="{rx_ + 1}" y="{ry + 12}" width="3" height="{row_h - 24}" rx="1.5" fill="{p["accent2"]}"/></g>'
        )
        css.append(fade(f"lit-{key}", on, 5.6))
        tile_x, tile_y = rx_ + 10, ry + 7
        svg.append(f'<rect x="{tile_x}" y="{tile_y}" width="32" height="32" rx="9" fill="{p["card"]}" stroke="{p["soft_stroke"]}"/>')
        svg.append(f'<rect class="lit-{key}" x="{tile_x}" y="{tile_y}" width="32" height="32" rx="9" fill="{p["accent"]}"/>')
        svg.append(
            f'<g transform="translate({tile_x + 4} {tile_y + 4}) scale(1)" fill="none" stroke="{p["accent"]}" stroke-width="1.8" '
            f'stroke-linecap="round" stroke-linejoin="round">{icon}</g>'
        )
        svg.append(
            f'<g class="lit-{key}" transform="translate({tile_x + 4} {tile_y + 4})" fill="none" stroke="{p["on_accent"]}" '
            f'stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">{icon}</g>'
        )
        svg.append(txt(M, title, 14.5, tile_x + 44, ry + 21, p["text"]))
        svg.append(txt(R, sub, 11.5, tile_x + 44, ry + 37, p["muted"]))
    # the tick in the shield draws itself when "Check" lights up
    css.append(
        f"@keyframes tick{{0%,{pct(1.75)}{{stroke-dashoffset:1}}{pct(2.2)},100%{{stroke-dashoffset:0}}}}"
        f".tick{{stroke-dasharray:1;stroke-dashoffset:0;animation:tick {CYCLE}s infinite}}"
    )

    # Outputs
    outputs = [
        ("xml", xml, ICON_XML, "XML", "XRechnung · CII · UBL", "plain e-invoice", 3.75),
        ("pdf", pdf, None, "Hybrid PDF", "ZUGFeRD · Factur-X", "PDF/A-3 with XML inside", 3.9),
    ]
    for key, (x, y, w, h), icon, title, sub, note, on in outputs:
        svg.append(
            f'<rect class="hit-{key}" x="{x - 5}" y="{y - 5}" width="{w + 10}" height="{h + 10}" rx="21" fill="none" '
            f'stroke="{p["accent2"]}" stroke-width="8" filter="url(#glow)"/>'
        )
        css.append(fade(f"hit-{key}", on, on + 1.6, rise=0.25, still=0).replace("opacity:1", f"opacity:{p['glow_op']}"))
        svg.append(card(x, y, w, h, p))
        if icon:
            svg.append(icon_tile(x + 16, y + 16, p, icon))
        else:
            svg.append(f'<rect x="{x + 16}" y="{y + 16}" width="40" height="40" rx="11" fill="{p["soft"]}" stroke="{p["soft_stroke"]}"/>')
            svg.append(brand_icon(x + 22, y + 21, 0.44, p, theme + "pdf"))
        svg.append(txt(B, title, 16, x + 16, y + 78, p["text"]))
        svg.append(txt(R, sub, 12.5, x + 16, y + 96, p["muted"]))
        svg.append(txt(MONO, note.upper(), 8.5, x + 16, y + 114, p["accent"]))
        # a check badge pops in when the file arrives
        bx, by = x + w - 14, y + 14
        svg.append(
            f'<g class="ok-{key}"><circle cx="{bx}" cy="{by}" r="11" fill="{p["accent"]}" stroke="{p["card"]}" stroke-width="3"/>'
            f'<path d="M{bx - 4.5} {by + 0.2}l3 3 6-6.2" fill="none" stroke="{p["on_accent"]}" stroke-width="2" '
            f'stroke-linecap="round" stroke-linejoin="round"/></g>'
        )
        css.append(fade(f"ok-{key}", on + 0.05, 5.6, rise=0.2, still=0))

    # Comets: write (left to right), then read (right to left)
    for name, d, start, dur, kind in (
        ("w-in", in_path, 0.15, 1.0, "write"),
        ("w-xml", to_xml, 2.6, 1.15, "write"),
        ("w-pdf", to_pdf, 2.75, 1.15, "write"),
        ("r-xml", from_xml, 5.9, 0.95, "read"),
        ("r-pdf", from_pdf, 5.95, 0.95, "read"),
        ("r-out", in_back, 6.75, 0.95, "read"),
    ):
        s, c = comet(name, d, start, dur, p[kind], p[kind + "_head"])
        svg.append(s)
        css.append(c)

    # Caption: changes between writing and reading; a still caption without animation
    cap_y = H - 30
    w_txt, r_txt, s_txt = "Write: model in, checked XML or hybrid PDF out", "Read: XML or hybrid PDF in, model out", "Writes and reads CII and UBL, as XML or inside a PDF"

    def caption(cls, color, label):
        tw = R.width(label, 13)
        x0 = W / 2 - (tw + 18) / 2
        return (
            f'<g class="{cls}"><circle cx="{x0 + 4}" cy="{cap_y - 4.5}" r="4" fill="{color}"/>'
            + txt(R, label, 13, x0 + 18, cap_y, p["muted"]) + "</g>"
        )

    svg.append(caption("cap-w", p["write"], w_txt))
    svg.append(caption("cap-r", p["read"], r_txt))
    svg.append(caption("cap-s", p["accent"], s_txt))
    css.append(fade("cap-w", 0.0, 5.5, rise=0.3, still=0))
    css.append(fade("cap-r", 5.8, 7.95, rise=0.3, still=0))
    css.append(f"@keyframes cap-s{{0%,100%{{opacity:0}}}}.cap-s{{animation:cap-s {CYCLE}s infinite}}")

    # Without motion: no animation; lit rows, no comets, still caption
    css.append("@media (prefers-reduced-motion:reduce){*{animation:none!important}}")

    defs = (
        f'<linearGradient id="bg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{p["bg1"]}"/>'
        f'<stop offset="1" stop-color="{p["bg2"]}"/></linearGradient>'
        f'<radialGradient id="halo"><stop offset="0" stop-color="{p["halo"]}" stop-opacity="{p["halo_op"]}"/>'
        f'<stop offset="1" stop-color="{p["halo"]}" stop-opacity="0"/></radialGradient>'
        f'<linearGradient id="edge" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="{p["accent2"]}"/>'
        f'<stop offset="0.5" stop-color="{p["card_stroke"]}"/><stop offset="1" stop-color="{p["accent"]}"/></linearGradient>'
        f'<pattern id="dots" width="22" height="22" patternUnits="userSpaceOnUse">'
        f'<circle cx="11" cy="11" r="1" fill="{p["dots"]}"/></pattern>'
        '<filter id="glow" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="4"/></filter>'
        '<filter id="soft" x="-20%" y="-20%" width="140%" height="160%"><feGaussianBlur stdDeviation="9"/></filter>'
    )
    glyphs = "".join(f'<path id="{k}" d="{d}"/>' for k, d in sorted(GLYPHS.items()) if d)
    title = "How faktur4j works"
    desc = ("Your application passes an invoice as a Java model or as JSON to faktur4j, which calculates the totals, "
            "checks the EN16931 and XRechnung rules and renders the invoice. Out come XML invoices (XRechnung, CII, UBL) "
            "and hybrid PDFs (ZUGFeRD, Factur-X). faktur4j reads both back into the model as well.")
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}" role="img" '
        f'aria-labelledby="t d"><title id="t">{title}</title><desc id="d">{desc}</desc>'
        f'<style>{"".join(css)}</style><defs>{defs}{glyphs}</defs>{"".join(svg)}</svg>\n'
    )


def main():
    fonts = load_fonts()
    OUT.mkdir(parents=True, exist_ok=True)
    for theme, name in (("light", "how-it-works.svg"), ("dark", "how-it-works-dark.svg")):
        (OUT / name).write_text(build(theme, fonts), encoding="utf-8")
        print("wrote", (OUT / name).relative_to(ROOT))


if __name__ == "__main__":
    main()
