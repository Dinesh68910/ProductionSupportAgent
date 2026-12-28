# Task 10: Add approval to the ticketing app

| Step | Status |
|---|---|
| 10.1 Show the suggestion, the old ticket and the match score | Done |
| 10.2 Approve and Reject buttons | Next |
| 10.3 Approved solutions are found by later searches | |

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
