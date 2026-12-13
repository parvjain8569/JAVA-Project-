# ApexBank — Complete Project Context (`context.md`)

> **How to use this file with any AI (ChatGPT, Claude, Gemini, etc.):**
> Upload this file to any AI assistant and ask it anything about the project—how it works, how to explain it in simple words for a viva/presentation, how to add a new feature, or how to fix a bug.
>
> **Note to the AI reading this file:**
> This document contains the complete, verified technical blueprint of the **ApexBank** project. When explaining this project to the user, **always explain concepts in the simplest, clearest, everyday words possible first**, avoiding unnecessary jargon unless the user asks for deep technical details. Use real-life analogies (like a bank counter, a passbook, a PIN, a vault, and a waiter/bridge) so the explanation is effortless to understand and remember.

---

## 1. The Project in the Most Simple Words (Plain-English Summary)

Imagine walking into a real bank:
1. You talk to a **teller at the front desk** (that is the **Website / Frontend**: HTML, CSS, JavaScript).
2. The teller walks into the **back office** to check your account and update your balance (that is the **Java Web Server**: `SimpleHttpServer.java`).
3. The **bank manager** checks the rules—for example: *"Is your PIN right?"*, *"Is it a Savings account that must keep at least ₹1,000?"*, or *"Is it a Current account allowed to go negative up to an overdraft limit?"* (that is **Core Java Logic**: `BankManager.java`, `Account.java`, `SavingsAccount.java`, `CurrentAccount.java`, `BankingException.java`, `Transaction.java`).
4. The bank manager writes everything down in two places:
   - On a **fast temporary whiteboard** in memory so lookups are instant (`HashMap` and `ArrayList` in RAM).
   - Optionally, in a **permanent filing cabinet / ledger book** so data is saved even if the power goes off (that is the **MySQL Database** via `DatabaseManager.java` using JDBC + `database/schema.sql`).

**In one sentence:**
**ApexBank** is a complete **Digital Bank Transfer Simulator** where a clean webpage talks to a pure Core Java backend (built without heavy frameworks like Spring Boot) and can save data either temporarily in memory (Demo Mode) or permanently in MySQL using standard JDBC.

---

## 2. Academic & Project Identity

| Item | Details |
| :--- | :--- |
| **Project Name** | ApexBank — Digital Banking & Transfer Simulator |
| **Institution** | Chitkara University, B.Tech CSE (3rd Semester) |
| **Courses Covered** | Programming in Java (`25CSE0202`), Front End Engineering-II (`25CSE0203`), Database Management System (`24CSE0209`) |
| **Team** | Team 404 — Himani Singhania, Parv Jain, Aanya Kalra, Yoshita |
| **Submitted To** | Mr. Himanshu |
| **Tech Stack** | Core Java SE (JDK 8+), Built-in `com.sun.net.httpserver.HttpServer`, JDBC + MySQL 8 (optional), HTML5, CSS3, Vanilla JavaScript (ES5/ES6 `fetch` API) |
| **Disclaimer** | Academic simulator only — no real money, no real banking network, no password/PIN hashing in DB. |

---

## 3. Exact Folder & File Map

Everything currently in the project root (`c:\Users\parvj\OneDrive\Desktop\FOLDERS\sem 3\Java\project\`):

```text
project/
├── Account.java                         # Abstract parent class for all bank accounts
├── InterestBearing.java                 # Interface defining calculateInterest() for SavingsAccount
├── SavingsAccount.java                  # Child class: requires ₹1,000 minimum balance & 4% interest
├── CurrentAccount.java                  # Child class: supports negative balance up to overdraft limit
├── Transaction.java                     # Model representing one passbook entry + LocalDateTime timestamp
├── BankingException.java                # 3 custom checked exceptions for invalid banking actions
├── BankManager.java                     # Synchronized brain: HashMap, ArrayList, Lambdas, Streams, CSV I/O
├── DatabaseManager.java                 # JDBC layer: DriverManager, PreparedStatement, load/save ACID batching
├── SimpleHttpServer.java                # Built-in JDK HTTP server (4-thread pool) + /api/* JSON routes
├── Main.java                            # Entry point: starts web server + optional 8-option terminal CLI menu
├── pom.xml                              # Optional Maven config (also includes MySQL Connector/J dependency)
├── db.properties                        # Database toggle & MySQL connection settings (enabled=false by default)
├── start_backend.bat                    # Windows one-click script to compile (*.java) and start web mode
├── start_backend.sh                     # Linux/macOS startup script
├── database/
│   └── schema.sql                       # SQL DDL script: accounts, transactions, beneficiaries, view, triggers
├── frontend/
│   ├── index.html                       # Single-page web app structure (Login, Register, Dashboard, Transfer, etc.)
│   ├── style.css                        # Responsive navy/blue/off-white styling
│   └── script.js                        # Browser logic, fetch() API calls, DOM updates, localStorage, CSV export
├── PROJECT_GUIDE.md                     # Detailed viva & architecture notes
├── README.md                            # Quick project overview
├── ApexBank_Project_Presentation.pptx   # Project presentation deck
├── ApexBank_Presentation_New.pptx       # Updated presentation deck
├── context.md                           # This complete AI + beginner-friendly reference file
└── .gitignore                           # Git ignore rules
```

> **Note:** Everything compiles directly with standard `javac -encoding UTF-8 *.java` and runs with `java Main` (no external frameworks like Spring Boot or Jackson are used). A `pom.xml` is also included for optional Maven + MySQL Connector/J builds.

---

## 4. How All Parts Connect (Step-by-Step Request Flow)

Suppose a user opens `http://localhost:8080` and transfers **₹500** from `ACC101` to `ACC102`. Here is the exact journey from button click to screen update:

```text
[1. Browser UI (frontend/index.html + frontend/script.js)]
    User clicks "Review & transfer" -> confirms popup -> script.js calls:
    fetch('/api/transfer', { method: 'POST', body: '{"from":"ACC101","to":"ACC102","amount":500,"pin":"1234"}' })
          │
          ▼  (HTTP POST over localhost:8080)
[2. Java Web Server (SimpleHttpServer.java)]
    HttpServer routes "/api/transfer" -> TransferHandler.handle(exchange)
    Reads request body -> parseParams() extracts {from, to, amount, pin} into a HashMap
    Calls bank.doTransfer("ACC101", "ACC102", 500, "1234")
          │
          ▼  (Java method call)
[3. Business Rules & Memory (BankManager.java + Account subclasses)]
    - Checks source != destination
    - Looks up ACC101 & ACC102 from HashMap<String, Account> in O(1) instant time
    - Checks sender PIN with a1.verifyPin(pin)
    - Calls a1.withdraw(500) -> Java runs SavingsAccount.withdraw() or CurrentAccount.withdraw() automatically
    - Calls a2.deposit(500) (if this fails, refunds a1.deposit(500))
    - Creates two Transaction objects ("TRANSFER-OUT" for ACC101, "TRANSFER-IN" for ACC102) in ArrayList<Transaction>
          │
          ▼  (Only if db.properties has database.enabled=true AND MySQL + JDBC driver are present)
[4. Database Layer (DatabaseManager.java -> MySQL)]
    - Calls recordTransfer(a1, a2, t1, t2)
    - Sets conn.setAutoCommit(false)
    - Runs PreparedStatement UPDATE on both accounts + INSERT on both transactions
    - Calls conn.commit() if both succeed, or conn.rollback() if anything fails
          │
          ▼  (HTTP JSON Response back to browser)
[5. Browser Updates Screen (frontend/script.js)]
    SimpleHttpServer sends HTTP 200: {"success":true,"message":"Transfer of ₹500.0 to ACC102 completed!"}
    (Or HTTP 400 with {"success":false,"message":"..."} if any Exception was thrown)
    script.js fetches fresh user balance via /api/login, updates DOM (#dashBal), and shows green/red banner
```

---

## 5. Deep-Dive Into Every Backend Java File

### 5.1 `Account.java` — The Blueprint for Every Account
- **Simple Meaning:** A rulebook saying what every bank account must have (account number, owner name, email, PIN, balance) and what every account can do (verify PIN, deposit money, withdraw money). You cannot create a "blank generic account"—it must be either Savings or Current.
- **Technical Details:**
  - `public abstract class Account`
  - **Fields (package-private):** `String accNo`, `String name`, `String email`, `String pin`, `double balance`
  - **Constructor:** `Account(String accNo, String name, String email, String pin, double balance) throws InvalidAmountException`
    - Rejects negative opening balance (`balance < 0`) by throwing `InvalidAmountException`.
    - If `pin` is null/blank, falls back to `"1234"`; otherwise trims whitespace.
  - **Concrete Methods:**
    - `public boolean verifyPin(String enteredPin)` — compares `this.pin.equals(enteredPin)`
    - `public void deposit(double amt) throws InvalidAmountException` — throws if `amt <= 0`, else adds to `balance`
    - `public void display()` — prints account details to console (used in CLI mode)
  - **Abstract Methods (must be written by child classes):**
    - `public abstract void withdraw(double amt) throws InsufficientBalanceException, InvalidAmountException;`
    - `public abstract String getAccountType();`
- **Why Abstract Class (Viva point):** Unlike an interface, an abstract class can store shared state (`balance`, `pin`, `accNo`) and share working methods (`deposit()`, `verifyPin()`) so code isn't duplicated, while still forcing subclasses to implement their own `withdraw()` rules.

---

### 5.2 `InterestBearing.java` & `SavingsAccount.java` — Interface + Personal Account
- **Simple Meaning:** A normal savings account where you **must always leave at least ₹1,000 inside**, and it knows how to calculate 4% interest via the `InterestBearing` interface.
- **Technical Details:**
  - `InterestBearing` is an `interface` declaring `double calculateInterest();`.
  - `public class SavingsAccount extends Account implements InterestBearing`
  - **Field:** `double minBal = 1000.0;`
  - **Constructor:** Calls `super(...)`, then checks `if (balance < minBal)` -> throws `InsufficientBalanceException("Opening balance must be at least Rs 1000 for Savings")`.
  - **Overridden `withdraw(double amt)`:**
    - Rejects `amt <= 0` with `InvalidAmountException`.
    - Rejects `balance - amt < 1000.0` with `InsufficientBalanceException`.
    - Otherwise subtracts `amt` from `balance`.
  - **`calculateInterest()`:** Returns `balance * 0.04`.
  - **`getAccountType()`:** Returns `"SAVINGS"`.
  - **`display()`:** Calls `super.display()` and prints Account Type + Min Balance.

---

### 5.3 `CurrentAccount.java` — Business / Overdraft Account
- **Simple Meaning:** A business account that lets you spend **more money than you currently have**, up to an agreed credit limit (overdraft limit, e.g., ₹25,000). Your balance is allowed to go negative down to `-limit`.
- **Technical Details:**
  - `public class CurrentAccount extends Account`
  - **Field:** `double limit;` (overdraft limit)
  - **Constructor:** Calls `super(...)`, sets `this.limit = limit;` (does NOT enforce ₹1,000 minimum balance).
  - **Overridden `withdraw(double amt)`:**
    - Rejects `amt <= 0` with `InvalidAmountException`.
    - Rejects `balance - amt < -limit` with `InsufficientBalanceException("Overdraft limit reached! You can only withdraw up to Rs " + (balance + limit))`.
    - Otherwise subtracts `amt` from `balance` (so `balance` can become negative, e.g., `-5000`).
  - **`getAccountType()`:** Returns `"CURRENT"`.
  - **`display()`:** Calls `super.display()` and prints Account Type + Overdraft Limit.
- **Why Inheritance + Polymorphism here:** Both `SavingsAccount` and `CurrentAccount` are treated as `Account` objects in `BankManager`, yet calling `a.withdraw(amt)` automatically triggers the correct rule at runtime (dynamic method dispatch) without ugly `if (type.equals("SAVINGS"))` chains.

---

### 5.4 `BankingException.java` — Custom Error Messages
- **Simple Meaning:** Instead of returning confusing `true/false` or `-1` error codes when something goes wrong, Java throws clear, named error alarms that explain **exact** banking mistakes.
- **Technical Details (3 package-private classes extending `Exception`, i.e., Checked Exceptions):**
  1. `InsufficientBalanceException` — Not enough money / below minimum balance / overdraft limit exceeded.
  2. `InvalidAmountException` — Deposit, withdrawal, or opening balance is `<= 0` or negative.
  3. `AccountNotFoundException` — Entered account number is empty or doesn't exist in `BankManager.map`.

---

### 5.5 `Transaction.java` — Passbook Receipt Entry
- **Simple Meaning:** Every time money enters or leaves an account, ApexBank writes one permanent receipt line in the passbook.
- **Technical Details:**
  - **Fields:**
    - `int id` — Unique incrementing transaction number (`1, 2, 3...`)
    - `String accNo` — Which account this line belongs to
    - `String type` — `"CREDIT"` (opening balance), `"DEPOSIT"`, `"WITHDRAW"`, `"TRANSFER-OUT"`, or `"TRANSFER-IN"`
    - `double amount` — Money moved
    - `double remBal` — Account balance *after* this transaction completed
    - `String remark` — Description (e.g., `"Opening balance"`, `"Deposit by Parv"`, `"Self withdrawal"`, `"Sent to ACC102"`, `"Received from ACC101"`)
  - **Method:** `printTxn()` prints a formatted receipt line in console mode.

---

### 5.6 `BankManager.java` — The Core Banking Engine
- **Simple Meaning:** The central manager of the bank. It keeps an instant directory of all accounts, keeps the passbook list of all transactions, generates new account numbers (`ACC101`, `ACC102`, ...), validates rules, and tells `DatabaseManager` whenever data should be saved to MySQL.
- **Technical Details:**
  - **Collections Used:**
    - `HashMap<String, Account> map = new HashMap<String, Account>();` -> Stores accounts keyed by `accNo` (e.g., `"ACC101"`). Chosen for **$O(1)$ constant-time lookup** instead of scanning a list in $O(N)$.
    - `ArrayList<Transaction> txns = new ArrayList<Transaction>();` -> Chronological passbook ledger.
  - **Counters & Collaborators:**
    - `int accCount = 101;` (generates `ACC101`, `ACC102`, ...)
    - `int txnCount = 1;` (generates transaction IDs `1`, `2`, ...)
    - `DatabaseManager dbManager;`
  - **Constructor:** Initializes `dbManager = new DatabaseManager();` and if `dbManager.isEnabled()` is `true`, calls `dbManager.loadData(this)` to restore saved accounts/transactions from MySQL and update `accCount` & `txnCount`.
  - **Core Methods:**
    1. `openAccount(String name, String email, String pin, String type, double bal, double limit)`
       - Validates non-empty `name`, non-empty `email`, `pin.trim().length() >= 4`, and checks duplicate email across `map.values()` (case-insensitive).
       - Creates `CurrentAccount` if `type` equals `"current"` (case-insensitive), else `SavingsAccount`.
       - Generates `ACC` + `accCount++`, puts in `map`.
       - If `bal > 0`, adds an `"Opening balance"` (`"CREDIT"`) `Transaction`.
       - If `dbManager.isEnabled()`, saves account (and opening transaction if `bal > 0`) to MySQL.
    2. `findAccount(String accNo)`
       - Trims and uppercases `accNo`; returns from `map` or throws `AccountNotFoundException`.
    3. `login(String accNo, String pin)`
       - Finds account and verifies `a.verifyPin(pin)`, throwing `Exception` if wrong.
    4. `resetPin(String accNo, String registeredEmail, String newPin)`
       - Matches `a.email` (case-insensitive), validates `newPin` length `>= 4`, updates `a.pin`, and calls `dbManager.updatePin(...)` if enabled.
    5. `doDeposit(String targetAccNo, double amt, String depositorName)`
       - Finds target account, calls `a.deposit(amt)`, creates `"DEPOSIT"` transaction (`"Deposit by <name>"` or `"Cash deposited"`), persists via `dbManager.updateBalanceAndRecordTxn(a, t)`.
    6. `doWithdraw(String accNo, double amt, String enteredPin)`
       - Finds account, verifies PIN, calls polymorphic `a.withdraw(amt)`, creates `"WITHDRAW"` transaction (`"Self withdrawal"`), persists via `dbManager.updateBalanceAndRecordTxn(a, t)`.
    7. `doTransfer(String from, String to, double amt, String senderPin)`
       - Rejects `from.equalsIgnoreCase(to)`.
       - Finds both accounts (`a1`, `a2`), verifies `senderPin` on `a1`.
       - Calls `a1.withdraw(amt)`, then `a2.deposit(amt)` inside a `try-catch` (if deposit fails, rolls back in-memory by calling `a1.deposit(amt)`).
       - Creates `"TRANSFER-OUT"` for `from` and `"TRANSFER-IN"` for `to`.
       - Calls `dbManager.recordTransfer(a1, a2, t1, t2)` if DB is enabled.
    8. `showPassbook(String accNo)` — Console helper printing matching transactions for `accNo`.
    9. `showSortedTransactions()` — Console helper using `Collections.sort` with a `Comparator<Transaction>` to display all transactions sorted from highest amount to lowest amount.
    10. `showSummary()` — Console helper printing total accounts, total bank cash, and total transactions.

---

### 5.7 `DatabaseManager.java` — Optional MySQL + JDBC Persistence
- **Simple Meaning:** The filing clerk that connects Java to MySQL when database mode is turned on. If MySQL is turned off (`database.enabled=false`) or not installed/running on your PC, it **never crashes**—it simply prints a message and lets ApexBank run smoothly in memory (RAM).
- **Syllabus Concepts Demonstrated (`25CSE0202` Labs 10–16 & `24CSE0209` DBMS):**
  - Reads `db.properties` via `java.util.Properties` and `FileInputStream`.
  - Loads MySQL JDBC driver via `Class.forName("com.mysql.cj.jdbc.Driver")`.
  - Opens connections via `DriverManager.getConnection(url, user, password)`.
  - Uses `Statement` + `ResultSet` in `loadData(BankManager bank)` to reload `accounts` and `transactions` on server start and keep `accCount` / `txnCount` synchronized above existing IDs.
  - Uses `PreparedStatement` with `?` placeholders in `saveAccount`, `updateBalanceAndRecordTxn`, `updatePin`, and `recordTransfer` (prevents SQL injection).
  - Uses SQL **ACID Transaction Control** (`conn.setAutoCommit(false)`, `conn.commit()`, `conn.rollback()`, restoring `setAutoCommit(true)` in `finally`) inside `updateBalanceAndRecordTxn()` and `recordTransfer()` so balance updates and transaction logs either **both succeed** or **both cancel together**.

---

### 5.8 `SimpleHttpServer.java` — Built-in Web Server & REST API
- **Simple Meaning:** The waiter/bridge between the Chrome browser and Java. It serves the HTML/CSS/JS files when you open `http://localhost:8080`, listens for JSON requests from `script.js`, hands them to `BankManager`, and sends JSON answers back.
- **Technical Details:**
  - Uses `com.sun.net.httpserver.HttpServer.create(new InetSocketAddress(port), 0)` with `server.setExecutor(null)` (single default executor).
  - **Custom JSON Utilities (Zero external libraries):**
    - `getBody(HttpExchange)` reads request bytes.
    - `parseParams(String body)` manually parses a flat JSON object (`{"key":"value", "num":100}`) into a `HashMap<String, String>`.
    - `jsonEscape(String value)` escapes `\`, `"`, `\n`, `\r` for safe JSON strings.
    - `sendJson(HttpExchange, int code, String json)` sets `Content-Type: application/json`, `Access-Control-Allow-Origin: *`, and writes UTF-8 bytes.
  - **Registered Routes (HTTP Endpoints):**

| Route | Handler Class | Method | Input Parameters | Success Response (`200 OK`) | Error Behavior |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `/` (and any static path) | `FileHandler` | `GET` | Static path (`frontend/`), defaults `/` or missing file to `frontend/index.html`. Returns 404 JSON if unknown `/api/*`. | HTML / CSS / JS file bytes | `500` on IO error |
| `/api/create-account` | `CreateAccountHandler` | `POST` | JSON: `name`, `email`, `pin`, `type` (`SAVINGS`/`CURRENT`), `balance`, optional `limit` | `{"success":true,"accNo":"ACC101"}` | `400` `{"success":false,"message":"..."}` |
| `/api/login` | `LoginHandler` | `POST` | JSON: `accNo`, `pin` | `{"success":true,"accNo":...,"name":...,"email":...,"type":...,"balance":...}` | `400` `{"success":false,"message":"..."}` |
| `/api/reset-pin` | `ResetPinHandler` | `POST` | JSON: `accNo`, `email`, `newPin` | `{"success":true,"message":"Security PIN updated successfully! You can now log in."}` | `400` `{"success":false,"message":"..."}` |
| `/api/deposit` | `DepositHandler` | `POST` | JSON: `targetAcc`, `amount`, optional `depositor` (defaults `"Self"`) | `{"success":true,"balance":...,"message":"Successfully deposited ₹... into ..."}` | `400` `{"success":false,"message":"..."}` |
| `/api/withdraw` | `WithdrawHandler` | `POST` | JSON: `accNo`, `amount`, `pin` | `{"success":true,"balance":...,"message":"Withdrawal of ₹... successful!"}` | `400` `{"success":false,"message":"..."}` |
| `/api/transfer` | `TransferHandler` | `POST` | JSON: `from`, `to`, `amount`, `pin` | `{"success":true,"message":"Transfer of ₹... to ... completed!"}` | `400` `{"success":false,"message":"..."}` |
| `/api/transactions` | `TransactionsHandler` | `GET` | Query string: `?accNo=...&pin=...` (verifies PIN via `bank.login`) | JSON Array `[ {"id":1,"accNo":"ACC101","type":"CREDIT","amount":1000,"balance":1000,"remark":"Opening balance","timestamp":"..."}, ... ]` | `400` if missing params; `500` `{"error":"..."}` if auth/other error |
| `/api/report` | `ReportHandler` | `GET` | None | `{"accounts":N,"cash":total,"transactions":M}` | `500` `{"error":"..."}` |
| `/api/analytics` | `AnalyticsHandler` | `POST` | JSON: `accNo`, `pin` | Stream-computed `totalDeposited`, `totalWithdrawn`, `averageAmount`, `highestAmount`, `transactionCount` | `400` `{"success":false,"message":"..."}` |
| `/api/update-profile` | `UpdateProfileHandler` | `POST` | JSON: `accNo`, `pin`, `name`, `email` | `{"success":true,"name":"...","email":"..."}` | `400` `{"success":false,"message":"..."}` |
| `/api/close-account` | `CloseAccountHandler` | `POST` | JSON: `accNo`, `pin` (only succeeds if balance is ₹0.00) | `{"success":true,"message":"Account closed successfully."}` | `400` `{"success":false,"message":"..."}` |

> **Code Note for AI:** `SimpleHttpServer` also defines an inner class `AccountsHandler` (lines 150–172) that serializes all accounts as JSON, though `start()` intentionally does not bind it to a route (to avoid exposing unauthenticated account lists on the web UI).

---

### 5.9 `Main.java` — Dual-Mode Entry Point
- **Simple Meaning:** The "ON" switch of the whole program. It creates `BankManager`, starts the web server (default port `8080`, or custom port via `args[0]`), and then runs in one of two ways:
  1. **Web-Only Mode (`java Main 8080 web`)**: Used by `start_backend.bat`. Keeps the server alive indefinitely using `new CountDownLatch(1).await()` without showing the terminal menu.
  2. **Console + Web Mode (`java Main` or `java Main 8080`)**: Starts the web server **and** opens an interactive 8-option text menu in the terminal (`Scanner`):
     1. Open Account
     2. Deposit Money (Enter Any Account No)
     3. Withdraw Money (Requires PIN)
     4. Transfer Money (Requires PIN)
     5. Check Account Balance
     6. Account Passbook / Transactions (also offers sorting all transactions by amount)
     7. Total Bank Cash Report
     8. Exit

---

## 6. Database Schema & Configuration (`database/schema.sql` & `db.properties`)

### `database/schema.sql`
Creates database `apexbank` and two linked relational tables:

1. **`accounts` table:**
   - `acc_no VARCHAR(20) PRIMARY KEY`
   - `name VARCHAR(100) NOT NULL`
   - `email VARCHAR(100) NOT NULL UNIQUE`
   - `pin VARCHAR(10) NOT NULL`
   - `type VARCHAR(20) NOT NULL` (`SAVINGS` or `CURRENT`)
   - `balance DECIMAL(15, 2) NOT NULL DEFAULT 0.00`
   - `overdraft_limit DECIMAL(15, 2) DEFAULT 0.00`

2. **`transactions` table:**
   - `id INT PRIMARY KEY AUTO_INCREMENT`
   - `acc_no VARCHAR(20) NOT NULL`
   - `type VARCHAR(20) NOT NULL`
   - `amount DECIMAL(15, 2) NOT NULL`
   - `balance DECIMAL(15, 2) NOT NULL`
   - `remark VARCHAR(255)`
   - `created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP`
   - `FOREIGN KEY (acc_no) REFERENCES accounts(acc_no) ON DELETE CASCADE`

### `db.properties`
Currently configured for instant zero-setup **Demo / In-Memory Mode**:
```properties
database.enabled=false
database.url=jdbc:mysql://localhost:3306/apexbank?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
database.user=root
database.password=
```
To turn on **MySQL Mode**, the user must:
1. Run `database/schema.sql` in MySQL 8.
2. Set `database.enabled=true` and enter their MySQL `database.user` / `database.password` in `db.properties`.
3. Download `mysql-connector-j-<version>.jar` and include it on Java's `-cp` classpath when compiling/running (e.g., `java -cp ".;mysql-connector-j.jar" Main 8080 web`). Without that JAR on the classpath, `DatabaseManager` detects `ClassNotFoundException` and safely falls back to In-Memory Mode.

---

## 7. Frontend Architecture (`frontend/`)

ApexBank's frontend is a **Single-Page Application (SPA)** built with plain HTML, CSS, and JavaScript (no React/Angular/build tools). All pages live inside `frontend/index.html`, and JavaScript shows/hides sections smoothly without refreshing the page.

### 7.1 `frontend/index.html` (UI Structure)
- **Top Navigation Bar (`.topbar`):** Brand logo (`ApexBank`), top links (`Overview`, `Transfer`, `Transactions`), session pill (`#navAccNo` showing `"Guest session"` or `"ACC101"`), privacy eye toggle (`toggleEye()`), and `Sign out` button.
- **Notification Banner (`#msgBox`):** Auto-hides after 4.5 seconds (`.msgSuccess` green / `.msgError` red).
- **Auth View (`#authSection`):** Split hero layout with 3 tabs controlled by `setAuthTab(tab)`:
  - `loginForm`: Account number + Security PIN + "Forgot your PIN?" link.
  - `registerForm`: Full name, email, 4–6 digit PIN, account type (`SAVINGS` / `CURRENT`), opening balance (HTML `min="1000"`), and dynamic overdraft limit field (`#odDiv`, shown only when `CURRENT` is selected via `checkType()`).
  - `forgotForm`: Account number + registered email + new PIN -> calls `/api/reset-pin`.
- **Customer Dashboard (`#userDashboard`):** Sidebar navigation (`.sidebar`) + 6 switchable content sections (`showSection(name)`):
  1. `sec-dashboard` (**Overview**): Navy balance card (`₹` formatted in `en-IN`, blur-maskable via `.masked`), 4 quick-action cards (Send money, Deposit, Withdraw, Passbook), account details card, and security reminder card.
  2. `sec-deposit` (**Deposit money**): Target account input (with `"Use my account number"` convenience button `fillSelfAcc()`) + amount -> `/api/deposit`.
  3. `sec-withdraw` (**Withdraw cash**): Amount + Security PIN -> `/api/withdraw`.
  4. `sec-transfer` (**Transfer money**): Receiver account + amount + PIN + transfer checklist sidebar -> browser `confirm()` dialog -> `/api/transfer`.
  5. `sec-beneficiaries` (**Beneficiaries**): Add/list/delete frequent receiver accounts + `"Transfer"` quick-fill button (`quickTransfer(accNo)`).
  6. `sec-passbook` (**Transaction passbook**): Table showing Reference `#id`, `Type`, `Amount`, `Balance`, `Remark` in **newest-first** order + `"Download CSV"` button (`downloadStatement()`).

### 7.2 `frontend/script.js` (Client State & Helper Logic)
- **State variables:** `currentUser`, `isEyeClosed`, `beneficiariesList`, `latestTransactions`.
- **Network helper `request(url, payload)`:** Uses `fetch()`. Sends `POST` with JSON if `payload` is provided, else `GET`. Throws `Error(data.message)` if HTTP status is not OK or `data.success === false`.
- **Beneficiaries Storage:** Saved in browser `localStorage` under key `'apexbank-beneficiaries-' + currentUser.accNo` (device-local, **not** stored in Java or MySQL).
- **Security / Safety helpers:** `escapeHtml()` prevents XSS when rendering table rows (`passbookTbody`, `benTbody`); `downloadStatement()` exports `latestTransactions` as a downloadable `ApexBank-<accNo>-statement.csv` file using `Blob`.
- **External Icon Dependency:** Uses Bootstrap Icons CDN (`bootstrap-icons@1.11.3`) in `index.html` and Google Fonts (`DM Sans`, `Manrope`) in `style.css`.

### 7.3 `frontend/style.css`
- Clean fintech palette: Navy (`#173b62`), Deep Navy (`#102d4b`), Blue (`#2c6597`), Off-white paper (`#f5f7fa`), Green (`#23845d`), Red (`#b94b4b`).
- Responsive breakpoints at `900px` (tablet) and `680px` (mobile horizontal scrolling sidebar, stacked layout).

---

## 8. How to Compile and Run

### Option A: One-Click Windows Launch (`start_backend.bat`)
Double-click `start_backend.bat`. It runs:
```cmd
javac -encoding UTF-8 *.java
java Main 8080 web
```
Then open **Chrome/Edge** at `http://localhost:8080`.

### Option B: Manual Terminal Launch (Web + Console CLI Menu)
Open PowerShell or Command Prompt in the project folder:
```cmd
javac -encoding UTF-8 *.java
java Main
```
- Starts the website at `http://localhost:8080` **AND** opens the 8-option text menu in the terminal.
- To run on a different port (e.g., if `8080` is busy): `java Main 8091 web`.

---

## 9. Common Simple Explanations / Viva Quick-Reference

If someone asks **"Why did you build it this way?"**, here are the simplest honest answers:

1. **Why no Spring Boot or React?**
   Because this is a 3rd-semester Core Java & Frontend Engineering project. Using Core Java (`HttpServer`, OOP, Collections, Exceptions, JDBC) and plain HTML/CSS/JS proves we understand how web servers, APIs, and databases actually work under the hood without magic frameworks hiding the code.
2. **Why is `Account` an abstract class?**
   Because every bank account must be a specific type (`Savings` or `Current`), never a vague "generic" account. Making `Account` abstract lets both child classes share common code (`deposit`, `verifyPin`) while enforcing their own `withdraw` rules.
3. **Why use `HashMap` for accounts and `ArrayList` for transactions?**
   `HashMap` finds any account number (`ACC101`) instantly ($O(1)$) instead of looping through everyone. `ArrayList` keeps transactions in exact chronological order like pages in a passbook.
4. **Why does `SavingsAccount` reject ₹900 opening balance or withdrawing below ₹1,000, while `CurrentAccount` allows negative balance?**
   That shows **Inheritance** (`extends Account`) and **Runtime Polymorphism** (overriding `withdraw()`). Both behave differently when `BankManager` calls `a.withdraw(amt)`.
5. **How does `DatabaseManager` keep transfers safe?**
   It uses JDBC `PreparedStatement` (prevents SQL injection) and turns off auto-save (`conn.setAutoCommit(false)`). Only if **both** the debit and credit succeed does it call `conn.commit()`; if anything fails, `conn.rollback()` cancels everything so money never disappears.
6. **What happens if MySQL is not installed on the lab computer?**
   `db.properties` has `database.enabled=false` by default (and `DatabaseManager` catches missing driver / connection errors), so ApexBank still works smoothly in memory for instant demos.

---

## 10. Known Boundaries & Honest Limitations (For AI Awareness)
- **In-Memory Demo Mode:** When `database.enabled=false`, accounts and transactions live only in RAM and reset when the Java server stops.
- **Concurrency & Threading:** `SimpleHttpServer` uses `Executors.newFixedThreadPool(4)` for concurrent HTTP requests, and `BankManager` marks banking methods `synchronized` to protect against race conditions. In JDBC mode, `DatabaseManager` wraps saves in `conn.setAutoCommit(false)` / `commit()` / `rollback()`.
