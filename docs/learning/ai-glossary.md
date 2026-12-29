# AI word list

One simple sentence for each word, and where you find it in this project.

## Models

| Word | Meaning | Here |
|---|---|---|
| **LLM, chat model** | A program that writes a text, one small piece after the other | `qwen2.5:3b` |
| **Embedding model** | A program that turns a text into numbers that describe its meaning | `nomic-embed-text` |
| **Local model** | It runs on your own computer; nothing is sent to an AI provider | Ollama |
| **Parameters, "3b"** | The learned numbers inside a model, here about 3 billion. More is often better, but slower | Task 1 |
| **Quantization** | Storing these numbers less exactly, so the model needs less memory | Task 1 |
| **Token** | A piece of a word; models read, write and count in tokens | Task 1, 7.1 |
| **Context window** | How many tokens a model can read and write in one call | 4096, the default of Ollama |
| **Temperature** | 0 = steady answers, higher = more variety | `application.yml` |
| **Cold start** | The first call is slow, because the model must be loaded | 7.1 |

## Asking a model

| Word | Meaning | Here |
|---|---|---|
| **Prompt** | The text that you give to a model | `src/main/resources/prompts` |
| **System prompt** | The fixed rules and the role | `*-system.txt` |
| **User prompt** | The question of this moment | `*-user.txt` |
| **Few-shot examples** | Some examples with answers inside the prompt | 7.6 |
| **Structured output** | The model must answer in a fixed form, for example JSON | `TicketAnalysis`, 7.3 |
| **AI Service** | A Java interface; LangChain4j writes the call to the model behind it | `EmailAnalyst`, `FixAdvisor` |
| **Hallucination** | The model invents something that sounds right | 7.1; "Trust this device" in 11.1 |

## Searching by meaning

| Word | Meaning | Here |
|---|---|---|
| **Embedding, vector** | The list of numbers for one text, here 768 numbers | `ticket_embeddings` |
| **Cosine similarity** | How much two such lists point in the same direction; 1 = same meaning | 8.1 |
| **Semantic search** | Search by meaning instead of by words | `JavaSimilarTicketSearch` |
| **Indexing** | Making the numbers for all solved tickets before anybody searches | `TicketIndexer` |
| **Top-K** | Take only the K best results, here 5 | 8.4 |
| **Threshold** | Below this score a result does not count, here 0.65 | 8.4 |
| **Recall** | How many of the right tickets were found | 8.4, 11.1 |
| **False alarm** | Something was found although nothing fits | 8.4, 11.1 |
| **Vector database, pgvector** | A database that compares embeddings itself. Here Java does it | 1.2, 8.3 |

## Answering with our own knowledge

| Word | Meaning | Here |
|---|---|---|
| **RAG** | First search in your own data, then give the results to the model for its answer | `FixSuggester`, 9.1 |
| **Grounding** | The model may only use the given facts | 9.1 |
| **Citation check** | Java checks that the named source was really given | `checkSource`, 9.2 |
| **Knowledge base** | The data in which the agent searches | The solved tickets |
| **Training, fine-tuning** | Changing the model itself. **We never do this** | 10.3 |

## Agents and safety

| Word | Meaning | Here |
|---|---|---|
| **Monitoring** | Watching an AI while people use it, for example how often they reject its answers | Dashboard, 12.3 |
| **Workflow** | Java decides every step; the model only answers questions | The app |
| **Agent (strict meaning)** | The model decides itself what to do next | `FixAgent`, test only, 9.4 |
| **Tool calling** | The model asks Java to run a method and gets the result | `TicketSearchTool`, 9.4 |
| **Prompt injection** | A text contains orders for the AI, such as "ignore your rules" | `InstructionDetector`, 7.4 |
| **Guardrail** | A limit in code that the model cannot talk itself around | 5.3, 9.2, 10.2 |
| **Human in the loop** | A person decides before something counts | Approve and Reject, 10.2 |
| **Fallback** | What happens if the AI fails: another try, then a person or a team | 7.5, 9.3 |

## Measuring

| Word | Meaning | Here |
|---|---|---|
| **Evaluation** | Compare many answers of the AI with answers that a person decided are right | 7.6, 11.1 |
| **Practice set** | Emails that you may look at to improve the prompt | `practice.yml` |
| **Test set** | New emails, only for measuring | `check.yml`, `final-emails.yml` |
| **Overfitting** | Very good with known emails, weaker with new ones: 100 % and then 67 % | 11.1 |
| **End to end** | Measuring the whole way, not one part | `FinalMeasurementTests` |
