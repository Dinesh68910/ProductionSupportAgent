# Task 12: New design for the pages

| Step | Status |
|---|---|
| 12.1 Design base, login and ticket list | Done |
| 12.2 Left side panel, dashboard with the ticket widgets | Done |
| 12.3 Chart and AI widgets on the dashboard | Done |

---

# Step 12.1: Design base, login and ticket list

## Goal

The pages worked but looked plain. Now they follow a dark dashboard design: rounded panels, pills, thin large numbers,
blue and mint colours. The filter of the ticket list also shows how many tickets are new, in progress and resolved, and
the page uses the full width of the window.

## Run it

Start the app and open http://localhost:8080. If the page still looks old, press Ctrl+F5: the browser kept the old styles.

## Flow

```text
GET /tickets --> TicketController.list()
                   |-- TicketService.list()            one page of tickets, as before
                   |-- TicketService.countByStatus()   {NEW=12, IN_PROGRESS=5, RESOLVED=64}
                   v
                 tickets.html
                   |-- filter         with the number of tickets for each status
                   '-- table

The browser then loads: /css/app.css --> /css/fonts/dm-sans.woff2
                        /css/logo.svg
```

## Classes, methods and files

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `TicketRepository.countByStatus` | Counts one status. Spring Data writes the SQL from the name | Status | Number | `TicketService` | Database off |
| `TicketService.countByStatus` | Counts every status, also those with 0 tickets | - | Status and number | `TicketController.list` | Database off |
| `TicketController.list` | As before, and gives the page `counts` and `total` | Filter, search, page | Name of the page | Browser | Unknown status: 400 |

| File | Job |
|---|---|
| `static/css/app.css` | All styles. The colours have names at the top, for example `--blue` |
| `static/css/fonts/dm-sans.woff2` | The font DM Sans, with its free licence `OFL.txt` |
| `static/css/logo.svg` | Our logo: a ticket with a check mark |
| `templates/login.html`, `tickets.html`, `fragments.html` | The new pages |

Tests: 258, of which 247 pass and 11 are skipped, because they need the real models. New: the counts with
a filter, and the page without any ticket.

## Decisions worth knowing

1. **Only real numbers.** The design picture had "13% better than yesterday". We do not measure that, so it is not shown.
2. **No buttons without a function**, such as Inbox or Reports.
3. **Each number is shown once.** The first version also had a "Queue summary" and three large numbers. They repeated
   the filter and took space from the table, so they were removed.
4. **The numbers count all tickets**, also when a filter is on. Otherwise "Resolved 100%" would appear with the filter
   Resolved.
5. **The font is in the project.** The pages need no internet, and no other company sees who opens them.
6. **The files are below `/css`**, because `SecurityConfig` allows only this folder before the login. No rule changed.
7. **A colour never stands alone.** "High" is red, but it also says "High". Not everybody sees red and green.

The welcome line and the share bar were on this page first. Step 12.2 moved them to the dashboard.

## A mistake that a test found

The share bar was missing at first:

```html
<li th:if="${count > 0}" th:with="count=${counts.get(option)}">
```

Thymeleaf has a fixed order: first `th:each`, then `th:if`, then `th:with`. The order in the file does not matter. So
`count` did not exist yet, and the condition was false. Now `th:if` asks `counts.get(option)` itself.

## AI topics covered

None. This step is Spring, HTML and CSS only. The AI part did not change.

## Limits

- The numbers do not refresh themselves; press F5.
- A small share gets a minimum width, so that its text fits. The bar is therefore not exact; the percentage is.
- Rounded percentages can add up to 99 or 101.
- The details page got the new colours, but its layout is the old one.

## Try it yourself

1. Change `--blue` in `app.css` to `#0f8a6d` and reload with Ctrl+F5. How many places change?
2. Make the browser window narrow. Below 760 pixels, each row of the table becomes a block.

## Check yourself

1. **Why does `countByStatus` return 0 instead of leaving a status out?** The page shows every status, and a missing
   value would be an error or an empty space.
2. **Why is `total` not calculated from the visible tickets?** The page shows at most 20 tickets, and only those of the
   filter.

---

# Step 12.2: Left side panel and dashboard

## Goal

After the login, an admin sees at once what needs a person. The menu is now on the left, with Dashboard and Tickets.

## Run it

Start the app, press Ctrl+F5 in the browser and log in. You land on http://localhost:8080/dashboard.

## What each widget means

"Open" means New or In progress.

| Widget | Exact meaning |
|---|---|
| Share bar | All tickets by status, also the 50 demo tickets |
| Open tickets | Not resolved |
| New today | Created since midnight, whatever the status |
| High urgency | Open, and the AI said HIGH |
| Waiting for your decision | Open, with a suggested fix that nobody approved or rejected |
| Needs attention | Open with HIGH urgency or manual review: the four oldest |
| Needs assignment | Open without a **person**. A team alone does not count |

## Flow

```text
Login --> GET / --> LoginController.home() --> redirect to /dashboard
                                                   |
                    DashboardController.show() <---+
                       |-- TicketService.countByStatus()      share bar
                       |-- DashboardService.numbers()         one SQL query, six numbers
                       |-- DashboardService.needsAttention()  one SQL query, at most four tickets
                       v
                    dashboard.html  +  fragments.html :: sidePanel('dashboard')
```

No AI is asked when the page opens. It works when Ollama is off.

## Classes and methods

| Class or file | Job |
|---|---|
| `DashboardController` | The page `/dashboard` |
| `DashboardService` | Reads the numbers with SQL |
| `KeyNumbers` | Six numbers |
| `AttentionTicket` | One card |
| `fragments.html` | The side panel, used by all three pages |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `DashboardService.numbers` | Counts in one query | - | `KeyNumbers` | `DashboardController` | Database off |
| `DashboardService.needsAttention` | Finds the oldest urgent tickets | - | At most 4 `AttentionTicket` | `DashboardController` | Database off |
| `AttentionTicket.age` | Says "2 h ago" | - | Text | `dashboard.html` | - |
| `DashboardController.show` | Fills the page | - | Name of the page | Browser | Database off |
| `LoginController.home` | Leads to the first page | - | Redirect | Spring, after the login | - |

Tests: 270, of which 259 pass and 11 are skipped. `DashboardServiceTests` gives every number a different value, so two of
them cannot be mixed up. `DashboardControllerTests` opens the page empty and with tickets.

## Decisions worth knowing

1. **The database counts, not Java.** `count(*) FILTER (WHERE ...)` counts six things in one pass. With a repository,
   Java would load every ticket with its whole text only to count it.
2. **The oldest urgent tickets come first.** These people have waited longest.
3. **A team is not a person.** The AI chooses a team, but nobody has said "I do it" yet.
4. **The side panel is one fragment with a parameter.** `sidePanel('tickets')` tells it which menu entry to mark.

## AI topics covered

No new one. But three numbers come from the AI: urgency, manual review and the suggested fixes. The urgency was right
for 19 of 30 emails in step 11.1. So "High urgency: 4" means "the AI thinks so". **An urgent ticket can be missing here.**

## Limits

- The page does not refresh itself; press F5.
- "Needs attention" shows four tickets. The number "High urgency" tells you if there are more.
- The list cannot be filtered by "without a person" yet, so the blue card leads to all tickets.

## Try it yourself

1. Assign a ticket to yourself. Which two numbers on the blue card can change?
2. Approve a suggested fix. "Waiting for your decision" goes down by one, but "Open tickets" stays. Why?

## Check yourself

1. **Why can "New today" be larger than "Open tickets"?** It also counts tickets that were created and resolved today.
2. **Why is `/dashboard` protected without a new rule?** `SecurityConfig` protects every page except the login and `/css`.

---

# Step 12.3: Chart and AI widgets

## Goal

The dashboard also shows how many tickets arrive, what the AI did with them, and whether people accept its fixes.

## Run it

Start the app, press Ctrl+F5 and open http://localhost:8080/dashboard. Move the mouse over the chart to see the number
of a day.

## What each widget means

| Widget | Exact meaning |
|---|---|
| New tickets | Tickets created on each day, or in each month. A day without tickets is 0. The last point is today, or this month, so it can still grow |
| What the AI did | All tickets that the AI has finished: fix suggested, given to a team, or manual review. Waiting tickets are not included |
| Approved or rejected | Decisions about suggested fixes. "Still open" is the same number as "Waiting for your decision" |
| Categories | Analyzed tickets for each category that the AI chose |

The buttons 7 days, 30 days and 12 months change only the chart. The other widgets count all tickets. The 50 demo tickets
are in the chart, but not in the AI widgets, because the AI never analyzed them.

## Flow

```text
GET /dashboard?period=DAYS_7
      |
DashboardController.show(period)
      |-- DashboardService.ticketsPerPeriod(period)
      |       SQL: one row for each day, with its number of tickets
      |       TicketChart: calculates scale, points and line
      |-- DashboardService.aiResults()     fix / team / manual review
      |-- DashboardService.decisions()     approved / rejected / still open
      |-- DashboardService.categories()    six categories
      v
dashboard.html draws it: SVG for the line, CSS for circles and bars. No JavaScript.
```

No AI is asked. Everything was saved in the steps 7.5, 9.1, 9.3 and 10.2, so there is no new table.

## Classes and methods

| Class | Job |
|---|---|
| `Period` | The three times: first day, distance between the points, names |
| `TicketChart` | Turns numbers into positions for the drawing |
| `AiResults` | Three numbers, their percent and the size of their circles |
| `Decisions`, `CategoryCount` | Only numbers |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `DashboardService.ticketsPerPeriod` | Counts new tickets for each day or month | `Period` | `TicketChart` | `DashboardController` | Database off |
| `DashboardService.aiResults` | Counts what the AI did | - | `AiResults` | `DashboardController` | Database off |
| `DashboardService.decisions` | Counts the decisions of people | - | `Decisions` | `DashboardController` | Database off |
| `DashboardService.categories` | Counts each category, also with 0 | - | Six `CategoryCount` | `DashboardController` | Database off |
| `Period.firstDay` | Where the chart starts | Today | Date | `DashboardService` | - |
| `TicketChart.scale` | Chooses round numbers for the left side, such as 6, 4, 2, 0 | - | Numbers | `dashboard.html` | - |
| `TicketChart.points` | Name, number and height of each point | - | `Point` list | `dashboard.html` | - |
| `TicketChart.line`, `area` | The line, and the area below it | - | SVG path | `dashboard.html` | - |
| `TicketChart.total`, `busiest` | The sentence above the chart | - | Number, name | `dashboard.html` | - |
| `AiResults.percent`, `circle` | Share, and diameter of a circle | One of the numbers | 0 to 100 | `dashboard.html` | - |
| `DashboardController.show` | Now with the period | `period`, or 30 days | Name of the page | Browser | Unknown period: 400 |

Tests: 286, of which 275 pass and 11 are skipped, because they need the real models. New are the first and last second of
a period, quiet days, the calculation of the drawing, and the empty page.

## Decisions worth knowing

1. **`generate_series` makes the days.** A normal `GROUP BY` returns only days with tickets. The line would then jump
   over quiet days and look busier than it was.
2. **The line never shows a wrong height.** Many curves swing above the highest point. Ours is flat at each point, so
   it stays between the two numbers.
3. **The area of a circle fits the number, not its diameter.** Otherwise a number twice as large would look four times
   as large.
4. **All drawings have one blue.** Each has its name beside it, so different colours would add nothing.
5. **No chart library.** One line needs no extra JavaScript, and nothing is loaded from the internet.

## AI topics covered

**Watching an AI in use (monitoring).** In step 11.1 we measured the AI with 30 emails whose answers we knew. In daily
use, nobody knows the right answer. But people leave signals:

| What you see | What it can mean |
|---|---|
| Many fixes are rejected | The old solutions do not fit, or the model writes them badly |
| Nearly all go to a team | The knowledge is too small, or the limit 0.65 is too strict |
| Much manual review | Ollama is off or too slow, or the injection check is too strict |
| One category grows suddenly | A real problem in a system, or the model puts everything there |

**A signal is not a proof.** An approved fix was accepted by a person, but it can still be wrong. And "1 of 2 rejected"
says little: look again after 30 or more decisions.

## Limits

- The categories are what the AI chose. In step 11.1, 20 of 30 were right.
- The AI widgets count all tickets since the beginning, so a change of last week is hard to see.
- A fix nobody decided about, on a ticket that is already resolved, counts in "Fix suggested" but not in "Still open".
- The page does not refresh itself; press F5.
- On a phone, tap on the chart to see a number.

## Try it yourself

1. Reject a suggested fix. Which three numbers change?
2. In `TicketChart.line`, replace `middle` with `x(i)` in the first curve point. What happens to the line?
3. Open `/dashboard?period=DAYS_90`. Why does the page not open?

## Check yourself

1. **Why can the AI widgets show fewer tickets than the chart?** Waiting tickets and the demo tickets have no AI result.
2. **Why is a high share of approved fixes not enough to trust the AI alone?** People can approve too quickly, and the
   tickets with no suggestion or with manual review are not part of this share.
