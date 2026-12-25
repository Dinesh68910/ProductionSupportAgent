# Task 7: Analyze emails with AI

| Step | Status |
|---|---|
| 7.1 "Hello LLM": one simple call from Java | Done |
| 7.2 AI Service with system and user prompts | Done |
| 7.3 Structured output: category, urgency, error, summary | Next |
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
Step 7.2 does that.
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

- `HelloModel` is only for learning and for your own questions. The agent uses the AI Service from step 7.2.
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

---

# Step 7.2: AI Service with system and user prompts

## Goal

The model gets our instructions and one email, and describes the problem in four lines. The result is still
plain text, and tickets do not use it yet.

## Run it

```powershell
# The standard email
.\mvnw.cmd test "-Dtest=RealModelTests#analyzesEmail" "-Dollama=true"

# Your own email
.\mvnw.cmd test "-Dtest=RealModelTests#analyzesEmail" "-Dollama=true" "-Dsubject=Cannot log in" "-Dbody=I only see Invalid credentials."
```

Real result for "The payment page shows error 502 since 10:15. Customers cannot pay.":

```text
Category: Server Error
Urgency: high
Error: 502
Summary: Customers cannot pay due to a 502 server error on the payment page.
```

## Flow

```text
At startup
  ChatModelConfig.emailAnalyst() --> AiServices.create() --> LangChain4j writes the class for EmailAnalyst

For each email
  RealModelTests --> EmailAnalyst.analyze(subject, body)
    --> system prompt: analyze-email-system.txt            our instructions
    --> user prompt:   analyze-email-user.txt              {{subject}} and {{body}} are filled in
    --> ChatModel.chat() --> Ollama --> qwen2.5:3b
  <-- the answer as a String
```

## Classes and methods

| Class or file | Job |
|---|---|
| `EmailAnalyst` | The AI Service: an interface without code of our own |
| `ChatModelConfig` | Now also creates the AI Service |
| `prompts/analyze-email-system.txt` | Who the model is, what to answer, and the rules |
| `prompts/analyze-email-user.txt` | The place for the email |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `EmailAnalyst.analyze` | Describes an email | Subject, body | Text with four lines | `RealModelTests` | Ollama off, too slow |
| `ChatModelConfig.emailAnalyst` | Creates the service | `ChatModel` | `EmailAnalyst` | Spring at startup | A prompt file is missing |

Tests:

| Test class | Proves |
|---|---|
| `EmailAnalystTests` (fake model) | Instructions and email are sent separately, nothing is remembered, special characters are safe |
| `RealModelTests.analyzesEmail` | The real model answers with the four lines |

## Decisions worth knowing

1. **Prompts are in text files, not in Java.** They change often, and are easier to read and compare there.
   They are part of the program, so they are committed like code.
2. **The interface says what we want, not how.** The rest of the code calls `analyze(subject, body)` and does
   not know that a model is behind it. Tests can replace it easily.
3. **No memory.** LangChain4j can add earlier messages to each call. We do not want that: details of one
   customer's email must not appear in the analysis of another.

## AI topics covered

### 1. System prompt and user prompt

| | System prompt | User prompt |
|---|---|---|
| Contains | Our instructions | The data: one email |
| Changes | Never, until we edit the file | With every email |
| Written by | Us | A stranger |

We sent the same email with and without the system prompt. Without it, the model did not analyze the email.
It wrote a new one:

```text
Hello team,
I hope this email finds you well. I am writing to inform you that the payment page has been
experiencing issues since 10:15 AM. ...
```

**In the code:** `@SystemMessage` and `@UserMessage` in `EmailAnalyst`

### 2. What makes a prompt work

| Part | In our prompt |
|---|---|
| Role | "You are an engineer in a production support team" |
| Task | "write a short analysis for your colleagues" |
| Format | "exactly these four lines and nothing else" |
| Meaning of the words | When urgency is high, medium or low |
| A way out | "If the email contains no error code or message, write Error: none" |

The way out matters. Without it, a model tends to invent an error, because it was asked for one.
Writing and improving prompts like this is called *prompt engineering*.
**In the code:** `prompts/analyze-email-system.txt`

### 3. Prompt template
The user prompt has holes, `{{subject}}` and `{{body}}`, which LangChain4j fills for each email. It fills them
only once: an email that itself contains `{{subject}}` stays as it is.
**In the code:** `@V("subject")`, and the test `doesNotFillPlaceholdersInsideEmail`

### 4. AI Service
An AI Service is a Java interface with a model behind it, like a Spring Data repository with a database behind it.

| | Spring Data repository | AI Service |
|---|---|---|
| We write | Interface and method names | Interface and prompts |
| The library writes | SQL and mapping | Messages and the call |
| Same input, same result? | Yes | Not always |

**In the code:** `AiServices.create(EmailAnalyst.class, model)`

### 5. A prompt asks; it does not guarantee
Two real answers that are not right:

| Email | Answer | Problem |
|---|---|---|
| "I only see Invalid credentials" | `Error: none` | The message is in the email, and even in the model's own summary |
| "Thank you for your help last week" | `Summary: Customer is asking for help ...` | The person asked for nothing |

A small model follows most instructions, not all. Better prompts and examples help, and step 7.6 measures how
often the answers are right. The final decision stays with a person.

## Limits

- The result is text. Java cannot use "Urgency: high" safely, and the model chooses its own category names,
  such as `Server Error` or `Inquiry`. Step 7.3 solves both.
- An email could contain orders to the model. Step 7.4 deals with that.
- The context window holds 4096 tokens. Ollama cuts longer input without telling us, so long emails need a limit too (step 7.4).

## Try it yourself

1. In `analyze-email-system.txt`, change "in one sentence" to "in at most five words". Run it again. No Java changes.
2. Remove the sentence about `Error: none`, and analyze an email without an error. Does the model invent one? Put it back.
3. Add `"-Dbody=Die Zahlungsseite zeigt Fehler 502"`. In which language does the model answer?

## Check yourself

1. **What belongs in the system prompt, and what in the user prompt?** Our instructions, and the data of this one call.
2. **Who writes the class for `EmailAnalyst`?** LangChain4j, at startup.
3. **Why does the service have no memory?** Emails of different people must not mix.
4. **The prompt says "exactly these four lines". Can Java rely on it?** No. It is a request, not a guarantee.
