# Task 1: Set up the software

| Step | Status |
|---|---|
| 1.1 Check Java and Ollama, create the database | Java and Ollama checked; you run the database part |
| 1.2 Decide where embeddings are stored | Decided: PostgreSQL stores, Java compares. pgvector postponed |
| 1.3 Call Ollama directly over HTTP | Done |

---

# Step 1.1: Check the tools and create the database

## Goal

Prove that the three things the agent depends on work, before writing any Java:

- **Java** runs our application.
- **Ollama** runs the AI models on this laptop.
- **PostgreSQL** stores tickets, and later the embeddings.

## Run it

From the project folder in PowerShell:

```powershell
# 1. Create the database (once)
& "C:\Program Files\PostgreSQL\16\bin\psql.exe" -h localhost -U postgres -f scripts\01-create-database.sql

# 2. Check everything
powershell -ExecutionPolicy Bypass -File scripts\check-setup.ps1
```

Command 1 first asks for your existing `postgres` password. It then asks you to choose a new
password for `support_agent`, twice. Keep that one: the application needs it later.
Command 2 asks for the `support_agent` password. Nothing appears on screen while you type.

## Flow

```text
check-setup.ps1
  |
  +-- Invoke-Check "Java"             --> Test-Java          --> java --version
  +-- Invoke-Check "Ollama models"    --> Test-OllamaModels  --> GET  /api/tags
  +-- Invoke-Check "Ollama chat"      --> Test-OllamaChat    --> POST /api/chat --> qwen2.5:3b
  +-- Invoke-Check "PostgreSQL login" --> Test-DatabaseLogin --> psql
  |
  +-- any check failed? --> exit code 1
```

What happens inside the chat check:

```text
"Say hello" --> Ollama --> split into tokens --> model predicts one token at a time --> "Hello! ..."
```

## Methods

### `check-setup.ps1`

| Function | Purpose | Returns | What can fail |
|---|---|---|---|
| `Invoke-Check(Name, Check)` | Runs one check, prints OK or FAIL | `$true` / `$false` | Nothing escapes: it catches the error so the other checks still run |
| `Test-Java` | Reads the major version and needs 17+ | Version text | Java missing or too old |
| `Test-OllamaModels` | Asks Ollama which models are downloaded | Confirmation text | Ollama not running, model missing |
| `Test-OllamaChat` | Sends "Say hello" to the model | Answer, token counts, time | Timeout, not enough memory, empty answer |
| `Test-DatabaseLogin` | Logs in as `support_agent`; also reports whether the optional pgvector is on | User and pgvector status | Wrong password, database not created |

`Invoke-Check` calls each `Test-...` function. The `-SkipDatabase` switch leaves out the login check.

### `01-create-database.sql`

1. Creates the login `support_agent`, without administrator rights. If the application is ever
   attacked, the damage stays inside its own database.
2. Asks for its password, so the password is never stored in the file.
3. Creates the database `support_agent`, owned by that login.

Running it again is safe: existing items are kept, and you are only asked for the password again.

## AI topics covered

### 1. Local LLM
An LLM (large language model) is a program that predicts the next piece of text. Ollama downloads
models and offers them through a web address on your own machine, `http://localhost:11434`. Support
emails therefore never leave the laptop, and there is no charge per call.
**In the code:** `$OllamaUrl`

### 2. Model size and quantization
Our model reports these values:

| Value | Meaning |
|---|---|
| `3.1B` parameters | 3.1 billion learned numbers. More usually means better answers, but slower and larger |
| `Q4_K_M` | Quantization: each number is stored in roughly 4-5 bits instead of 16 |

At 16 bits, 3.1 billion numbers need about 6.2 GB. Quantized, the download is 1.9 GB. A little
accuracy is lost, but the model fits on your 4 GB graphics card. When measured, it used about
2.2 GB, all of it on the card.
**In the code:** `$ChatModel = 'qwen2.5:3b'`

### 3. Tokens
Models read and write tokens, which are words or parts of words. Our run showed **31 tokens in**,
although "Say hello" is only two words. The rest is added around it: markers showing who is
speaking, and this model's built-in default system prompt. Tokens matter because they decide speed
and how much text fits in one request.
**In the code:** `prompt_eval_count` (in) and `eval_count` (out) in `Test-OllamaChat`

### 4. Context window
This is the most tokens a model can handle at once, input and output together. This model supports
32,768, but Ollama loaded it with 4,096 here to save memory. A long email chain could exceed that,
so we return to this in Task 7.

### 5. Chat model and embedding model

| | Chat model | Embedding model |
|---|---|---|
| Ours | `qwen2.5:3b` | `nomic-embed-text` |
| Input | Text | Text |
| Output | New text | A list of numbers representing the meaning |
| Used for | Analysis and suggestions (Tasks 7, 9) | Finding similar tickets (Task 8) |

### 6. Message roles
The request contains `role = 'user'`. The three basic roles are `system` (instructions from the
developer), `user` (the input) and `assistant` (the model's answer).
**In the code:** `messages` in `Test-OllamaChat`

## Try it yourself

1. Run the check twice in a row. The second chat is normally faster, because the model is already
   in memory.
2. In `Test-OllamaChat`, change `Say hello` to `Explain error 502 in one sentence`. Compare the
   tokens out and the time.
3. Run `ollama ps` straight after a check. It shows the memory used and whether the model is on
   the GPU.

## Check yourself

1. **Why do we need two models?** One writes text; the other turns text into numbers for searching.
2. **Why were there 31 input tokens for two words?** Role markers and the default system prompt are added.
3. **What does quantization trade away?** A little accuracy, in return for less memory.
4. **Why does the application not log in as `postgres`?** To limit the damage if something goes wrong.

---

# Step 1.2: Where are the embeddings stored?

## Decision

**PostgreSQL stores the numbers in a normal `real[]` column. Java compares them using LangChain4j.**
pgvector is postponed, because installing it on Windows needs a C compiler.

| | Our design now | pgvector (later, optional) |
|---|---|---|
| Creates the numbers | `nomic-embed-text` | `nomic-embed-text` |
| Connects Java to the model | LangChain4j | LangChain4j |
| Stores the numbers | PostgreSQL | PostgreSQL |
| **Compares the numbers** | **Java** | **Database** |
| Kept after a restart | Yes | Yes |
| Needs a C compiler | No | Yes, once |
| Best for | Small numbers of tickets, like our 50 | Many thousands of tickets |

## Flow (built in Task 8)

```text
Save:    solved ticket --> nomic-embed-text --> 768 numbers --> PostgreSQL real[] column

Search:  new ticket    --> nomic-embed-text --> 768 numbers
                                                   |
         PostgreSQL --> saved numbers --> Java: CosineSimilarity.between(new, old)
                                                   |
                                          sort by score --> top 5
```

The weak point is that Java reads every saved embedding for each search. That is fine for 50 tickets
and slow for 100,000. pgvector solves this with an index inside the database.

## Later: moving to pgvector (optional, step 8.5)

1. Install pgvector and enable it in the database.
2. Change the column from `real[]` to `vector(768)`. The saved numbers are converted, not created again.
3. Replace the Java comparison with a database query.

## AI topics covered

There is no code in this step. These ideas are used in Task 8.

### 1. Vector
A list of numbers, like a position on a map. A map needs 2 numbers; `nomic-embed-text` uses 768.
Texts with similar meanings get positions close to each other.

### 2. Cosine similarity
Measures whether two vectors point in the same direction. Close to 1 means similar; close to 0
means unrelated.

Example with invented 3-number vectors `[payment, login, network]`, for the new ticket
"Card payment fails" = `[0.9, 0.1, 0.0]`:

| Old ticket | Vector | Similarity |
|---|---|---|
| Payment page shows error 502 | `[0.8, 0.2, 0.1]` | 0.984 |
| User cannot log in | `[0.1, 0.9, 0.2]` | 0.214 |
| VPN keeps disconnecting | `[0.0, 0.2, 0.9]` | 0.024 |

### 3. Vector database
A database that can sort rows by similarity. pgvector gives PostgreSQL this ability. In our design
now, PostgreSQL only stores the vectors and Java does the sorting.

### 4. Semantic search and keyword search
Keyword search for "card declined" misses a ticket titled "payment failed". Semantic search
compares meaning, so it can find it.

## Check yourself

1. **Who creates the numbers?** `nomic-embed-text`, in both designs.
2. **Who compares them in our design?** Java, using LangChain4j.
3. **Are the numbers lost on restart?** No, they are saved in PostgreSQL.
4. **When would pgvector be the better choice?** With many thousands of tickets.

---

# Step 1.3: Call the two models directly

## Goal

See exactly what goes into each model and what comes out. LangChain4j will send these same kinds of
requests for us from Java, so nothing about it will be magic.

## Run it

```powershell
powershell -ExecutionPolicy Bypass -File scripts\03-try-ollama.ps1
```

Real result on this laptop:

```text
--- Chat model: text in, text out ---
Question : What does HTTP error 502 mean? Answer in one sentence.
Answer   : HTTP error 502 indicates that the server received an invalid response from an
           upstream server, effectively a "bad gateway" error.
Tokens   : 36 in, 28 out

--- Embedding model: text in, numbers out ---
Text     : Payment page shows error 502
Count    : 768 numbers
First 5  : 0.0469, 0.0424, -0.1308, -0.0503, -0.0055
```

## Flow

```text
03-try-ollama.ps1
  |
  +-- Get-ChatReply(question)
  |     --> Invoke-Ollama --> POST /api/chat  --> qwen2.5:3b       --> new text
  |
  +-- Get-Embedding(text)
        --> Invoke-Ollama --> POST /api/embed --> nomic-embed-text --> 768 numbers
```

## Methods

| Function | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `Invoke-Ollama` | Sends JSON to Ollama and reads the JSON reply | Path, request | Reply object | The two functions below | Ollama not running, timeout |
| `Get-ChatReply` | Asks the chat model | Question | Answer and token counts | Script body | A fluent answer that is wrong |
| `Get-Embedding` | Turns text into numbers | Text | 768 numbers | Script body | Model not downloaded |

## AI topics covered

### 1. System prompt and user prompt
The `system` message says how the model should behave. The `user` message is the actual question.
In Task 7, our rules go in `system` and the email text goes in `user`.
**In the code:** `messages` in `Get-ChatReply`

### 2. Temperature
Controls how random the choice of the next token is. `0` picks the most likely one, so answers are
nearly the same every time. Higher values give more variety. We want steady results for support
tickets, so we use 0.
**In the code:** `options = @{ temperature = 0 }`

### 3. Embedding
One text becomes 768 numbers, whether it is short or long. A single number means nothing to a
person; the numbers are useful only when compared with those of another text.
**In the code:** `Get-Embedding`

### 4. The models remember nothing
Each request is separate. The model does not know your previous question unless we send it again.
That is why the agent must look up old tickets and include them in the prompt (Task 9).

### 5. Hallucination
The chat model writes likely text, not checked facts. It can sound sure and be wrong, so an engineer
approves every fix.

## Try it yourself

```powershell
# 1. Ask something else
powershell -ExecutionPolicy Bypass -File scripts\03-try-ollama.ps1 -Question "How do I fix a full disk on Linux?"

# 2. Embed another text: still 768 numbers, with different values
powershell -ExecutionPolicy Bypass -File scripts\03-try-ollama.ps1 -Text "Cannot log in"
```

3. Change `temperature` to `1.5` in the script and run it three times. Compare the answers.

## Check yourself

1. **Which model answers questions, and which one helps to search?** `qwen2.5:3b` answers;
   `nomic-embed-text` helps to search.
2. **Does a longer text give more than 768 numbers?** No, the count is always the same.
3. **Why temperature 0 for tickets?** The same email should get the same category each time.
4. **Will LangChain4j replace Ollama?** No. It is the Java library that sends these requests to Ollama.
