"""Compose scalable preview lettering over independent artwork."""

import base64
import html
import os
import re
from dataclasses import dataclass
from functools import lru_cache
from io import BytesIO
from pathlib import Path

from PIL import ImageFont

MEASURE_SIZE = 256
FACES = {
    "arial.ttf": ("Arial, sans-serif", 400),
    "arialbd.ttf": ("Arial, sans-serif", 700),
    "ariblk.ttf": ("'Arial Black', Arial, sans-serif", 900),
}
COMPARE_SCALE_CSS = ".native-view { display: block; } #zoom:checked ~ main .native-view { zoom: 2; }"
COMPARE_SCALE_INPUT = '<input id="zoom" type="checkbox"> <label for="zoom">View both sides at 2x</label>'


@dataclass(frozen=True)
class VariableFont:
    path: Path
    weight: int
    width: int | None = None


def preview_faces(directory=None, heading=None):
    if directory is None:
        return {
            "heading": heading or "ariblk.ttf", "bold": "arialbd.ttf",
            "heavy": "ariblk.ttf", "label": "arialbd.ttf",
            "position": "arial.ttf", "tile": "arial.ttf",
        }
    directory = Path(directory).resolve()
    bold = VariableFont(directory / "nunitosans" / "NunitoSans[YTLC,opsz,wdth,wght].ttf", 900, 90)
    return {
        "heading": heading or directory / "goldman" / "Goldman-Regular.ttf",
        "bold": bold, "heavy": bold,
        "label": directory / "rajdhani" / "Rajdhani-Bold.ttf",
        "position": VariableFont(directory / "rubik" / "Rubik[wght].ttf", 400),
        "tile": VariableFont(directory / "exo2" / "Exo2[wght].ttf", 500),
    }


@lru_cache(maxsize=16)
def measure_font(face):
    path = face.path if isinstance(face, VariableFont) else Path(face)
    if not path.is_absolute():
        path = Path(os.environ["WINDIR"]) / "Fonts" / path
    font = ImageFont.truetype(path, MEASURE_SIZE)
    if isinstance(face, VariableFont):
        axes = {b"Weight": face.weight}
        if face.width is not None:
            axes[b"Width"] = face.width
        font.set_variation_by_axes([
            axes.get(axis["name"], axis["default"]) for axis in font.get_variation_axes()
        ])
    return font


def image_element(image, x=0, y=0, *, logical_size=None):
    output = BytesIO()
    image.save(output, format="PNG")
    data = base64.b64encode(output.getvalue()).decode("ascii")
    width, height = logical_size or image.size
    rendering = "auto" if logical_size else "pixelated"
    return (f'<image x="{x}" y="{y}" width="{width}" height="{height}" '
            f'image-rendering="{rendering}" href="data:image/png;base64,{data}"/>')


def inline_preview(path, font_rules):
    svg = path.read_text(encoding="utf-8")
    before, found, after = svg.partition("<style>")
    if not found:
        return svg
    styles, _, rest = after.partition("</style>")
    font_rules.update(dict.fromkeys(re.findall(r"@font-face\{[^}]+\}", styles)))
    return before + rest


def ellipsize(font, text, width):
    if font.getlength(text) <= width:
        return text
    suffix = "\u2026"
    if font.getlength(suffix) > width:
        return ""
    for length in range(len(text) - 1, 0, -1):
        candidate = text[:length].rstrip() + suffix
        if font.getlength(candidate) <= width:
            return candidate
    return suffix


class Scene:
    def __init__(self, faces=None):
        self.faces = faces if faces is not None else preview_faces()
        self.elements = []
        self.embedded_fonts = {}

    def image(self, image, x, y, *, logical_size=None):
        self.elements.append(image_element(image, x, y, logical_size=logical_size))

    def text(self, text, bounds, *, color="#ffffff", face="bold", align="left",
             shadow=None, shadow_offset=(1, 1), hotkey=None, emphasis=None, fixed_cap_height=False, tracking=0,
             outline=None):
        x, y, w, h = bounds
        face = self.faces.get(face, face)
        font = measure_font(face)
        name, weight = self.font_style(face)
        settings = ""
        if isinstance(face, VariableFont):
            width = f",'wdth' {face.width}" if face.width is not None else ""
            settings = f"font-optical-sizing:none;font-variation-settings:'wght' {face.weight}{width};"
        full_text = text
        if fixed_cap_height:
            _, cap_top, _, _ = font.getbbox("H", anchor="ls")
            scale = h / -cap_top
            ty = y + h
            text = ellipsize(font, text, w / scale)
        else:
            left, top, right, bottom = font.getbbox(text, anchor="ls")
            scale = min((w - tracking * len(text)) / (right - left), h / (bottom - top))
            ty = y + (h - (bottom - top) * scale) / 2 - top * scale
        if align == "center":
            tx, anchor = x + w / 2, "middle"
        elif align == "right":
            tx, anchor = x + w, "end"
        else:
            tx, anchor = x, "start"

        def line(content, fill, dx=0, dy=0, hidden=False):
            css = settings + ("user-select:none;pointer-events:none;" if hidden else "")
            style = f' style="{html.escape(css)}"' if css else ""
            spacing = f' letter-spacing="{tracking}"' if tracking else ""
            stroke = ""
            if outline and not hidden:
                ink, width = outline
                stroke = f' stroke="{ink}" stroke-width="{width}" stroke-linejoin="round" paint-order="stroke"'
            accessibility = ' aria-hidden="true"' if hidden else ""
            if not hidden and text != full_text:
                accessibility = f' aria-label="{html.escape(full_text)}"'
            return (f'<text x="{tx + dx:.3f}" y="{ty + dy:.3f}" text-anchor="{anchor}" '
                    f'font-family="{html.escape(name)}" font-weight="{weight}" '
                    f'font-size="{scale * MEASURE_SIZE:.3f}" fill="{fill}"{spacing}{stroke}{style}{accessibility}>'
                    f'{content}</text>')

        if shadow:
            self.elements.append(line(html.escape(text), shadow, *shadow_offset, hidden=True))
        content = html.escape(text)
        if hotkey is not None:
            index, tint = hotkey
            emphasis = (index, index + 1, tint)
        if emphasis is not None:
            start, end, tint = emphasis
            content = (f'{html.escape(text[:start])}<tspan fill="{tint}">'
                       f'{html.escape(text[start:end])}</tspan>{html.escape(text[end:])}')
        self.elements.append(line(content, color))

    def font_style(self, face):
        if face in FACES:
            return FACES[face]
        path = face.path if isinstance(face, VariableFont) else Path(face)
        if path not in self.embedded_fonts:
            # The comparison inlines multiple scenes; aliases must agree across their stylesheets.
            stem = "".join(c for c in path.stem if c.isascii() and c.isalnum())
            self.embedded_fonts[path] = f"Preview{stem}"
        return f"{self.embedded_fonts[path]}, Arial, sans-serif", 400

    def snapshot(self):
        clone = Scene(self.faces)
        clone.extend(self)
        return clone

    def extend(self, scene):
        self.elements.extend(scene.elements)
        self.embedded_fonts.update(scene.embedded_fonts)

    def save(self, path, background, bounds, title):
        x, y, right, bottom = bounds
        w, h = right - x, bottom - y
        fonts, notices = [], []
        for font, name in self.embedded_fonts.items():
            data = base64.b64encode(font.read_bytes()).decode("ascii")
            fonts.append(f'@font-face{{font-family:{name};src:url(data:font/ttf;base64,{data})}}')
            license_file = font.with_name("OFL.txt")
            if license_file.is_file():
                notices.append(f"{font.name}\n{license_file.read_text(encoding='utf-8-sig')}")
        style = f'<style>{"".join(fonts)}</style>\n' if fonts else ""
        license_text = html.escape("\n".join(notices))
        metadata = f'<metadata>{license_text}</metadata>\n' if license_text else ""
        path.write_text(
            f'<svg xmlns="http://www.w3.org/2000/svg" class="native-view" width="{w}" height="{h}" '
            f'viewBox="{x} {y} {w} {h}" text-rendering="geometricPrecision" '
            f'aria-label="{html.escape(title)}">\n{metadata}{style}{image_element(background)}\n'
            f'{"".join(self.elements)}\n</svg>\n', encoding="utf-8")
