---
patch: Name the comment sort a thread is in
---
With your comment sort on *Suggested*, the toolbar and the sort sheet now name the sort a
thread's comments are really in, and mark the one the post suggests.

## What it changes

- **The toolbar names the real sort.** Sync showed Reddit's raw value, such as `new` or
  `confidence`, and *Top* where nothing was suggested, a sort Reddit never applies by default.
  It now shows the sort the comments are in, capitalized.
- **The sort sheet selects it.** A post suggesting Best had nothing selected at all.
- ***(Suggested)* sits on the sort the post suggests**, rather than on whichever sort was
  selected, so picking Best on a post suggesting New no longer reads *Best (suggested)*.
- **Which sort is asked for is not changed.** Reddit sorts by the post's own suggestion, or the
  subreddit's where the post has none, exactly as before.
