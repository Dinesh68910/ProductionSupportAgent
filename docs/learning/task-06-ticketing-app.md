# Task 6: Build the ticketing app

| Step | Status |
|---|---|
| 6.1 Users table and login for two admins | Done |
| 6.2 Ticket list with status filter and number search | Next |
| 6.3 Ticket details with status, assignment and solution | |

---

# Step 6.1: Login for two admins

## Goal

Dinesh and Roja can log in with a browser. Nobody else can open any page.

## Run it

```powershell
# 1. Once: choose the email address and first password of both admins
powershell -ExecutionPolicy Bypass -File scripts\set-admin-logins.ps1

# 2. Close and reopen VS Code, then start the app
.\mvnw.cmd spring-boot:run

# 3. Open http://localhost:8080 and log in

# 4. When both logins work: remove the saved passwords, only the hashes are needed now
powershell -ExecutionPolicy Bypass -File scripts\set-admin-logins.ps1 -Clear
```

The log shows `Login created for Dinesh` and `Login created for Roja`, only at the first start.

## Flow

```text
App starts
  --> Flyway runs V3__create_users.sql
  --> AdminCreator.run()
        for each admin in application.yml:
          no email address?      --> warning, continue
          login already exists?  --> nothing to do
          password unsuitable?   --> warning, continue
          otherwise              --> PasswordEncoder.encode() --> save AppUser

Browser opens /
  --> pageSecurity: logged in? no --> /login --> LoginController.login() --> login.html

Browser sends the form (POST /login, handled by Spring Security)
  --> userDetailsService: find the user by email
  --> compare the typed password with the BCrypt hash
        |-- wrong --> /login?error
        |-- right --> / --> LoginController.home() --> home.html
```

## Classes and methods

All are in the package `ticketing.login`.

| Class | Job |
|---|---|
| `AppUser`, `AppUserRepository` | One row of `users`, and finding it |
| `AdminProperties` | Reads the `admin` section of `application.yml` |
| `AdminCreator` | Creates missing logins at startup |
| `SecurityConfig` | Who may open what, and how passwords are checked |
| `LoginController` | Shows the login page and the first page |

| Method | Purpose | Input | Output | Called by | What can fail |
|---|---|---|---|---|---|
| `AdminCreator.run` | Handles each admin | None used | None | Spring, after startup | Database unavailable |
| `createIfMissing` | Creates one login | Admin settings | None | `run` | Bad settings: only a warning |
| `isAcceptable` | Checks the password length | Password | true / false | `createIfMissing` | Nothing |
| `SecurityConfig.pageSecurity` | Rules for all pages | `HttpSecurity` | Filter chain | Spring at startup | Nothing |
| `passwordEncoder` | Creates and checks hashes | None | BCrypt encoder | Spring at startup | Nothing |
| `userDetailsService` | Finds a user for the login | Email address | User with hash and role | Spring Security, at each login | Unknown user: login refused |
| `LoginController.login` | Shows the form | None | `login` page | Browser | Nothing |
| `LoginController.home` | Greets the user | Logged-in user | `home` page | Browser | Database unavailable |

Tests:

| Test class | Proves |
|---|---|
| `LoginTests` | Visitors reach only the login page, both admins can log in, wrong logins fail, only hashes are stored |
| `AdminCreatorTests` | Missing or bad settings create no login, and do not stop the app |

## Decisions worth knowing

1. **Hash, not encryption.** A hash cannot be turned back into the password. The login hashes the typed
   password again and compares. Even someone who steals the table does not have the passwords.
2. **BCrypt is slow on purpose,** and adds random *salt*: two people with the same password get different hashes.
3. **Every page is closed unless we open it.** A page added later cannot be forgotten.
4. **Same message for a wrong password and an unknown address.** Otherwise people could test which
   addresses exist.
5. **CSRF token.** Each form has a hidden random value. Another website cannot know it, so it cannot send
   forms in your name. `th:action` adds it.
6. **A restart never changes a password,** even when the environment variable has a new value.
7. **Email addresses are not in `application.yml`,** because the code is also on GitHub.

## Limits

- There is no page to change a password. To set a new one, delete that user's row, run
  `set-admin-logins.ps1` again and restart.
- Repeated wrong logins are not blocked. The app only accepts connections from this laptop, so that is
  acceptable now. It must be added before the app is opened to a network.
- Both admins have the same rights.

## AI topics covered

No model is called yet. This step prepares the *human in the loop*.

### 1. Who approves?
In Task 10 a person approves each AI suggestion, and the app records who did it. That record is only worth
something if we know who is logged in.
**In the code:** the `Principal` in `LoginController.home`

### 2. Closed by default
The rule "nothing is allowed unless we allow it" also suits AI agents. In Task 9 the model may only use the
tools we give it.
**In the code:** `anyRequest().hasRole("ADMIN")`

## Try it yourself

1. Open http://localhost:8080/anything without logging in. You land on the login page.
2. Look at the hashes:
   `& "C:\Program Files\PostgreSQL\16\bin\psql.exe" -h localhost -U support_agent -d support_agent -c "SELECT email, password_hash FROM users"`
3. In `login.html`, change `th:action` to `action` and log in. It fails, because the CSRF token is
   missing. Then change it back.

## Check yourself

1. **Can we look up a forgotten password?** No, only the hash is stored.
2. **Who handles `POST /login`?** Spring Security, not our controller.
3. **Why does a new page need a login automatically?** `anyRequest()` covers every page not named before it.
4. **Why may the environment variables be removed later?** They are used only to create the login.
