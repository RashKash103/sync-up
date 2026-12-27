---
patch: Fix Redgifs API
---

Makes RedGifs links play again. RedGifs refuses Sync's requests as Sync makes them.

## What it changes

- **A token RedGifs accepts.** Each request carries a temporary token fetched the way RedGifs
  expects now, with the same user agent it was issued for.
- **The first step no longer fails.** Sync asks a RedGifs address that has been removed before
  anything else, and stopped there. That answer is given in the app, so the rest goes ahead.
- **A refused token is replaced.** A token stops working when the phone moves between networks,
  and restarting the app used to be the only way out. A refused request is now tried once more
  with a new token.

## Limits

- **A deleted or missing gif stays missing.** A new token cannot bring back something RedGifs
  no longer has.
