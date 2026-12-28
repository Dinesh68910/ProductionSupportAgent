# Task 11: Test and demo

| Step | Status |
|---|---|
| 11.1 Measure with 30 new emails | Done |
| 11.2 Compare with a second model | Left out for now |
| 11.3 Demo script, notes overview and AI word list | Done |

---

# Step 11.1: Measure with 30 new emails

## Goal

How good is the agent with emails that it, and we, have never tested before? The project document asks for four numbers.

## Run it

Ollama must be running. It takes about 5 minutes. Your mailbox and your database are not used.

```powershell
.\mvnw.cmd test "-Dtest=FinalMeasurementTests" "-Dollama=true"
```

## Results of 28 December 2026

Model `qwen2.5:3b`, 50 example tickets, minimum score 0.65.

| Success measure of the project | Result | |
|---|---|---|
| 1. Correct category | **20 of 30** | 67 % |
| 2. Correct fix suggestions | **15 of 21** suggestions | 71 % |
| 3. Right team, when no old ticket fits | **7 of 12** | 58 % |
| 4. Time from email received to ticket created | **23 s** on average, 38 s at most | without Gmail's delivery time |

More details:

| | Result |
|---|---|
| Right old ticket found, when there was one | **18 of 18** |
| Rightly no suggestion, when there was none | 9 of 12 |
| Right urgency | 19 of 30 |
| One ticket and one reply per email | 30 of 30 |

A second run with the same emails gave the same counts (23 s, at most 39 s). The words of four fixes changed a little,
although the temperature is 0.

A program counts the categories, old tickets and teams. **The text of the 21 fixes was judged by reading**, by Claude,
not by a support engineer. So number 2 is an opinion. Please check the table below yourself.

### The 6 wrong or useless fixes

| Email | From | What is wrong |
|---|---|---|
| Will the policy system be off on Sunday night? | TKT-913, right | Only says "check it". The real answer (second Sunday, 1:00 to 5:00) is missing |
| Cover ended by mistake | TKT-929, right | Moves the **policy** to another number. The old solution moved the **payment** |
| Salary comes later than the premium | TKT-934, right | "Check if it is possible". The real answer is: yes, once a year, under Billing, Due date |
| The call center phones are silent | TKT-946, wrong | Another problem |
| Smart card is refused | TKT-938, wrong | Even invents a menu "Trust this device" |
| Folder of the audit team | TKT-906, wrong | A permission in another system. Close, but not the same |

### What the results tell us

1. **The search is the strong part.** Every old ticket was found, although the words were different.
2. **The category is the weak part.** 7 of the 10 mistakes are the same: a problem that is described politely, without
   an error message, becomes `QUESTION`. The urgency then becomes `LOW` as well.
3. **A wrong category gives a wrong team.** Two of the five team mistakes come from it; the other three are wrong
   suggestions.
4. **A wrong category does not stop a right fix.** The search does not use the category (only `OTHER` skips it).

### Compared with step 7.6

| | Practice set, 20 | Check set, 10 | These 30 |
|---|---|---|---|
| Category | 100 % | 90 % | **67 %** |

The prompt was improved with the practice set, so that number is too good. These 30 emails also use more everyday words
and fewer error codes. **The last number is the one to tell other people.**

## Flow

```text
final-emails.yml (30) --> fake mailbox, one email every 2 seconds
                               |
                 the whole app runs with its normal settings:
                 InboxReader --> TicketService --> reply
                 AnalysisJob --> SuggestionJob           (both real models)
                               |
                 wait until every ticket has a fix, a team or "manual review"
                               |
                 compare tickets, analyses and suggestions with the right answers
```

Only the mailbox and the database are replaced. So this measures what a user would get, not one single class.

## Classes and methods

| Class or file (all in `src/test`) | Job |
|---|---|
| `final-emails.yml` | 30 emails with category, urgency, old ticket and team |
| `FinalEmail` | One of them, with the right answers |
| `FinalEmailTests` | Checks the emails without a model: 30, all categories, not used before |
| `FinalMeasurementTests` | Runs the app and counts |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `FinalEmail.readAll` | Reads the file | - | 30 emails | Both tests | A wrong category name |
| `FinalEmail.rightResult` | What the agent should do | - | Old ticket or team | The measurement | - |
| `FinalMeasurementTests.sendAll` | Sends the emails | Emails | Time of each email | The measurement | - |
| `FinalMeasurementTests.finished` | Counts tickets that are ready | - | Number | The measurement | More than 15 minutes: test fails |
| `measuresTheFourSuccessMeasures` | Compares and prints | - | The numbers | You | An email without a ticket or reply |

Tests: 255, of which 244 pass and 11 are skipped, because they need the real models.

## Decisions worth knowing

1. **The answers were written before the AI saw the emails.** Otherwise one is tempted to say "that is also right".
2. **Nothing was improved afterwards.** No prompt, setting or answer. An exam does not count if you change it after
   reading the result.
3. **The test does not fail because of bad AI answers.** At first it did, below 70 % right categories. That number was a
   guess, and the first run was below it. The limit was removed, because this test reports; it does not judge. Only
   "one ticket and one reply per email" must always be right.
4. **The emails are sent two seconds apart.** The app looks every 30 seconds, so the waiting time depends on the moment.

## AI topics covered

### 1. Evaluation from end to end
Testing each part alone is not enough. Here one sees how a mistake travels: wrong category, then wrong team.

### 2. Unseen test data
An AI is only measured honestly with data that nobody used to improve it. After you have looked at the results and
changed something, this set is a practice set too, and you need new emails.

### 3. Several numbers, not one
"The AI is 70 % right" says little. Search 100 %, category 67 %: now we know where to work.

### 4. Who judges a text?
A category can be compared by a program. Whether a fix is useful, only a person who knows the systems can say.

### 5. Small numbers
With 30 emails, one email is 3 %. Do not take 67 % or 70 % as a difference.

## Limits

- Emails, old tickets and answers are invented by the same author (Claude). Real emails are longer and less clear.
- Every matching old ticket was used once. Ten solved tickets about one problem were not tested.
- Gmail's own delivery time is not in the 23 seconds.

## What could help next

Each idea needs new emails to measure it.

| Idea | Why |
|---|---|
| The skipped step 11.2, a stronger model | The category is a decision of the chat model |
| Examples of polite problem reports in the prompt | 7 of the 10 category mistakes |
| A higher minimum score | The 3 wrong suggestions had 0.65 to 0.69, the right ones 0.73 or more. **But** in step 8.4, a minimum of 0.70 lost half of the right tickets. So this is not clear at all |

## Try it yourself

1. Read the 21 fixes in the output. Do you agree with 15?
2. Write five emails from your own work, with the right answers first. Add them to a copy of the file.

## Check yourself

1. **Why is 67 % more honest than 100 %?** The prompt was improved with the emails that gave 100 %.
2. **Why not change the prompt now and run the 30 emails again?** Then they are practice emails, not a test.
3. **Why can the fix be right when the category is wrong?** The search compares the text of the email, not the category.
4. **Why is the average time about 23 seconds?** The app looks into the mailbox every 30 seconds.

---

# Step 11.3: Demo, overview and word list

## Goal

Show the project in five minutes, and find things again later.

| File | For whom |
|---|---|
| [demo-script.md](../demo-script.md) | You, when you present to the manager |
| [README.md](README.md) | You: all learning notes, and which class belongs to which step |
| [ai-glossary.md](ai-glossary.md) | You: the AI words in one simple sentence each |

## Tested

The three demo emails went through the real app with both models, a fake mailbox and a temporary database:

| Time | What happened |
|---|---|
| 0 s | Emails 1 and 2 sent |
| 19 s | Email 1: fix from TKT-924, score 0.73 |
| 25 s | Email 2: no fix, Infrastructure Team |
| | Email 1 approved, email 2 solved, email 3 sent |
| 30 s after sending | Email 3: fix from **TKT-1002**, the ticket solved a moment before, score 0.80 |

The first idea for email 2 was a broken telephone system. The measurement showed that this email gets a **wrong fix**,
so another email is used. A demo shows what works; the results table in the script shows what does not.

One small mistake is visible in the demo: for email 1 the AI writes "502 Bad Gateway", but the email only says
"Bad Gateway".

## "Done when" check of Task 11

*The results are recorded and the demo runs from email to approval.* Both are done.

## Limits

- The rehearsal used a fake mailbox. Practise once with your real Gmail account: delivery takes some seconds more.
- The people in the rehearsal were a script. Practise the speaking yourself with a clock.

## Try it yourself

1. Practise the demo twice. The second time, email 2 finds a fix. Why? The script tells you what to do about it.
