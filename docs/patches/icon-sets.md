---
patch: Icon sets
settings:
  - key: sync_up_icon_set
    where: Settings > General
notes:
  sync_up_icon_set: >-
    Shows each set's bar, toolbar, and post icons side by side, so they can be told apart at a
    glance.
---

Lets you choose the icons Sync draws from ten sets. It starts on Sync's own, so nothing changes
until a set is chosen.

## What it changes

- **Ten sets.** Sync's own, [Tabler](https://tabler.io/icons), [Lucide](https://lucide.dev),
  [Phosphor](https://phosphoricons.com), [Material Symbols](https://fonts.google.com/icons),
  [Material Design Icons](https://pictogrammers.com/library/mdi/),
  [Heroicons](https://heroicons.com), [Fluent](https://github.com/microsoft/fluentui-system-icons),
  [Bootstrap](https://icons.getbootstrap.com), and [Iconoir](https://iconoir.com).
- **Where they are drawn.** The bottom bar and the rail, the toolbar, a post's vote, comment,
  save, and menu buttons, the video player's controls, and the viewer's actions.
- **Matched to what they replace.** Each icon is drawn at the size and in the color Sync gives
  the one it replaces, so it follows the theme as Sync's did.
- **Filled where Sync fills.** A vote, a save, and the bottom bar's chosen section are drawn
  filled in. Where Lucide and Iconoir only draw the house and envelope as outlines, a filled one is
  made from the outline, with the door and the flap cut out.
- **A bottom bar icon pops** as it is chosen.
- **No restart.** Changing set redraws the screen you are on, and the rest as they are next
  opened.

<!-- settings -->

## Limits

- **Only the places above.** Sync's icons anywhere else are left as they are.
- **The Expressive style holds the icon set.** While Expressive is chosen it draws Material
  Symbols and the row is locked, unless its locks are turned off on its page.
