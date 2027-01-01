---
patch: Tidy the profile page
settings:
  - key: sync_up_profile_tidy
    where: Settings > Post options
capture:
  profile-menu:
    settings: {ui_mode_new: 1}
    open: https://www.reddit.com/user/sample_hiker
    then: ["input tap 1193 125", "sleep 3"]
    crop: [0, 0.355, 1, 1]
  profile-header:
    settings: {ui_mode_new: 1}
    open: https://www.reddit.com/user/sample_hiker
    crop: [0, 0.03, 1, 0.268]
pictures:
  - {shot: profile-header.webp, caption: "The account's age, last activity, and trophies over its name"}
  - {shot: profile-menu.webp, caption: "A profile's menu, with Sync's own actions last"}
---
Moves the actions about a user out of the row under their name and into the profile's menu, and
says more about the account over its name.

## What it changes

- **A shorter row under the name.** Message, Follow, Friend, Tag user, Paint user, Trophies,
  Share, and Block leave it, so what is left is the sort and *Show hidden posts*.
- **They are in ⋮ instead**, at the top of the profile's menu. Each does exactly what the chip
  did, and says what tapping it now will do, such as *Unfollow* for an account you follow.
  Sync's own *More actions* is the last entry.
- **Search their posts.** An entry in the menu asks for some words and searches the account's
  posts for them, with Sync's own search.
- **More over the name.** The line with the karma also says how long the account has been on
  Reddit, when it was last active, and how many trophies it has.
- **The sort button shows the sort.** The toolbar's sort button is drawn with the picture of the
  sort in use, the same one Sync's sort sheet gives it, so it can be told once the header has
  scrolled away.
- **It can be turned off** in the app, which puts Sync's own row and header back.

<!-- settings -->

## Limits

- **Search finds posts, not comments.** Reddit's search has nothing for comments.
- **An X or Instagram account read through a mirror has fewer actions.** Tag user, Paint user, and
  Share are in ⋮, *Open in browser* stays in the row, and the line over the name has its posts
  and, on X, when it joined. This follows *Tabs on X and Instagram profiles*.
