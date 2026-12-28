# Task 10: Add approval to the ticketing app

| Step | Status |
|---|---|
| 10.1 Show the suggestion, the old ticket and the match score | Done |
| 10.2 Approve and Reject buttons | Done |
| 10.3 Approved solutions are found by later searches | Next |

---

# Step 10.1: Show the suggestion

## Goal

The suggested fix was only a row in the database. Now the ticket page shows it, together with everything a person needs
to judge it: the old ticket, its **original solution**, and the match score.

## Run it

Start the app and open a ticket. Below "AI analysis" there is a new box "Suggested fix":

| Situation | The box shows |
|---|---|
| There is a suggestion | Fix, link to the old ticket, original solution, match score |
| No similar ticket | "The AI has no fix to suggest." and the team |
| The AI failed three times | "The AI did not give a usable answer." and the team |
| Not finished yet | "Waiting for the AI." Press F5 after some seconds |
| Manual review, or not analyzed | No box |

A real result, which shows why the original solution is there:

| "Paid two times by mistake" | |
|---|---|
| Suggested fix | Check if the payment was booked to an old policy number. If so, move the payment to the right policy... |
| From old ticket | TKT-945: Customer was charged twice for one renewal |
| Original solution | Confirmed both payments in the gateway report and refunded the second one... |
| Match score | 0.78 |

The right old ticket and a good score, but the AI wrote the fix of **another** ticket. A person sees this at once.

## Flow

```text
In the background:
SimilarTicketSearch --> SimilarTicket(ticket, score)
        |
FixSuggester.suggest() --> Suggestion(source with score, fix)      the score was lost here before
        |
SuggestionService --> SavedSuggestion --> ticket_suggestions, new column score

When the admin opens the page:
GET /tickets/1002 --> TicketController.details() --> detailsPage()
        |-- SuggestionService.of(ticket)              the saved suggestion
        |-- TicketService.findByNumber("TKT-945")     the old ticket with its original solution
        v
ticket.html, box "Suggested fix"
```

No AI is asked when the page opens. It only shows what is saved, so it is fast and works when Ollama is off.

## Classes and methods

| Class or file | What changed |
|---|---|
| `Suggestion` (new) | A fix with its checked source and score |
| `V9__add_suggestion_score.sql` (new) | The column `score` |
| `FixSuggester`, `SavedSuggestion`, `SuggestionService` | Pass the score on and save it |
| `TicketController.detailsPage` | Reads suggestion and old ticket for the page |
| `ticket.html` | The new box |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `FixSuggester.suggest` | As before, now with the score | Ticket | `Suggestion`, or empty | `SuggestionService` | Ollama off, wrong source |
| `FixSuggester.checkSource` | Finds the given ticket that the model named | Text of the model, given tickets | `SimilarTicket` | `suggest` | Refuses a wrong source |
| `SavedSuggestion.suggested` | Keeps number, score and fix | `Suggestion` | - | `SuggestionService` | - |
| `TicketController.detailsPage` | Fills the page | Ticket, form | Name of the page | `details`, `save` | Database off |

There are now two similar records:

| Record | Meaning |
|---|---|
| `SuggestedFix` | What the **model** answered. Not checked |
| `Suggestion` | What **we** made of it: checked source, with the score |

Tests: `TicketControllerTests` (fix, old ticket, solution and score on the page; HTML is shown as text; a missing old
ticket), `FixSuggesterTests` (the score belongs to the chosen ticket), `SuggestionServiceTests` (the score is saved).

## Decisions worth knowing

1. **The original solution comes from the old ticket, not from the AI.** It is always what a person really wrote.
2. **The score is shown as 0.78, not as 78 %.** It says how similar two texts are. It does not say that the fix is
   right with a chance of 78 %.
3. **The page also shows the limit** (0.65 from `application.yml`). A number alone says little.
4. **Suggestions from before this step have no score.** The page then leaves that line out.

## AI topics covered

### 1. Human in the loop
The AI prepares, a person decides. For that, the person must be able to **check** the answer, not only see it.

### 2. Showing the source
A text written by an AI looks convincing, right or wrong. The original next to it makes a mistake visible.

### 3. A score is not a probability
The embedding model compares the **problems**. It knows nothing about the fix that the chat model writes later. In the
example above the score is good and the fix is wrong.

## Limits

- The buttons to approve or reject come in step 10.2. Until then, the box is only information.
- If somebody changes the solution of the old ticket, the page shows the new text.
- The page does not refresh itself.

## Try it yourself

1. Open a ticket with a suggestion, follow the link, and compare the two problems.
2. Set `min-score` to 0.80 and restart. New emails get fewer suggestions. Which ones are missing?

## Check yourself

1. **Does opening the page ask the AI?** No. It reads three saved things: the ticket, the suggestion and the old ticket.
2. **Why show the original solution?** The AI can mix up tickets or leave something out.
3. **Score 0.86: is the fix right with a chance of 86 %?** No. Only the two problems are very similar.

---

# Step 10.2: Approve or reject

## Goal

Below the suggested fix there are two buttons. The app saves the decision, who made it, and when.

| Button | What happens |
|---|---|
| **Approve** | "Approved by Dinesh, 28 Dec 2026, 15:47" |
| **Reject** | "Rejected by ...", and the ticket goes to the team of its category (step 9.3) |

**Approving changes nothing in any system.** It means "this fix fits". A person still does the work, then writes the
solution and sets the ticket to Resolved, as before.

## Run it

Start the app, open a ticket with a suggested fix, and press a button. See all decisions:

```sql
SELECT s.ticket_id, s.source_ticket, s.decision, u.name, s.decided_at, s.team
FROM ticket_suggestions s JOIN users u ON u.id = s.decided_by
ORDER BY s.decided_at;
```

## Flow

```text
Button "Approve" or "Reject"
        |
POST /tickets/1001/decision   (decision=APPROVED)
        |
TicketController.decide()            who? from the login, not from the form
        |
SuggestionService.decide()           starts a transaction
        |-- findByTicketId()         reads the row and locks it
        |-- SavedSuggestion.decide() is there a fix? has nobody decided yet?
        |       no --> message on the page, nothing is saved
        v
saved: decision, decided_by, decided_at, and the team after a rejection
        |
redirect to the ticket page          F5 does not send the decision again
```

## Classes and methods

| Class or file | Job |
|---|---|
| `Decision` (new) | `APPROVED` or `REJECTED` |
| `V10__add_suggestion_decision.sql` (new) | Three columns, and a check that they are filled together |
| `SavedSuggestion`, `SavedSuggestionRepository`, `SuggestionService` | The rules, the lock and the saving |
| `TicketController`, `ticket.html` | The buttons and the result |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `TicketController.decide` | Receives the button | Ticket id, decision, login | Next page | Browser | 404 unknown ticket, 400 unknown decision, 403 without the hidden form token |
| `SuggestionService.decide` | Saves the decision | Ticket, decision, person | - | `TicketController` | No fix, or already decided |
| `SavedSuggestionRepository.findByTicketId` | Reads and locks the row | Ticket id | Suggestion | `decide` | Database off |
| `SavedSuggestion.decide` | Checks the rules | Decision, person, team | - | `SuggestionService` | `TicketChangeRefusedException` |

Tests: `SuggestionServiceTests` (who and when; team after a rejection; no decision without a fix; **two admins click at
the same moment, and only one decision counts**), `TicketControllerTests` (buttons, result, second decision refused).

## Decisions worth knowing

1. **The person comes from the login.** If the form contained the name, somebody could decide for somebody else.
2. **A decision counts once.** The second admin sees who was faster.
3. **A rejected fix is not deleted.** With all decisions, we can see how often people accept the AI.
4. **The status stays as it is.** An approved fix is not yet a solved problem.
5. **After a rejection, the AI does not try again.** It would mostly give the same answer.

## AI topics covered

### 1. Approval as a guardrail
The strongest guardrail is a person. The AI can only write a text; nothing happens without a person.

### 2. Feedback from real use
Every click is a small label: this suggestion was good or bad. How good is the AI in daily work?

```sql
SELECT decision, count(*) FROM ticket_suggestions WHERE decision IS NOT NULL GROUP BY decision;
```

Our 25 test emails are invented. These labels come from real tickets, so in the long run they are worth more.

### 3. Do not click without reading
People get used to a good AI and approve without checking. The original solution stands next to the fix for this reason.

## Limits

- A decision cannot be changed on the page. After a wrong click, delete the suggestion in the database; the AI then
  writes a new one: `DELETE FROM ticket_suggestions WHERE ticket_id = 1005;`
- Text that you typed into "Solution" but did not save is lost when you press Approve or Reject. Save it first.
- There is no field for the reason of a rejection.

## Try it yourself

1. Open the same ticket in two browser tabs. Approve in the first one, reject in the second one.
2. Reject a fix and look at "Assigned to" in the ticket list.

## Check yourself

1. **Does Approve repair anything?** No. It saves a decision. A person does the work.
2. **Why does the row get a lock?** So that two decisions at the same moment cannot both be saved.
3. **Why keep rejected fixes?** To measure how good the suggestions are.
