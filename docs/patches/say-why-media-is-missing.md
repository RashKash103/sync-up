---
patch: Say why media is missing
---

Where a picture, GIF, or video will not load, says why, in place of Sync's general error.

## What it changes

- **The service is asked once, after the failure.** Sync's *Error connecting to Redgifs*,
  *Could not load video*, or *Glide failed to grab this image* becomes what really happened:
    - *Deleted from RedGifs*
    - *Gfycat shut down, and RedGifs doesn't have this one*
    - *Deleted from Reddit*, or *Removed from Reddit* for a video whose media Reddit pulled
    - *Deleted from Imgur*, with *and no archive kept a copy* where
      [Automatically undelete Imgur media](#automatically-undelete-imgur-media) looked
    - Streamable's own reason, such as a copyright claim
- **In the viewer and in the peek.**
- **Nothing is asked unless something has already failed.**

## Limits

- **A failed connection keeps Sync's own words**, since there is no answer to read.
- **A deleted Imgur picture** still shows Imgur's own placeholder, which already says so.
- **Albums are not covered yet.**
