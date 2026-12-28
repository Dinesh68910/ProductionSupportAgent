# Task 9: Suggest a fix or assign a team

| Step | Status |
|---|---|
| 9.1 Suggest a fix from similar solved tickets (RAG) | Done |
| 9.2 Check that the AI used a ticket that was really found | Next |
| 9.3 No similar ticket: assign a team | |
| 9.4 Search as a tool: agent compared with our fixed workflow | |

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
- A real problem that the analysis wrongly calls OTHER gets no suggestion.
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
