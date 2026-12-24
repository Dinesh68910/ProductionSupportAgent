# Task 5: Save tickets and reply

| Step | Status |
|---|---|
| 5.1 Create the `tickets` table, entity and repository | Done |
| 5.2 Save each new email as a ticket | Next |
| 5.3 Reply to the sender | |
| 5.4 Add follow-up emails to the ticket | |

---

# Step 5.1: The tickets table

## Goal

Create the place where tickets are stored, and the Java classes that save and read them.
Emails are not saved yet. Step 5.2 connects them.

## Run it

```powershell
# 1. Once: save the database password (it is checked first, and never shown)
powershell -ExecutionPolicy Bypass -File scripts\set-database-password.ps1

# 2. Close and reopen VS Code, then start the app
.\mvnw.cmd spring-boot:run
```

Result of the first start, on a temporary test server (shortened):

```text
Migrating schema "public" to version "1 - create tickets"
Successfully applied 1 migration to schema "public", now at version v1
Started SupportAgentApplication
```

On the second start there was nothing left to do:

```text
Schema "public" is up to date. No migration necessary.
```

## Flow

```text
App starts
  --> connect to PostgreSQL       address and login from application.yml, password from DB_PASSWORD
  --> Flyway                      is V1__create_tickets.sql already applied?
        |-- no  --> run it, and write that down in flyway_schema_history
        |-- yes --> skip it
  --> Hibernate                   does the Ticket class match the table? If not, the app stops
  --> Spring Data                 writes the code of TicketRepository
  --> app is ready

Saving a ticket (used from step 5.2)
  new Ticket(...)                 status NEW, no id yet
  --> tickets.save(ticket)        INSERT; the database chooses the id: 1001
  --> ticket.getNumber()          "TKT-1001"
```

## The table

| Column | Meaning |
|---|---|
| `id` | Chosen by the database, starting at 1001 |
| `message_id` | ID of the email. `UNIQUE`: one email can have only one ticket |
| `sender`, `subject`, `body` | From the email |
| `status` | `NEW` for now; later tasks add more |
| `created_at` | When the ticket was created |

## Classes and methods

| Class | Job |
|---|---|
| `Ticket` | One object = one row |
| `TicketStatus` | The allowed statuses |
| `TicketRepository` | Saves and finds tickets |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `Ticket(...)` | Creates a `NEW` ticket with the current time | Message ID, sender, subject, body | Unsaved ticket | Tests now, step 5.2 later | Nothing |
| `Ticket()` | Empty object that JPA fills from a row | None | Empty ticket | JPA only | Nothing |
| `getNumber` | The number people see | None | `TKT-1001` | Tests now, step 5.3 later | Not saved yet: `IllegalStateException` |
| `save` (from Spring Data) | Inserts or updates a row | Ticket | Saved ticket with its id | Tests now, step 5.2 later | Second ticket for one email: `DataIntegrityViolationException` |
| `existsByMessageId` | Does this email have a ticket? | Message ID | true / false | Tests now, step 5.2 later | Database unavailable |

Tests in `TicketRepositoryTests`:

| Test | Proves |
|---|---|
| `savesAndReadsTicket` | All fields survive the trip to the table and back |
| `numbersTicketsInOrder` | Numbers start at 1001 or later and go up by one |
| `hasNoNumberBeforeSaving` | An unsaved ticket never shows "TKT-null" |
| `refusesSecondTicketForSameEmail` | The database blocks duplicates |

`TestDatabase` starts a real, temporary PostgreSQL for the tests. Your own database is never touched.

## Decisions worth knowing

1. **Flyway creates the table, not Hibernate.** The SQL files are a history of every change.
   Never edit a file that has already run: Flyway notices and stops the app. Add `V2__...sql` instead.
2. **The ticket number is not stored.** It is only "TKT-" plus the `id`, so the two can never disagree.
3. **Numbers can have gaps.** A failed save still uses up a number. This is normal in PostgreSQL.
4. **Duplicates are blocked by the database.** A check in Java alone can fail if two checks run at the
   same moment. The `UNIQUE` rule cannot.

## AI topics covered

No model is called in this step. It prepares two things the agent needs.

### 1. Long-term memory
An AI model remembers nothing between two calls. Whatever the agent must know later has to be saved
outside the model. The `tickets` table is that memory: in Task 8 the agent searches solved tickets in it.
**In the code:** `Ticket`, `TicketRepository`

### 2. Idempotency: safe to repeat
An agent works alone and may retry after a crash. Repeating must not create a second ticket.
In step 4.3 the handled IDs were only in memory. Now the database can enforce the rule permanently.
**In the code:** `UNIQUE` on `message_id`

## Try it yourself

1. See the table:
   `& "C:\Program Files\PostgreSQL\16\bin\psql.exe" -h localhost -U support_agent -d support_agent -c "\d tickets"`
2. In `Ticket`, rename the field `sender` to `senderName` and run the tests. Hibernate reports the missing
   column. Then change it back.
3. Start the app twice and compare the Flyway lines.

## Check yourself

1. **Why does `getNumber()` fail before saving?** The database chooses the id during the save.
2. **What stops two tickets for one email?** The `UNIQUE` rule on `message_id`.
3. **How do you add a column later?** With a new file, such as `V2__add_category.sql`.
4. **Who writes the code of `existsByMessageId`?** Spring Data, from the method name.

## If the app does not start

| Message | Fix |
|---|---|
| `password authentication failed` | `DB_PASSWORD` is missing or wrong: run `set-database-password.ps1`, then reopen VS Code |
| `database "support_agent" does not exist` | Run `scripts\01-create-database.sql` (see task-01-setup.md) |
| `Connection refused` | Start the Windows service `postgresql-x64-16` |
