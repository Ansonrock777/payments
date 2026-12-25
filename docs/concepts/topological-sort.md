# Topological sort

Put things in an order in which everything comes after what it waits for.

**Example:** "Compare" waits for "upload", and "upload" waits for "get the file". The only right order is: get the
file, upload, compare.

## Hand trace (Kahn's algorithm)

Count for each job how many others it still waits for. Then: take one with 0, and cross it off everybody's list.

| Step | Get file | Upload | Compare | Take |
|---|---|---|---|---|
| Start | 0 | 1 | 1 | Get file |
| 1 | done | **0** | 1 | Upload |
| 2 | done | done | **0** | Compare |

**A circle (E37):** A waits for B, and B waits for A. Both counts are 1. Nobody has 0, so nothing can be taken, and two
things are left over. That is how we notice it. We refuse the whole group and store nothing.

**Big-O:** O(jobs + links). Every job is taken once and every link is crossed off once.

## Who does what

- The **sort** decides the order in which jobs are *stored*, and refuses circles.
- The **database** decides when a job may *run*: only when everything it waits for is `DONE`
  ([leases](leases-and-skip-locked.md)).

**Limit:** if a job is dead, everything after it waits until staff retries it. That is on purpose: a refund must not
reach the ledger before its capture.

## Where

- Code: `TopologicalSort`, `JobRepository.addAll`
- Proved by: `TopologicalSortTest` (also compared with a slow, simple circle check on random graphs),
  `JobGraphTest` (T9)
