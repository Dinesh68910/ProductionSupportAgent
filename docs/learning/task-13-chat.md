# Task 13: Chat window

| Step | What | Status |
|---|---|---|
| 13.1 | Chat window, example questions, one ticket by its number, without AI | Done |
| 13.2 | Free typing: the AI finds the kind of question | Open |
| 13.3 | "How did we fix ... before?" | Open |
| 13.4 | Follow-up questions such as "Who works on it?" | Open |
| 13.5 | Measure with about 40 questions | Open |

---

# Step 13.1: The chat window

## Goal

A **Chat** page in the side panel. An engineer chooses a question or types a ticket number, and gets the answer from the
database. The AI comes in step 13.2; this step builds the part that will then write all answers with numbers.

## Run it

Start the app, press Ctrl+F5 and open http://localhost:8080/chat. Click a question. Then type a ticket number, such as
`TKT-924`, and press Enter.

## What you can ask now

| Question | Answer |
|---|---|
| Which open tickets are high urgency? | Tickets that the AI rated HIGH |
| Which open tickets have no person? | A team alone does not count as a person |
| Which suggested fixes wait for a decision? | Nobody has approved or rejected them |
| Which open tickets need manual review? | The AI did not analyze the email |
| Which open tickets are assigned to me? | "Me" is the person who is logged in |
| Which tickets came in today? | Since midnight, also resolved ones |
| How many tickets are there? | The numbers of the dashboard |
| How many tickets does each category have? | Chosen by the AI |
| How many fixes were approved or rejected? | Decisions of people |
| What can I ask? | Help |
| `TKT-1001` or `1001` | One ticket: summary, error, suggested fix, decision, solution |

A list shows the 10 oldest tickets, but the sentence above it always has the real number. Any other text gets the answer
"I cannot understand free questions yet".

## Flow

```text
click on a question, or type a number and press Enter
      |
chat.js        shows the question and "Thinking...", sends it in the background
      |
POST /chat     ChatController.askWithoutReload(topic, question)
      |
      |-- a button was pressed --> ChatService.answer(topic)
      |-- text was typed ------> ChatService.answer(question)
      |                              ticket number?      --> aboutTicket()
      |                              example question?   --> answer(topic)
      |                              something else?     --> "I cannot understand ... yet"
      |
      |      lists   --> TicketFinder        fixed SQL, only reads
      |      numbers --> DashboardService    the same numbers as the dashboard
      v
ChatHistory.add()      remembers question and answer in the login session
      |
chat.html, only the part "exchange"
      |
chat.js        puts this HTML at the end of the conversation
```

## Classes and methods

| Class or file | Job |
|---|---|
| `ChatController` | The three addresses of the chat |
| `ChatService` | Decides how to answer, and writes the sentences |
| `ChatTopic` | The ten questions, each with a long and a short text |
| `TicketFinder` | One query for all lists; only the condition changes |
| `ChatAnswer` | Text, names with values, tickets and the source |
| `TicketCard` | What a ticket shows in an answer |
| `ChatHistory` | The conversation of one login session |
| `chat.html`, `chat.js` | The page, and sending without a reload |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `ChatController.show` | Shows the page | - | Name of the page | Browser | - |
| `ChatController.askWithoutReload` | Answers one question | Topic or text | Only the new HTML | `chat.js` | Empty, too long, unknown topic: 400 |
| `ChatController.ask` | The same without JavaScript | Topic or text | Redirect to the page | Browser | The same |
| `ChatController.startAgain` | Empties the conversation | - | Redirect | Button "New chat" | - |
| `ChatService.answer(ChatTopic, ...)` | Answers an example question | Topic, login | `ChatAnswer` | `ChatController` | Database off |
| `ChatService.answer(String, ...)` | Finds out what was typed | Text, login | `ChatAnswer` | `ChatController` | Database off |
| `ChatService.aboutTicket` | Collects all about one ticket | Number | `ChatAnswer` | `answer` | Unknown number: a friendly sentence |
| `TicketFinder.highUrgency` and the other lists | Finds tickets | -, login or id | Up to 10 cards and the total | `ChatService` | Database off |
| `ChatHistory.add`, `all`, `clear` | Remembers, reads, empties | Question, answer | The conversation | `ChatController` | - |
| `chat.js: ask` | Sends a form, puts the answer into the page | Click or Enter | - | Browser | Server off: red message, the text stays |

Tests: 313, of which 302 pass and 11 are skipped, because they need the real models. New are 27: every question without
and with tickets, the same numbers as the dashboard, 12 tickets with only 10 shown, HTML in a question or subject, two
people who do not see each other's chat, and no access without a login. `ChatServiceTests` runs with an AI address where
nobody answers, which proves that this step needs no AI.

## Decisions worth knowing

1. **Java writes the numbers, not the AI.** This stays so in 13.2. A model can write "5 tickets" when there are 7, and
   it looks just as sure. The database counts correctly every time.
2. **A question never becomes SQL.** `TicketFinder` has fixed conditions; typed text is only ever a parameter. A question
   such as `1' OR '1'='1` therefore finds nothing.
3. **Each answer says where it comes from.** The reader can then judge how far to trust it.
4. **`@SessionScope` gives every login its own `ChatHistory`.** The controller has only one field, but Spring forwards
   each call to the object of the right person.
5. **The server draws the HTML, not JavaScript.** Thymeleaf escapes every text, so an email subject with `<script>` is
   shown and never runs. The page also works without JavaScript, with a reload.
6. **The chat only reads.** Approving a fix by a sentence would be quick, but a misunderstood sentence would then change
   a ticket.

## AI topics covered

**None in this step**, and that is on purpose. But one idea is prepared here, called **grounding**: the answer comes
from real data, and the AI will only help to find the right data. The fixed list `ChatTopic` is what the AI chooses from
in step 13.2.

## Limits

- No free questions yet (13.2).
- The conversation is gone after a logout or a restart, and keeps only the last 20 questions.
- An old answer does not change when a ticket changes. The time below it shows how old it is.
- "Show open OUTAGE tickets" is not possible yet; it comes with the free questions.

## Try it yourself

1. Ask "How many tickets are there?", resolve a ticket, and ask again. Compare the two answers.
2. Open the chat in a private window and log in as the other person. Is your conversation there?
3. Turn off JavaScript in the browser (F12, Ctrl+Shift+P, "Disable JavaScript"). What is different?
4. In `TicketFinder`, change `MAX_CARDS` to 3. What does the sentence say now?

## Check yourself

1. **Why does the sentence say 12 when only 10 tickets are shown?** `count(*) OVER ()` counts before `LIMIT` cuts.
2. **Why are there two methods for `POST /chat`?** One returns only the new part for `chat.js`, the other works without
   JavaScript. The header `X-Requested-With` tells Spring which one to call.
3. **Why does the chat still work when Ollama is off?** Nothing in this step asks a model.
