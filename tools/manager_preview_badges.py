"""Original vector badges based on the clubs' football identities."""

import html
from dataclasses import dataclass


OUTLINES = {
    "patch": "M22 6h20l15 13v25L42 57H22L7 44V19Z",
    "ticket": "M15 7h34l8 9v8a8 8 0 0 0 0 16v8l-8 9H15l-8-9v-8a8 8 0 0 0 0-16v-8Z",
    "arch": "M7 28a25 22 0 0 1 50 0v19l-9 10H16L7 47Z",
    "soft": "M18 7h28q11 0 11 11v28q0 11-11 11H18Q7 57 7 46V18Q7 7 18 7Z",
    "pennant": "M15 7h34l8 9v25L32 57 7 41V16Z",
    "wide": "M16 10h32l10 12v20L48 54H16L6 42V22Z",
}


@dataclass(frozen=True)
class Badge:
    outline: str
    field: str
    rim: str
    motif: str
    art: str


BADGES = {
    "Milan": Badge("patch", "#b62435", "#ef8190", "Rossonero stripes and red devil", """
        <path fill="#22222b" d="M12 19l7-6v37l-7-6ZM27 8h10v47H27Zm18 5 7 6v25l-7 6Z"/>
        <path fill="#fff0d6" d="M16 19q5 3 10 5h12q6-2 10-5l-3 13H19Z"/>
        <path fill="#e44b49" stroke="#43212a" stroke-width="2" d="M19 30q4-6 13-6t13 6l-2 9-5 3-2 7h-8l-2-7-5-3Z"/>
        <path fill="#fff0d6" d="m22 32 8 3-5 2Zm20 0-3 5-5-2ZM27 41h10l-3 4h-4Z"/>
    """),
    "Juventus": Badge("ticket", "#efeee6", "#fdfaf0", "Bianconero stripes and zebra", """
        <path fill="#272832" d="M16 9h6v46h-6Zm12 0h8v46h-8Zm14 0h6v46h-6Z"/>
        <path fill="#fff5e3" stroke="#272832" stroke-width="2" d="M17 49q0-12 8-20l-5-10q-1-4 3-4l8 7 2-9q4-3 5 2l1 9 4 5 1 5 8 7q2 5-5 7l-7-1-6-4-3 6Z"/>
        <path fill="#282833" d="m22 34 8 8-10-4Zm4-6 9 7-11-3Zm6-4 8 7-10-3Zm-13 19 5 5-5-1Zm19-9 4 3-3 2-3-3Z"/>
        <path fill="#44424c" d="M44 38q3 0 7 4 1 3-4 5l-6-1q-2-2 3-8Z"/>
        <circle cx="47" cy="42" r="1" fill="#f3dcc3"/>
    """),
    "Sampdoria": Badge("wide", "#245caf", "#8cc9f1", "Blucerchiato bands and sailor", """
        <path fill="#fff4dd" d="M8 24h48v16H8Z"/>
        <path fill="#cf3947" d="M8 27h48v5H8Z"/>
        <path fill="#26252d" d="M8 32h48v5H8Z"/>
        <path fill="#f6c68b" stroke="#172c48" stroke-width="2" d="M21 27h22l1 13-6 8H26l-6-8Z"/>
        <path fill="#30303a" d="M21 37q4 2 7-2 4-3 8 0 3 4 7 2l-1 6-5 5H27l-5-5Z"/>
        <path fill="#fff1d7" stroke="#172c48" stroke-width="2" d="M17 27l4-8q6-5 11-2 5-3 11 2l4 8-5 3H22Z"/>
        <path fill="#274464" d="M21 25h22l-2 4H23Zm4 7h3v3h-3Zm11 0h3v3h-3Z"/>
        <path fill="#ffe1aa" d="M28 39h8l-2 3h-4Z"/>
    """),
    "Lazio": Badge("arch", "#9ed5ef", "#ebfaff", "Sky blue and white eagle", """
        <path fill="#77badf" d="M10 40q12-7 27 0t17 0v6l-7 9H17l-7-9Z"/>
        <path fill="#fff6e6" stroke="#2d6185" stroke-width="2" d="M15 48q8-11 8-20 0-9 9-12 8-2 13 6l-1 7-5 3-2 9-9 8Z"/>
        <path fill="#e4ab52" stroke="#2d6185" stroke-width="1.5" d="M40 23q13 1 12 8l-4 4-1-5-7-1Z"/>
        <path fill="#2d6185" d="m33 23 6 1-3 4-3-1Z"/>
        <path fill="#b9dbe9" d="M21 45q9-8 9-14l3 5-2 6-5 4Z"/>
    """),
    "Parma": Badge("wide", "#edbc36", "#fff1ad", "Gialloblu bands and Crociati shirt", """
        <path fill="#24477f" d="M10 20h44l2 3v3H8v-3Zm-2 20h48v1l-5 6H13l-5-6Z"/>
        <path fill="#fff4de" stroke="#24415f" stroke-width="2" d="m22 19 6-3q4 5 8 0l6 3 8 9-6 6-4-3v17H24V31l-4 3-6-6Z"/>
        <path fill="#25252d" d="M30 22h4v23h-4Zm-5 8h14v4H25Z"/>
        <path fill="#e2bb4d" d="m17 27 5-5 2 2-5 5Zm30 0-2 2-5-5 2-2Z"/>
    """),
    "Napoli": Badge("patch", "#309fda", "#b3edff", "Azzurro and the Napoli N", """
        <path fill="#1d78bd" d="M9 37q12-6 23 0t23 0v6L41 55H23L9 43Z"/>
        <path fill="#196ca8" d="M23 18h6l12 16V18h6v29h-6L29 32v15h-6Z"/>
        <path fill="#fff6e5" d="M20 16h6l12 16V16h6v29h-6L26 30v15h-6Z"/>
        <path fill="none" stroke="#9de0ef" stroke-width="2" d="M25 51q4-2 8 0t8 0"/>
    """),
    "Roma": Badge("soft", "#922c40", "#f5aa55", "Giallorosso wolf", """
        <path fill="#652537" d="M9 38q12-4 23 0t23 0v8q0 9-9 9H18q-9 0-9-9Z"/>
        <path fill="#a08980" stroke="#f8bd73" stroke-width="2" d="m16 15 11 10 5-2 5 2 11-10-2 19 6 5-8 3-6 8H26l-6-8-8-3 6-5Z"/>
        <path fill="#5c4c51" d="m19 22 7 6-6 2Zm26 0-1 8-6-2Zm-23 9 7 3-4 3Zm20 0-3 6-4-3Z"/>
        <path fill="#f5dec0" d="M24 39h4l4-5 4 5h4l-2 7-4 3h-4l-4-3Z"/>
        <path fill="#473640" d="M28 40h8v3l-4 2-4-2Zm2 6h4v2h-4Z"/>
    """),
    "Torino": Badge("pennant", "#792541", "#eab2af", "Granata bull", """
        <path fill="#55243b" d="M10 34h44v6L32 55 10 40Z"/>
        <path fill="#fff0d9" d="M24 33q-12-1-11-15 5 9 13 7h12q8 2 13-7 1 14-11 15l-2 12H26Z"/>
        <path fill="#d99987" d="m16 33 10 1-3 5Zm32 0-7 6-3-5Z"/>
        <path fill="#ddab98" d="M24 40q0-5 8-5t8 5v4q0 4-8 4t-8-4Z"/>
        <path fill="#673045" d="m23 30 6 3-4 2Zm18 0-2 5-4-2Zm-14 12h3v3h-3Zm7 0h3v3h-3Z"/>
    """),
    "Foggia": Badge("pennant", "#29252d", "#e77774", "Two Rossonero Satanelli", """
        <path fill="#a52939" d="M17 9h8v41l-8-5Zm12 0h7v44l-4 2-3-2Zm11 0h8v36l-8 5Z"/>
        <path fill="#fa6657" stroke="#25232d" stroke-width="2" d="M13 21l6 4 5-5 4 10q5 8-1 14-7 5-13-2-4-4-1-10Z"/>
        <path fill="#f7dfb7" stroke="#25232d" stroke-width="2" d="m34 16 6 5 6-3 4 11q3 9-4 12-7 3-12-3-5-4-1-11Z"/>
        <path fill="#492731" d="m16 31 5 2-3 3Zm10-1v5l-4-1Zm-9 8 9-1-3 4Zm19-11 5 2-4 3Zm11 0-1 5-4-3Zm-10 8 9-1-4 4Z"/>
        <path fill="none" stroke="#f2bc91" stroke-width="2" d="M28 42q6 9 13 5l5-4"/>
    """),
    "Cremonese": Badge("soft", "#9da1aa", "#e2dce0", "Grigiorosso stripes and stitched football", """
        <path fill="#a33147" d="M12 13q3-4 8-4v46q-5 0-8-4Zm15-4h10v46H27Zm17 0q5 0 8 4v38q-3 4-8 4Z"/>
        <circle cx="32" cy="33" r="15" fill="#eed8bb" stroke="#493642" stroke-width="2"/>
        <path fill="#d2a985" d="M20 38q12 4 24-2-3 10-12 10-8 0-12-8Z"/>
        <path fill="none" stroke="#783f48" stroke-width="2" d="M18 31q9-5 15 0t13 2m-19-9 1 9m4-8 1 10m4-8 1 9"/>
    """),
    "Genoa": Badge("patch", "#263d68", "#e6ac88", "Rossoblu griffin", """
        <path fill="#a33b4c" d="M32 8h9l14 12v23L41 55h-9Z"/>
        <path fill="#dc954d" stroke="#523343" stroke-width="2" d="M27 46Q13 39 15 21l8 7-1-8 10 11 2 12Z"/>
        <path fill="#ffd27c" stroke="#523343" stroke-width="2" d="m29 23 1-9 7 6q8-2 12 4l4 6-6 4-2-5-6 2 1 8-6 3 3 7H23l4-16Z"/>
        <path fill="#69404a" d="m37 24 6-1-3 4Z"/>
        <path fill="none" stroke="#ffda91" stroke-width="2" d="m17 29 7 7m-6 0 7 6"/>
    """),
    "Cagliari": Badge("wide", "#254567", "#edacaa", "Rossoblu and the island of Sardinia", """
        <path fill="#b53f51" d="M52 17l4 6v18l-9 11H17l-6-7Z"/>
        <path fill="#f6eadb" stroke="#26364f" stroke-width="2" d="m26 15 3 3 5-3 6-1 3 6-5 4 2 5-2 5 1 7-5 7-4-3-5 4-5-3 1-7 3-4-1-5 3-5-2-5Z"/>
        <path fill="#b63f50" d="M30 27h3v13h-3Zm-4 4h11v3H26Z"/>
        <path fill="none" stroke="#eec4bd" stroke-width="2" d="M41 43q3-2 7-1m-6-5 8-1"/>
    """),
    "Inter": Badge("ticket", "#245eaf", "#88b4ef", "Nerazzurro stripes and Biscione", """
        <path fill="#202838" d="M16 9h7v46h-7Zm12 0h8v46h-8Zm13 0h7v46h-7Z"/>
        <path fill="none" stroke="#1b2e49" stroke-width="8" d="M39 24q-20-4-22 8-2 14 16 15 13 0 14-8 1-7-8-7-7 0-7 6"/>
        <path fill="none" stroke="#efc271" stroke-width="5" d="M39 24q-20-4-22 8-2 14 16 15 13 0 14-8 1-7-8-7-7 0-7 6"/>
        <path fill="#ffdb8d" d="M36 21q4-5 11-3l4 4-3 5H38Z"/>
        <circle cx="45" cy="21" r="1.3" fill="#21273a"/>
        <path fill="none" stroke="#f0a18a" stroke-width="1.5" d="m50 24 4 1 1-1m-1 1 1 1"/>
    """),
    "Reggiana": Badge("arch", "#722a45", "#e5b3b0", "Granata and Reggiana R", """
        <path fill="#a34e66" d="M12 45 52 24l2 5v5L16 50Z"/>
        <path fill="#502338" d="M23 19h13q11 0 11 10 0 6-6 9l8 11h-9l-7-10h-3v10h-7Zm7 6v8h6q4 0 4-4t-4-4Z" fill-rule="evenodd"/>
        <path fill="#ffebd4" d="M20 16h13q11 0 11 10 0 6-6 9l8 11h-9l-7-10h-3v10h-7Zm7 6v8h6q4 0 4-4t-4-4Z" fill-rule="evenodd"/>
    """),
    "Fiorentina": Badge("arch", "#63429a", "#d5b9f1", "Viola and a red Florentine lily", """
        <path fill="#4e357b" d="M9 40q13-4 23 0t23 0v6l-8 9H17l-8-9Z"/>
        <path fill="#e96972" stroke="#ffe8d9" stroke-width="2" d="M32 14q8 6 5 17 4-11 13-10 0 9-7 15l-7 3 1 5 5 3-10 4-10-4 5-3 1-5-7-3q-7-6-7-15 9-1 13 10-3-11 5-17Z"/>
        <path fill="none" stroke="#ffe2ac" stroke-width="2" d="M23 41h18m-9-6V23"/>
    """),
    "Bari": Badge("ticket", "#f7eadc", "#d45b63", "Biancorosso cockerel", """
        <path fill="#e6a19d" d="M10 19 36 9h11L10 26Zm7 30 37-14v6L20 54Z"/>
        <path fill="#cd3d4c" stroke="#643441" stroke-width="1.8" d="M27 38q-13-1-13-16 9 1 13 10-5-9-1-14 8 4 7 15Z"/>
        <path fill="#3b3038" d="M23 37q9-8 15-6l-1-6q0-6 6-7 5 0 7 6l-4 8q-1 12-10 13-8 0-13-8Z"/>
        <path fill="#d74752" d="M38 20q-4-5 0-7l3 4 1-5q4-1 4 5 5-3 6 1l-3 4Zm7 9 4-2q3 7-2 7Z"/>
        <path fill="#d79651" d="m48 23 7 3-7 2Z"/>
        <circle cx="46" cy="23" r="1.5" fill="#fff0d6"/>
        <path fill="none" stroke="#81464a" stroke-width="2" d="M31 42l1 7m5-7 2 7m-10 0h5m2 0h5"/>
    """),
    "Brescia": Badge("pennant", "#225fa9", "#8bc7ed", "White V and swallow", """
        <path fill="#19477f" d="M9 30 32 43 55 30v10L32 55 9 40Z"/>
        <path fill="#fff2df" d="M10 24 32 38 54 24v8L32 47 10 32Z"/>
        <path fill="#b6def4" d="M16 15q12 1 16 6 4-5 16-6-6 8-11 10l2 6-7-4-7 4 2-6q-5-2-11-10Z"/>
    """),
    "Padova": Badge("soft", "#f7e9da", "#df8d89", "Biancoscudato cross and football", """
        <path fill="#e1b5b3" d="M9 43q12 4 23 0t23 0v3q0 9-9 9H18q-9 0-9-9Z"/>
        <path fill="#b63449" d="M22 14h7v13h16v7H29v17h-7V34H12v-7h10Z"/>
        <circle cx="42" cy="42" r="10" fill="#fff4e1" stroke="#723d47" stroke-width="2"/>
        <path fill="#723d47" d="m42 37 5 3-2 5h-6l-2-5Zm-8 2 4 1-2 4-2-1Zm14 2 3-2v4l-3 2Zm-7 5 4 2-1 3h-4Z"/>
    """),
}


def badge_svg(club, size, *, x=0, y=0):
    badge = BADGES[club]
    outline = OUTLINES[badge.outline]
    label = html.escape(f"{club}: {badge.motif}")
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" '
        f'x="{x}" y="{y}" viewBox="0 0 64 64" role="img" aria-label="{label}" '
        f'data-club-badge="{html.escape(club)}">'
        '<g stroke-linecap="round" stroke-linejoin="round">'
        f'<path d="{outline}" transform="translate(0 2)" fill="#201e2a" opacity=".28"/>'
        f'<path d="{outline}" fill="{badge.field}" stroke="#201e2a" stroke-width="3"/>'
        f'<path d="{outline}" fill="none" stroke="{badge.rim}" stroke-width="1"/>'
        f'{badge.art}</g></svg>'
    )
