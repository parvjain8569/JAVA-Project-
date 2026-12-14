# ApexBank — Complete Study & Viva Notes (`NOTES.md`)

> **Who this is for:** A complete, step-by-step guide written in **simple, everyday English** so you understand every single file, line, connection, database table, and button in **ApexBank** — and can answer any teacher/viva question without getting stuck.

---

## 1. The Whole Project in 60 Seconds (Simple Bank Analogy)

Think of **ApexBank** like a real bank branch:

1. **The Front Desk / Counter (`frontend/` — HTML, CSS, JavaScript):**
   This is what the customer sees in Chrome (`http://localhost:8080`). They type their account number, PIN, transfer amount, etc., and click buttons.
2. **The Receptionist / Bridge (`SimpleHttpServer.java`):**
   Java has a built-in web server (`HttpServer`). When you click a button in the browser, JavaScript sends a JSON message over `localhost:8080`. `SimpleHttpServer` catches that message, reads what you asked for, hands it to `BankManager`, and sends back a JSON reply (`200 OK` or `400 Bad Request`).
3. **The Bank Manager (`BankManager.java`):**
   The brain of the bank. It checks your PIN, prevents negative balances, runs transfers safely, tracks your passbook, and calculates analytics.
4. **The Bank Rulebooks (`Account.java`, `SavingsAccount.java`, `CurrentAccount.java`, `InterestBearing.java`, `Transaction.java`, `BankingException.java`):**
   These Java classes define what an account is, how Savings vs Current accounts behave when withdrawing money, what a transaction receipt looks like, and what error alarms get thrown if a rule is broken.
5. **The Fast Whiteboard vs Permanent Filing Cabinet (`HashMap/ArrayList` vs `DatabaseManager.java` + MySQL):**
   - **Demo Mode (`database.enabled=false` in `db.properties`):** Everything stays in RAM (`HashMap` + `ArrayList`). Super fast, zero setup, resets when the server stops.
   - **Database Mode (`database.enabled=true` in `db.properties`):** `DatabaseManager.java` uses **JDBC** to load saved data from MySQL when the server starts, and saves every new account, deposit, withdrawal, transfer, profile edit, beneficiary, and closed account permanently in MySQL.

---

## 2. How Frontend, Java Backend, and Database Connect (End-to-End Trace)

Students often wonder: *"How does an HTML button run Java code and update MySQL without Spring Boot?"*

Here is the **exact step-by-step chain** when you open the website and send ₹500 to a friend:

### Step A: Opening the Website (`GET /`)
1. You run `java Main` (which starts `SimpleHttpServer` on port `8080`).
2. You open Chrome and visit `http://localhost:8080/`.
3. Chrome sends an HTTP `GET /` request to Java on port `8080`.
4. `SimpleHttpServer`'s `FileHandler` sees `/` → automatically maps it to `frontend/index.html`, reads the bytes from disk using `FileInputStream`, sets `Content-Type: text/html`, and sends it to Chrome.
5. Inside `index.html`, Chrome sees `<link rel="stylesheet" href="style.css">` and `<script src="script.js"></script>`, so Chrome asks `FileHandler` for `/style.css` (`text/css`) and `/script.js` (`application/javascript`). Now the full UI is running in Chrome!

### Step B: Clicking a Button (Example: Transferring ₹500 from `ACC101` to `ACC102`)
1. **HTML Form Submit (`frontend/index.html`):**
   When you submit the Transfer form, `onsubmit="handleTransfer(event)"` runs in `script.js`.
2. **Prevent Page Reload + Confirm (`frontend/script.js`):**
   `event.preventDefault()` stops the browser from refreshing the page. `openConfirmModal(...)` pops up our custom confirmation box. Once you click **Confirm transfer**, JavaScript calls:
   ```js
   request('/api/transfer', { from: 'ACC101', to: 'ACC102', amount: 500, pin: '1234' })
   ```
   Inside `request()`, `fetch()` converts that JS object into a JSON string (`JSON.stringify`) and sends an HTTP `POST` request to `http://localhost:8080/api/transfer` with header `Content-Type: application/json`.
3. **Java Receives & Parses JSON (`SimpleHttpServer.java`):**
   - `HttpServer` passes the request to a worker thread from `Executors.newFixedThreadPool(4)`.
   - Because the URL is `/api/transfer`, Java runs `TransferHandler.handle(exchange)`.
   - `getBody(exchange)` reads the incoming text bytes from `exchange.getRequestBody()`.
   - `parseParams(body)` parses the JSON text into a `HashMap<String, String>` (`p.get("from")`, `p.get("to")`, `p.get("amount")`, `p.get("pin")`).
4. **Java Runs Business Rules (`BankManager.java` + `Account` subclasses):**
   - `TransferHandler` calls `bank.doTransfer(from, to, amt, pin)`.
   - Because `doTransfer` is `synchronized`, no two threads can touch balances at the exact same instant.
   - `BankManager` checks `from != to`, looks up both accounts in `HashMap<String, Account> map` in $O(1)$ time, verifies sender PIN (`a1.verifyPin(pin)`), calls `a1.withdraw(amt)` (polymorphism automatically checks ₹1,000 min balance for Savings OR overdraft limit for Current!), and calls `a2.deposit(amt)`.
   - It creates two `Transaction` objects (`TRANSFER-OUT` and `TRANSFER-IN`) and adds them to `ArrayList<Transaction> txns`.
5. **Database Saves Atomically via JDBC (`DatabaseManager.java`):**
   - If `database.isEnabled()` is `true`, `BankManager` calls `database.saveTransfer(a1, a2, t1, t2)`.
   - `DatabaseManager` turns off auto-save (`conn.setAutoCommit(false)`), runs `PreparedStatement` `UPDATE` for both account balances and `INSERT` for both transaction rows, and calls `conn.commit()`. If anything goes wrong, `conn.rollback()` cancels everything so money never disappears halfway!
6. **Java Sends JSON Back to Browser (`SimpleHttpServer.java`):**
   - If everything succeeded: `sendJson(exchange, 200, "{\"success\":true,\"message\":\"Transfer of ₹500.0 to ACC102 completed!\"}")`.
   - If Java threw an exception (wrong PIN, low balance, missing account): the `catch` block runs `sendJson(exchange, 400, "{\"success\":false,\"message\":\"" + e.getMessage() + "\"}")`.
7. **Browser Updates Screen (`frontend/script.js`):**
   - `await request(...)` receives the JSON.
   - `refreshUserSession()` fetches the updated balance (`₹1,500.00`) + analytics, calls `updateUI()` to update the DOM (`dashBal`), clears the form, and calls `showMsg(...)` to show the green success banner — **all without reloading the page**.

---

## 3. Every Backend Java File Explained in Super Detail

### File 1: `Account.java` (Abstract Base Class)
- **Simple Meaning:** The parent template for all bank accounts. Every real account has an account number, name, email, PIN, and balance, and can verify a PIN or deposit money.
- **Fields (Package-Private):**
  - `String accNo` (e.g. `"ACC101"`)
  - `String name`, `String email`, `String pin`
  - `double balance`
- **Constructor:** `Account(String accNo, String name, String email, String pin, double balance) throws InvalidAmountException`
  - If `balance < 0`, throws `InvalidAmountException("Balance cannot be negative")`.
  - If `pin` is null or blank, defaults to `"1234"`; otherwise trims spaces.
- **Concrete Methods (Shared by all child classes):**
  - `verifyPin(String enteredPin)`: Returns `this.pin.equals(enteredPin)`.
  - `deposit(double amt) throws InvalidAmountException`: Throws if `amt <= 0`, else adds `amt` to `balance`.
  - `display()`: Prints account info in Console CLI mode.
- **Abstract Methods (No body — child classes MUST write them):**
  - `public abstract void withdraw(double amt) throws InsufficientBalanceException, InvalidAmountException;`
  - `public abstract String getAccountType();`
- **Why Abstract Class instead of Interface or Normal Class?**
  1. **Why not Normal Class?** There is no generic "Account" in real banking — you must open either Savings or Current. `abstract` stops anyone from doing `new Account(...)`.
  2. **Why not Interface?** An interface cannot store mutable variables (`balance`, `pin`) or share working method bodies (`deposit()`, `verifyPin()`). Using an abstract class avoids duplicating `deposit()` and `verifyPin()` in every child class.

---

### File 2: `InterestBearing.java` (Interface)
- **Simple Meaning:** A small contract (capability badge) saying *"this account type earns interest and knows how to calculate it."*
- **Code:**
  ```java
  public interface InterestBearing {
      double calculateInterest();
  }
  ```
- **Why keep this separate from `Account`?**
  Not all accounts earn interest! `SavingsAccount` earns interest (`implements InterestBearing`), whereas `CurrentAccount` does not (it has overdraft instead). This cleanly shows **Abstract Class vs Interface** in Java: `Account` defines *what you are* (`extends Account`), while `InterestBearing` defines *an extra ability you have* (`implements InterestBearing`).

---

### File 3: `SavingsAccount.java` (Inheritance + Interface + Polymorphism)
- **Simple Meaning:** A normal personal account where you must keep **at least ₹1,000** inside at all times, and you earn **4% annual interest**.
- **Declaration:** `public class SavingsAccount extends Account implements InterestBearing`
- **Key Field:** `double minBal = 1000.0;`
- **Constructor:** Calls `super(accNo, name, email, pin, balance)`. Then checks `if (balance < minBal)` → throws `InsufficientBalanceException("Opening balance must be at least Rs 1000 for Savings")`.
- **Methods:**
  - `withdraw(double amt)`: Checks `amt <= 0` (`InvalidAmountException`) and `balance - amt < minBal` (`InsufficientBalanceException`), otherwise subtracts `amt`.
  - `calculateInterest()`: Returns `balance * 0.04` (4% of current balance — shown on Dashboard and returned by `/api/login`).
  - `getAccountType()`: Returns `"SAVINGS"`.
  - `display()`: Calls `super.display()` + prints account type and `minBal`.

---

### File 4: `CurrentAccount.java` (Overdraft Business Account)
- **Simple Meaning:** A business account with an **overdraft limit** (credit buffer, e.g., ₹25,000). Even if your balance is ₹500, you can withdraw more and go negative down to `-limit`.
- **Declaration:** `public class CurrentAccount extends Account`
- **Key Field:** `double limit;` (overdraft limit)
- **Constructor:** Calls `super(...)`, sets `this.limit = limit;` (does NOT enforce ₹1,000 minimum balance).
- **Methods:**
  - `withdraw(double amt)`: Checks `amt <= 0`, then checks `if (balance - amt < -limit)` → throws `InsufficientBalanceException("Overdraft limit reached! You can only withdraw up to Rs " + (balance + limit))`. Otherwise subtracts `amt`.
  - `getAccountType()`: Returns `"CURRENT"`.
  - `display()`: Calls `super.display()` + prints `Overdraft Limit`.
- **Why separate `SavingsAccount` & `CurrentAccount` instead of one `if-else` inside `Account`?**
  **Runtime Polymorphism + Open/Closed Principle.** `BankManager` just calls `a.withdraw(amt)` without knowing or caring whether `a` is Savings or Current — Java automatically picks the right `withdraw()` method at runtime (Dynamic Method Dispatch). Adding a `SalaryAccount` later wouldn't require changing `Account.java`.

---

### File 5: `BankingException.java` (Custom Checked Exceptions)
- **Simple Meaning:** Clear, named banking error alarms so the code knows *exact* reasons why an action failed.
- **3 Classes (all `extends Exception`, making them Checked Exceptions):**
  1. `InsufficientBalanceException` — Withdrawal/transfer violates minimum balance or overdraft limit, or opening Savings with `< 1000`.
  2. `InvalidAmountException` — Amount is `<= 0` or opening balance `< 0`.
  3. `AccountNotFoundException` — Account number is empty or does not exist in `BankManager.map`.
- **Why Custom Checked Exceptions instead of returning `false` or `-1`?**
  A `false` only says *"it failed"*, not *why*. Checked exceptions **force** `BankManager`, `SimpleHttpServer`, and `Main` to write `try-catch` blocks so every error becomes a clean message shown to the user (`HTTP 400` JSON in web mode, clear error text in console mode).

---

### File 6: `Transaction.java` (Passbook Audit Entry + Java Date-Time API)
- **Simple Meaning:** One printed line in your bank passbook recording a single movement of money, including exact date and time.
- **Fields:**
  - `int id` (`1, 2, 3...`)
  - `String accNo`
  - `String type` (`"CREDIT"`, `"DEPOSIT"`, `"WITHDRAW"`, `"TRANSFER-OUT"`, `"TRANSFER-IN"`)
  - `double amount`
  - `double remBal` (remaining balance immediately after that transaction)
  - `String remark`
  - `LocalDateTime timestamp`
- **Constructors (Constructor Overloading + `this(...)` Chaining):**
  - 6-arg constructor calls `this(id, accNo, type, amount, remBal, remark, LocalDateTime.now())`.
  - 7-arg constructor accepts a saved `LocalDateTime` (used when loading older records back from MySQL!).
- **Method:** `getFormattedTimestamp()` formats `timestamp` using `DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a")` (e.g., `14 Dec 2026, 05:30 am`).

---

### File 7: `BankManager.java` (Central Engine, Collections, Threads & Streams)
- **Simple Meaning:** The heart of the banking system. It stores accounts, transactions, and beneficiaries in memory, enforces security/validation rules, runs all operations safely under `synchronized`, and delegates persistence to `DatabaseManager`.
- **Data Structures:**
  - `HashMap<String, Account> map`: Maps `"ACC101"` → `Account` object. Chosen because looking up an account by number is **$O(1)$ instant** instead of looping through a list in $O(N)$.
  - `ArrayList<Transaction> txns`: Chronological list of every passbook transaction in order.
  - `HashMap<String, ArrayList<String[]>> beneficiaries`: Maps each owner's `accNo` to their list of saved beneficiaries (`{ targetAccNo, nickname, holderName }`).
  - `int accCount = 101`, `int txnCount = 1`: Auto-incrementing IDs.
  - `DatabaseManager database`: Optional JDBC helper.
- **Constructor:**
  Creates `new DatabaseManager()`. If `database.isEnabled()` is `true`, tries `database.load(this)` to restore existing MySQL rows. If MySQL fails/isn't running, catches the error, calls `database.disable()`, prints a friendly notice, and seamlessly runs in Demo Mode!
- **All Methods (All marked `synchronized` to prevent race conditions when multiple threads run at once):**
  1. `openAccount(...)`: Checks non-empty name/email, PIN length `>= 4`, duplicate email across `map.values()`, creates `CurrentAccount` or `SavingsAccount`, generates `"ACC" + accCount++`, stores in `map`, creates `"CREDIT"` `"Opening balance"` txn if `bal > 0`, calls `database.saveAccount(acc, t)`.
  2. `findAccount(accNo)`: Trims & uppercases `accNo`, returns `map.get(clean)` or throws `AccountNotFoundException`.
  3. `login(accNo, pin)`: Finds account + verifies PIN.
  4. `resetPin(accNo, registeredEmail, newPin)`: Checks registered email matches, validates `newPin.length() >= 4`, updates `a.pin`, calls `database.updatePin(...)`.
  5. `doDeposit(targetAccNo, amt, depositorName)`: Finds account, calls `a.deposit(amt)`, logs `"DEPOSIT"` txn, calls `database.saveTransaction(a, t)`.
  6. `doWithdraw(accNo, amt, enteredPin)`: Verifies PIN, calls polymorphic `a.withdraw(amt)`, logs `"WITHDRAW"` txn, calls `database.saveTransaction(a, t)`.
  7. `doTransfer(from, to, amt, senderPin)`: Prevents self-transfer, finds both accounts, verifies sender PIN, withdraws from `a1`, deposits to `a2` (if `a2.deposit` fails, refunds `a1.deposit(amt)`), creates `"TRANSFER-OUT"` and `"TRANSFER-IN"` txns, calls `database.saveTransfer(a1, a2, t1, t2)`.
  8. `updateProfile(accNo, pin, name, email)`: Verifies PIN via `login()`, checks valid non-empty name & email (`@` and `.`), checks no *other* account already uses that email, updates `account.name` & `account.email`, calls `database.updateProfile(...)`.
  9. `closeAccount(accNo, pin)`: Verifies PIN via `login()`, ensures balance is `₹0.00` (`account.balance > 0.01 || account.balance < -0.01` rejects it), removes account from `map`, removes them from all beneficiary lists, removes their transactions from `txns`, calls `database.deleteAccount(...)`.
  10. `addBeneficiary(...)` / `removeBeneficiary(...)` / `getBeneficiaries(...)`: Validates owner PIN and confirms target account exists (`findAccount(targetAccNo)`), prevents adding self or duplicates, updates memory & calls `database.saveBeneficiary` / `database.deleteBeneficiary`.
  11. `getAnalytics(accNo)` **(Java Stream API — Lab 18):** Filters `txns` by `accNo`, computes `totalDeposited`, `totalWithdrawn`, `averageAmount`, `highestAmount`, and `transactionCount` using `.stream().filter(...).mapToDouble(...).sum()` / `.average()` / `.max()`.
  12. `showSortedTransactions()` **(Lambda Expression — Lab 17):** Uses `list.sort((o1, o2) -> Double.compare(o2.amount, o1.amount))` to sort highest to lowest in console mode.
  13. `exportTransactionsCsv(fileName)` **(File Handling — Lab 20):** Uses `BufferedWriter` + `FileWriter` inside `try-with-resources` to write a CSV file on disk.
  14. `showPassbook()`, `showSummary()`, `getTransactionsForAccount()`, `getAccountsSnapshot()`: Console reporting and snapshot helpers.

---

### File 8: `DatabaseManager.java` (JDBC MySQL Layer)
- **Simple Meaning:** The filing clerk that speaks SQL to MySQL using Java's built-in **JDBC (`java.sql.*`)** classes.
- **How Config & Graceful Fallback Work:**
  - Constructor reads `db.properties` using `Properties` + `FileInputStream`.
  - Reads `database.enabled`, `database.url`, `database.username` (also checks `database.user`), and `database.password`.
  - If `enabled == true`, loads the driver via `Class.forName("com.mysql.cj.jdbc.Driver")`. If the MySQL Connector JAR is missing, catches `ClassNotFoundException` and disables DB mode cleanly without crashing.
- **JDBC Operations (100% Classroom Labs 10–16):**
  - `createTables(conn)`: Runs `CREATE TABLE IF NOT EXISTS` for `accounts`, `transactions`, and `beneficiaries`.
  - `load(BankManager bank)`: Uses `Statement` + `ResultSet` (`rs.getString()`, `rs.getDouble()`, `rs.getInt()`, `rs.getTimestamp()`) to load all accounts, transactions, and beneficiaries (`INNER JOIN` between `beneficiaries` and `accounts`) on startup, and updates `bank.accCount` / `bank.txnCount` so new IDs never clash.
  - `saveAccount(acc, openingTxn)`: Uses `conn.setAutoCommit(false)`, inserts into `accounts` + optional opening transaction via `PreparedStatement` `?` placeholders, then `conn.commit()` (or `conn.rollback()` on error).
  - `saveTransaction(acc, t)`: Atomically updates `accounts.balance` and inserts 1 row into `transactions` inside one transaction (`commit()` / `rollback()`).
  - `saveTransfer(fromAcc, toAcc, t1, t2)`: Atomically updates **both** balances and inserts **both** transaction rows (`Lab 16: Transaction Management`).
  - `updatePin()`, `updateProfile()`, `deleteAccount()`, `saveBeneficiary()`, `deleteBeneficiary()`: Clean single-query `PreparedStatement` `UPDATE` / `INSERT` / `DELETE` methods.
  - `getTypeTotalsFromDb(accountNo)`: Uses SQL `GROUP BY type` and `SUM(amount)` (`DBMS Lab 5`).
- **Why `PreparedStatement` instead of `Statement` with `+` strings?**
  `PreparedStatement` uses `?` placeholders so user input (like a quote `'` in a remark or name) can never break the SQL or cause **SQL Injection**.

---

### File 9: `SimpleHttpServer.java` (Built-in Web Server & JSON API)
- **Simple Meaning:** Turns Core Java into a real web server without Tomcat or Spring Boot, using Java's built-in `com.sun.net.httpserver.HttpServer`.
- **Concurrency:** Uses `server.setExecutor(Executors.newFixedThreadPool(4))` (Java Lab 8: Thread Pool) so 4 browser requests can be handled at once.
- **Helper Methods:**
  - `getBody(exchange)`: Reads raw HTTP POST request text.
  - `parseParams(body)`: Custom lightweight JSON parser that converts `{"key":"value","num":100}` into a `HashMap<String, String>` without Jackson/Gson JARs.
  - `jsonEscape(value)`: Escapes `\`, `"`, `\n`, `\r` so responses are always valid JSON.
  - `sendJson(exchange, code, json)`: Sets `Content-Type: application/json`, CORS header `Access-Control-Allow-Origin: *`, and sends the HTTP status (`200`, `400`, `404`, `500`) + UTF-8 JSON bytes.
- **All Registered Endpoints:**

| HTTP Method & URL | Handler Class | Calls `BankManager` | Returns (`200 OK`) |
| :--- | :--- | :--- | :--- |
| `GET /` (or `/style.css`, `/script.js`) | `FileHandler` | Reads from `frontend/` | HTML / CSS / JS file bytes (`404` JSON if unknown `/api/*`) |
| `POST /api/create-account` | `CreateAccountHandler` | `openAccount(...)` | `{"success":true,"accNo":"ACC101"}` |
| `POST /api/login` | `LoginHandler` | `login(...)` | Account JSON + `interest` (`InterestBearing`) + `limit` (`CurrentAccount`) |
| `POST /api/reset-pin` | `ResetPinHandler` | `resetPin(...)` | `{"success":true,"message":"Security PIN updated..."}` |
| `POST /api/deposit` | `DepositHandler` | `doDeposit(...)` | `{"success":true,"balance":...,"message":...}` |
| `POST /api/withdraw` | `WithdrawHandler` | `doWithdraw(...)` | `{"success":true,"balance":...,"message":...}` |
| `POST /api/transfer` | `TransferHandler` | `doTransfer(...)` | `{"success":true,"message":...}` |
| `GET /api/transactions?accNo=...&pin=...` | `TransactionsHandler` | `login(...)` + `getTransactionsForAccount(...)` | JSON Array of transactions with `timestamp` |
| `POST /api/analytics` | `AnalyticsHandler` | `login(...)` + `getAnalytics(...)` | `totalDeposited`, `totalWithdrawn`, `averageAmount`, `highestAmount`, `transactionCount` |
| `POST /api/update-profile` | `UpdateProfileHandler` | `updateProfile(...)` | `{"success":true,"name":...,"email":...}` |
| `POST /api/close-account` | `CloseAccountHandler` | `closeAccount(...)` | `{"success":true,"message":"Account closed successfully."}` |
| `GET` / `POST /api/beneficiaries` | `BeneficiariesHandler` | `getBeneficiaries` / `addBeneficiary` / `removeBeneficiary` | Array of `{accNo, name, holder}` or `{success:true}` |
| `GET /api/report` | `ReportHandler` | Reads `map` & `txns` | `{"accounts":N,"cash":total,"transactions":M}` |

*(Note: `AccountsHandler` also exists in `SimpleHttpServer.java` as an inner class, intentionally not bound to a route in `start()` so customer lists aren't publicly exposed.)*

---

### File 10: `Main.java` (Program Launcher & Dual Mode)
- **Simple Meaning:** The starting point (`public static void main(String[] args)`).
- **What happens at startup:**
  1. Creates `BankManager bank = new BankManager();` (which initializes `DatabaseManager` and loads MySQL data if enabled).
  2. Creates `SimpleHttpServer server = new SimpleHttpServer(bank);` and starts it on port `8080` (or `args[0]` if a custom port is passed, e.g., `java Main 8091`).
  3. Checks `args[1]`:
     - **`java Main 8080 web`** (used by `start_backend.bat`): Pauses main thread forever using `new CountDownLatch(1).await()` so the web server stays running cleanly without printing the CLI menu.
     - **`java Main`** (default): Runs the 9-option `Scanner` console menu (`1. Open Account` ... `8. Export Transactions to CSV`, `9. Exit`) while the web server ALSO runs in the background! Catch blocks specifically catch `InsufficientBalanceException`, `InvalidAmountException`, and `AccountNotFoundException`.

---

## 4. Database Files Explained (`database/schema.sql` & `db.properties`)

### `database/schema.sql` (MySQL DDL, Constraints, Index, View & Triggers)
1. **`accounts` table:**
   - `account_no VARCHAR(20) PRIMARY KEY`
   - `customer_name`, `email` (`UNIQUE`), `pin`, `account_type`, `balance DECIMAL(14,2)`, `overdraft_limit DECIMAL(14,2)`
2. **`transactions` table:**
   - `id INT PRIMARY KEY`, `account_no VARCHAR(20)`, `type`, `amount`, `remaining_balance`, `remark`, `created_at TIMESTAMP`
   - `FOREIGN KEY (account_no) REFERENCES accounts(account_no) ON DELETE CASCADE` (closing an account automatically deletes its SQL transactions too!).
3. **`beneficiaries` table (3NF Normalization + Foreign Keys):**
   - Links `owner_account_no` and `beneficiary_account_no` both to `accounts(account_no)` with `ON DELETE CASCADE`.
4. **`CREATE INDEX idx_txn_account ON transactions(account_no);`**
   - Speeds up passbook `WHERE account_no = ?` queries (DBMS Lab 7).
5. **`CREATE OR REPLACE VIEW account_overview AS ...`**
   - Virtual table combining `accounts` and `transactions` using `LEFT JOIN` and `GROUP BY` to show total transaction count per customer (DBMS Lab 7).
6. **`audit_log` + Triggers (`trg_pin_change` & `trg_account_close`):**
   - `AFTER UPDATE` trigger automatically inserts an audit record whenever `OLD.pin <> NEW.pin`.
   - `AFTER DELETE` trigger automatically records `"Account closed"` when an account is deleted (DBMS Lab 12).

### `db.properties`
```properties
database.enabled=false
database.url=jdbc:mysql://localhost:3306/apexbank?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
database.username=root
database.password=
```
- When `database.enabled=false`: Runs instantly in memory (great for quick lab demos).
- To enable MySQL: Run `database/schema.sql` in MySQL, set `database.enabled=true` + password in `db.properties`, and run with MySQL Connector/J (`mvn compile exec:java` via `pom.xml`, or include `mysql-connector-j.jar` on `java -cp`).

---

## 5. Frontend Files Explained (`frontend/`)

The frontend is a **Single-Page Application (SPA)**: everything lives inside one HTML file (`index.html`), and JavaScript (`script.js`) hides/shows panels using `style.display = 'block'` / `'none'` instead of reloading pages.

### `frontend/index.html` (Page Structure)
1. **Top Bar (`.topbar`):** Brand logo, quick nav (`Overview`, `Transfer`, `Transactions`), `#navAccNo` pill (`Guest session` or `ACC101`), Privacy eye button (`toggleEye()`), `Sign out` button.
2. **Notification Banner (`#msgBox`):** Green (`msgSuccess`) or red (`msgError`) toast that hides automatically after 4.5 seconds.
3. **Auth Screen (`#authSection`):** Split layout with 3 forms switched by `setAuthTab(tab)`:
   - `loginForm`: Account number + PIN
   - `registerForm`: Name, Email, PIN, Type (`SAVINGS`/`CURRENT`), Opening Balance, Overdraft limit (`#odDiv`, shown only when `CURRENT` is chosen)
   - `forgotForm`: Account number + Registered Email + New PIN
4. **Logged-in Dashboard (`#userDashboard`):** Left sidebar (`.sidebar`) + 7 content views:
   - `sec-dashboard`: Navy balance card (`#dashBal`), 4 quick-action cards, **4 Analytics stat cards** (`Total Credited`, `Total Debited`, `Average Txn`, `Highest Txn`), Account Details panel (including **Annual interest 4%** or **Overdraft limit**), and Security reminder panel.
   - `sec-deposit`: Target account (with `"Use my account number"` helper button) + Amount.
   - `sec-withdraw`: Amount + Security PIN.
   - `sec-transfer`: Receiver account + Amount + PIN + Transfer safety tips.
   - `sec-beneficiaries`: Add beneficiary form + Saved beneficiaries table with `Transfer` (prefills transfer form) and `Remove` buttons.
   - `sec-passbook`: Search box (`#txnSearch`), Type dropdown (`#txnTypeFilter`), Sort dropdown (`#txnSort`), Download CSV button, and 6-column table (`Reference`, `Type`, `Amount`, `Balance`, `Remark`, `Date & Time`).
   - `sec-settings` (**Account settings**):
     - **Manage your profile:** Full name, Email address, Security PIN confirmation (`Save profile changes`).
     - **Close account:** Security PIN confirmation + red `Close my account` button.
5. **Custom Confirmation Modal (`#confirmModal`):** Clean pop-up overlay used before confirming Transfers or Closing an Account.

### `frontend/script.js` (Client Logic)
- **Global State:** `currentUser`, `isEyeClosed`, `beneficiariesList`, `latestTransactions`, `confirmCallback`.
- **`request(url, payload)`:** Uses `async/await` + `fetch()`. Sends `POST` JSON if `payload` exists, else `GET`. Parses JSON response and throws `Error(data.message)` if HTTP status isn't OK or `success === false`.
- **`refreshUserSession()`:** Re-fetches fresh account details + balance (`updateUI()`) and reloads Java Stream analytics (`fetchAnalytics()`) after every deposit, withdrawal, or transfer.
- **`renderPassbook()`:** Applies live client-side search (by `#id` or remark), type filtering, and sorting (`newest`, `oldest`, `amount_desc`, `amount_asc`).
- **`downloadStatement()`:** Builds a CSV string from `latestTransactions` (including `Timestamp`), creates a `Blob`, and triggers a browser file download (`ApexBank-ACC101-statement.csv`).
- **`escapeHtml(value)`:** Converts `&`, `<`, `>`, `"`, `'` into HTML entities before inserting text into tables — **prevents XSS attacks**.

### `frontend/style.css` (Design & Responsive Layout)
- Uses CSS variables (`--navy: #173b62`, `--navy-deep: #102d4b`, `--blue: #2c6597`, `--paper: #f5f7fa`), **CSS Grid** (`.auth-layout`, `.app-layout`, `.quick-actions`, `.analytics-grid`, `.filter-bar`, `.two-column`), and **Flexbox** (`.topbar`, `form`, `.detail-row`).
- **Responsive breakpoints:** `@media(max-width:900px)` collapses grids to 2 columns; `@media(max-width:680px)` switches sidebar into a horizontal scroll bar and stacks all cards into 1 column.

---

## 6. How Our Project Covers All 3 Syllabi

| Course | Syllabus Concept | Where It Lives in ApexBank |
| :--- | :--- | :--- |
| **Java (`25CSE0202`)** | Abstraction, Inheritance, Polymorphism, Interface | `Account.java`, `SavingsAccount.java`, `CurrentAccount.java`, `InterestBearing.java` |
| **Java (`25CSE0202`)** | Custom Exceptions (`try-catch`, `throw`, `throws`) | `BankingException.java`, `Main.java`, `SimpleHttpServer.java` |
| **Java (`25CSE0202`)** | Collections (`HashMap`, `ArrayList`) | `BankManager.java` (`map`, `txns`, `beneficiaries`) |
| **Java (`25CSE0202`)** | Multithreading, `synchronized`, Thread Pool | `BankManager.java` (`synchronized` methods), `SimpleHttpServer.java` (`Executors.newFixedThreadPool(4)`) |
| **Java (`25CSE0202`)** | Lambdas, Stream API, Date-Time, File I/O | `BankManager.java` (`sort` lambda, `getAnalytics` streams, `exportTransactionsCsv` `BufferedWriter`), `Transaction.java` (`LocalDateTime`) |
| **Java (`25CSE0202`)** | JDBC (`DriverManager`, `PreparedStatement`, `ResultSet`, `commit`/`rollback`) | `DatabaseManager.java` |
| **DBMS (`24CSE0209`)** | DDL, Primary/Foreign/Unique Keys, `ON DELETE CASCADE` | `database/schema.sql` (`accounts`, `transactions`, `beneficiaries`) |
| **DBMS (`24CSE0209`)** | Joins (`INNER JOIN`, `LEFT JOIN`), Aggregates (`GROUP BY`, `SUM`, `COUNT`) | `DatabaseManager.java` (`load` beneficiary `INNER JOIN`, `getTypeTotalsFromDb`), `schema.sql` (`account_overview`) |
| **DBMS (`24CSE0209`)** | Indexes, Views, Triggers, ACID Transactions | `database/schema.sql` (`idx_txn_account`, `account_overview`, `trg_pin_change`, `trg_account_close`), `DatabaseManager.java` |
| **Frontend (`25CSE0203`)** | HTML5 Semantic Tags, CSS3 Grid/Flexbox, Responsive Queries | `frontend/index.html`, `frontend/style.css` |
| **Frontend (`25CSE0203`)** | ES6+ (`async/await`, arrow functions), `fetch` REST APIs, DOM, Modals, Search/Filter/Sort, CSV Blob | `frontend/script.js` |

---

## 7. Quick-Reference Viva Q&A (Simple & Confident Answers)

1. **Q: Explain your project in one line.**
   > *"ApexBank is a Core Java + Web Banking Simulator using JDK's built-in `HttpServer`, OOP polymorphism, synchronized collections, Java Streams, JDBC/MySQL persistence, and an HTML/CSS/JS single-page frontend."*
2. **Q: Why didn't you use Spring Boot or React?**
   > *"Our Java course (`25CSE0202`) focuses on Core Java fundamentals without hiding networking, threads, or SQL behind heavy frameworks. Using `com.sun.net.httpserver.HttpServer`, pure JDBC, and vanilla HTML/CSS/JS shows we understand exactly how requests, JSON, and SQL work underneath."*
3. **Q: How are Frontend and Backend connected?**
   > *"JavaScript's `fetch()` sends HTTP `GET`/`POST` requests with JSON data to `http://localhost:8080/api/...`. `SimpleHttpServer` parses the JSON, calls `BankManager`, and sends back JSON (`200 OK` or `400 Bad Request`), which JavaScript uses to update the webpage DOM without reloading."*
4. **Q: Why is `Account` an abstract class, and why do you also have `InterestBearing`?**
   > *"Every real bank account must be Savings or Current, never a generic `Account`, and `Account` lets both share fields and `deposit()` code. `InterestBearing` is an interface specifically for accounts that earn interest (`SavingsAccount`), while `CurrentAccount` skips it — showing both abstract class and interface."*
5. **Q: How does Runtime Polymorphism work in your code?**
   > *"Both `SavingsAccount` and `CurrentAccount` override `withdraw(double amt)` with different rules (₹1,000 minimum balance vs negative overdraft limit). When `BankManager` calls `a.withdraw(amt)`, Java decides at runtime which version to execute."*
6. **Q: Why `HashMap` for accounts instead of `ArrayList`?**
   > *"`HashMap<String, Account>` finds any account like `ACC101` in $O(1)$ constant time instead of scanning every account one by one in $O(N)$ time. `ArrayList` is used for `txns` because passbook entries are chronological."*
7. **Q: What happens if two users transfer money at the same time?**
   > *"We use `Executors.newFixedThreadPool(4)` in `SimpleHttpServer` to serve multiple requests concurrently, and mark all money-changing methods in `BankManager` as `synchronized` so two threads cannot modify balances at the same time (preventing race conditions)."*
8. **Q: How does `DatabaseManager` keep transfers safe in MySQL?**
   > *"In `saveTransfer()`, we call `conn.setAutoCommit(false)`, update both balances and insert both transaction rows using `PreparedStatement`, and only call `conn.commit()` if all 4 queries succeed. If any error occurs, `conn.rollback()` undoes everything (ACID Atomicity)."*
9. **Q: Why use `PreparedStatement` instead of `Statement`?**
   > *"`PreparedStatement` binds values safely into `?` placeholders, preventing SQL Injection and improving query reuse."*
10. **Q: What happens if MySQL is not installed on the viva computer?**
    > *"If `database.enabled=false` in `db.properties` or MySQL/driver is unavailable, `DatabaseManager` disables DB mode cleanly and ApexBank automatically runs in Demo Mode in RAM without crashing."*
