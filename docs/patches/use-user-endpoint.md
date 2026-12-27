---
patch: Use /user/ endpoint
---

Makes profiles load again. Sync fetched them from the short `/u/` form, which Reddit no longer
serves, and they are now fetched from `/user/`.

## What it changes

- **Profiles load.** A user's header, posts, and comments are asked for at the address Reddit
  still answers.
- **No mix-ups with Sync's other requests.** Sync's check of whether you have Reddit Premium
  asks a similar address, and the two answering each other once crashed the app on opening your
  own profile. The check now asks an address of its own, which gives the same answer.
