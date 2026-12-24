# Meteor Litematica Printer

A [Meteor Client](https://meteorclient.com) addon that builds your [Litematica](https://github.com/sakura-ryoko/litematica) schematic for you.

## Requirements

| Component | Version |
|---|---|
| Minecraft | 1.21.11 |
| Fabric Loader | 0.19.3 or newer |
| Fabric API | 0.141.6+1.21.11 |
| Meteor Client | 1.21.11 (target build 86, compiled against the 1.21.11 snapshot) |
| Litematica + MaLiLib | 1.21.11 (compiled against 0.26.11 and 0.27.16) |

## Install

1. Open the **Actions** tab, select the latest successful **Build** run and download the artifact.
2. Unzip it and put the `.jar` in your `mods` folder, next to Meteor, Litematica and MaLiLib.

## Usage

1. Load and place a schematic with Litematica.
2. Open the Meteor GUI and enable **Litematica > litematica-printer**.
3. Keep the materials in your inventory and walk around the build.

## Settings

| Setting | Meaning |
|---|---|
| `range` | Reach for placing (default 4.5, max 5.5) |
| `delay`, `blocks-per-tick` | Printing speed |
| `order` | Bottom-up or closest first |
| `rotate`, `rotation-delay` | Server-side rotation for oriented blocks |
| `air-place` | Place blocks without a neighbor |
| `respect-render-layers` | Only print visible layers |
| `pull-from-inventory`, `pull-slot`, `swap-back` | Hotbar handling |

## Limitations

- Does not break wrong blocks.
- Does not place fluids or waterlog blocks.
- Does not adjust repeaters, comparators, or open doors and trapdoors after placing.
- Places only the first item of candles, pickles, snow layers and similar stacked blocks.
- With `rotate` off, only orientations that match your current view are placed.

## Building

Requires JDK 21: `./gradlew build`. The jar is written to `build/libs`.

Many servers forbid automated building. Check the rules before using this.
