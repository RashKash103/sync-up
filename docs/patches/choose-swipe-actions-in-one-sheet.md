---
patch: Choose swipe actions in one sheet
settings:
  - key: sync_up_post_swipe_rows
    where: Settings > Post options
  - key: sync_up_comment_swipe_rows
    where: Settings > Comment options
---

Chooses the three actions a long swipe on a post or a comment steps through in one sheet, in
order, in place of Sync's three separate lists.

## What it changes

- **One row in place of three.** *Settings > Post options* and *Settings > Comment options* each have a single
  row, *Swipe actions for posts* or *for comments*, where Sync had three lists.
- **The same sheet as the bars.** It opens the sheet used to choose the bottom bar's buttons: the
  three actions in order, each chosen once, dragged into place by their handles.
- **Backups read as before.** It writes Sync's own three settings, so a backup is exactly what it
  was.

<!-- settings -->
