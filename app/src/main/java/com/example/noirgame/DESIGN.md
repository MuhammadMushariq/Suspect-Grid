# NOIR — Design system (v1)

Look: **1940s case file.** Aged paper suspect cards on a night-black table, brass for "you can act here", typewriter stamps for evidence.
Canvas mockup: "NOIR card and board design" (Suspect card states + Turn screen).

## Colors

| Token | Hex | Use |
|---|---|---|
| `Night` | `#0D0D0F` | App background |
| `Smoke` | `#1A1A1D` | Panels, info boxes, chips |
| `Line` | `#36343B` | Hairlines, chip borders, dead-card border |
| `Paper` | `#E8DFC8` | Alive card face |
| `Plate` | `#DDD2B6` | Card name plate |
| `PaperRule` | `#C4B796` | Card border, plate divider |
| `Sepia` | `#5A4B37` | Portrait silhouette |
| `Halo` | `#D9CCAE` | Portrait background disc |
| `Ink` | `#1C1A17` | Text on paper |
| `Brass` | `#C9A24A` | Primary accent: tap targets, arrows, primary button, headings on dark |
| `Blood` | `#B3261E` | Killer role; `#D0453C` for red text/marks on dark |
| `InkBlue` | `#2E5A94` | Inspector role, CLEARED stamp and tick |
| `Charcoal` | `#26252A` | Dead card face (plate `#1E1D22`) |
| `Chalk` | `#9A968F` | Dead card text and outline |
| `Text` | `#EDE6D6` | Primary text on dark |
| `Muted` | `#A39A88` | Secondary text on dark |
| `Disabled` | `#3A3940` | Blocked arrows/buttons |

Killer = red, Inspector = blue everywhere (badges, tabs, win screens). Cleared vs dead also differ in shape (tick vs cross), not color alone.

## Type

| Font | Use | Notes |
|---|---|---|
| Playfair Display 400/700/900 | Suspect names, screen titles, big numbers | Names in UPPERCASE, +0.04–0.06em tracking |
| Special Elite | Stamps (CLEARED, DECEASED), case numbers, section labels, case log lines | Labels 11sp with +0.14em tracking |
| Inter 400/500/600 | Buttons, hints, counters, body | Buttons 15sp/600 |

Android: download the TTFs from Google Fonts into `app/src/main/res/font/` (`playfair_display_bold.ttf`, `special_elite.ttf`, `inter_regular.ttf`, `inter_semibold.ttf`) and wrap them in `FontFamily`s. All three are OFL-licensed.

## Suspect card

Two sizes from one component:

| | Board (in grid) | Detail (dialogs, reveals) |
|---|---|---|
| Size | 54 × 72 dp | 176 × 236 dp |
| Corner radius | 5 dp | 10 dp |
| Portrait | 40 dp disc, top 6 dp | 128 dp disc, top 34 dp |
| Name plate | surname only, 8sp | first name 14sp + surname 17sp |
| Case number | hidden | top-left, Special Elite 12sp |
| Gap in grid | 4 dp | — |

Anatomy: paper face → halo disc with sepia fedora silhouette (placeholder until real portraits; portrait slot keeps the same box) → name plate pinned to the bottom with a 1 dp divider. Soft drop shadow on alive cards only.

### States (can combine: e.g. *mine* + *alive*; *cleared* + *target* shows only cleared)

| State | Board size | Detail size |
|---|---|---|
| **Alive** | Paper card, sepia silhouette | + case number, full name |
| **Mine** (your identity) | 2 dp brass border + blue/red "YOU" band across the top | 3 dp brass border + "YOU · INSPECTOR/KILLER" corner tab |
| **Target** (legal Kill/Arrest) | 4 brass corner brackets + faint brass glow ring | same, larger brackets |
| **Cleared** | blue tick top-right, silhouette faded (`#8C7E68`) | rotated blue "CLEARED" stamp |
| **Dead** | charcoal face, dashed chalk outline portrait, struck-through name, red cross top-right | + rotated red "DECEASED" stamp |

Design choice: don't bracket suspects the player already knows are innocent (cleared, or in your evidence hand), even though the engine allows arresting them. It keeps the brackets meaningful.

## Turn screen layout (phone, 390 × 844 reference)

Top to bottom, 16 dp padding, 12 dp gaps:
1. Header: `Name · Role` (Playfair 22/700) and `Turn N · Deck N` (Inter 13 muted); kills counter right-aligned (`4 / 14`, red).
2. "SINCE YOUR LAST TURN" box: Smoke panel, radius 10, Special Elite lines.
3. Board: 5×5 cards, chevron arrows (14 dp icons in 24 dp touch strips) on all four sides; blocked arrows in `Disabled`.
4. One-line hint (what tapping does this turn).
5. Evidence chips (Inspector) — Smoke pills, 1 dp Line border.
6. Bottom action row pinned to the bottom: primary = Brass filled, secondary = outlined; 48 dp tall.

## Motion (Phase 5)

- Shift: row/column slides one cell (200 ms, ease-out); the wrapped card fades out/in at the edges.
- Kill: card flips (rotationY 0→180°, 300 ms) from paper to charcoal, red cross fades in last.
- Exonerate: CLEARED stamp drops in (scale 1.4→1, 150 ms) with a light haptic.
- Target brackets: slow brass glow pulse (1.6 s loop) on the player's own turn only.
- Collapse: line fades and the remaining grid closes the gap (250 ms).
