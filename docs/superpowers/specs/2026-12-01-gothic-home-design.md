# Gothic home-screen theme

Status: approved by the user on 2026-12-01.

## Intent

Recreate the supplied monochrome Gothic reference on the Infinix X6728B home screen. The user selected the full-screen treatment, including wallpaper, Nova placement, icons, and widgets. Adapt the reference home screen to the phone’s 720 × 1600 display.

## Approaches

- Use the installed Nova Launcher and Agent Widget instances. This keeps real app shortcuts and independently editable widgets. Selected implementation approach.
- Use a single full-screen visual composition. This allows exact illustration placement but requires a separate interaction layer. Rejected because existing Nova and widgets already provide the required controls.

## Visual design

- Original black-and-white cathedral wallpaper, deep blacks, pale stonework, and a restrained central glow.
- Wide smoky glass agenda at the top, with a date column and today/tomorrow text. Use clearly identified sample entries; do not imply access to the user’s calendar.
- Square silver ornamental frames containing original white lilies and burning candles. Place lilies on the middle left and candles on the lower right.
- Real app shortcuts in the spaces beside the frames. Use the existing monochrome icon pack where possible, readable small labels, and consistent sizing.
- Four working shortcuts in a dark translucent dock. Use installed apps; preserve displaced shortcuts and folders on another page or in the restorable backup.
- Keep enough dark wallpaper visible for the cathedral imagery to read. Match the reference’s home-screen composition; the separate lock-screen example is not part of this change.

## Implementation and constraints

Create a reusable local theme pack containing wallpaper, image assets, plain widget HTML, flat string-map JSON, and setup notes. Reuse existing widget instances where practical. Retain local-only asset loading and existing ADB commands. No new app dependency, account, playback integration, live calendar service, or launcher replacement is required.

The glass effect uses transparent gradients and borders. The bitmap renderer cannot sample or blur the live wallpaper behind a widget.

## Preservation and checks

Before changes, save a Nova export, widget workspaces, widget IDs, and a home-screen screenshot. These are saved in `C:/Users/YOUR_USER/AppData/Local/Temp/opencode/gothic-home-before/`. The Nova export is `original.novabackup`.

Verify the theme on the physical Infinix, check frame crops and text at actual widget sizes, test real shortcuts and per-widget refreshes, and save a final screenshot plus a second Nova export. Confirm original widget content remains available in the backup.
