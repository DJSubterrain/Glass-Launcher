# Glass Launcher

A personal Android home screen in the spirit of Nova Launcher, with a glass look, and no ads or AI.
No third-party libraries and no network access.

## Version 0.2.1
- Home pages with a configurable grid, dock (hide it, no background, glass bar, or a glass sheet from the bottom).
- App drawer in swipeable pages (alphabetical, left to right), configurable columns and rows, most-used apps pinned in the first row.
- Category tabs in the drawer (hold an app and let go to choose its category; keep it in the main list or only in the category).
- Search and Play Store buttons at the top of the drawer.
- Icon packs (ADW/Nova/Apex format), chosen separately for the desktop/dock and the drawer.
- Names under icons: on/off, size and bold, separately for the desktop and drawer.
- Gestures: swipe up = drawer, swipe down = notifications, double tap = lock screen, two-finger swipe up = settings,
  hold = page previews (+ / −), pinch outward = recent apps. Lock, notifications and recents need the accessibility switch.
- Settings in pages, like Nova.

## Coming next
Folders, gesture options, backup and restore, widget resizing, landscape.


## 0.2.1
- Less lag (non-debuggable build, lazy drawer pages, bigger icon cache)
- Desktop is hidden while the drawer is open (wallpaper only)
- Gestures page explains "Allow restricted settings" for sideloaded apps
- Dragging an app out of the drawer starts after 12dp and closes the drawer; errors show a message

## 0.2.2
- Dock: drop onto any slot; dropping on an occupied slot swaps the icons
