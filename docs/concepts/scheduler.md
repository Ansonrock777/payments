# Scheduler

One thread sleeps until the next job is due. A sooner job wakes it up.

**Example:** The next job is due in 10 minutes, so it sleeps. User 1 pays, and a job for "now" is saved. The
scheduler wakes up at once and runs it. Before, we asked the table every second, even when nothing happened.

## The rule that makes it simple

**The table is the truth. The heap is only a reminder.**

| What happens | Why it is fine |
|---|---|
| The app restarts and the heap is gone | The first thing it does is read the table again |
| A job is cancelled while it is in the heap (E36) | The reminder rings, claiming the job fails, nothing runs |
| The same job is in the heap twice | The second claim fails |
| Another copy of the app adds a job, or a worker dies | The table is read again every 10 seconds |

So we never have to search the heap or remove something from the middle. A [heap](heap.md) could not do that quickly.

## When does it wake up?

1. The first job in the heap is due.
2. A new or repeated job is saved. This is told **after the commit**, or a worker could look for a row it cannot see yet.
3. A job is done, and others were waiting for it.
4. It is time to read the table again.

Jobs that are due later than the next read are not kept. They are found when their time comes, so the heap stays small.

## Limits

- One read brings at most 1,000 jobs. With more, it reads again as soon as those are handed out.
- It runs 4 jobs at a time. Four slow shops can hold up everybody else for up to 7 seconds each.

## Where

- Code: `JobScheduler`, events from `JobRepository`
- Proved by: `JobSchedulerTest`, `SchedulerIT` (the real app, with the regular read switched to once an hour)
