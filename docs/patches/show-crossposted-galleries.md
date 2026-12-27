---
patch: Show crossposted galleries
---

Draws a crossposted gallery with its pictures. Reddit puts the pictures only on the original
post, so Sync drew the crosspost as an album with no picture.

## What it changes

- **The original's gallery is copied onto the crosspost**, so it is drawn and opened like the
  original, with "xpost from" still shown.

## Limits

- **Crossposts already in the feed's cache** stay as they were until the feed is loaded again.
- A crossposted picture or video already worked, since Reddit gives those a preview of their own.
