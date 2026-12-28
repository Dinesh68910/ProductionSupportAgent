# Task 8: Find similar tickets

| Step | Status |
|---|---|
| 8.1 Turn sentences into numbers and compare them | Done |
| 8.2 Create about 50 dummy solved tickets | Done |
| 8.3 Store their embeddings in PostgreSQL | Done |
| 8.4 Search: the 5 most similar tickets above a minimum score | Done |
| 8.5 Optional, later: pgvector | Not needed now |

---

# Step 8.1: Embeddings and similarity

## Goal

The agent should find old tickets about the **same problem**, even if they use other words. In this step Java turns
sentences into numbers and compares them. No tickets and no database yet, and the app does not use it yet.

## Run it

Ollama must be running.

```powershell
# The standard search
.\mvnw.cmd test "-Dtest=RealEmbeddingTests" "-Dollama=true"

# Your own search
.\mvnw.cmd test "-Dtest=RealEmbeddingTests" "-Dollama=true" "-Dquery=I cannot sign in"
```

Real result:

```text
Embedding: 768 numbers, starting with [0.028015267, 0.06485016, -0.1870766, 0.004212106]
Search: Customers cannot pay online
  0.732  Customers can pay their premium online again
  0.592  The premium payment page shows 502 Bad Gateway
  0.575  Policyholders see a white page with Bad Gateway when they renew by card
  0.496  Agent account is locked after a wrong password
  0.448  You are invited to our lunch on Thursday
  0.448  The daily claims report is empty
  0.388  How do I add a nominee to a life policy?
```

## Flow

```text
"Customers cannot pay online"                 "Policyholders see a white page ..."
        |                                                |
TextEmbedder.embedQuery()                     TextEmbedder.embedDocument()
  adds "search_query: "                         adds "search_document: "
        |                                                |
        +------> POST /api/embed, nomic-embed-text <-----+
        |                                                |
   768 numbers                                      768 numbers
        |                                                |
        +--------> CosineSimilarity.between() <----------+
                              |
                            0.575
```

## Classes and methods

| Class | Job |
|---|---|
| `EmbeddingModelConfig` | Connects to the embedding model, as `ChatModelConfig` does for the chat model |
| `TextEmbedder` | Turns text into 768 numbers |
| `CosineSimilarity` (from LangChain4j) | Compares two lists of numbers |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `EmbeddingModelConfig.embeddingModel` | Creates the connection | Settings | `EmbeddingModel` | Spring at startup | Nothing, even if Ollama is off |
| `TextEmbedder.embedDocument` | Embeds a text to be found later | Text | 768 numbers | Tests; step 8.3 | Ollama off, too slow |
| `TextEmbedder.embedQuery` | Embeds a text to search with | Text | 768 numbers | Tests; step 8.4 | Ollama off, too slow |

Tests:

| Test class | Proves |
|---|---|
| `CosineSimilarityTests` | How the comparison works, with 2 numbers instead of 768, also calculated by hand |
| `TextEmbedderTests` | The right word is put in front of each text |
| `EmbeddingModelConfigTests` | The settings reach Ollama; only one try |
| `RealEmbeddingTests` | The real model. Skipped without `-Dollama=true` |

## Decisions worth knowing

1. **Two methods instead of one.** `nomic-embed-text` expects `search_document:` or `search_query:` in front of the
   text. With two method names, the prefix cannot be forgotten or mixed up.
2. **No AI Service this time.** An embedding model needs no prompt and gives no text back, so a simple call is enough.
3. **LangChain4j calculates the similarity.** The test contains the same formula by hand; it is only a few lines.

## AI topics covered

### 1. Embedding
A list of numbers that stands for the meaning of a text. Think of a map: a town has 2 numbers, and nearby towns have
similar numbers. Here each text has a place on a "map" with 768 directions. One single number means nothing to us.
**In the code:** `TextEmbedder`

### 2. Cosine similarity
Imagine each list of numbers as an arrow. Cosine similarity tells how much two arrows point in the same direction.

| Result | Arrows | Meaning |
|---|---|---|
| 1 | Same direction | Very similar |
| 0 | Right angle | Nothing in common |
| -1 | Opposite direction | Does not appear in practice with our texts |

The result is **not a percentage**. Even the lunch invitation got 0.448. What counts is the order, and the distance
between good and bad matches. The numbers of another model cannot be compared with these.
**In the code:** `CosineSimilarityTests`

### 3. Search by meaning, not by words

| Search | Keyword search for "cannot pay online" | Search by meaning |
|---|---|---|
| "Policyholders see a white page with Bad Gateway when they renew by card" | Not found, no common word | Third of seven |

This is called *semantic search*.

### 4. Similar topic is not the same meaning
The highest score, 0.732, went to "Customers **can** pay again". That is the opposite! For the embedding both texts are
about "customers, paying, online". The small word "not" changes little. So a high score means "same topic", never
"same problem" for sure. That is why later the chat model and a person look at the result (Tasks 9 and 10).

### 5. More text helps
"I cannot sign in" put the locked account only in third place. Then we compared whole emails with the 20 practice
emails from step 7.6:

| Search with | Best match | Second |
|---|---|---|
| Sample email 11, "Renewal payments failing on website" | **0.748** Customers cannot pay premium online | 0.698 |
| An email about a locked account | **0.820** Agent account locked | 0.671 |
| An email about printer paper (nothing similar exists) | 0.598 Customer address is wrong | 0.574 |

With whole emails, the right one came first, and only the right one was above 0.7. That fits our setting `min-score: 0.7`.
But these are three searches. Step 8.4 measured it with 25 emails and changed the setting to 0.65.

### 6. Two models with two jobs

| | Chat model | Embedding model |
|---|---|---|
| Name | `qwen2.5:3b` | `nomic-embed-text` |
| Gives back | Text | 768 numbers |
| Used for | Understanding an email | Finding similar ones |

## Limits

- The model reads at most 2048 tokens. Ollama cuts longer texts without an error.
- The first call can be slow, because Ollama loads the model: up to 35 seconds on this laptop.
- Both models together need space in the memory. If one has to make room for the other, the next call is slow again.

## Try it yourself

1. Search for `The website is broken when I buy a policy`. Which sentence wins?
2. Add a sentence of your own to `SENTENCES` in `RealEmbeddingTests`, for example in another language.
3. Draw the arrows of `CosineSimilarityTests` on paper.

## Check yourself

1. **What does the embedding model give back?** 768 numbers, no text.
2. **Is 0.75 a 75 % match?** No. It is only useful compared with other scores of the same model.
3. **Why did "Customers can pay again" win?** Same topic. Embeddings hardly notice "not".
4. **Why two methods for one model?** Because saved texts and searches need different words in front.

---

# Step 8.2: 50 solved tickets as knowledge

## Goal

A search needs something to search in. This step saves 50 invented tickets that are already solved, each with the
problem **and** the solution. There is no AI in the new code; it prepares the data for the AI.

## Run it

Stop the app first. Then start it **once** with the switch:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--demo.solved-tickets=true"
```

The log shows:

```text
Demo tickets: 50 added, 0 were already there
```

After that, start the app as always. The tickets stay in the database. Search for `TKT-924` on the ticket page.

To remove them again (in `psql` or pgAdmin):

```sql
DELETE FROM tickets WHERE message_id LIKE '<demo-%';
```

## Flow

```text
app starts with demo.solved-tickets=true
        |
DemoTicketLoader.run()
        |
DemoTicket.readAll()  <-- demo/solved-tickets.yml
        |
saveIfMissing(), 50 times
        |-- not there yet --> INSERT, status RESOLVED
        +-- already there --> left as it is
        |
log: how many were added
```

## Classes and methods

| Class or file | Job |
|---|---|
| `demo/solved-tickets.yml` | The 50 tickets: number, date, sender, subject, body, solution |
| `DemoTicket` | One ticket from the file |
| `DemoTicketLoader` | Saves them at startup, only when switched on |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `DemoTicket.readAll` | Reads the file | - | 50 tickets | `DemoTicketLoader.run` | A field is missing: error with the ticket number |
| `DemoTicketLoader.run` | Saves all missing tickets | - | - | Spring, once after startup | Database error: nothing is saved, the app stops |
| `DemoTicketLoader.saveIfMissing` | Saves one ticket | Ticket | 1 = added, 0 = already there | `run` | Database error |

Changed:

| Where | Change | Why |
|---|---|---|
| `SavedAnalysisRepository.findWaitingTickets` | Skips resolved tickets | Otherwise 50 old tickets keep the AI busy for minutes, while new emails wait |
| `tickets.html`, `ticket.html` | "Not analyzed" instead of "Waiting" for them | The AI will not come |

Tests:

| Test class | Proves |
|---|---|
| `DemoTicketTests` | 50 different tickets, numbers below 1001, one with error 502, none looks like an order to the AI |
| `DemoTicketLoaderTests` | Saved completely; a second start changes nothing; real tickets keep their numbers; the AI skips them |
| `TicketControllerTests` | The pages show "Not analyzed" |

## Decisions worth knowing

1. **Numbers TKT-901 to TKT-950.** Real tickets start at 1001, so their numbering does not change.
2. **Off by default.** Invented data must never get into a database by accident.
3. **No Flyway migration.** A migration would put the invented tickets into every database, also into those of the tests.
4. **The same table as real tickets.** Later the search treats old and new solved tickets in the same way.
5. **SQL instead of `TicketRepository`.** With JPA the database chooses the number; here we choose it.

## AI topics covered

### 1. Knowledge base
The texts an AI application may search in. The model `qwen2.5:3b` knows nothing about our systems. The solved tickets
do. We do not train the model with them: it stays the same, and later it gets the matching tickets to read.
**In the code:** `demo/solved-tickets.yml`

### 2. The quality of the data limits the quality of the answer
The best search cannot find a solution that nobody wrote down. "Fixed it" helps nobody; "the disk was full of old log
files, deleted them, restarted" does.

### 3. Good test data contains traps
Some tickets are similar on purpose, but have another cause:

| Ticket | Problem | Cause |
|---|---|---|
| TKT-924 | Nobody can pay, error 502 | Disk full |
| TKT-938 | Card payments rejected | API key expired |
| TKT-947 | Claims portal very slow | Database index missing |
| TKT-911 | Claims portal not reachable | Not enough memory |

### 4. First look: is this data good to search in?
Measured with the real model outside the app. The search itself comes in step 8.4.

| Search with | Best match | Score | Matches from 0.7 |
|---|---|---|---|
| `error 502` | TKT-924 payment page shows error 502 | 0.758 | 1 |
| Sample email 2, claims portal slow | TKT-947 claims portal extremely slow | 0.888 | 2 |
| Sample email 3, account locked | TKT-921 agent portal account locked | 0.862 | 1 |
| Sample email 11, renewal payments failing | TKT-924 payment page shows error 502 | 0.730 | 3 |
| Email about a printer | TKT-939 wrong address | 0.587 | 0 |
| Email about a lunch | TKT-934 change the due date | 0.545 | 0 |

The expected ticket came first for all 10 sample emails tried (1 to 9 and 11). But I wrote the tickets and knew these
emails, so this is an easy test. Other emails will be harder.

For email 11, the wrong tickets TKT-938 (0.720) and TKT-945 (0.704) are also above 0.7, very close to the right one.

## Limits

- The tickets are invented and clean. Real tickets are longer, with typing errors and poor solutions.
- A change in the file does not change tickets that are already saved. Delete them with the SQL above and load again.

## Try it yourself

1. Start with the switch a second time. What does the log say?
2. Change the solution of TKT-924 on the page, then start with the switch again. Is your text still there?
3. Add ticket 951 to the file and load again. Which test fails, and why?

## Check yourself

1. **Do we train the model with these tickets?** No. They are only texts to search in.
2. **Why does the AI skip resolved tickets?** They need no help any more, and new emails would have to wait.
3. **Why numbers below 1001?** So that they never take the number of a real ticket.
4. **Why is the good result above no proof?** The author of the tickets knew the emails used for the search.

---

# Step 8.3: Save the embeddings in PostgreSQL

## Goal

Each solved ticket gets its 768 numbers **once**, and they stay in the database. A search then only has to embed the
new email, and nothing is lost at a restart. This works for the demo tickets and for every ticket you resolve later.

## Run it

Ollama must be running, and the demo tickets of step 8.2 must be loaded. Start the app as always:

```powershell
.\mvnw.cmd spring-boot:run
```

After about 10 seconds or more (the first call loads the model), the log shows:

```text
50 solved tickets can now be found by the search
```

The number is higher if you have resolved tickets of your own. Look at the numbers (in `psql` or pgAdmin):

```sql
SELECT ticket_id, model, cardinality(embedding) AS numbers, embedding[1:4] AS first_four
FROM ticket_embeddings WHERE ticket_id IN (924, 938);
```

```text
 ticket_id |      model       | numbers |                    first_four
-----------+------------------+---------+---------------------------------------------------
       924 | nomic-embed-text |     768 | {0.03936996,0.058399837,-0.16892931,-0.044105936}
       938 | nomic-embed-text |     768 | {0.049821507,0.043247562,-0.16514024,-0.011063071}
```

Both tickets are about payments, and already the first numbers look alike.

## Flow

```text
every 10 seconds: IndexJob.indexNewTickets()
        |
TicketIndexer.indexNew()
        |
TicketEmbeddingRepository.findTicketsToEmbed()   resolved, and no embedding of this model yet
        |
for each ticket:
   textOf(ticket)                  subject + body, without the solution
        |
   TextEmbedder.embedDocument() --> Ollama --> 768 numbers
        |-- works --> save in ticket_embeddings, next ticket
        +-- fails --> log a warning and stop; the next run tries again
```

## Classes and methods

| Class or file | Job |
|---|---|
| `V6__create_ticket_embeddings.sql` | New table: ticket, model, numbers |
| `TicketEmbedding` | One row of this table |
| `TicketEmbeddingRepository` | Saves the rows and finds tickets without one |
| `TicketIndexer` | Creates and saves the embeddings |
| `IndexJob` | The timer |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `IndexJob.indexNewTickets` | Starts a run | - | - | Spring, every 10 seconds | Spring logs an error, the timer goes on |
| `TicketIndexer.indexNew` | Embeds up to 100 tickets | - | - | `IndexJob` | Ollama off: warning, tried again later |
| `TicketIndexer.textOf` | Chooses the text to embed | Ticket | Subject and body | `indexNew`; step 8.4 | Nothing |
| `TicketEmbeddingRepository.findTicketsToEmbed` | Finds what is missing | Model name, limit | Tickets | `indexNew` | Database off |

Settings in `application.yml`:

| Setting | Value | Meaning |
|---|---|---|
| `agent.index.enabled` | true | false = no embeddings are created |
| `agent.index.check-interval` | 10s | Pause between two runs |
| `spring.task.scheduling.pool.size` | 3 (was 2) | Emails, analysis, embeddings: one thread each |

Tests:

| Test class | Proves |
|---|---|
| `TicketIndexerTests` | Only resolved tickets, only once, continues after a failure, new numbers for a new model |
| `EmailToTicketTests` | Emails arrive and are answered while **both** models hang. With 2 threads this test fails |

## Decisions worth knowing

1. **`real[]` instead of pgvector.** A normal PostgreSQL column for a list of numbers, so nothing must be installed.
   PostgreSQL only stores them; Java compares them in step 8.4.
2. **A table of its own.** Saving an embedding never disturbs an admin who is editing the ticket, as in step 7.5.
3. **The solution is not embedded.** A new email describes a problem, so we compare problem with problem. The solution
   is still in the `tickets` table and is read after the search.
4. **The name of the model is saved too.** If you change `embedding-model`, all tickets get new numbers by themselves.
5. **Stop at the first failure.** If Ollama is off, 50 more tries would fail as well.

## AI topics covered

### 1. Indexing
Preparing the texts before anybody searches: embed once, save, use many times. The slow part is done in the
background; a search needs only one call to the model.
**In the code:** `TicketIndexer.indexNew`

### 2. Vector store
A place that keeps embeddings together with the thing they stand for. Ours is a normal table. pgvector would add
comparing inside the database.
**In the code:** `V6__create_ticket_embeddings.sql`

### 3. What to embed
This choice decides what the search can find. We embed the problem only.
**In the code:** `TicketIndexer.textOf`

### 4. One model for everything that is compared
Each embedding model has its own "map". The same place on two maps means different things, so numbers of two models
must never be mixed.
**In the code:** `findTicketsToEmbed` and the column `model`

### 5. Numbers cannot be turned back into the email, but they are still private
Nobody can read the text directly from 768 numbers. But parts of it can sometimes be guessed with special models, so
protect embeddings like the emails themselves.

## Limits

- Follow-up emails are not embedded, only the first email of a ticket.
- A long email is cut by the model after 2048 tokens; the end is then not searched.
- If one ticket always fails, the tickets after it wait too. The log names the ticket.
- If a resolved ticket is opened again, its embedding stays. The search in step 8.4 must therefore ask for resolved
  tickets only.

## Try it yourself

1. Resolve one of your own tickets on the page and wait 10 seconds. What does the log say?
2. Stop Ollama, resolve another ticket and read the warning. Start Ollama again and wait.
3. Run `DELETE FROM ticket_embeddings;` and watch the log. Nothing is lost, because everything can be created again.

## Check yourself

1. **Why save the numbers?** Otherwise each search would have to embed all tickets again.
2. **Who compares the numbers?** Java, in step 8.4. PostgreSQL only stores them.
3. **Why is the solution left out?** New emails contain only problems.
4. **What happens with another embedding model?** All resolved tickets are embedded again.
5. **Why 3 threads?** If both AI jobs hang, one thread is still free for the emails.

---

# Step 8.4: Search for similar tickets

## Goal

A new problem goes in, and up to 5 similar **solved** tickets come out, best first, each with its solution. If nothing
is similar enough, the list is empty. The app does not call the search yet; Task 9 uses it to suggest a fix.

## Run it

Ollama must be running. The test uses a temporary database, so yours is not touched.

```powershell
# The "Done when" check of Task 8
.\mvnw.cmd test "-Dtest=RealSearchTests#findsOldPaymentTicket" "-Dollama=true"

# Your own search
.\mvnw.cmd test "-Dtest=RealSearchTests#findsOldPaymentTicket" "-Dollama=true" "-Dquery=I cannot sign in"

# Measure the minimum score with 25 emails
.\mvnw.cmd test "-Dtest=RealSearchTests#measuresMinScore" "-Dollama=true"
```

Real result of the first one:

```text
Search: error 502
  0.758  TKT-924 Premium payment page shows error 502
         Solution: The payment service had stopped because its server disk was full of old log files. ...
```

## Flow

```text
SimilarTicketSearch.findSimilar("error 502")
        |
TextEmbedder.embedQuery()                      1 call to Ollama: 768 numbers for the search
        |
TicketEmbeddingRepository.findSearchable()     saved numbers of all resolved tickets, from PostgreSQL
        |
CosineSimilarity.between(), once per ticket    a score for each ticket
        |
drop scores below 0.65  -->  sort, best first  -->  keep 5
        |
withTickets()                                  read these few tickets with their solutions
        |
List<SimilarTicket>
```

## Classes and methods

| Class or file | Job |
|---|---|
| `SimilarTicketSearch` | Interface: what a search can do |
| `JavaSimilarTicketSearch` | The search as we do it now: compare in Java |
| `SimilarTicket` | One result: the ticket and its score |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `SimilarTicketSearch.findSimilar` | Finds similar solved tickets | Text of a problem | 0 to 5 tickets | Tests; Task 9 | Ollama off: error, not an empty list |
| `JavaSimilarTicketSearch.withTickets` | Adds subject, text and solution | Ids and scores | Tickets in the same order | `findSimilar` | Database off |
| `TicketEmbeddingRepository.findSearchable` | Reads the numbers to compare | Model name | Embeddings | `findSimilar` | Database off |

Tests:

| Test class | Proves |
|---|---|
| `JavaSimilarTicketSearchTests` | Order, at most 5, minimum score, no reopened tickets, no numbers of another model |
| `RealSearchTests` | The real model: finds TKT-924, and measures the minimum score. Skipped without `-Dollama=true` |

`search-emails.yml` has 25 new emails: 15 about a problem that a demo ticket solved, in other words, and 10 that fit no
ticket.

## The minimum score, measured

| Minimum score | Right ticket first | Right ticket found | Wrongly found something |
|---|---|---|---|
| 0.60 | 12 of 15 | 15 of 15 | 6 of 10 |
| **0.65** | 11 of 15 | **14 of 15** | **1 of 10** |
| 0.70 (before) | 6 of 15 | 7 of 15 | 1 of 10 |
| 0.75 | 4 of 15 | 4 of 15 | 0 of 10 |

So `min-score` is now **0.65**. With 0.7, the search missed half of the right tickets.

Three emails show the limits:

| Email | First result | Right ticket |
|---|---|---|
| "Too many mails to policyholders" | "Reminders are **not** sent" (0.757) | Second. "Not" hardly counts, as in step 8.1 |
| "Report a possible fraud" | "Upload of claim photos fails" (0.710) | None fits. The words "claim" and "photo" were enough |
| "Please block a user" | "Former employee can still log in" (0.647) | It is the right one, but just below 0.65 |

## How fast is it?

Measured on this laptop with random numbers, without the call to Ollama:

| Solved tickets | Whole search | Of this: reading from PostgreSQL | Of this: comparing in Java |
|---|---|---|---|
| 50 | 0.14 s | 0.08 s | 0.0001 s |
| 1,000 | 0.46 s | 0.40 s | 0.001 s |
| 5,000 | 1.8 s | 1.7 s | 0.006 s |

Comparing is extremely fast. **Reading all the numbers from the database** takes the time. For our 50 tickets this does
not matter. With many thousands, keep the numbers in memory, or use pgvector, which compares inside the database.

## Decisions worth knowing

1. **An interface.** If pgvector comes later, only a second class is written. Task 9 does not notice the change.
2. **An error is not an empty list.** "Nothing similar" and "Ollama is off" need different reactions.
3. **Only resolved tickets.** A reopened ticket has a solution that did not work.
4. **0.65 rather accepts one wrong ticket too many.** Task 9 and a person check the results afterwards. A ticket that
   the search leaves out cannot be found by anybody later.

## AI topics covered

### 1. Retrieval
Finding the right texts for a question. It is the "R" of RAG (retrieval-augmented generation), which follows in Task 9.
**In the code:** `JavaSimilarTicketSearch.findSimilar`

### 2. Top-K
Only the best K results are used; here K is 5. The chat model in Task 9 can read only a limited amount of text.
**In the code:** `limit(settings.maxResults())`

### 3. Threshold
The minimum score. Without it, a search **always** returns something, also for a broken printer.
**In the code:** `filter(match -> match.score() >= settings.minScore())`

### 4. Recall and false alarms
*Recall* = how many of the right tickets are found (14 of 15). A *false alarm* = something is found although nothing
fits (1 of 10). A lower limit improves the first and worsens the second. You cannot have both perfect.
**In the code:** `RealSearchTests.measuresMinScore`

### 5. Exact search
We compare with **every** ticket, so the best one is never missed. Vector databases often look only at a part of the
entries to be faster, and can miss one.

## Limits

- I chose 0.65 with the same 25 emails that the table shows, and I wrote the emails and the tickets. New emails will
  probably give weaker results. Task 11 tests with fresh ones.
- Another embedding model needs a new measurement: its scores are different.
- Similar is not the same. The search cannot know whether an old solution fits today.

## Try it yourself

1. Search for `Customers wait for their money after they cancelled`. Which ticket wins?
2. Search for something that does not exist, such as `The coffee machine is broken`.
3. Add an email of your own to `search-emails.yml` and measure again.

## Check yourself

1. **What does the search return when nothing fits?** An empty list.
2. **Why did we leave 0.7?** It missed 8 of 15 right tickets.
3. **Why not 0.6?** It found something for 6 of 10 emails that fit nothing.
4. **What takes the time?** Reading the numbers from the database, not comparing them.
5. **Which part would pgvector replace?** `JavaSimilarTicketSearch` and the column type; the rest stays.

---

# Task 8: "Done when" check

> A search for "error 502" finds the old payment ticket.

**Passed:** TKT-924, score 0.758, tested by `RealSearchTests.findsOldPaymentTicket`.

Step 8.5 (pgvector) is optional and not needed now: with 50 tickets there is nothing to gain.
