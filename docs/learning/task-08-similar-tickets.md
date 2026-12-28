# Task 8: Find similar tickets

| Step | Status |
|---|---|
| 8.1 Turn sentences into numbers and compare them | Done |
| 8.2 Create about 50 dummy solved tickets | Done |
| 8.3 Store their embeddings in PostgreSQL | Next |
| 8.4 Search: the 5 most similar tickets above a minimum score | |
| 8.5 Optional, later: pgvector | |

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
But these are three searches; step 8.4 checks it with more tickets.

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
