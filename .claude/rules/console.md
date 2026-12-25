---
paths:
  - "ops-console/**"
---
# Console rules (all details: docs/DESIGN.md)
- Something new on a screen goes into docs/DESIGN.md first, then into the code.
- Colour only carries a meaning (done, waiting, failed, dead), always with a mark and a word.
- Tables and thin rules. No cards, gradients, shadows, big number tiles or decorative icons.
- Money: `formatPaise` only, right-aligned, never through a float.
- Plain words first, the state name in small mono text beside them.
- The time of not knowing is dashed and has a sentence. The dashes never move.
- Every screen has loading, empty, error and old data. Look at all four, in light, dark and at 375 px.
- Everything works with the keyboard alone. Touch targets are 44 px high.
- The password stays in memory. Text from the API is shown as text, never as HTML.
- `src/api/schema.d.ts` is made by `npm run gen:api`. Never edit it by hand.
