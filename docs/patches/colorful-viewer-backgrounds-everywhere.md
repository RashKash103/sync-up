---
patch: Colorful viewer backgrounds everywhere
---

Makes Sync's *Use colorful backgrounds* apply however a picture is opened, so one opened from
the feed is drawn on a color from the picture, as one opened from its post is.

## What it changes

- **The same picture, the same backdrop.** Sync only knew the color when the picture was opened
  from its post; opened from the feed, it was drawn on black. Where Sync has no color, the
  picture on the screen is sampled instead.
- **Sync's own setting decides.** With *Use colorful backgrounds* off (Settings > Media), the
  viewer stays black either way.
