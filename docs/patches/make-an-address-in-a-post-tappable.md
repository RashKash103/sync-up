---
patch: Make an address in a post tappable
---

Draws a bare address in a post's body as a link, whatever site it points at.

## What it changes

- **Every address is a link.** Sync made a bare address tappable only where it recognized the
  host, which is Reddit, Imgur, and a couple besides. Any address in a post body is now written
  as a link.
- **Links already written are left alone**, including ones whose words carry escaped brackets,
  so nothing is wrapped twice.
