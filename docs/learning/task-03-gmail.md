# Task 3: Connect Gmail

| Step | Status |
|---|---|
| 3.1 Test account, app password, environment variables | Done |
| 3.2 Connect to the inbox with IMAP | Done |

---

# Step 3.1: Save the mail settings

## Goal

Let the app read the test mailbox without writing any password in the project.

## Run it

```powershell
powershell -ExecutionPolicy Bypass -File scripts\set-mail-settings.ps1          # save
powershell -ExecutionPolicy Bypass -File scripts\set-mail-settings.ps1 -Check   # look, password hidden
```

Then **close and reopen VS Code and PowerShell**. A program reads environment variables only when
it starts.

## Flow

```text
You paste the app password (hidden)
  --> Read-AppPassword removes spaces and checks for 16 letters
  --> saved as MAIL_USERNAME and MAIL_PASSWORD for your Windows user
  --> application.yml reads ${MAIL_USERNAME} and ${MAIL_PASSWORD} (step 3.2)
  --> Gmail
```

## Methods

| Function | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `Read-AppPassword` | Asks for the password without showing it | What you paste | 16 letters | Script body | Normal Gmail password used by mistake |
| `Show-MailSettings` | Shows whether both are saved | None | Text on screen | Script body | Nothing |

## App password and normal password

| | Normal password | App password |
|---|---|---|
| Opens | The whole Google account | Mail access for an app |
| Works with 2-Step Verification from an app | No | Yes |
| If it leaks | Change it everywhere | Delete it; nothing else changes |

An environment variable keeps the password out of the code and git. It is not encrypted: programs
running as your Windows user can read it. That is fine for a test account; real companies use a
secret manager, such as Azure Key Vault or AWS Secrets Manager.

## AI topics covered

**None directly.** This prepares for the AI part:

- The mailbox is the agent's **input**. Everything the AI analyzes in Task 7 starts here.
- **Least access:** an agent should hold only the access it needs. Here that is one test mailbox, never
  your personal one.
- Secrets must never be put into a prompt. The model does not need them, and it could repeat them.

## Try it yourself

1. Run the script with a wrong password such as `hello`. It refuses, and saves nothing.
2. Run it with `-Check` before and after saving.

## Check yourself

1. **Why reopen VS Code?** It read the environment variables when it started.
2. **Why not put the password in `application.yml`?** That file is saved in git.
3. **What do you do if the app password leaks?** Delete it in the Google account and create a new one.

---

# Step 3.2: Connect to the inbox

## Goal

Prove that the app can log in to Gmail. It only counts the messages; reading them is Task 4.

## Run it

```powershell
.\mvnw.cmd spring-boot:run
```

Real result:

```text
Started SupportAgentApplication in 2.176 seconds
Connected to inbox of <your test address>: 2 messages
```

A new Gmail account usually already contains welcome emails from Google.

## Flow

```text
The app has started
  --> Spring calls InboxConnectionCheck.run()
        --> countMessages()
              --> connectionSettings()        10-second limits
              --> store.connect()             log in to imap.gmail.com, port 993, encrypted
              --> folder.open(READ_ONLY)      nothing in the mailbox can change
              --> getMessageCount()
              --> folder and connection are closed
        |-- worked       --> "Connected to inbox of ...: 2 messages"
        |-- wrong login  --> "The mail server refused the login..."
        |-- other error  --> "Cannot read the inbox at ..."
  --> the app keeps running in all three cases
```

IMAP is the protocol for **reading** mail. SMTP is for **sending**, used in Task 5.

## Methods

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `InboxConnectionCheck.run` | Checks once at startup and logs the result | Startup arguments (not used) | None | Spring, after startup | Mail errors are logged, not thrown |
| `InboxConnectionCheck.countMessages` | Logs in and counts messages | Settings | Number of messages | `run`, tests | Wrong password, no internet, unknown folder |
| `InboxConnectionCheck.connectionSettings` | Sets the time limits | Protocol name | `Properties` | `countMessages` | Nothing |
| `InboxProperties.toString` | Prints the settings without the password | None | Text | Logging | Nothing |

Tests in `InboxConnectionCheckTests` use **GreenMail**, a fake mail server that runs only during
the tests:

| Test | Proves |
|---|---|
| `countsMessages` | Two emails sent, two counted |
| `refusesWrongPassword` | A wrong password gives a login error |
| `hidesPasswordWhenPrinted` | The password does not appear in printed settings |

The Spring Integration Mail library is added here but first used in Task 4, for checking the inbox
every 30 seconds.

## AI topics covered

**No model is used yet.** Three habits here matter for every AI agent:

- **Start read-only.** The agent first gets permission to look, not to change.
- **Expect failure.** An outside service, whether Gmail or an AI model, can be slow or unavailable.
  Time limits and clear messages keep the app running. We do the same for Ollama in Task 7.
- **Test with a fake.** Tests use a fake mail server now, and a fake AI model later, so they are fast
  and give the same result every time.

## Try it yourself

1. Send an email to the test address and start the app again. The count goes up by one.
2. See the wrong-login message without changing your saved password:
   `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--inbox.password=wrong"`
3. Start without the mailbox:
   `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--inbox.enabled=false"`

## Check yourself

1. **Does counting mark emails as read?** No, the folder is opened read-only.
2. **Why does the app keep running if Gmail is down?** The ticket pages should still work.
3. **Why do the tests not use the real Gmail account?** They must work without internet or a password,
   and give the same result each time.
4. **What does `imaps` mean?** IMAP over an encrypted connection.
