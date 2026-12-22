# The frame

| | |
|---|---|
| Model | Pastigio, Frameo, `ZC002`; firmware `ZC002_20260313` |
| Hardware | Allwinner A33, 1 GB of RAM, 10.1 inches |
| Screen | 1280×800, landscape, 160 dpi |
| Android | 6.0.1, 32-bit ARM, WebView 106 |
| Root | `adb shell su 0 <command>`; it can't remount `/system` |

A Grafana grid row is about 38 px, so one screen holds about 20 rows. That is arithmetic, not a measurement.

## How it was rooted

The route is Wes Bos's [photo-frame-dashboard](https://github.com/wesbos/photo-frame-dashboard), `docs/pastigio-zc002.md`, used at commit `346b712`. The work was done on 2026-12-21 without opening the case:

1. An SD card with the repo's FEL stub booted the frame into Allwinner's recovery mode.
2. A read-only U-Boot, loaded over USB, exposed the storage for a full backup, read twice.
3. The Mac's public ADB key was added to `/data/misc/adb/adb_keys` in a copy of that backup, and the repo's guarded writer wrote only the changed ranges back.

The firmware ships its own `su`, so an authorized ADB key is all root takes. USB needs a USB-A to USB-C data cable; this one runs through a powered hub.

Follow that guide for another frame rather than copying anything from this one. The write plan is built from one frame's own backup and doesn't transfer.

## What isn't in this repo

The backup holds Wi-Fi credentials and serial numbers, so it stays on the Mac that made it, in the photo-frame-dashboard clone: `backups/a33-emmc-full.img`. The script that removes the ADB key is there too, `diagnostics/a33-data-patch/restore-data.scr`. Lose that folder and the full restore goes with it.
