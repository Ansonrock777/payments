---
paths:
  - "fake-bank/**"
---
# Fake bank rules
- Faults are chosen by the test or by a seed, never plain random.
- Keep the charge count per payment, so a test can check "charged once" at the bank.
- A repeated bank key returns the first result.
- State is in memory. Restarting the bank loses it.
