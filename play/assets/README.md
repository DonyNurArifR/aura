# Play Store assets

- `icon-512.png`: the memory orb (icon 15, `design/icons/15-memory-orb.svg`) rendered with macOS Quick Look (`qlmanage`, the tool `tools/icons/build_icons.py` uses) at 1024 px and reduced to 512 px with Pillow (Lanczos). 32-bit PNG. The tile is full bleed, because Play applies its own mask.
- `feature-1024x500.png`: a first design, not a final one. The orb, 400 px tall, centred on a solid `#0E0E0E` background (the icon tile colour, `BACKGROUND` in `tools/icons/marks.py`). 24-bit PNG, no alpha. The owner approves or replaces it.
- `phone/`: real screenshots. Live-flavor debug build, real Gemma 4 E2B model, arm64 Android 16 emulator, display set to 1080x2160.

Check the files with `python3 docs/store-assets/check_assets.py play/assets/icon-512.png play/assets/feature-1024x500.png`.
