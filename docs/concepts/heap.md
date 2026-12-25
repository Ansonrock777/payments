# Heap

A heap always knows its smallest item. We ask it: "which job is due first?"

**Example:** Jobs are due at 5, 3 and 8 o'clock. The heap answers "3" at once, without looking through all of them.

## The picture

It is a tree in which no child is smaller than its parent. It is stored in a plain list: the children of place `i` are
at `2i+1` and `2i+2`.

```
      1            list:  1  3  2  7  4
     / \           place: 0  1  2  3  4
    3   2
   / \
  7   4
```

## Hand trace

**Add 0:** put it at the end, then swap it with its parent while it is smaller.

| List | What happens |
|---|---|
| 1 3 2 7 4 **0** | At place 5. The parent is at place 2 and holds 2. Smaller, swap |
| 1 3 **0** 7 4 2 | At place 2. The parent holds 1. Smaller, swap |
| **0** 3 1 7 4 2 | At the top. Done |

**Take the smallest (0):** the last item takes its place and sinks, always swapping with the **smaller** child.

| List | What happens |
|---|---|
| **2** 3 1 7 4 | 0 is out, 2 was last. Children are 3 and 1. The smaller is 1, swap |
| 1 3 **2** 7 4 | Place 2 has no children. Done |

**Big-O:** look at the smallest: O(1). Add or take out: O(log n), one path of the tree. For 1,000 jobs that is about 10
swaps. A sorted list would need O(n) to add.

## Edge cases

- **Two jobs for the same instant (E35):** the older job (smaller ID) comes first. Without this rule the order would
  depend on how the tree happens to look.
- **Empty heap:** gives `null`.
- **Swapping with the wrong child:** if 2 above had been swapped with 3, then 3 would sit on top of 1. The test finds it.

**Limit:** a heap finds only the smallest. "Is job 17 in there?" means looking through everything. We never ask that:
see [scheduler](scheduler.md).

## Where

- Code: `MinHeap`, `DueJob.ORDER`
- Proved by: `MinHeapTest`, which compares every step with Java's `PriorityQueue`
