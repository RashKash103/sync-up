---
patch: Fix a superscript holding brackets
---

Draws a superscript holding brackets, such as a Wikipedia citation marker, as a small raised
`[2]` rather than as broken characters.

## What it changes

- **Citations read as citations.** Sync reads a backslash escape correctly everywhere except
  inside a superscript, where `^(\[2\])` came out as `\2])`: the bracket eaten, its backslash
  kept, and the superscript's closing parenthesis left among the words. A post quoting a
  Wikipedia article read as though part of a sentence had been lost.
- **Only that one case is touched.** The backslash is taken off a bracket inside a superscript
  and nothing else. Every other escape is left as written, so an escaped asterisk still reads as
  an asterisk rather than turning into emphasis.
