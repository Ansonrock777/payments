---
paths:
  - "**/db/migration/**"
---
# Migration rules
- Never edit a committed migration. Add a new V<n>__description.sql.
- LF line endings.
- Migrations run as the owner role. The app role has no DELETE or TRUNCATE; grant UPDATE per table.
- Ask before dropping a table or column, or deleting data.
