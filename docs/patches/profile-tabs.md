---
patch: Profile tabs
settings:
  - key: sync_up_profile_tabs
    where: Settings > Post options
  - key: sync_up_profile_swipe
    where: Settings > Post options
  - key: sync_up_profile_messages
    where: Settings > Post options
  - key: sync_up_profile_mirrored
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
    settings: {ui_mode_new: 1}
    open: https://www.reddit.com/user/sample_hiker
    then: ["tap: Messages", "sleep 4"]
    crop: [0, 0.15, 1, 0.85]
  profile-x-about:
    settings: {ui_mode_new: 1, sync_up_x: true}
    files: {sync_up_servers: {sync_up_x_instance: "https://mirror.example"}}
    open: https://x.com/sample_skywatch
    then: ["tap: About", "sleep 3"]
    crop: [0, 0.03, 1, 0.82]
pictures:
  - {shot: profile-tabs.webp, caption: "A profile's tabs, under its header"}
  - {shot: profile-about.webp, caption: "About: the bio with its links, the account, and your note"}
  - {shot: profile-communities.webp, caption: "Communities: where the account posts and comments"}
  - {shot: profile-messages.webp, caption: "Messages: the ones you have exchanged with the account"}
  - {shot: profile-x-about.webp, caption: "An X account read through your mirror"}
---
Puts tabs across the top of a profile: its posts and comments, a page about the account, where
it posts, and the messages you have exchanged with it.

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
- **Messages.** The messages you and the account have sent each other, newest first, with
  *Send a message*. Reddit cannot be asked for one person's messages, so your inbox and sent
  messages are read 500 at a time, and *Look further* reads the next 500. Nothing is read until
  you open the tab. *Show a Messages tab* turns it off.
- **Swiping between tabs,** when turned on. Swipe left for the next tab and right for the one
  before. On the first tab, swiping right goes back, as it always has. Sync's own swipe
  actions on a post, which are on unless you turn them off, keep a left swipe that begins on one.
- **X and Instagram accounts have tabs too,** when you read them through a mirror. X has Posts,
  About, Replies, and Media, and Instagram has Posts, About, and Reels. About shows what your
  mirror knows: the name, the badge, the bio with its handles tappable, followers, posts, and
  links, and on X the place, the website, and when the account joined. *Tabs on X and Instagram
  profiles* turns this off.

<!-- settings -->

## Limits

- **A swipe over something that scrolls sideways** scrolls that instead of changing the tab.
- **The sort is for the feed.** On About, Communities, and Messages it is dimmed.
- **Reddit keeps no list of the communities an account has joined.** Communities shows where it
  writes, which is the nearest thing.
- **Messages holds Reddit's private messages,** not its chats.
- **A bare `@name` is not a link**, since nothing says which service it is on.
- **A mirrored account has no sort,** since neither service sorts an account's posts.
- **Your mirror decides what there is.** Anything it leaves out has no row on About.
