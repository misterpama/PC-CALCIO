"""Independent spot illustrations for the Decisioni visual proof."""

import math
import random

from preview_manager_hub import BLACK, rect


def ticket(draw, scene, x, y):
    center = (x + 33, y + 22)
    angle = math.radians(-27)

    def paper(points, color, outline=None, shadow=0):
        cx, cy = center
        draw.polygon([(cx + u * math.cos(angle) - v * math.sin(angle) + shadow,
                       cy + u * math.sin(angle) + v * math.cos(angle) + shadow) for u, v in points],
                     fill=color, outline=outline)

    sheet = ((-24, -16), (22, -16), (22, 16), (-24, 16))
    paper(sheet, "#6e91b1", shadow=3)
    paper(sheet, "#f5f2e7", "#6a7076")
    paper(((-22, -13), (20, -13), (20, -4), (-22, -4)), "#d6dde4")
    paper(((-21, -2), (-4, -2), (-4, 12), (-21, 12)), "#88a340")
    paper(((-20, 1), (-5, 1), (-5, 4), (-20, 4)), "#eecc29")
    paper(((-18, 8), (-7, 8), (-7, 10), (-18, 10)), "#d85037")
    for v in (0, 3, 10, 12):
        paper(((0, v), (19, v), (19, v + 1), (0, v + 1)), "#9ea7b0")
    cx, cy = center
    scene.elements.append(f'<g transform="rotate(-27 {cx} {cy})">')
    scene.text("CALCIO", (cx - 21, cy - 13, 40, 8), face="heading", color="#163552", align="center")
    scene.text("INGRESSO", (cx, cy + 4, 20, 4), face="label", color=BLACK, align="center")
    scene.elements.append("</g>")


def cash_stacks(scene, x, y, increase):
    def bundle(left, top, count):
        for i in reversed(range(1, count)):
            u, v = left + 0.19 * i, top + 1.15 * i
            paper = "#ebecd2" if i % 2 else "#d7deb6"
            scene.elements.append(f"""
<rect transform="matrix(.87 -.36 .56 .52 {u:.2f} {v:.2f})" width="22" height="11"
      rx=".55" fill="{paper}" stroke="#657744" stroke-width=".58"/>""")
        scene.elements.append(f"""
<g transform="matrix(.87 -.36 .56 .52 {left} {top})">
  <rect width="22" height="11" rx=".65" fill="#e1e6ba" stroke="#647844" stroke-width=".65"/>
  <rect x="1.15" y="1.1" width="19.7" height="8.8" rx=".65" fill="none" stroke="#7d9056" stroke-width=".5"/>
  <path d="M1.5 3.8Q4.2 3.8 4.2 1.4M1.5 7.3Q4.2 7.3 4.2 9.6M17.9 1.4Q17.9 3.8 20.5 3.8
           M17.9 9.6Q17.9 7.3 20.5 7.3" fill="none" stroke="#899956" stroke-width=".55"/>
  <ellipse cx="9.5" cy="5.5" rx="3.3" ry="3.1" fill="#c6d291" stroke="#6e8249" stroke-width=".5"/>
  <path d="M8 7.4h3.1v-.8l-1-.5c.8-.9.4-2.6-.7-2.6s-1.6 1.7-.8 2.6l-.6.5z" fill="#748951"/>
  <path d="M15.2 4.2h3.3m-3.3 1.2h3.9m-3.9 1.2h2.7M3.3 5.2h1.8m-1.8 1.2h1.3"
        fill="none" stroke="#6c8051" stroke-width=".55" stroke-linecap="round"/>
</g>""")
        if count > 3:
            depth = 1.15 * (count - 1)
            scene.elements.append(f"""
<path d="M{left + 17.7} {top + .95}l2.27 -.94 1.03 {depth:.2f} -2.27 .94z"
      fill="#d9c696" stroke="#9e8d61" stroke-width=".35"/>
<path transform="matrix(.87 -.36 .56 .52 {left} {top})" d="M13.25 0h2.6v11h-2.6z"
      fill="#f3e7c2" stroke="#a49364" stroke-width=".35"/>""")

    scene.elements.append(f'<g class="credit-notes" transform="translate({x} {y})">')
    bundle(1.7, 21 if increase else 15, 3 if increase else 7)
    bundle(37.4, 15 if increase else 21, 7 if increase else 3)
    scene.elements.append('<path d="M27 18h3v-3l6 5-6 5v-3h-3z" fill="#467bc5"/></g>')


def perimeter_board(draw, scene, x, y):
    rng = random.Random(349)
    palette = ("#4e4b54", "#2b3440", "#a9a99e", "#d34b37", "#2f52b5", "#bbad5c")
    rect(draw, (x, y, 94, 41), "#656962")
    for px in range(x, x + 94, 3):
        for py in range(y, y + 8, 2):
            rect(draw, (px, py, min(3, x + 94 - px), 2), rng.choice(palette))
    rect(draw, (x, y + 33, 94, 8), "#98b338")
    rect(draw, (x, y + 7, 82, 29), "#fffcf0", "#4b5047")
    rect(draw, (x + 82, y + 7, 12, 29), "#f6f7e9", "#777b6e")
    rect(draw, (x + 86, y + 13, 5, 6), "#4d483e")
    draw.ellipse((x + 88, y + 22, x + 93, y + 31), fill="#cf5c46")
    scene.text("DINAMIC", (x + 4, y + 10, 73, 10), face="wordmark", color="#253adc", align="center")
    scene.text("MULTIMEDIA", (x + 2, y + 22, 77, 10), face="label", color="#d5aa24", align="center",
               emphasis=(4, 9, "#47a050"))
