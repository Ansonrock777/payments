# LRU cache

Keep the answers that were used last. When it is full, throw out the one nobody has asked for the longest.

**Example:** There is room for 2 answers. We store A, then B, then somebody asks for A, then C arrives. B has to go,
because A was used more recently.

## Hand trace (room for 2, newest on the left)

| Step | List | Why |
|---|---|---|
| put A | A | |
| put B | B, A | |
| get A | **A**, B | Reading counts as using, so A moves to the front |
| put C | C, A | Full. B is at the back and goes |
| get B | nothing | It is gone. We ask the database |

## How it works

- A **hash map** finds an entry in one step.
- A **linked list** remembers the order. Every entry knows its two neighbours, so it can be taken out and put at the
  front without walking through the list.

**Big-O:** `get` and `put` are O(1). Memory is O(size). With only a map, finding the oldest would be O(n). With only
a list, finding a key would be O(n).

## Rules for this cache

- Only **final** answers go in, and only **after the commit**. "Not finished yet" would become a lie one second
  later, and a rolled back answer never happened.
- The request's hash is still compared on a hit. Same key with another amount is a 409, cached or not.
- Nothing is ever changed or removed by hand, because a final answer never changes.

**Limit:** it lives in the memory of one app and is empty after a restart. That is fine: the table is the truth, the
cache only saves a database round trip.

## Where

- Code: `LruCache`, `PaymentService.remember`
- Proved by: `LruCacheTest`, which compares every step with Java's own `LinkedHashMap`
