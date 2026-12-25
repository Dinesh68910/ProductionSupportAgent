# Task 6: Build the ticketing app

| Step | Status |
|---|---|
| 6.1 Users table and login for two admins | Done |
| 6.2 Ticket list with status filter and number search | Done |
| 6.3 Ticket details with status, assignment and solution | Done |

---

# Step 6.1: Login for two admins

## Goal

Dinesh and Roja can log in with a browser. Nobody else can open any page.

## Run it

```powershell
# 1. Once: choose the email address and first password of both admins
powershell -ExecutionPolicy Bypass -File scripts\set-admin-logins.ps1

# 2. Close and reopen VS Code, then start the app
.\mvnw.cmd spring-boot:run

# 3. Open http://localhost:8080 and log in

# 4. When both logins work: remove the saved passwords, only the hashes are needed now
powershell -ExecutionPolicy Bypass -File scripts\set-admin-logins.ps1 -Clear
```

The log shows `Login created for Dinesh` and `Login created for Roja`, only at the first start.

## Flow

```text
App starts
  --> Flyway runs V3__create_users.sql
  --> AdminCreator.run()
        for each admin in application.yml:
          no email address?      --> warning, continue
          login already exists?  --> nothing to do
          password unsuitable?   --> warning, continue
          otherwise              --> PasswordEncoder.encode() --> save AppUser

Browser opens /
  --> pageSecurity: logged in? no --> /login --> LoginController.login() --> login.html

Browser sends the form (POST /login, handled by Spring Security)
  --> userDetailsService: find the user by email
  --> compare the typed password with the BCrypt hash
        |-- wrong --> /login?error
        |-- right --> / --> LoginController.home() --> ticket list (step 6.2)
```

## Classes and methods

All are in the package `ticketing.login`.

| Class | Job |
|---|---|
| `AppUser`, `AppUserRepository` | One row of `users`, and finding it |
| `AdminProperties` | Reads the `admin` section of `application.yml` |
| `AdminCreator` | Creates missing logins at startup |
| `SecurityConfig` | Who may open what, and how passwords are checked |
| `LoginController` | Shows the login page and leads to the first page |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `AdminCreator.run` | Handles each admin | None used | None | Spring, after startup | Database unavailable |
| `createIfMissing` | Creates one login | Admin settings | None | `run` | Bad settings: only a warning |
| `isAcceptable` | Checks the password length | Password | true / false | `createIfMissing` | Nothing |
| `SecurityConfig.pageSecurity` | Rules for all pages | `HttpSecurity` | Filter chain | Spring at startup | Nothing |
| `passwordEncoder` | Creates and checks hashes | None | BCrypt encoder | Spring at startup | Nothing |
| `userDetailsService` | Finds a user for the login | Email address | User with hash and role | Spring Security, at each login | Unknown user: login refused |
| `LoginController.login` | Shows the form | None | `login` page | Browser | Nothing |
| `LoginController.home` | Leads to the ticket list | None | Redirect to `/tickets` | Browser | Nothing |

Tests:

| Test class | Proves |
|---|---|
| `LoginTests` | Visitors reach only the login page, both admins can log in, wrong logins fail, only hashes are stored |
| `AdminCreatorTests` | Missing or bad settings create no login, and do not stop the app |

## Decisions worth knowing

1. **Hash, not encryption.** A hash cannot be turned back into the password. The login hashes the typed
   password again and compares. Even someone who steals the table does not have the passwords.
2. **BCrypt is slow on purpose,** and adds random *salt*: two people with the same password get different hashes.
3. **Every page is closed unless we open it.** A page added later cannot be forgotten.
4. **Same message for a wrong password and an unknown address.** Otherwise people could test which
   addresses exist.
5. **CSRF token.** Each form has a hidden random value. Another website cannot know it, so it cannot send
   forms in your name. `th:action` adds it.
6. **A restart never changes a password,** even when the environment variable has a new value.
7. **Email addresses are not in `application.yml`,** because the code is also on GitHub.

## Limits

- There is no page to change a password. To set a new one, delete that user's row, run
  `set-admin-logins.ps1` again and restart.
- Repeated wrong logins are not blocked. The app only accepts connections from this laptop, so that is
  acceptable now. It must be added before the app is opened to a network.
- Both admins have the same rights.

## AI topics covered

No model is called yet. This step prepares the *human in the loop*.

### 1. Who approves?
In Task 10 a person approves each AI suggestion, and the app records who did it. That record is only worth
something if we know who is logged in.
**In the code:** the `Principal` in `CurrentUserName.userName` (step 6.2)

### 2. Closed by default
The rule "nothing is allowed unless we allow it" also suits AI agents. In Task 9 the model may only use the
tools we give it.
**In the code:** `anyRequest().hasRole("ADMIN")`

## Try it yourself

1. Open http://localhost:8080/anything without logging in. You land on the login page.
2. Look at the hashes:
   `& "C:\Program Files\PostgreSQL\16\bin\psql.exe" -h localhost -U support_agent -d support_agent -c "SELECT email, password_hash FROM users"`
3. In `login.html`, change `th:action` to `action` and log in. It fails, because the CSRF token is
   missing. Then change it back.

## Check yourself

1. **Can we look up a forgotten password?** No, only the hash is stored.
2. **Who handles `POST /login`?** Spring Security, not our controller.
3. **Why does a new page need a login automatically?** `anyRequest()` covers every page not named before it.
4. **Why may the environment variables be removed later?** They are used only to create the login.

---

# Step 6.2: Ticket list with status filter and number search

## Goal

After the login you see all tickets, newest first. You can show one status only, or find a ticket by its number.

## Run it

```powershell
.\mvnw.cmd spring-boot:run
# Open http://localhost:8080 and log in
```

| Address | Shows |
|---|---|
| `/tickets` | All tickets, 20 on a page |
| `/tickets?status=NEW` | Only new tickets |
| `/tickets?number=TKT-1001` | One ticket; `1001` works too |

## Flow

```text
Browser opens /tickets?status=NEW
  --> pageSecurity: logged in? (step 6.1)
  --> CurrentUserName.userName(): name for the top bar
  --> TicketController.list(status, number, page)
        |-- a number was typed --> TicketService.findByNumber() --> findById()
        |-- otherwise          --> TicketService.list()
                                     |-- no status --> findAll(page)
                                     |-- status    --> findByStatus(status, page)
  --> tickets.html draws the table
```

## Classes and methods

| Class | Job |
|---|---|
| `TicketController` | Reads the address and chooses what to show |
| `TicketService` | Finds the tickets |
| `TicketStatus` | Now `NEW`, `IN_PROGRESS` and `RESOLVED`, each with a label for people |
| `CurrentUserName` | Gives every page the name of the logged-in user |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `TicketController.list` | Prepares the list page | `status`, `number`, `page` | `tickets` page | Browser | Unknown status: error 400 |
| `TicketService.list` | One page of tickets | Status or null, page | `Page<Ticket>` | `TicketController.list` | Database unavailable |
| `TicketService.findByNumber` | Finds one ticket | Typed text | Ticket or empty | `TicketController.list` | Not a number: empty |
| `TicketRepository.findByStatus` | Reads one status | Status, page | `Page<Ticket>` | `TicketService.list` | Database unavailable |
| `CurrentUserName.userName` | Finds the user's name | `Principal` | Name, or null on the login page | Spring, before each controller method | Database unavailable |
| `TicketStatus.getLabel` | Text for people | None | `In progress` | `tickets.html` | Nothing |

Tests:

| Test class | Proves |
|---|---|
| `TicketControllerTests` | List, filter, search and pages work; HTML from an email is shown as plain text |
| `TicketServiceTests` (extended) | Accepted number formats, order and page size |

## Decisions worth knowing

1. **The filter is in the address.** You can bookmark or send `/tickets?status=NEW`, and Back works.
2. **A number search ignores the status.** Someone who types a number wants that ticket, wherever it is.
3. **20 tickets on a page.** The database sends only those, so the page stays fast with thousands of tickets.
4. **`th:text`, never `th:utext`.** `th:text` turns `<` into `&lt;`. A script in a subject is shown and does not run.
5. **No migration.** `status` is a text column, so new values fit without changing the table.

## Limits

- The search finds numbers only, not words. Searching by meaning comes in Task 8.
- The page does not refresh itself. Press F5 to see new tickets.

## AI topics covered

No model is called yet, but two ideas return later.

### 1. Exact search compared with search by meaning
`findByNumber` finds exactly what you type, or nothing. That is right for a number. It would fail for a problem:
"cannot sign in" and "login fails" share no word. Task 8 finds such pairs with embeddings.

| Search | Good for | Added in |
|---|---|---|
| Exact | Numbers, IDs, status | This step |
| By meaning (semantic) | Problem descriptions | Task 8 |

**In the code:** `TicketService.findByNumber`

### 2. Untrusted text on the way out
Email text comes from strangers, so it must be harmless wherever it is used. Here it could attack the browser;
in Task 7 it could try to give orders to the model. AI answers will be shown on these pages too, and they
get the same treatment: a model can repeat harmful text that it read in an email.
**In the code:** `th:text` in `tickets.html`, and the test `showsHtmlAsPlainText`

## Try it yourself

1. Search for `1001`, `tkt-1001` and `hello`. The first two find the ticket; the last finds nothing.
2. In `TicketService`, set `TICKETS_PER_PAGE` to 2 and restart. The page links appear. Then change it back.
3. Send a test email with the subject `<b>Hello</b>`. The list shows the `<b>` as text.

## Check yourself

1. **Why does the page not load all tickets?** It would get slower with every ticket. `PageRequest` asks for only 20.
2. **How does `NEW` in the address become `TicketStatus.NEW`?** Spring converts it, and answers 400 if no such status exists.
3. **Who puts `userName` in the page?** `CurrentUserName`, before each controller method runs.
4. **Why is exact search not enough for finding similar problems?** People describe the same problem with different words.

---

# Step 6.3: Ticket details with status, assignment and solution

## Goal

Click a ticket number to read its emails, assign it, change its status and write the solution. This finishes Task 6.

## Run it

```powershell
.\mvnw.cmd spring-boot:run
# Open http://localhost:8080, log in and click a ticket number
```

At the first start Flyway runs `V4__add_ticket_work.sql`. Existing tickets stay as they are, with nobody assigned.

## Flow

```text
Browser opens /tickets/1001
  --> TicketController.details() --> find() --> followUpsOf() --> ticket.html

Admin presses Save (POST /tickets/1001)
  --> TicketController.save()
  --> TicketService.update()
        version changed since the page was opened? --> not saved
        no status, or unknown person?              --> not saved
        Ticket.changeWork(): resolved, but no solution? --> not saved
        otherwise --> saveAndFlush()
  --> saved:     redirect to /tickets/1001?saved
  --> not saved: same page, with the reason and the typed text
```

## Classes and methods

| Class | Job |
|---|---|
| `TicketForm` | The values sent from the page |
| `Ticket` | Now also has an assignee, a solution and a version |
| `TicketService` | Checks and saves a change |
| `TicketController` | Shows the page and receives the form |
| `TicketChangeRefusedException` | A rule was broken; its message is for the admin |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `TicketController.details` | Shows a ticket | id | `ticket` page | Browser | Unknown id: error 404 |
| `TicketController.save` | Receives the form | id, `TicketForm` | Redirect, or the page with a reason | Browser | Unknown id: error 404 |
| `TicketService.find` | Finds a ticket | id | Ticket or empty | Controller | Database unavailable |
| `TicketService.followUpsOf` | Reads later emails | Ticket | List, oldest first | Controller | Database unavailable |
| `TicketService.update` | Checks and saves | id, `TicketForm` | None | `save` | Rule broken, or an old version |
| `Ticket.changeWork` | Sets the three values | Status, assignee, solution | None | `update` | Resolved without solution |
| `TicketForm.of` | Fills the form | Ticket | `TicketForm` | `details` | Nothing |

`fragments.html` holds the top bar, so both ticket pages use the same one.

Tests:

| Test class | Proves |
|---|---|
| `TicketControllerTests` | Dinesh assigns and Roja resolves; follow-ups, error messages, unknown ticket |
| `TicketServiceTests` | Saving, the solution rule, unknown person, two people at once |

## Decisions worth knowing

1. **A resolved ticket needs a solution.** Task 8 searches solved tickets. One without a solution would teach the agent nothing.
2. **The version protects work.** Without it, the second person to press Save would silently overwrite the first.
   This is called *optimistic locking*: nobody is blocked, but an old page cannot be saved.
3. **Redirect after saving.** Pressing F5 then loads the page again instead of sending the form twice.
4. **A failed save keeps your text.** A long solution should never be lost to an error message.
5. **V4, not a changed V1.** V1 has already run on your database, and Flyway refuses edited files.

## Limits

- The ticket shows its current values, but not who changed what and when.
- A follow-up email on a resolved ticket is added, but the ticket stays resolved.
- The sender gets no email when the ticket is resolved.

## Done when

"Both admins can log in, and Dinesh can assign a ticket that Roja resolves."
The test `dineshAssignsAndRojaResolves` checks the second part, and `LoginTests.acceptsBothAdmins` the first.

## AI topics covered

No model is called yet. This page is where people and the AI will work together.

### 1. Human in the loop
In Task 10 the AI's suggested fix appears on this page, and a person approves or rejects it. The AI writes a
suggestion; only a person's click changes the ticket.
**In the code:** `TicketController.save` is reached only through the form

### 2. The knowledge base starts here
A *knowledge base* is the text an AI may look things up in. Ours will be the solved tickets: problem plus
solution. The quality of the AI's suggestions depends on the solutions you write here.

| Solution text | Useful later? |
|---|---|
| "Fixed" | No |
| "Disk of the payment server was full. Deleted old logs and restarted it." | Yes |

**In the code:** the solution rule in `Ticket.changeWork`

### 3. Rules belong in code, not in the model
The rule "resolved needs a solution" is checked by Java, for everybody. When the AI fills in values later, it
passes the same check. A prompt can ask a model to follow a rule; only code guarantees it.
**In the code:** `TicketService.update`

## Try it yourself

1. Set a ticket to Resolved without a solution and save. Read the message.
2. Open the same ticket in two browser tabs. Save in the first, then in the second. The second is refused.
3. Log in as Dinesh in a normal window and as Roja in a private window. Assign a ticket and resolve it.

## Check yourself

1. **Why is the version in a hidden field?** It tells the server which state of the ticket you saw.
2. **Why does `save` redirect?** So that F5 does not send the form again.
3. **Why must a resolved ticket have a solution?** Task 8 finds solved tickets to suggest their solutions.
4. **Could we write that rule in a prompt instead?** Not safely. A model may ignore it; Java code does not.
