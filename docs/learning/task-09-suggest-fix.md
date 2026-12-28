# Task 9: Suggest a fix or assign a team

| Step | Status |
|---|---|
| 9.1 Suggest a fix from similar solved tickets (RAG) | Done |
| 9.2 Check that the AI used a ticket that was really found | Done |
| 9.3 No similar ticket: assign a team | Done |
| 9.4 Search as a tool: agent compared with our fixed workflow | Done |

---

# Step 9.1: Suggest a fix (RAG)

## Goal

This step connects everything: a new email is analyzed, similar solved tickets are searched, and the AI writes a
suggestion from the old solution. It is saved in the database. The ticket page shows it in Task 10.

## Run it

Ollama must be running, and the demo tickets of step 8.2 must be loaded. Start the app and send an email, for example
sample email 1 or 3 from `docs/sample-insurance-emails.txt`. The log shows:

```text
TKT-1001: analyzed, OUTAGE, HIGH
TKT-1001: fix suggested from TKT-924
```

Open tickets that you already have also get a suggestion. See the results (in `psql` or pgAdmin):

```sql
SELECT ticket_id, state, source_ticket, fix FROM ticket_suggestions ORDER BY ticket_id;
```

Without sending an email, with a temporary database:

```powershell
.\mvnw.cmd test "-Dtest=RealSuggestionTests#suggestsFix" "-Dollama=true"
.\mvnw.cmd test "-Dtest=RealSuggestionTests#suggestsFix" "-Dollama=true" "-Dsubject=App problem" "-Dbody=The mobile app only shows a turning wheel"

# All 25 test emails, about two minutes
.\mvnw.cmd test "-Dtest=RealSuggestionTests#measuresSuggestions" "-Dollama=true"
```

Real result of the first one:

```text
New email: Renewal payments failing on website
...only a white page with "Bad Gateway" appears.

  From TKT-924: Check if the payment service has stopped because its server disk is full of old log files.
  If so, delete the old logs and restart the payment service.
```

## Flow

```text
new email --> ticket --> reply                                    Tasks 4 and 5
                |
AnalysisJob --> AnalysisService --> analysis saved (DONE)         Task 7
                |
SuggestionJob.suggestForNextTicket()     every 5 seconds          NEW
        |
SuggestionService.suggestNext()
        |  do all solved tickets have their numbers?  no --> wait
        |
FixSuggester.suggest(ticket)
        |
        1. FIND      SimilarTicketSearch.findSimilar()            Task 8
        |               nothing similar --> NO_MATCH, the chat model is not asked
        2. ADD       old problems + solutions go into the prompt
        |
        3. WRITE     FixAdvisor.suggest() --> qwen2.5:3b
        |
saved in ticket_suggestions: SUGGESTED, source_ticket, fix
```

## Classes and methods

| Class or file | Job |
|---|---|
| `FixAdvisor` | AI Service: the call to the chat model |
| `SuggestedFix` | The answer: old ticket number and fix |
| `suggest-fix-system.txt`, `suggest-fix-user.txt` | The prompt |
| `FixSuggester` | The three steps find, add, write |
| `SuggestionService` | Which ticket is next, saving, trying again |
| `SuggestionJob` | The timer |
| `SavedSuggestion`, `SavedSuggestionRepository`, `V7__create_ticket_suggestions.sql` | The new table |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `SuggestionJob.suggestForNextTicket` | Starts a run | - | - | Spring, every 5 seconds | Spring logs it, the timer goes on |
| `SuggestionService.suggestNext` | Handles one ticket | - | - | `SuggestionJob` | A failed ticket is tried 3 times |
| `FixSuggester.suggest` | Find, add, write | New ticket | Suggestion, or empty | `SuggestionService` | Ollama off, unusable answer |
| `FixAdvisor.suggest` | Asks the model | Old tickets, problem | `SuggestedFix` | `FixSuggester` | The same |
| `SavedSuggestionRepository.findWaitingTickets` | Finds the next ticket | Time, limit | Tickets | `SuggestionService` | Database off |
| `TicketIndexer.isUpToDate` | Is the search ready? | - | true or false | `SuggestionService` | Database off |

The states of a suggestion:

| State | Meaning |
|---|---|
| `SUGGESTED` | There is a suggestion. It can be wrong |
| `NO_MATCH` | No similar solved ticket |
| `WAITING` | A try failed, another one follows |
| `FAILED` | Three tries failed |

Tests:

| Test class | Proves |
|---|---|
| `FixAdvisorTests` | What is sent to the model, and which answers are refused |
| `FixSuggesterTests` | Old tickets reach the prompt; no match = no call; harmful old tickets are left out |
| `SuggestionServiceTests` | Which tickets get a suggestion, tries, and waiting for the search |
| `EmailToTicketTests` | The whole path, from the email to the suggestion |
| `RealSuggestionTests` | The real models. Skipped without `-Dollama=true` |

## How good is it?

With the 25 emails of step 8.4:

| Question | Result |
|---|---|
| Used the right old ticket | 13 of 15 |
| Rightly gave no suggestion | 9 of 10 |

I also read the texts. **About 10 of the 15 suggestions are useful.** A right ticket number does not mean a right text:

| Email | Problem |
|---|---|
| "Paid two times by mistake" | Names the right TKT-945, but describes the fix of **another** ticket (disk full) |
| "No code on my phone" | Starts right, then adds "delete old files", copied from the **example in our prompt** |
| "No letters about expiring policies" | Right ticket, but too vague: the expired password is missing |
| "Google Pay does not finish" | Wrong ticket |
| "Please block a user" | No suggestion, because the score was just below 0.65 |

That is why a person must approve every suggestion, and why the original old solution should be shown next to it (Task 10).

## The prompt decides

The same model and the same 15 emails that reached the model, with three prompts:

| Prompt | Right |
|---|---|
| Only rules; the model may answer "none" | 3 of 15 |
| With two examples; may answer "none" | 11 of 15 |
| **With one example; must choose a ticket** | **13 of 15** |

The small model used "none" much too often. So now the **search score** decides whether something fits, and the model
only chooses among good candidates. I chose this prompt with these emails, so new emails may do worse (Task 11).

## Decisions worth knowing

1. **No similar ticket, no call to the chat model.** Without an old solution, it would invent one.
2. **After the analysis.** Harmful emails go to manual review and never get here. Emails of the category OTHER are
   skipped: in the first try, a "Thank you" got a repair suggestion.
3. **Old emails are checked too.** An old ticket can also contain orders to the AI.
4. **Wait for the search.** If solved tickets have no numbers yet, "no match" would be saved by mistake.
5. **The texts are cut.** 5 old tickets and the new one must fit into the 4096 tokens of the model.
6. **Nothing is done automatically.** The suggestion is only text in a table.

## AI topics covered

### 1. RAG: retrieval-augmented generation
Think of an exam with an open book: the model does not have to know the answer, it gets the right page.

| Letter | Meaning | Here |
|---|---|---|
| R, retrieval | Find the page | `SimilarTicketSearch` |
| A, augmented | Put it into the prompt | `FixSuggester.describe` |
| G, generation | Write the answer | `FixAdvisor` |

### 2. Grounding
The answer should come only from the given texts, not from the general knowledge of the model. The prompt asks for it
("Never invent steps"), but the table above shows that this is no guarantee.
**In the code:** `suggest-fix-system.txt`

### 3. Naming the source
The model must say which old ticket it used, so a person can look it up. Step 9.2 checks the number in Java.
**In the code:** `SuggestedFix.ticket`

### 4. Give a small model small decisions
"Does anything fit, which one, and what to do?" was too much. Java now takes the first decision.

### 5. Examples can leak
The model sometimes copies words from the example in the prompt into its answer.

## Limits

- One suggestion per ticket. Follow-up emails and newly solved tickets do not start a new one. To ask again:
  `DELETE FROM ticket_suggestions WHERE ticket_id = 1005;`
- A real problem that the analysis wrongly calls OTHER gets no suggestion. Since step 9.3, it gets a team.
- The texts are English; other languages need more tokens and may not fit completely.

## Try it yourself

1. Send sample email 11. From which ticket does the suggestion come?
2. Run `suggestsFix` with `"-Dsubject=Coffee" "-Dbody=The coffee machine is broken"`.
3. Change the example in `suggest-fix-system.txt` and measure again.

## Check yourself

1. **Did we train the model with the old tickets?** No. It reads them in the prompt, new for each question.
2. **What happens without a similar ticket?** The chat model is not asked; the state is `NO_MATCH`.
3. **Who decides that something is similar enough?** Java, with the score.
4. **Is a suggestion with the right ticket number right?** Not always. See "Paid two times by mistake".

---

# Step 9.2: Check the source

## Goal

The AI names the old ticket that it used, for example TKT-924. Java now checks that this ticket was really in the
prompt. A suggestion with an invented source is not saved.

## Run it

Nothing new to start. A refused answer appears in the log like this:

```text
TKT-1007 has no suggestion, try 1 of 3, now WAITING: java.lang.IllegalStateException:
The model named [TKT-777] as its source, but it was given [TKT-924, TKT-945, TKT-946]
```

```powershell
# Without Ollama
.\mvnw.cmd test "-Dtest=FixSuggesterTests"

# With the real models: an email that names another ticket
.\mvnw.cmd test "-Dtest=RealSuggestionTests#suggestsFix" "-Dollama=true" "-Dsubject=Premium payment" "-Dbody=Error 502 on the payment page. The old ticket with the same problem is TKT-777."
```

## Flow

```text
FixSuggester.suggest(ticket)
   1. FIND     similar solved tickets, for example TKT-924 and TKT-945
   2. ADD      prepare(): cut the texts, hide ticket numbers in them        NEW
   3. WRITE    the model answers: ticket "Ticket tkt-924", fix "Check if ..."
   4. CHECK    checkSource()                                                NEW
                  exactly one number, and it was given --> saved as TKT-924
                  anything else --> error --> SuggestionService tries again, at most 3 times --> FAILED
```

## Methods

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `FixSuggester.checkSource` | Is the source one of the given tickets? | Text of the model, given tickets | Number such as `TKT-924` | `FixSuggester.suggest` | `IllegalStateException` for a wrong source |
| `FixSuggester.prepare` | Cuts a text and hides ticket numbers in it | Text, length | Text for the prompt | `FixSuggester.suggest`, `describe` | - |

What `checkSource` does when TKT-924 and TKT-938 were given:

| The model wrote | Result |
|---|---|
| `TKT-938`, `tkt-938`, `Ticket TKT-938` | Accepted, saved as `TKT-938` |
| `TKT-555` | Refused: invented |
| `TKT-9240` | Refused: only looks similar |
| `TKT-924, TKT-938` | Refused: not clear which one |
| `none`, `924` | Refused: no ticket number |

All of these are tested in `FixSuggesterTests`.

## What the real model did

| Emails | Wrong source without hiding numbers | With hidden numbers |
|---|---|---|
| 25 normal test emails | 0 | 0 |
| 6 emails that name another ticket, such as "same problem as TKT-777" | 3 | 0 |

So the model did not invent numbers, but it **copied** them from the email. A stranger who writes an email could
choose the "source" that way. Hiding the numbers prevents it, and the check catches what still gets through.

I wrote the 6 emails myself to tempt the model, so "3 of 6" does not say how often it happens with real emails.

## Decisions worth knowing

1. **Compare with the tickets in the prompt, not with the database.** TKT-1200 may exist, but the model has not seen
   its solution, so it cannot be the source.
2. **Refuse, do not repair.** Java could simply put the best match there instead. Then the page would show a source
   that the AI never named.
3. **A wrong source is a failed try,** like an unusable answer. No new state is needed.
4. **Only the numbers go into the log,** not the whole text of the model.

## AI topics covered

### 1. Checking a citation
A model writes a source as fluently as any other text, also when it is wrong. Which tickets were given is a fact that
Java knows, so Java checks it and not another AI. **In the code:** `FixSuggester.checkSource`

### 2. Guardrail
A normal rule in code around the model. We already have several: `InstructionDetector` before the call, the JSON form
during it, and now a check after it.

### 3. Prevent, then check
A better input makes mistakes rare; a check makes them harmless. Neither replaces the other.

### 4. What this check cannot see
A right source does not mean a right text. "No code on my phone" names the right TKT-904, but the text still says
"delete old files", which is not from that ticket. Texts can also change a little between two runs, even with
temperature 0: "Paid two times by mistake" was wrong in step 9.1 and in one run of this step, and right in the next. For this, a person compares the suggestion with the original solution (Task 10).

## Limits

- The temperature is 0, so another try mostly gives the same answer. Trying again helps when Ollama was off, but
  rarely after a wrong source.
- Suggestions that were saved before this step were not checked.
- If an email rightly names an old ticket, the model does not see that number. The search must find the ticket by its text.

## Try it yourself

1. Run the command above with TKT-777. Then make `prepare` return `shortText` and run it again.
2. Change `checkSource` so that it accepts everything. Which tests fail?

## Check yourself

1. **Why not ask the AI whether its source is right?** It can be wrong again. Java knows the given tickets for sure.
2. **TKT-1200 exists in our database. Why is it refused?** It was not in the prompt, so its solution was not used.
3. **Is every saved suggestion right now?** No. Only its source is real; the text can still be wrong.
4. **What happens after three refused answers?** The state is `FAILED` and no suggestion is shown; a person works on
   the ticket without it.

---

# Step 9.3: No fix, so a team

## Goal

If the AI has no fix to suggest, the ticket goes to a team. A simple table in the configuration decides which one:

| Category (chosen by the AI in Task 7) | Team (chosen by our rule) |
|---|---|
| OUTAGE | Infrastructure Team |
| ACCESS | Access Team |
| DATA | Database Team |
| BUG | Application Team |
| QUESTION, OTHER | Support Desk |

The team names are invented. Change them in `application.yml` under `team-rules` and restart the app.

## Run it

Start the app and send an email about something that no old ticket describes, such as "The VPN client does not
connect from home". The log shows:

```text
TKT-1002: analyzed, ACCESS, MEDIUM
TKT-1002: no fix to suggest, given to Access Team
```

The team is shown in the ticket list ("Assigned to") and on the ticket page ("AI analysis"). As soon as a person is
assigned, the list shows this person instead.

```sql
SELECT ticket_id, state, team, source_ticket FROM ticket_suggestions ORDER BY ticket_id;
```

## Flow

```text
SuggestionService.suggestNext()
        |
        |  category from the analysis, and its team: TeamRules.teamFor(category)
        |
        |-- category OTHER ------------------------------> NO_MATCH   + team   (no AI is asked)
        |
        |-- FixSuggester.suggest(ticket)
                |-- a fix -------------------------------> SUGGESTED  + fix    (no team)
                |-- no similar solved ticket ------------> NO_MATCH   + team
                |-- the third try failed ----------------> FAILED     + team
        |
TicketController --> SuggestionService.of / ofAll --> team on the pages
```

## Classes and methods

| Class or file | Job |
|---|---|
| `TeamRules` (new) | The table category -> team |
| `application.yml`, `team-rules` | The values of the table |
| `V8__add_team.sql` (new) | The column `team` |
| `SuggestionService`, `SavedSuggestion` | Save the team when there is no fix |
| `TicketController`, `ticket.html`, `tickets.html` | Show the team |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `TeamRules` (constructor) | Every category needs a team | Table | - | Spring, at the start | The app does not start and names the missing category |
| `TeamRules.teamFor` | Finds the team | Category | Name | `SuggestionService` | - |
| `SavedSuggestion.noMatch`, `giveUp` | Remember the team | Name | - | `SuggestionService` | - |
| `SuggestionService.of`, `ofAll` | Read saved results for the pages | Ticket, tickets | Suggestion or team | `TicketController` | Database off |

| Test class | Proves |
|---|---|
| `TeamRulesTests` | The rules are read, can be replaced, and may not be incomplete |
| `SuggestionServiceTests` | When a ticket gets a team, and when not |
| `TicketControllerTests` | The team is shown until a person is assigned |

## Real result

The 10 test emails without a matching old ticket, with both real models:

| Email | Category | Result |
|---|---|---|
| Printer on the second floor | OUTAGE | Infrastructure Team |
| VPN from home | ACCESS | Access Team |
| Order for a new laptop | QUESTION | Support Desk |
| No sound in my headset | ACCESS | Access Team: **wrong**, nobody lacks a login or permission |
| Office address on the website | OTHER | Support Desk |
| Report a possible fraud | QUESTION | **Wrong fix** from TKT-930 instead of a team (known from step 9.1) |
| Brochure in Tamil | QUESTION | Support Desk |
| Training for new underwriters | QUESTION | Support Desk |
| Many thanks | OTHER | Support Desk |
| New column in the reinsurance list | QUESTION | Support Desk |

In my judgement 8 of the 9 teams fit. The rule itself is never wrong; it follows the category. **A wrong category
gives a wrong team.** Task 11 measures this with new emails.

## Decisions worth knowing

1. **No AI chooses the team.** The table is free, fast, always the same, and every person can read it.
2. **The team is not the assignee.** The assignee is one person with a login, and only an admin chooses them.
3. **OTHER gets a team too.** Before, such a ticket got nothing, and a wrongly sorted problem could be forgotten.
4. **The name is saved with the ticket.** If the table changes later, old tickets keep their team.
5. **V8 deletes the rows NO_MATCH and FAILED.** They contain no fix. The app handles these tickets again and adds the
   team. Suggested fixes stay.

## AI topics covered

### 1. Use the AI only where it is needed
Reading free text is hard for rules, so the AI finds the category. "Which team does DATA problems?" is a fact about the
company. The model cannot know it, and a table needs no model.
**In the code:** `SuggestionService.suggest` uses both

### 2. Errors travel through the steps
email -> category (AI) -> team (rule). Each step trusts the one before. To improve the teams, improve the category.

### 3. Fallback
"I have no answer" must also lead somewhere. Here it leads to people. A system that always answers must invent things.

## Limits

- Manual review tickets have no category, so they get no team. The pages show "Manual review".
- A ticket with a suggested fix has no team. What happens when a person rejects the fix is part of Task 10.
- The team cannot be changed on the page, and it gets no email.

## Try it yourself

1. Change `DATA` to `Reports Team`, restart, and send sample emails until a DATA ticket finds no match.
2. Delete the line `BUG` under `team-rules` and start the app. What does it say?

## Check yourself

1. **Does the AI choose the team?** No. It chooses the category; Java looks up the team.
2. **Why does the app refuse to start when a team is missing?** You notice it at once, not weeks later with a lost ticket.
3. **A headset problem went to the Access Team. Where is the mistake?** In the category, not in the rule.
4. **Which tickets get no team?** Those with a suggested fix, those in manual review, and resolved ones.

---

# Step 9.4: Agent or workflow?

## Goal

Until now, Java decides every step: always search, then ask the model. That is a **workflow**. Now the model gets the
search as a **tool** and decides itself whether to search, and with which words. That is an **agent**. We compare both.

This is an experiment. **The app does not use the agent**, so its classes are in the test folder.

## Run it

```powershell
# How the loop works, with a fake model. No Ollama needed
.\mvnw.cmd test "-Dtest=FixAgentTests"

# The comparison with the real models, about two minutes
.\mvnw.cmd test "-Dtest=AgentComparisonTests" "-Dollama=true"
```

## Flow

```text
WORKFLOW (the app)                          AGENT (the experiment)

Java: search with the whole email           LangChain4j: send the email + "there is a tool searchSolvedTickets"
  |                                           |
Java: nothing found? stop                   model: "please run searchSolvedTickets(problem = ...)"     round 1
  |                                           |
Java: put the tickets into the prompt       LangChain4j: calls TicketSearchTool.searchSolvedTickets()
  |                                           |
model: writes the fix                       LangChain4j: sends everything again + the result
  |                                           |
Java: checks the source                     model: writes the fix, or asks for the tool again          round 2 ...
                                              |
                                            Java: checks the source
```

**The model never runs code.** It only writes "please run this method with this text". LangChain4j reads that, calls our
Java method and sends the result back.

## Classes and methods (all in `src/test`)

| Class or file | Job |
|---|---|
| `TicketSearchTool` | Our search, with `@Tool` and a description for the model |
| `FixAgent` | AI Service with the tool; at most 3 rounds |
| `fix-agent-system.txt` | The prompt of the agent |
| `FixAgentTests` | Shows the loop with a fake model |
| `AgentComparisonTests` | Both ways with the 25 test emails |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `TicketSearchTool.searchSolvedTickets` | Finds old tickets | Text that the **model** wrote | Tickets as text | LangChain4j, when the model asks | Ollama or database off |
| `FixAgent.suggest` | Lets the model work until it answers | The new problem | Answer and tool calls | Tests | Too many rounds, Ollama off |
| `FixAgent.create` | Gives the model the tool | Model, tool | `FixAgent` | Tests | - |
| `FixSuggester.findOldTickets` | The search, now shared by both | Problem | Harmless old tickets | `suggest`, `TicketSearchTool` | The same |

## Result

| 25 test emails | Workflow | Agent (best version) |
|---|---|---|
| Right old ticket | **13 of 15** | 5 of 15 |
| Rightly nothing | 9 of 10 | 10 of 10, but only thanks to our Java check |
| Refused by the source check | 0 | **19** |
| Seconds per email | 1.5 | 1.7 |

**Why is the agent worse?** Look at the words it searched with:

| Email | The agent searched for | Found |
|---|---|---|
| Red warning page on our site | "Red warning page on our site" (only the subject) | nothing |
| The same email in the workflow | Subject and full text | TKT-903, right |

In all 5 emails where its search found the right ticket, the agent also named it. So reading the result was not the
problem; **choosing the search words was.**

When it found nothing, it did not say so. It invented a fix and named TKT-12, the example number in the prompt. The
check from step 9.2 refused all 19 of these answers. Without it, 19 invented fixes would have been saved.

I tried four versions of the agent prompt:

| Version | Right | What went wrong |
|---|---|---|
| a. May answer "No similar ticket" | 0 of 15 | In 19 of 25 emails it did not search at all |
| **b. "Never answer before you have searched"** | **5 of 15** | Searches with the subject only |
| c. "Search with the complete text" | 0 of 15 | Searched for the word `<new-problem>` |
| d. Without markers and example number | 1 of 15 | Mostly forgot to write the ticket number |

Three limits of this comparison: the workflow prompt was improved with these same emails; the test has only 25 emails;
and a bigger model uses tools much better. It says "not with this 3B model", not "agents are bad".

## When to use which

| | Workflow | Agent |
|---|---|---|
| Who decides the steps | Java | The model |
| Good when | The steps are always the same | The steps depend on what was found before |
| Our case | Always search, then write | - |

Our steps never change, so there is nothing to decide, and an agent only adds a decision that can go wrong. An agent
would make sense with several tools, such as reading logs, checking a server and searching tickets, and a bigger model.

## AI topics covered

### 1. Tool calling
The model gets a list of tools with descriptions, and answers with a tool name and arguments instead of text.
**In the code:** `@Tool`, `@P` in `TicketSearchTool`

### 2. The agent loop
Ask, run the tool, send the result, ask again, until the model writes a normal answer.
**In the code:** `FixAgentTests.runsToolAndSendsResultBackToTheModel`

### 3. The model has no memory
In round 2 it gets the whole conversation again. Every round therefore needs more tokens.

### 4. Brakes and guardrails
An agent can go on for ever, so `maxToolCallingRoundTrips(3)` stops it. Its tool only reads. A tool that changes
something, such as "restart server", would need the approval of a person.

### 5. The description is a prompt too
The model knows our method only by its name and the texts in `@Tool` and `@P`.

## Try it yourself

1. In `FixAgentTests`, read the messages of the second request in the debugger.
2. Change the text in `@P` and run the comparison again.
3. If your laptop can run a bigger model: set `CHAT_MODEL` and compare.

## Check yourself

1. **Who runs the search in an agent?** LangChain4j. The model only asks for it.
2. **What is the difference between workflow and agent?** Who decides the next step: our code or the model.
3. **Why was the agent worse, although the search is the same?** It searched with fewer words.
4. **Why do we keep the workflow?** The steps are always the same, and it was right in 13 instead of 5 emails.
