---
patch: Choose the post menu's rows
settings:
  - key: sync_up_post_menu_rows
    where: Settings > Post options
---

Lets the rows of a post's `⋮` menu be put in any order and left out.

## What it changes

- **Every row in one list.** *Settings > Posts > Post menu* opens the same sheet the bars use,
  listing every row of a post's menu. Drag a row by its handle, and turn it on or off with its
  switch.
- **This bundle's rows too.** The archive rows and *Report a Sync problem* are listed beside
  Sync's own.
- **A switch turned off by mistake is easy to undo.** A row switched off stays where it is,
  dimmed, until the sheet is saved and opened again, so it can be turned back on in its place.
  This holds in every list of buttons.
- **Dividers can go anywhere.** They are thin entries in the same list, starting where Sync draws
  its two. Add as many as you like with *Add a divider*, and take one out with its ×. Two let go
  side by side merge into one, and a divider with nothing shown after it is not drawn.

<!-- settings -->

## Limits

- **Sync still decides what applies.** A row Sync leaves out because it does not apply, such as
  *Edit* on someone else's post, stays out whatever is chosen.
