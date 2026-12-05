# DESIGN.md — Editorial Paper & Ink Studio (v2.0)

## Visual World
A Swiss-Arabic editorial paper workstation: warm tactile paper canvas in light mode, deep obsidian studio in dark mode, anchored by high-contrast ink typography and a signature Vermilion Crimson brand accent. Floating obsidian control docks keep thumbs near primary controls while PDF pages float cleanly with realistic depth.

## Color Tokens

### Light Theme (`res/values/colors.xml`)
| Token | Hex | Role |
|---|---|---|
| `bg_canvas` | `#F4F2EC` | Warm editorial paper workspace background |
| `bg_surface` | `#FFFFFF` | Elevated cards, top bars, dialogs |
| `bg_surface_alt` | `#ECE9E0` | Tonal chips, subtle input fills, muted containers |
| `bg_viewer_desk` | `#E5E2D9` | Reading/editing desk behind white PDF pages |
| `bg_hero` | `#151821` | High-contrast obsidian hero focal card on Home |
| `border_subtle` | `#E2DFD5` | 1dp hairline card & bar dividers |
| `text_primary` | `#12151E` | Deep ink headings and body copy (15:1+ contrast) |
| `text_secondary` | `#575E6E` | Supporting descriptions & metadata (5.7:1+ contrast) |
| `brand_primary` | `#D92D20` | Bold Vermilion Crimson primary CTAs & active states |
| `dock_bg` | `#171A23` | Floating bottom control pill dock |

### Dark Theme (`res/values-night/colors.xml`)
| Token | Hex | Role |
|---|---|---|
| `bg_canvas` | `#0D1017` | Deep obsidian canvas |
| `bg_surface` | `#161B26` | Elevated card & bar surface |
| `bg_surface_alt` | `#202736` | Secondary chips and controls |
| `bg_viewer_desk` | `#07090D` | High-contrast page backdrop |
| `bg_hero` | `#D92D20` | Bold Vermilion focal hero card |
| `border_subtle` | `#262E3F` | Crisp dark hairline stroke |
| `text_primary` | `#F3F5F8` | Primary readable white-slate text |
| `text_secondary` | `#A1AABB` | Secondary metadata |
| `brand_primary` | `#F04438` | Luminous Vermilion for dark surfaces |
| `dock_bg` | `#1D2433` | Elevated floating bottom dock |

### Semantic Tool Accents
- **Editor / Brand:** Vermilion `#D92D20` (`#F87171` dark)
- **Merge / Read:** Cobalt `#2563EB` (`#60A5FA` dark)
- **Split:** Amber `#D97706` (`#FBBF24` dark)
- **Pages:** Teal `#0D9488` (`#2DD4BF` dark)
- **Privacy / Success:** Emerald `#059669` (`#34D399` dark)

## Typography, Spacing & Radius Scale
- **Hero Title:** `24sp` Bold
- **Top Bar Title:** `18sp` Bold (`12sp` subtitle)
- **Card Title:** `15.5sp`–`16sp` Bold
- **Body / Input:** `14sp`–`15sp` Regular
- **Captions / Dock Labels:** `11sp`–`12.5sp` Medium/Bold
- **Spacing:** `4 / 8 / 12 / 16 / 20 / 24dp` grid
- **Corner Radii:** `24dp` (Hero, Dialogs, Floating Docks), `18dp` (Bento & Mode Cards), `14dp` (Inputs, Page Tiles, Icon Badges), `999dp` (Pill Buttons & Status Chips)
- **Touch Targets:** Minimum `42dp`–`48dp` interactive hit zones on all buttons and icon controls.
