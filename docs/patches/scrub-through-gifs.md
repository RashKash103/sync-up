---
patch: Scrub through GIFs
---

Opens a GIF Reddit hosts, such as one linked in a comment, as a video with a position bar, so
it can be paused and scrubbed.

## What it changes

- **The video Reddit keeps of the GIF is played instead.** Sync's GIF decoder has no controls.
  Reddit keeps an MP4 of every such GIF and sends it beside the comment, so the viewer plays
  that, with the position bar, pausing, and the rest of the video controls.

## Limits

- **A GIF Reddit sent no MP4 for** opens as before.
