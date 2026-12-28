# Demo: Production Support Agent in 5 minutes

For the person who presents. The manager sees one email become a ticket with a suggested fix, approves it, and sees
the agent use a solution that was written during the demo.

## 15 minutes before

1. Start PostgreSQL and Ollama. Close big programs: the laptop has little memory.
2. Start the app with the 50 old example tickets:

   ```powershell
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--demo.solved-tickets=true"
   ```

3. Log in at http://localhost:8080.
4. Open a second mailbox, from which you send the emails. Save the three emails below as drafts.
5. **Warm up:** send any short email and wait for its result. This loads both AI models, so the demo does not start
   with a long pause.
6. **If you practised before:** set every solved "Drive S:" or "Shared folders" ticket back to "In progress".
   Otherwise email 2 already finds your own solution from the practice.
7. Do not practise in the last hour: the app answers one person at most 5 times per hour, and then the automatic reply
   would be missing.

## The five minutes

| Time | You do | You say |
|---|---|---|
| 0:00 | Send **emails 1 and 2**, then show the ticket list | "Engineers sort support emails by hand and solve the same problems again. This agent does the first part. It runs only on this laptop, and the tools are free." |
| 1:00 | Refresh. Show the two tickets, and the automatic reply in the other mailbox | "Every email becomes a ticket, and the sender gets the number at once." |
| 1:30 | Open the ticket of **email 1**: category, urgency, suggested fix, old ticket | "The old ticket is about a payment page with error 502. The email uses other words. The agent finds the old ticket by its meaning, not by its words." |
| 2:10 | Compare the fix with the original solution, press **Approve** | "The agent only suggests. A person decides, and we save who and when. It changes nothing in any system." |
| 2:30 | Open the ticket of **email 2**: no fix, Infrastructure Team | "For this one it knows no solution. It does not invent one; it gives the ticket to the right team." |
| 2:50 | Paste **the solution**, set the status to Resolved, press Save. Wait 10 seconds, send **email 3** | "The engineer solves it and writes down what was wrong. Now somebody else reports the same problem in other words." |
| 3:20 | Show the results below while the app works | "We tested it with 30 new emails." |
| 4:20 | Refresh, open the ticket of **email 3** | "The new suggestion comes from the ticket we solved a minute ago. Nobody trained the AI; our knowledge grew." |
| 4:45 | End | "Next, I suggest a test with real, anonymised emails of one team." |

The pages do not refresh themselves: press F5. A result needs up to a minute after you send the email.

## The results to show

Measured on 28 December 2026 with 30 new, invented emails:

| Question | Result |
|---|---|
| Did it find the old ticket with the same problem? | **18 of 18** |
| Was the suggested fix useful? | **15 of 21** (71 %) |
| Was the category right? | **20 of 30** (67 %) |
| No old ticket: did it go to the right team? | **7 of 12** (58 %) |
| Time from email to ticket | **23 seconds** on average, without the delivery time of Gmail |

Say it openly: **finding old solutions is the strength; the category is not reliable yet.** That is why a person
approves every fix. The emails and answers are invented, so real emails can give other numbers.

## Questions the manager may ask

| Question | Answer |
|---|---|
| Does our data leave the company? | The AI runs on this laptop and sends nothing to an AI provider. The emails themselves go through the Gmail test account. |
| What if the fix is wrong? | It happened 6 times in 21. The original solution is shown next to it. The engineer presses Reject, and the ticket goes to a team. |
| Can an email trick the AI? | Emails that look like orders to an AI are not sent to it; a person reads them. The check finds known English patterns, not every trick. |
| What does it cost? | No licence costs. The small model runs on a normal laptop. |
| How can it get better? | Real solved tickets, and a stronger model on a better computer. Both must be measured again. |
| Does it work with Jira or ServiceNow? | Not yet. It is on the list for after version 1. |

## If something goes wrong

| Problem | What to do |
|---|---|
| No ticket after one minute | Look at the log. Is the internet connection working? |
| "Waiting for the AI" for more than a minute | Is Ollama running? The ticket is safe, and the app tries again by itself. |
| Another result than expected | Use it: "This is why a person decides." Press Reject. |
| Nothing works | Show the tickets from your practice run. |

## The three emails

### Email 1: the agent knows a similar problem

**Subject:** Renewal payments failing on website

```text
Hi,

Policyholders tell us that the website breaks when they try to renew. After
choosing the card, only a white page with "Bad Gateway" appears. It happens to
everyone, and no renewal has been completed since this morning.

Please help quickly.

Regards,
Vikram
Renewals Team
```

### Email 2: a new kind of problem

**Subject:** Drive S: has gone for everyone

```text
Hi Support,

Nobody in the building can open the shared files on drive S:. Windows says
"The network path was not found". All departments have stopped working.

Thanks,
Gautam
```

**The solution:**

```text
The file server had lost its network connection after a change in the firewall. The network team corrected the firewall rule and restarted the file server.
```

### Email 3: the same problem as email 2, in other words

**Subject:** Shared folders cannot be opened

```text
Hello,

Since this morning our whole office cannot reach the common folders on the
network. Word and Excel files that we all use are not available.

Regards,
Kunal
```
