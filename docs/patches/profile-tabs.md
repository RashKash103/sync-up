---
patch: Profile tabs
settings:
  - key: sync_up_profile_tabs
    where: Settings > Post options
  - key: sync_up_profile_messages
    where: Settings > Post options
capture:
  profile-tabs:
    settings: {ui_mode_new: 1}
    open: https://www.reddit.com/user/sample_hiker
    crop: [0, 0, 1, 0.6]
  profile-about:
    settings: {ui_mode_new: 1}
    open: https://www.reddit.com/user/sample_hiker
    then: ["tap: About", "sleep 3"]
    crop: [0, 0.15, 1, 0.85]
  profile-communities:
    settings: {ui_mode_new: 1}
    open: https://www.reddit.com/user/sample_hiker
    then: ["tap: Communities", "sleep 3"]
    crop: [0, 0.15, 1, 0.6]
  profile-messages:
    settings: {ui_mode_new: 1, sync_up_profile_messages: true}
    open: https://www.reddit.com/user/sample_hiker
    then: ["tap: Messages", "sleep 4"]
    crop: [0, 0.15, 1, 0.85]
pictures:
  - {shot: profile-tabs.webp, caption: "A profile's tabs, under its header"}
  - {shot: profile-about.webp, caption: "About: the bio with its links, the account, and your note"}
  - {shot: profile-communities.webp, caption: "Communities: where the account posts and comments"}
  - {shot: profile-messages.webp, caption: "Messages: the ones you have exchanged with the account"}
---
Puts tabs across the top of a profile: its posts and comments, a page about the account, where
it posts, and, if you turn it on, the messages you have exchanged with it.

## What it changes

- **Tabs under the header.** Overview, About, Posts, Comments, and Communities, plus Saved,
  Upvoted, Downvoted, and Hidden on your own profile. They stay at the top once the header has
  scrolled away. They take the place of Sync's *Overview* and *About* chips. Tapping the tab
  you are on goes back to its top, and each page keeps its place while you look at another.
- **Drawn in your style.** Stock and Glass use Sync's own chips, as its tabs for open posts on a
  tablet do. Expressive draws them as a connected button group, like its vote buttons.
- **About.** The account's bio, with every `u/` and `r/` in it tappable, and a handle tappable
  where the service is named before it, as in `ig @name` or `twitter: name`. Then how long the
  account has been on Reddit, when it was last active, its karma, and its trophies, which open
  Sync's own list of them. Then your
  private note about it, which is Sync's *Tag user*, with the same links.
- **Communities.** Where the account posts and comments, most first, from everything Project
  Arctic Shift has recorded of it. When the archive is not answering, it is worked out from the
  account's latest few hundred posts and comments instead, and the page says so.
- **Messages,** when turned on. The messages you and the account have sent each other, newest
  first, with *Send a message*. Reddit cannot be asked for one person's messages, so your inbox
  and sent messages are read 500 at a time, and *Look further* reads the next 500.

<!-- settings -->

## Limits

- **You change tabs by tapping, not by swiping.** A swipe across a profile already goes back, or
  carries out your swipe actions on a post.
- **The sort is for the feed.** On About, Communities, and Messages it is dimmed.
- **Reddit keeps no list of the communities an account has joined.** Communities shows where it
  writes, which is the nearest thing.
- **A bare `@name` is not a link**, since nothing says which service it is on.
- **A mirrored Instagram or X account has no tabs.** Its page is drawn as before.
