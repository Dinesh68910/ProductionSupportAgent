# Task 7: Analyze emails with AI

| Step | Status |
|---|---|
| 7.1 "Hello LLM": one simple call from Java | Done |
| 7.2 AI Service with system and user prompts | Next |
| 7.3 Structured output: category, urgency, error, summary | |
| 7.4 Protection against prompt injection | |
| 7.5 Retry, and manual review if the AI fails | |
| 7.6 Check against 10 labelled emails | |

---

# Step 7.1: Hello LLM

## Goal

Java asks the local model one question and gets an answer. Emails and tickets do not use the AI yet.

## Run it

Ollama must be running. The mailbox and the database are not needed.

```powershell
# The standard question
.\mvnw.cmd test "-Dtest=RealModelTests" "-Dollama=true"

# Your own question
.\mvnw.cmd test "-Dtest=RealModelTests" "-Dollama=true" "-Dquestion=What is a database index?"
```

Real result on this laptop:

```text
Question: What does HTTP error 502 mean? Answer in one sentence.
Call 1: HTTP error 502 indicates that the server received an invalid response from an upstream server, ...
        44 tokens in, 28 tokens out, 13.7 seconds
Call 2: (the same answer)
        44 tokens in, 28 tokens out, 2.8 seconds
```

## Flow

```text
At startup
  application.yml --> AgentProperties --> ChatModelConfig.chatModel() --> ChatModel (nothing is sent)

For each question
  RealModelTests --> HelloModel.ask(question)
    --> ChatModel.chat()          LangChain4j turns the question into JSON
    --> POST /api/chat            Ollama loads the model if needed
    --> qwen2.5:3b                writes the answer, token by token
    <-- ChatResponse              LangChain4j turns the JSON into Java objects
  <-- ModelAnswer(text, tokensIn, tokensOut, time)
```

This is the same call as in `scripts/03-try-ollama.ps1` (step 1.3). LangChain4j now does the HTTP and JSON work.

## Classes and methods

| Class | Job |
|---|---|
| `ChatModelConfig` | Connects to Ollama with our settings |
| `HelloModel` | Asks a question |
| `ModelAnswer` | The answer with tokens and time |
| `AgentProperties` | Now also has `agent.ai.timeout` |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `ChatModelConfig.chatModel` | Creates the connection | `AgentProperties` | `ChatModel` | Spring at startup | Nothing, even if Ollama is off |
| `HelloModel.ask` | Asks and measures | Question | `ModelAnswer` | `RealModelTests` | Ollama off, model missing, too slow |

Tests:

| Test class | Uses | Proves |
|---|---|---|
| `HelloModelTests` | A fake model | Our code returns the text, tokens and time |
| `ChatModelConfigTests` | A small web server that plays Ollama | Settings are sent; the time limit works; the app starts without Ollama |
| `RealModelTests` | The real model | The connection really works. Skipped without `-Dollama=true` |

## Decisions worth knowing

1. **Our code sees only the interface `ChatModel`.** Another model needs a new setting. Another provider needs
   a change only in `ChatModelConfig`.
2. **The stable LangChain4j library, not its Spring starter.** The starter is still beta and is built for a
   newer Spring Boot than ours. One `@Bean` replaces it.
3. **A time limit of 120 seconds.** A model can hang. Without a limit, the agent would wait for ever.
4. **No automatic retry.** LangChain4j normally tries again by itself. We turned that off, so that step 7.5
   decides it in one place.
5. **Jackson 2.23.0 in `pom.xml`.** LangChain4j is built with it. Spring Boot would choose an older version.

## AI topics covered

### 1. The call to a model
A model is a function: text in, text out. It remembers nothing between calls. Call 2 did not know about call 1.
Everything the model should know must be in the message, every time.
**In the code:** `model.chat(...)` in `HelloModel.ask`

### 2. Tokens in and tokens out
A *token* is a piece of a word. Tokens in is what the model reads; tokens out is what it writes.

| | Meaning | Effect |
|---|---|---|
| Tokens in | Question and instructions | Must fit in the *context window* (4096 tokens in Ollama here) |
| Tokens out | The answer | Written one by one, so long answers take longer |

Why 44 tokens for one short question? Ollama added a hidden text, because we sent no instructions:
`You are Qwen, created by Alibaba Cloud. You are a helpful assistant.` That is the default *system prompt* of
this model. With a system prompt of our own the default disappears: with only "Hi" there, it was 29 tokens.
In step 7.2 we write our own.
**In the code:** `response.tokenUsage()`

### 3. Cold start
The first call took 13.7 seconds, the second 2.8. In the first one, Ollama had to load about 2 GB into the
graphics card. It unloads the model after about 5 minutes without questions.
**In the code:** `timeout` in `ChatModelConfig`, long enough for a cold start

### 4. Hallucination
We asked: `What is ticket TKT-1001 about?` The model has never seen our tickets. Its two answers:

```text
Call 1: ... a request to improve the user experience for flight booking on the company's website.
Call 2: ... a request to improve the user experience on the cloud platform.
```

Both are invented, and both sound certain. This is called *hallucination*. A model writes text that is likely,
not text that is checked. So we give it the facts (Task 9), check its output in Java, and let a person decide (Task 10).

### 5. Temperature
At 0 the model always takes the most likely next token; higher values add chance. But look again at the two
answers above: they are different, **at temperature 0**. It makes answers steadier, not guaranteed equal:
tiny differences in the calculation can change a close decision. So we never compare model text word by word.
**In the code:** `.temperature(ai.temperature())`

### 6. Testing code that uses AI
The real model is slow, and its answers can change. So normal tests use a fake model and check *our* code.
A few separate tests use the real model. Its quality is measured in step 7.6.
**In the code:** `FakeModel` in `HelloModelTests`

## Limits

- `HelloModel` is only for learning. From step 7.2 on, an AI Service takes its place.
- The answer comes in one piece at the end, not word by word. Emails do not need more.

## Try it yourself

1. Ask about something only you know, such as your company's server names. Does the model admit that it does not know?
2. Add `"-Dagent.ai.temperature=1.5"` to the command. The two answers now differ more often.
3. Add `"-DCHAT_MODEL=not-installed"`. The error says `model 'not-installed' not found`.

## Check yourself

1. **Why is the first call slower?** Ollama must load the model into memory.
2. **Does call 2 know the answer of call 1?** No. A model remembers nothing between calls.
3. **Why were there more tokens in than we wrote?** The default system prompt of the model is added.
4. **Can we trust an answer that sounds certain?** No. Invented answers sound the same as right ones.
5. **Why do most tests use a fake model?** They are fast, need no Ollama, and always give the same result.
