---
patch: Stack a link post's picture over its title in columns
---
In the *Cards* view with more than one column, puts a link post's picture across the top of its
card with the title underneath, instead of squeezing the title beside a small square.

## What it changes

- **Room for the title.** A link post's card puts its picture in a small square on the right
  and gives the title what is left. At two columns that left a word or two to a line. The
  picture now goes across the top and the words have the whole width, as an image post's card
  already does.
- **A sharper picture.** It is fetched at a size to match, rather than a small thumbnail
  stretched across the card.
- **Follows the column.** The navigation rail's tablet mode is covered, and a rotation or a fold
  settles it again.
- **One column is unchanged.**
