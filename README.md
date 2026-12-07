# Red Emulator

Red Emulator is a personal Android build for playing PlayStation (PS1) and
PlayStation Portable (PSP) games from files already on your device, alongside
the other systems listed below. It is installed outside the Play Store.

It is based on Nemuroid, a Nothing OS–styled fork of
[Lemuroid](https://github.com/Swordfish90/Lemuroid) by Swordfish90, built on
[LibretroDroid](https://github.com/Swordfish90/LibretroDroid) and libretro
cores (PCSX-ReARMed for PS1, PPSSPP for PSP). Licensed under GPLv3 (see COPYING).

## Build

Push to `main` and GitHub Actions builds the APK (`.github/workflows/build-apk.yml`).
Download it from the run's **Artifacts**. Push a tag like `v1.0.0` to also publish
it under **Releases**.

Signing: add these repository secrets so every build is signed with the same key
(needed to update without uninstalling): `RED_KEYSTORE_BASE64`,
`RED_KEYSTORE_PASSWORD`, `RED_KEY_ALIAS`, `RED_KEY_PASSWORD`. Without them the
APK is signed with the public debug key.

Emulator cores are downloaded from GitHub the first time you open a game for
each system, so the phone needs internet once per system.

---

## Original Nemuroid README


## Description

Nemuroid is a specialized fork of the Lemuroid project, redesigned with a Nothing OS aesthetic. Lemuroid is an open-source emulation project for Android based on Libretro. This fork emphasizes a distinct visual identity inspired by Nothing's design language, featuring a custom UI, unique typography, and optimized interactions.

### UI Refinements (Nemuroid):
- **Nothing OS Aesthetics**: Redesigned UI components to match the Nothing OS look and feel.
- **Ndot Font Integration**: Native support for Ndot57 typography across game titles, system names, and navigation.
- **Floating Navigation Dock**: A custom, rounded-rectangular navigation bar positioned for easy access and modern aesthetics.
- **Refined Selection Indicators**: Sleek, focused highlights for a clean and intuitive user experience.
- **Monochrome Cartridge Overlay**: Game cards feature a simplified, monochrome cartridge-inspired design with white borders and system-specific pills.
- **Dot-Matrix Placeholders**: Loading states and missing covers feature a custom dot-matrix grid and Ndot initials.
- **Interactive Boot Animation**: A tactile "cartridge insertion" animation that triggers reactively as the game engine loads
- **One-Handed Mode**: Dedicated one-handed touch layout with D-Pad and face buttons grouped on either the Left or Right side of the screen, with secondary controls placed inward for comfortable single-handed play.
- **Enhanced Display & Touch Customization**: Real-time sliders for game screen vertical position (move screen up/down), game screen size, button scaling, overall controller scale, and margins.
- **Black and white themes**: It reads system information and uses a black or white theme
- **Gruvbox themes**: The app has an option to use the color tones of Gruvbox
It originated from a rib of [Retrograde](https://github.com/retrograde/retrograde-android), but graduated to a standalone project integrating [LibretroDroid](https://github.com/Swordfish90/LibretroDroid).

### Visuals
|Screen 1|Screen 2|Screen 3|Screen 4|
|---|---|---|---|
|![Screen1](screenshots/screen1.jpg)|![Screen2](screenshots/screen2.jpg)|![Screen3](screenshots/screen3.jpg)|![Screen4](screenshots/screen4.jpg)|

#### White Version
|Screen 1|Screen 2|Screen 3|Screen 4|
|---|---|---|---|
|![Screen1_W](screenshots/screen1_W.jpg)|![Screen2_W](screenshots/screen2_W.jpg)|![Screen3_W](screenshots/screen3_W.jpg)|![Screen4_W](screenshots/screen4_W.jpg)|

### Supported Systems:
- Atari 2600 (A26) ([stella](https://docs.libretro.com/library/stella/))
- Atari 7800 (A78) ([prosystem](https://docs.libretro.com/library/prosystem/))
- Atari Lynx (Lynx) ([handy](https://docs.libretro.com/library/handy/))
- Nintendo (NES) ([fceumm](https://docs.libretro.com/library/fceumm/))
- Super Nintendo (SNES) ([snes9x](https://docs.libretro.com/library/snes9x/))
- Game Boy (GB) ([gambatte](https://docs.libretro.com/library/gambatte/))
- Game Boy Color (GBC) ([gambatte](https://docs.libretro.com/library/gambatte/))
- Game Boy Advance (GBA) ([mgba](https://docs.libretro.com/library/mgba/))
- Sega Genesis (aka Megadrive) ([genesis_plus_gx](https://docs.libretro.com/library/genesis_plus_gx/))
- Sega CD (aka Mega CD) ([genesis_plus_gx](https://docs.libretro.com/library/genesis_plus_gx/))
- Sega Master System (SMS) ([genesis_plus_gx](https://docs.libretro.com/library/genesis_plus_gx/))
- Sega Game Gear (GG) ([genesis_plus_gx](https://docs.libretro.com/library/genesis_plus_gx/))
- Nintendo 64 (N64) ([mupen64plus](https://docs.libretro.com/library/mupen64plus/))
- PlayStation (PSX) ([PCSX-ReARMed](https://docs.libretro.com/library/pcsx_rearmed/))
- PlayStation Portable (PSP) ([ppsspp](https://docs.libretro.com/library/ppsspp/))
- FinalBurn Neo (Arcade) ([fbneo](https://github.com/libretro/FBNeo/))
- Nintendo DS (NDS) ([desmume](https://docs.libretro.com/library/desmume/)/[MelonDS](https://docs.libretro.com/library/melonds/))
- NEC PC Engine (PCE) ([beetle_pce_fast](https://docs.libretro.com/library/beetle_pce_fast/))
- Neo Geo Pocket (NGP) ([mednafen_ngp](https://docs.libretro.com/library/beetle_neopop/))
- Neo Geo Pocket Color (NGC) ([mednafen_ngp](https://docs.libretro.com/library/beetle_neopop/))
- WonderSwan (WS) ([beetle_cygne](https://docs.libretro.com/library/beetle_cygne/))
- WonderSwan Color (WSC) ([beetle_cygne](https://docs.libretro.com/library/beetle_cygne/))
- Nintendo 3DS (3DS) ([citra](https://docs.libretro.com/library/citra/))

### Features:
- Android TV support
- Automatically save and restore game states.
- ROMs scanning and indexing
- Optimized touch controls
- Quick save/load
- Support for Zipped ROMs
- Display simulation (LCD/CRT)
- Gamepad support
- Local multiplayer
- Tilt input
- Customizable touch controls (size and position)
- Cloud save sync
- HD mode
- Import / export your save files and states, create a zipped folder with your saves in one folder, states in the other like the app provides


### Languages:
You can help translate Lemuroid in your native language by going here: https://crowdin.com/project/lemuroid
