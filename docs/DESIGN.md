# Couch launcher: design

Mood: Teenage Engineering and Nothing. Black, off-white and greys, one red accent, monospace labels in capitals, a dot-matrix clock, a faint dot grid over everything.

## Tokens
| Token | Value |
|---|---|
| ink / background | #0A0A0A |
| paper / text | #F2F2F0 |
| grey text | #B9B7B1 |
| muted text | #8A8A87 |
| accent | #FF3B1F (sun, focus ring, progress, badges, location dot) |
| glass | rgba(20,20,21,0.72) with 1 px rgba(255,255,255,0.22) border |
| dot grid | 1.2 px dots, rgba(255,255,255,0.07), every 22 px |

Fonts (Google Fonts): Doto 900 for the clock, Space Mono for labels (uppercase, 1.5 to 2 px tracking), Inter 600 for show titles.

## Layout at 1920 × 1080 (scale to the TV's resolution)
- Margins: 96 px left and right, 64 px top.
- Clock: 440 px Doto, centred, top 110 px, letter-spacing -6 px.
- Wallpaper layers (SVG, viewBox 0 0 1920 1080): sky gradient #1E2023 → #3A3B3D → #77736C → #2A2B2D; red sun r 46 at (1520, 300); back ridge #4A4B4D; clock; mid ridge #232427 (peaks around y 440 to 470, covering the bottom of the digits); front ridge #0A0A0A. Exact paths are in `design/mockup.html`.
- Dock: top 836 px, six 112 px circles, 40 px apart, monogram placeholder in the mockup (use real app icons).
- Shelf: 480 px tall, 40 px top padding, header row then four cards 414 × 233 px, 24 px gap, 20 px radius.
- Profile pills: 56 px tall, 40 px initial circle.
