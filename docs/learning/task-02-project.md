# Task 2: Create the project

| Step | Status |
|---|---|
| 2.1 Spring Boot project, Maven Wrapper, local git | Done |
| 2.2 Packages and `application.yml` | Done |

---

# Step 2.1: The smallest Spring Boot project

## Goal

An application that starts without errors. Everything else is added to it in small steps.

## Run it

```powershell
.\mvnw.cmd test              # run the tests
.\mvnw.cmd spring-boot:run   # start the app; press Ctrl+C to stop
```

Then open http://localhost:8080. You see an error page with **404**. That is correct: the server is
running, but we have no pages yet.

Java 25 prints some `WARNING` lines about Maven and Mockito. They come from those tools, not from our
code. Look for `BUILD SUCCESS`.

## Flow

```text
mvnw.cmd spring-boot:run
  --> downloads Maven 3.9.11 (first time only)
  --> compiles the code
  --> SupportAgentApplication.main()
        --> SpringApplication.run()
              --> finds components in com.learning.supportagent and below
              --> auto-configuration sees Spring Web and starts Tomcat on port 8080
              --> "Started SupportAgentApplication in 1.493 seconds"
```

## Files

| File | Purpose |
|---|---|
| `pom.xml` | Project name, Spring Boot version and libraries |
| `mvnw.cmd`, `mvnw`, `.mvn/` | Maven Wrapper: uses the right Maven, because the installed 3.6.2 is too old |
| `SupportAgentApplication.java` | Starts the app |
| `SupportAgentApplicationTests.java` | Checks that the app can start |
| `.gitignore` | Keeps build output, secrets and private notes out of git |
| `.gitattributes` | Keeps the correct line endings in the wrapper scripts |

## Methods

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `SupportAgentApplication.main` | Starts Spring and the web server | Command-line options | None; keeps running | Java | Port 8080 in use, wrong settings |
| `SupportAgentApplicationTests.contextLoads` | Proves that Spring can start | None | Pass or fail | `mvnw test` | Any broken component or setting |

## AI topics covered

**None in this step.** It prepares for the AI part:

- LangChain4j will be one more dependency in `pom.xml` (Task 7).
- The AI is only one part of the application. Email, database, rules and screens are normal Java.
- `contextLoads` will warn us if adding an AI library breaks the startup.

## Try it yourself

1. Start the app on another port:
   `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081"`
2. Remove `@SpringBootApplication`, run the tests and read the error. Then put it back.
3. Run `.\mvnw.cmd dependency:tree` to see how many libraries one starter brings in.

## Check yourself

1. **Why is a 404 a good result here?** The server answered; we just have no page yet.
2. **Why use `mvnw.cmd` instead of `mvn`?** It uses Maven 3.9.11; Spring Boot needs 3.6.3 or newer.
3. **Why does an empty test method check anything?** `@SpringBootTest` starts Spring before it runs.
4. **Why must our packages be under `com.learning.supportagent`?** Spring only searches there.

---

# Step 2.2: Packages and settings

## Goal

Give each part of the agent its own place, and keep the values we will want to change out of the
Java code.

## Packages

| Package | Job | Filled in |
|---|---|---|
| `email` | Read emails, send replies | Tasks 3-5 |
| `ticketing` | Tickets and web pages | Tasks 5, 6, 10 |
| `knowledge` | Embeddings and similar tickets | Task 8 |
| `agent` | Talk to the AI models | Tasks 7, 9 |
| `rules` | Decisions made by Java, not by the AI | Task 9 |

Each has only a `package-info.java`, which describes the package. `agent` also has `AgentProperties`.

## Flow

```text
Environment variable CHAT_MODEL (optional)
  --> application.yml:  chat-model: ${CHAT_MODEL:qwen2.5:3b}
        --> @ConfigurationPropertiesScan finds AgentProperties
              --> Spring creates Ai and Search; their constructors check the values
                    |-- valid   --> the app starts; any class can ask for AgentProperties
                    |-- invalid --> the app stops with a clear message
```

`${CHAT_MODEL:qwen2.5:3b}` splits at the first colon: the name is `CHAT_MODEL`, and the default is
`qwen2.5:3b`.

## Methods

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `Ai` constructor | Checks the model settings | URL, two model names, temperature | `Ai` record | Spring at startup | Empty name, temperature outside 0-2 |
| `Ai.requireText` | Refuses an empty value | Value, setting name | None | `Ai` constructor | Missing or blank value |
| `Search` constructor | Checks the search settings | Maximum results, minimum score | `Search` record | Spring at startup | Fewer than 1 result, score outside 0-1 |

Tests in `AgentPropertiesTests`:

| Test | Proves |
|---|---|
| `readsApplicationYml` | Values reach the Java object |
| `chatModelCanBeReplaced` | `CHAT_MODEL` changes the model without a code change |
| `rejectsScoreAboveOne` | A bad value is refused |

## AI topics covered

No model is called yet, but these settings control how the AI will behave.

### 1. Why the model name is a setting
Models change often. In Task 11 we compare `qwen2.5:3b` with `qwen3.5:4b` by changing one value.
The embedding model is different: if it changes, all saved embeddings must be created again, because
numbers from two models cannot be compared.

### 2. Temperature
0 gives steady answers, which suits sorting tickets into categories.
**In the code:** `agent.ai.temperature`

### 3. Top-K and minimum score
`max-results: 5` returns at most 5 similar tickets. `min-score` drops weak matches, so the AI is not
given unrelated tickets. If it is too low, bad suggestions get through; if too high, good matches are
missed. 0.7 is only a starting guess, which we tune in Task 8.
**In the code:** `agent.search`

### 4. AI and rules are kept apart
The `agent` package suggests; the `rules` package decides. An AI answer can vary or be wrong, while a
Java rule always gives the same result.

## Safety

- `server.address: localhost` means other computers on the network cannot open the app.
- Passwords will come from environment variables with no default. The first is added in Task 3.

## Try it yourself

1. Start with a bad value and read the message:
   `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--agent.search.min-score=1.5"`
2. In `application.yml`, delete the text after `chat-model:` and start the app. Then put it back.
3. Add a test that checks `new AgentProperties.Search(0, 0.7)` is refused.

## Check yourself

1. **What does `${CHAT_MODEL:qwen2.5:3b}` mean?** Use the variable `CHAT_MODEL`, or `qwen2.5:3b` if
   it is not set.
2. **Why stop at startup for a bad setting?** It is easier to fix than strange AI answers later.
3. **What must happen if the embedding model changes?** All embeddings must be created again.
4. **Who picks the team for a ticket, the AI or a rule?** A Java rule, in the `rules` package.
