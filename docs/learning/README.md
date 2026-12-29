# Learning notes

Production Support Agent: an email becomes a ticket, the AI looks for a similar solved ticket and suggests a fix, and a
person approves it.

## The way of an email

```text
email --> ticket and reply --> AI analysis --> search in solved tickets --> suggested fix --> Approve or Reject
          Task 4, 5            Task 7          Task 8       |               Task 9            Task 10
                                                            +--> nothing similar: a team
                                                                 Task 9
          a person solves the ticket --> its solution is found by the next search
          Task 6                         Task 10
```

## The notes

| Note | What was built | Main AI topics |
|---|---|---|
| [Task 1](task-01-setup.md) | Ollama, database | Local models, tokens, embeddings |
| [Task 2](task-02-project.md) | Spring Boot project | AI settings |
| [Task 3](task-03-gmail.md) | Connection to Gmail | - |
| [Task 4](task-04-receive-emails.md) | Reading emails | Clean input, untrusted input |
| [Task 5](task-05-save-tickets.md) | Tickets and replies | Memory of an agent, preventing loops |
| [Task 6](task-06-ticketing-app.md) | Login, list, details page | Human in the loop |
| [Task 7](task-07-ai-analysis.md) | Category, urgency, summary | Prompts, structured output, prompt injection, evaluation |
| [Task 8](task-08-similar-tickets.md) | Similar tickets | Embeddings, cosine similarity, top-K |
| [Task 9](task-09-suggest-fix.md) | Suggested fix or team | RAG, checking the source, tools and agents |
| [Task 10](task-10-approval.md) | Approve and reject | Feedback, growing knowledge |
| [Task 11](task-11-test-and-demo.md) | Measurement and demo | Evaluation from end to end |
| [Task 12](task-12-design.md) | New design, side panel and dashboard | Watching an AI in use |
| [Task 13](task-13-chat.md) | Chat window (step 13.1 of 5 is done) | Grounding; more from step 13.2 |

Words you forgot: [ai-glossary.md](ai-glossary.md). Presenting it: [demo-script.md](../demo-script.md).

## Where the AI is in the code

Only three places talk to a model. Everything else is normal Java.

| Class | Model | Question to the model |
|---|---|---|
| `EmailAnalyst` | Chat | What kind of problem is it, and how urgent? |
| `TextEmbedder` | Embedding | Which numbers describe the meaning of this text? |
| `FixAdvisor` | Chat | Which of these old tickets fits, and what should we do now? |

(`HelloModel` is the first experiment from step 7.1. The agent does not use it.)

| Decided by Java or a person, never by the AI | Class |
|---|---|
| Is the email safe to give to the AI? | `InstructionDetector` |
| Which old tickets are similar enough? | `JavaSimilarTicketSearch` |
| Was the named source really given? | `FixSuggester` |
| Which team? | `TeamRules` |
| Is the fix accepted? | A person, saved by `SuggestionService` |

## If you have one hour

1. `EmailAnalyzer` and `prompts/analyze-email-system.txt`: how one question to a model works
2. `JavaSimilarTicketSearch`: search by meaning
3. `FixSuggester`: RAG in one class
4. `EmailToTicketTests`: the whole way in one test
5. [Results of Task 11](task-11-test-and-demo.md): how good it really is
