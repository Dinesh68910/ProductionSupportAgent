# Task 5: Save tickets and reply

| Step | Status |
|---|---|
| 5.1 Create the `tickets` table, entity and repository | Done |
| 5.2 Save each new email as a ticket | Done |
| 5.3 Reply to the sender | Done |
| 5.4 Add follow-up emails to the ticket | Done |

---

# Step 5.1: The tickets table

## Goal

Create the place where tickets are stored, and the Java classes that save and read them.
Step 5.2 connects the emails to it.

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
| `Ticket(...)` | Creates a `NEW` ticket with the current time | Message ID, sender, subject, body | Unsaved ticket | `TicketService.create` | Nothing |
| `Ticket()` | Empty object that JPA fills from a row | None | Empty ticket | JPA only | Nothing |
| `getNumber` | The number people see | None | `TKT-1001` | `EmailHandler`, tests | Not saved yet: `IllegalStateException` |
| `save` (from Spring Data) | Inserts or updates a row | Ticket | Saved ticket with its id | `TicketService.create` | Second ticket for one email: `DataIntegrityViolationException` |
| `existsByMessageId` | Does this email have a ticket? | Message ID | true / false | `TicketService.hasTicketFor` | Database unavailable |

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

---

# Step 5.2: Save each new email as a ticket

## Goal

One email becomes one ticket: `NEW`, with the next number. Also after a restart.

## Run it

```powershell
.\mvnw.cmd spring-boot:run
```

Result with the real test inbox (3 emails), on a temporary database:

```text
First start:   TKT-1001 created: ...
               TKT-1002 created: ...
               TKT-1003 created: ...
Second start:  no new tickets
```

**The first start turns every email of the last 3 days into a ticket**, including automatic ones such as
Google's security alerts. That is expected: only the *reply* to automatic emails is forbidden (step 5.3).

See your tickets:

```powershell
& "C:\Program Files\PostgreSQL\16\bin\psql.exe" -h localhost -U support_agent -d support_agent -c "SELECT id, status, sender, subject FROM tickets ORDER BY id"
```

## Flow

```text
Timer, every 30 seconds
  --> InboxReader.readEmails()
        for each email of the last 3 days:
          InboxPollingConfig.isNew()
            --> TicketService.hasTicketFor(messageId)     asks the database
                  |-- true  --> skip, without downloading it
                  |-- false --> download, clean the text
  --> split()                                             one email at a time
  --> EmailHandler.handle(email)
        --> TicketService.hasTicketFor()                  two copies in one check?
        --> TicketService.create()
              --> new Ticket(...)                         status NEW
              --> TicketRepository.save()                 the database gives the id
        --> log "TKT-1001 created"
        |-- error --> logged; the next check tries this email again
```

## Classes and methods

| Class | Job |
|---|---|
| `EmailHandler` (new) | Decides what happens with one email. Replies and follow-ups come here next |
| `TicketService` (new) | The ticket actions other packages may use |
| `ProcessedEmails` (removed) | The in-memory list; the database does this job now |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `EmailHandler.handle` | Creates a ticket if there is none | `IncomingEmail` | None | `inboxFlow` | Nothing leaves it: errors are logged |
| `TicketService.hasTicketFor` | Does this email have a ticket? | Message ID | true / false | `isNew`, `handle` | Database unavailable |
| `TicketService.create` | Saves a `NEW` ticket | Message ID, sender, subject, body | Saved `Ticket` | `handle` | Database unavailable, duplicate email |

Tests:

| Test | Proves |
|---|---|
| `EmailToTicketTests.createsOneTicketAndOneReplyPerEmail` | The whole path works, and many checks still give one ticket |
| `EmailHandlerTests.ignoresEmailThatHasTicket` | A second copy gives no second ticket |
| `EmailHandlerTests.doesNotPassErrorsOn` | One failing email does not stop the others |

## Decisions worth knowing

1. **`ticketing` knows nothing about emails.** `create` takes plain text values, so tickets could later
   come from a web form too. The dependency goes one way: `email` --> `ticketing`.
2. **Saving the ticket is also what marks the email as handled.** It is one action, so a crash cannot
   leave an email marked as handled without a ticket.
3. **If the database is down**, the check fails, is logged, and runs again 30 seconds later. No email is lost.
   But an email older than `lookback-days` (3) is no longer looked at.
4. **The body is no longer written to the console.** It may hold private information; it is in the table.
5. **The invisible "zero" character is removed** from subject and body. PostgreSQL cannot store it, so one
   such email would fail on every check.

## AI topics covered

No model is called yet.

### 1. Durable state
An agent works in several stages: ticket, reply, analysis, suggestion. Its progress must survive a crash
or restart. The ticket row holds that progress; in Task 7 the analysis results are added to it.
**In the code:** `TicketService.hasTicketFor`

### 2. Isolating failures
A model call can be slow or fail. One bad item must never stop the whole agent. The same pattern is used
for AI errors in Task 7.
**In the code:** the `catch` in `EmailHandler.handle`

## Try it yourself

1. Send an email to the test address. A line `TKT-... created` appears within about 30 seconds.
2. Restart the app: no ticket is created twice.
3. Stop the PostgreSQL service while the app runs, send an email, and start the service again.
   The ticket is created on a later check.

## Check yourself

1. **Where does the app remember handled emails now?** In the `tickets` table, by `message_id`.
2. **Why does `handle` catch errors?** So the other emails in the same check are still handled.
3. **When is a failed email tried again?** On the next check, because it still has no ticket.
4. **Why check `hasTicketFor` twice?** The first avoids a download; the second catches two copies in one check.

---

# Step 5.3: Reply to the sender

## Goal

A person who sends an email gets one reply: `[TKT-1001] ticket created`. Programs never get a reply.
The reply appears **inside the sender's own conversation**, not as a separate email.

## Run it

```powershell
# With real replies
.\mvnw.cmd spring-boot:run

# Tickets only, no emails sent
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--reply.enabled=false"
```

**Every new ticket from a person sends a real email.** On the very first start, this includes the emails
of the last 3 days. Emails that already have a ticket never get a reply later.

## Flow

```text
InboxReader.toEmail(message)
  --> AutomaticEmailDetector.isAutomatic()        headers and sender --> IncomingEmail.automatic

EmailHandler.handle(email)
  --> TicketService.create()                      the ticket is saved first
  --> TicketReplySender.sendTicketCreated()
        --> reasonNotToReply()
              |-- replies turned off?             --> log, stop
              |-- automatic email?                --> log, stop
              |-- the agent's own address?        --> log, stop
              |-- subject contains [TKT-...]?     --> log, stop
              |-- more than 5 tickets this hour?  --> log, stop
              |-- none of these
                    --> createReply()
                    --> JavaMailSender.send()     smtp.gmail.com, encrypted
                    |-- error --> log; the ticket stays
```

## How the reply joins the conversation

The first version used the subject `[TKT-1001] ticket created`. Gmail showed it as a separate conversation,
because it groups emails only when **both** of these match:

| What | Example | In `createReply` |
|---|---|---|
| Hidden headers that name the earlier email | `In-Reply-To: <abc@mail.gmail.com>` | `In-Reply-To`, `References` |
| The same subject | `Hey` --> `Re: Hey` | `replySubject` |

So the ticket number is now the first line of the text, not the subject.

## The text of the reply

The wording is in two files. Change them freely, without touching Java:

| File | Used by |
|---|---|
| `src/main/resources/mail/ticket-created.html` | Most mail programs: with layout |
| `src/main/resources/mail/ticket-created.txt` | Mail programs that show only text |

`{{number}}` and `{{sender}}` are filled in by `fill`. The name comes from `reply.sender-name` in
`application.yml`. Keep the content of both files the same, and restart the app after a change.

## Why loop protection matters

```text
Without protection:
  someone on holiday writes --> we reply --> their out-of-office program replies
  --> new ticket, we reply --> it replies again --> ... for ever
```

There are five layers, because no single one catches everything:

| Layer | Stops |
|---|---|
| Hidden headers, such as `Auto-Submitted` and `List-Unsubscribe` | Out-of-office messages, newsletters, delivery errors |
| Sender names, such as `no-reply@` | Programs that forget the headers |
| Own address | The agent talking to itself |
| `[TKT-...]` in the subject | Answers that already belong to a ticket |
| At most 5 replies per person per hour (`reply.max-per-hour`) | Everything the other layers miss |

Our own reply also carries `Auto-Submitted: auto-replied`, so other well-behaved programs do not answer us.

## Classes and methods

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `AutomaticEmailDetector.isAutomatic` | Was this sent by a program? | Message, sender | true / false | `InboxReader.toEmail` | Damaged email |
| `isProgramAddress` | Recognizes `no-reply@` and similar | Sender | true / false | `isAutomatic` | Nothing |
| `TicketReplySender.sendTicketCreated` | Sends the reply if allowed | Ticket number, email | None | `EmailHandler.handle` | Nothing leaves it: errors are logged |
| `reasonNotToReply` | The rules | Email | A reason, or null | `sendTicketCreated` | Database unavailable |
| `readTemplate` | Reads a wording file at startup | Path | Text | Constructor | Missing file: the app does not start |
| `fill` | Puts in the ticket number and our name | Template, number | Text | `createReply` | Nothing |
| `replySubject` | `Hey` becomes `Re: Hey`; removes line breaks | Subject | Subject | `createReply` | Nothing |
| `TicketService.countLastHour` | Tickets of one person in the last hour | Sender | Number | `reasonNotToReply` | Database unavailable |
| `createReply` | Builds the message | Ticket number, email | `MimeMessage` | `sendTicketCreated` | Broken sender address |

`JavaMailSender` comes from Spring, set up by `spring.mail` in `application.yml`.

Tests:

| Test class | Proves |
|---|---|
| `AutomaticEmailDetectorTests` | Which headers and addresses count as automatic, and that people do not |
| `TicketReplySenderTests` | Every rule above, and that errors do not stop the agent |
| `EmailToTicketTests` | The whole path: one reply to a person, none to `no-reply@` |

All use a fake mail server or a stand-in. No test sends a real email.

## Decisions worth knowing

1. **Save first, reply second.** Nobody is told about a ticket that does not exist.
2. **A failed reply is not tried again.** The ticket is safe, but the sender hears nothing, so look for
   `the reply to ... failed` in the log. Trying again could send the same reply twice.
3. **The reply never repeats the email's body.** Sender addresses can be faked. Otherwise someone could use
   the agent to deliver their own text to a stranger. The subject must be repeated for the conversation,
   so a faked email could still deliver a subject line. Normal mail programs have the same weakness.
4. **Line breaks are removed from the subject.** In a raw email, a line break in the subject could start a
   new header, such as `Bcc:`, and send our reply to other people.

## Limits

- An answer to our reply still becomes a new ticket. Step 5.4 adds it to the existing one.
- A fully disguised program can still get up to 5 replies per hour.
- A person who sends more than 5 new emails in an hour gets tickets for all, but no more replies that hour.

## AI topics covered

No model is called yet.

### 1. The first action
Until now the agent only observed and remembered. This is its first *act* that other people notice, and it
cannot be undone. That is why its rules are strict.
**In the code:** `TicketReplySender`

### 2. Guardrails in code
Whether an email may be sent is decided by plain Java rules, not by a model. Rules give the same answer
every time and can be tested. Task 9 uses the same idea: the model suggests, code and people decide.
**In the code:** `reasonNotToReply`

### 3. Loop prevention
Agents can trigger themselves or each other. Every agent needs a way to stop.
**In the code:** `AutomaticEmailDetector`, and the `Auto-Submitted` header in `createReply`

## Try it yourself

1. Send an email from your own account. You get one reply, and the log shows `reply sent to`.
2. Start with `--reply.enabled=false` and send another. You get a ticket, but no reply.
3. In Gmail, open the reply and choose "Show original". Find `Auto-Submitted: auto-replied`.

## Check yourself

1. **Why is the ticket saved before the reply is sent?** So that the reply is always true.
2. **What would happen without loop protection?** Two programs could answer each other for ever.
3. **Why five layers?** Some programs forget the headers, so one check is not enough.
4. **Why not let AI decide whether to reply?** The rule is simple and must never be wrong by chance.

---

# Step 5.4: Add follow-up emails to the ticket

## Goal

When someone answers our reply, the answer is added to their ticket instead of creating a new one.

## Run it

```powershell
.\mvnw.cmd spring-boot:run
```

1. Send an email to the test address and wait for the reply in the same conversation.
2. Press "Reply" in that conversation. The log shows `TKT-...: follow-up added from ...`.
3. See the stored answers:

```powershell
& "C:\Program Files\PostgreSQL\16\bin\psql.exe" -h localhost -U support_agent -d support_agent -c "SELECT ticket_id, sender, left(body, 60) AS body FROM ticket_messages ORDER BY id"
```

## Flow

```text
EmailHandler.handle(email)
  --> TicketService.hasTicketFor()          already saved? --> stop
  --> TicketService.addFollowUp()
        1. same conversation?               References header names the email of a ticket
        2. if not: number in the subject?   findByNumberIn("TKT-1001 still down") --> ticket 1001
        found, and the same sender?
              |-- yes --> save a TicketMessage --> log, no reply, stop
              |-- no  --> empty
  --> empty: TicketService.create() and reply, as in steps 5.2 and 5.3
```

| Email | Sender | Result |
|---|---|---|
| Answer in the conversation of TKT-1001 | Same person | Added to TKT-1001 |
| New email, subject `TKT-1001 still down` | Same person | Added to TKT-1001 |
| Answer in the conversation of TKT-1001 | Someone else | New ticket |
| Subject `TKT-9999` (does not exist) | Anyone | New ticket |
| New email, subject `Error 502` | Anyone | New ticket |

**What is `References`?** When you press "Reply", your mail program adds a hidden list with the IDs of the
earlier emails. The first email's ID is saved in `tickets.message_id`, so the answer leads us to the ticket.

## The new table

One ticket has many messages. The first email stays in `tickets`; later ones go to `ticket_messages`.

| Column | Meaning |
|---|---|
| `ticket_id` | The ticket. `REFERENCES`: it must exist |
| `message_id` | ID of the follow-up email. `UNIQUE`: it is added only once |
| `sender`, `body`, `created_at` | From the email, and when it was saved |

It is created by `V2__create_ticket_messages.sql`. `V1` stays unchanged, because it has already run.

## Classes and methods

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `TicketService.addFollowUp` | Adds the email if it is a follow-up | Message ID, sender, subject, body, references | The ticket, or empty | `EmailHandler.handle` | Database unavailable |
| `InboxReader.referencesOf` | Reads the IDs of the earlier emails | Message | List of IDs, often empty | `toEmail` | Damaged email |
| `TicketService.findByNumberIn` | Finds the ticket named in a text | Subject | The ticket, or empty | `addFollowUp` | Database unavailable |
| `TicketService.hasTicketFor` (changed) | Now also looks at follow-ups | Message ID | true / false | `isNew`, `handle` | Database unavailable |
| `TicketMessageRepository.findByTicketIdOrderById` | Messages of a ticket, oldest first | Ticket id | List | Tests now, details page in Task 6 | Database unavailable |

Tests:

| Test | Proves |
|---|---|
| `TicketServiceTests.addsFollowUpOfSameConversation` | A normal answer finds its ticket without a number |
| `TicketServiceTests.addsFollowUpOfSamePerson` | The number is found in different subjects |
| `TicketServiceTests.refusesFollowUpOfStranger` | Knowing the number and the conversation is not enough |
| `TicketServiceTests.ignoresSubjectWithoutKnownNumber` | Wrong and impossible numbers are harmless |
| `EmailHandlerTests.addsFollowUpToTicket` | No new ticket and no reply |
| `EmailToTicketTests` | The whole path, from first email to follow-up |

## Decisions worth knowing

1. **The sender must match.** Ticket numbers are easy to guess.
2. **A stranger's email is not lost.** It becomes its own ticket, for a person to look at.
3. **A follow-up gets no reply.** The sender already knows the number, and it keeps loops impossible.

## Limits

- A colleague who answers in the same conversation gets a separate ticket with its own number.
- A sender address can be faked, so the check is not perfect. Gmail filters many fakes, not all.
- The body of an answer usually includes the older quoted text.

## AI topics covered

No model is called yet.

### 1. Conversation context
A follow-up such as "it works again" means nothing alone. Keeping all messages under one ticket gives the
model the whole story later, instead of separate pieces.
**In the code:** `TicketMessage`, `findByTicketIdOrderById`

### 2. Protecting the agent's memory
Whatever is stored in a ticket will later be read by the model. If anyone could write into any ticket, they
could plant false information there. This is called *memory poisoning*. The sender check is a first defence.
**In the code:** the `filter` in `addFollowUp`

### 3. Rules before AI
A model could guess which ticket an email belongs to. The conversation headers are exact, fast and free.
Use a model only where simple rules are not enough.
**In the code:** `addFollowUp`

## Try it yourself

1. Send a **new** email with the subject `TKT-1003 more details` (use your number). It is added to that ticket.
2. In Gmail, open the reply and choose "Show original". Find `In-Reply-To` and `References`.
3. In `addFollowUp`, remove the `.filter(...)` and run `TicketServiceTests`. See which test fails, then
   put it back.

## Check yourself

1. **Why a second table?** One ticket can have any number of follow-ups.
2. **Why V2 and not a change in V1?** V1 has already run; Flyway would refuse the changed file.
3. **Why check the sender?** So that a stranger cannot write into someone's ticket.
4. **Why must `hasTicketFor` look in both tables?** Otherwise a follow-up would be read again on every check.
