# ApexBank — Complete Project & Viva Master Guide
**Course Reference:** Chitkara University, B.Tech CSE (3rd Semester)  
**Subjects Covered:** Programming in Java (25CSE0202) & Front End Engineering-II (25CSE0203)  
**Submitted By:** Team 404 (Himani Singhania, Parv Jain, Aanya Kalra, Yoshita)  
**Submitted To:** Mr. Himanshu  

---

## 1. How the Frontend and Backend Connect (Complete End-to-End Flow)

Students often struggle to explain how a browser webpage (HTML/CSS/JS) communicates with a standalone Java application without Spring Boot or external heavy servers. Here is the exact, deep architecture of how ApexBank achieves this:

```
+-----------------------------------------------------------------------------------------+
|                                    CLIENT BROWSER                                       |
|                                                                                         |
|   1. User clicks "Confirm Transfer" on HTML form                                        |
|   2. script.js gathers values: { fromAcc, toAcc, amount, pin }                          |
|   3. fetch('/api/transfer', { method: 'POST', body: JSON.stringify(...) })              |
+-----------------------------------------------------------------------------------------+
                                           |  HTTP POST Request (JSON Payload)
                                           v  over TCP Socket (Port 8080)
+-----------------------------------------------------------------------------------------+
|                       JAVA BACKEND SERVER (SimpleHttpServer.java)                       |
|                                                                                         |
|   4. com.sun.net.httpserver.HttpServer listens on port 8080                             |
|   5. Route matches: createContext("/api/transfer", new TransferHandler())               |
|   6. TransferHandler reads InputStream from HttpExchange and parses JSON parameters    |
|   7. Calls BankManager.doTransfer(from, to, amount, pin)                                |
+-----------------------------------------------------------------------------------------+
                                           |  Java Method Execution
                                           v  (Thread-Synchronized)
+-----------------------------------------------------------------------------------------+
|                           BUSINESS ENGINE & MEMORY STORAGE                              |
|                                                                                         |
|   8. BankManager checks PIN, balance, overdraft, and existence                          |
|   9. HashMap<String, Account> retrieves sender & receiver in O(1) time                  |
|  10. Atomic balance updates: sender.balance -= amt  &  receiver.balance += amt          |
|  11. ArrayList<Transaction> records two immutable audit log entries                     |
+-----------------------------------------------------------------------------------------+
                                           |  JSON String Output
                                           v  via HttpExchange.getResponseBody()
+-----------------------------------------------------------------------------------------+
|                                    CLIENT BROWSER                                       |
|                                                                                         |
|  12. Java sends HTTP 200 OK: {"success": true, "message": "Transfer successful!"}       |
|  13. script.js receives Promise resolution: res.json().then(data => ...)                |
|  14. DOM updates dynamically (balance re-renders, passbook refreshed, toast displayed)  |
+-----------------------------------------------------------------------------------------+
```

### Detailed Breakdown of the Steps:

1. **Native Java HTTP Server (Zero External Frameworks)**:
   - We use Java SE's built-in `com.sun.net.httpserver.HttpServer`. It binds to an `InetSocketAddress` on port `8080` and uses a four-thread pool (`Executors.newFixedThreadPool(4)`) to handle concurrent requests.
   - Every API endpoint is registered with `server.createContext(path, handler)`.
   - When a browser makes a request, the server allocates an `HttpExchange` object containing request headers, input streams, and output streams.

2. **Serving Static Web Assets (`/`)**:
   - The root context `server.createContext("/", new FileHandler())` intercepts requests for HTML, CSS, and JS files.
   - When the user visits `http://localhost:8080`, `FileHandler` reads `frontend/index.html` from disk and writes the raw bytes with `Content-Type: text/html`.
   - It similarly serves `style.css` (`text/css`) and `script.js` (`application/javascript`), allowing the entire website to run without needing Apache, Nginx, or Node.js.

3. **Client-to-Server Communication (`fetch` API)**:
   - The browser does **not** perform traditional full-page form submissions (which cause screen flickers and page reloads).
   - Instead, `script.js` intercepts form submissions using `event.preventDefault()` and invokes JavaScript's asynchronous `fetch(url, options)`.
   - The request payload is serialized to a standard JSON string: `JSON.stringify({ accNo: "ACC101", pin: "1234" })`.

4. **JSON Parsing in Pure Java**:
   - `SimpleHttpServer` contains a custom string parser `parseParams(body)` that reads key-value pairs without requiring external third-party dependencies like Jackson or Gson.
   - It extracts the parameters into a `HashMap<String, String>` and passes them to the banking engine.

5. **JSON Response & Dynamic DOM Update**:
   - The server sets response headers: `Content-Type: application/json` and sends HTTP status codes:
     - `200 OK`: Operation succeeded (`{"success": true, ...}`).
     - `400 Bad Request`: Validation or business rule failed (`{"success": false, "message": "..."}`).
   - JavaScript receives the JSON response in `.then(data => ...)` and updates specific DOM elements (`document.getElementById("dashBal").innerText = ...`) without reloading the page.

### Active REST Endpoints (`SimpleHttpServer.java`)
| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/create-account` | Create a customer account |
| POST | `/api/login` | Verify account number and PIN |
| POST | `/api/reset-pin` | Reset PIN after email check |
| POST | `/api/deposit` | Deposit funds |
| POST | `/api/withdraw` | Withdraw funds after PIN check |
| POST | `/api/transfer` | Transfer between accounts |
| GET | `/api/transactions?accNo=...&pin=...` | Return passbook rows for the verified account |
| GET | `/api/report` | Return a basic bank summary |
| POST | `/api/analytics` | Return per-account deposit/withdrawal totals, average, highest amount and count (Stream API) |
| POST | `/api/update-profile` | Update name/email after PIN verification |
| POST | `/api/close-account` | Close an account only when its balance is zero |

---

## 2. In-Depth Backend Java Source File Explanations

Here is every backend Java file, what Java concepts are used in each, and **why** they were chosen over alternative designs.

---

### File 1: `Account.java` (Abstract Base Model)
- **Role in Project:** Serves as the central domain model representing a generic bank account.
- **Key Code Elements:**
  - `public abstract class Account`: Cannot be instantiated directly.
  - Attributes: `accNo`, `name`, `email`, `pin`, `balance`.
  - Abstract methods: `public abstract void withdraw(double amt)` and `public abstract String getAccountType()`.
  - Concrete methods: `deposit(double amt)`, `verifyPin(String enteredPin)`, `display()`.

#### Why Did We Use an Abstract Class Instead of an Interface or a Normal Class?
1. **Why not a Concrete Class?**
   - In banking, there is no such thing as a "generic" account. Every real account must be either a **Savings Account** (with interest & minimum balance) or a **Current Account** (with an overdraft limit). Making `Account` abstract prevents invalid operations like `new Account(...)`.
2. **Why not an Interface?**
   - An interface cannot hold common mutable state variables (`balance`, `accNo`, `pin`) or share concrete common implementations (`deposit()`, `verifyPin()`). An abstract class allows us to write the `deposit()` and `verifyPin()` code **once** and reuse it across all account types, adhering strictly to the **DRY (Don't Repeat Yourself)** principle.
   - However, we also define the `InterestBearing` interface (implemented by `SavingsAccount.calculateInterest()`) so the project demonstrates both abstract classes and interfaces.

#### Why Encapsulation?
- Fields like `balance` and `pin` are protected from arbitrary outside modification. A class outside `Account` cannot arbitrarily do `account.balance = 99999999;`. Any balance change must pass through `deposit()` or `withdraw()`, where validation checks (such as positive amounts and minimum balance rules) are strictly enforced.

---

### File 2: `SavingsAccount.java` (Inheritance, Interface & Polymorphism)
- **Role in Project:** Models a personal retail savings account.
- **Key Code Elements:**
  - `extends Account`: Inherits all fields and methods from `Account`.
  - `double minBal = 1000.0;`: The business rule enforcing a minimum balance threshold.
  - `super(...)`: Invokes the parent `Account` constructor.
  - Overridden `withdraw(double amt)`:
    ```java
    if (balance - amt < minBal) {
        throw new InsufficientBalanceException("Cannot withdraw! Minimum balance of Rs 1000 required");
    }
    balance = balance - amt;
    ```

#### Why Inheritance & Polymorphism Here?
- **Inheritance (`extends`)**: Eliminates code duplication. `SavingsAccount` automatically receives `accNo`, `name`, `email`, `pin`, `balance`, and `deposit()` from `Account` without rewriting a single line.
- **Runtime Polymorphism (Method Overriding)**:
  - Both `SavingsAccount` and `CurrentAccount` implement `withdraw(double amt)`, but each behaves completely differently at runtime.
  - When `bankManager.doWithdraw(accNo, amt, pin)` is executed, the runtime system dynamically dispatches the call to `SavingsAccount.withdraw()` or `CurrentAccount.withdraw()` depending on the actual object instance in memory. This is dynamic method dispatch.

---

### File 3: `CurrentAccount.java` (Overdraft Business Logic)
- **Role in Project:** Models a commercial/business account equipped with credit overdraft protection.
- **Key Code Elements:**
  - `double limit`: Represents the pre-approved credit line (overdraft limit, e.g., ₹25,000).
  - Overridden `withdraw(double amt)`:
    ```java
    if (balance - amt < -limit) {
        throw new InsufficientBalanceException("Overdraft limit reached! You can only withdraw up to Rs " + (balance + limit));
    }
    balance = balance - amt;
    ```

#### Why Did We Design It This Way Instead of an `if-else` inside a Single Class?
- **If we had used a single class with an `if (type.equals("SAVINGS"))` check:**
  - The class would violate the **Open/Closed Principle (SOLID)**. Every time the bank introduces a new account type (e.g., `SalaryAccount` or `FixedDepositAccount`), we would have to modify the core `Account` class and add more messy `if-else` statements.
  - With polymorphism, each account type lives in its own class. Adding a new account type simply requires creating `NewTypeAccount extends Account` without touching existing, tested code.

---

### File 4: `BankingException.java` (Custom Exception Hierarchy)
- **Role in Project:** Defines domain-specific checked exceptions for handling business rule violations.
- **Classes Defined:**
  - `InsufficientBalanceException extends Exception`: Thrown when a withdrawal or transfer exceeds available funds/overdraft.
  - `InvalidAmountException extends Exception`: Thrown when a user attempts to deposit or withdraw negative or zero amounts.
  - `AccountNotFoundException extends Exception`: Thrown when an invalid account number is entered.

#### Why Use Custom Exceptions Instead of Returning Error Codes or Booleans?
1. **Why not return `false` or `-1`?**
   - If a method returns `boolean`, the caller only knows that the operation failed, but **not why** (Was it wrong PIN? Missing account? Insufficient balance? Negative amount?).
   - Error codes can be ignored by caller code. Exceptions **force** the calling layer (`BankManager` and `SimpleHttpServer`) to handle the error using structured `try-catch` blocks.
2. **Why Checked Exceptions (`extends Exception`) instead of Unchecked (`extends RuntimeException`)?**
   - In financial applications, error conditions (like low balance) are **recoverable business scenarios**, not fatal programming bugs. Checked exceptions guarantee at compile-time that every transaction is surrounded by an error-handling path that returns a clear JSON error message to the user.

#### Core Java & DBMS Concepts Covered Across the Merged Project
- **Abstraction & Interfaces:** `Account` defines common account behaviour; `InterestBearing` is an interface implemented by `SavingsAccount` (`calculateInterest()`).
- **Encapsulation, Inheritance & Polymorphism:** `SavingsAccount` and `CurrentAccount` extend `Account` and override `withdraw()`.
- **Collections:** `HashMap` ($O(1)$ account lookup) and `ArrayList` (chronological passbook).
- **Multithreading:** `synchronized` methods in `BankManager` protect balance updates; `Executors.newFixedThreadPool(4)` handles concurrent HTTP requests in `SimpleHttpServer`.
- **Lambda & Streams:** Transaction sorting uses a lambda expression; `getAnalytics()` uses `filter`, `mapToDouble`, `average`, `max`, and `Collectors.groupingBy`.
- **Date-Time API & File I/O:** `LocalDateTime` timestamps every `Transaction`; `BankManager.exportTransactionsCsv()` demonstrates `BufferedWriter` with try-with-resources.
- **JDBC & DBMS:** `Connection`, `Statement`, `PreparedStatement`, `ResultSet`, `setAutoCommit(false)`, `commit()`, `rollback()`, plus `beneficiaries` FK table, `account_overview` view, index, and triggers in `database/schema.sql`.

---

### File 5: `Transaction.java` (Immutable Financial Audit Model)
- **Role in Project:** Represents a single, permanent audit record of a financial movement.
- **Attributes:**
  - `int id`: Monotonically increasing transaction sequence number.
  - `String accNo`: The account affected.
  - `String type`: Operation category (`DEPOSIT`, `WITHDRAW`, `CREDIT`).
  - `double amount`: Value moved.
  - `double remBal`: Balance immediately after the transaction completed.
  - `String remark`: Explanatory note (e.g., "Transfer to ACC102", "Self withdrawal").

#### Why is a Separate Transaction Entity Necessary?
- In real banking, balances are never edited in isolation without an audit trail. If an auditor asks why an account has ₹14,500, the system must produce an unalterable history of every rupee credited or debited. `Transaction` provides this historical transparency.

---

### File 6: `BankManager.java` (Central Business Engine & Collections)
- **Role in Project:** The brain of the banking application. Manages all in-memory accounts and transaction records.
- **Key Data Structures Used:**
  - `HashMap<String, Account> map = new HashMap<String, Account>();`
  - `ArrayList<Transaction> txns = new ArrayList<Transaction>();`
  - Auto-incrementing counters: `accCount = 101;`, `txnCount = 1;`

#### Why Use `HashMap<String, Account>` Instead of an `ArrayList<Account>`?
- **Speed & Time Complexity:**
  - If we store 10,000 accounts in an `ArrayList`, searching for `ACC105` requires iterating through the list from index 0 to the end, resulting in **$O(N)$ linear time complexity**.
  - `HashMap` uses hashing to map the account number key directly to its memory bucket, giving **$O(1)$ constant time lookup**. No matter how many accounts exist, looking up an account takes instant time.

#### Why Use `ArrayList<Transaction>` for Transactions?
- Transactions are sequential and ordered chronologically. We append new transactions to the end (`txns.add(t)` in $O(1)$ amortized time) and iterate over them to generate statements and passbooks. An `ArrayList` provides fast indexed traversal.

#### How Concurrency & Atomicity Are Maintained:
- Methods like `doTransfer()` are atomic. When money moves from Account A to Account B:
  1. Sender balance is checked and debited.
  2. Receiver balance is credited.
  3. Both debit and credit transaction records are added to `txns`.
  - If Step 1 throws `InsufficientBalanceException`, the execution immediately aborts before Step 2. Receiver never gets credited if sender debit fails, ensuring zero money creation or destruction.

---

### File 7: `SimpleHttpServer.java` (RESTful Web Adapter)
- **Role in Project:** Connects the outside web browser to the Java `BankManager`.
- **Key Components:**
  - Inner handler classes implementing `com.sun.net.httpserver.HttpHandler`:
    - `LoginHandler`: Handles `/api/login` (validates account number & PIN).
    - `CreateAccountHandler`: Handles `/api/create-account` (onboards new customers).
    - `DepositHandler`: Handles `/api/deposit`.
    - `WithdrawHandler`: Handles `/api/withdraw`.
    - `TransferHandler`: Handles `/api/transfer`.
    - `TransactionsHandler`: Handles `/api/transactions?accNo=...&pin=...`.
    - `FileHandler`: Serves HTML, CSS, and JS files from the `frontend/` directory.

#### Why Nested Inner Classes for Handlers?
- Each handler class encapsulates the request-response logic for one specific REST endpoint. Grouping them inside `SimpleHttpServer` keeps network parsing and serialization clean, maintainable, and decoupled from the core business logic in `BankManager`.

---

### File 8: `DatabaseManager.java` (JDBC Database Persistence Engine)
- **Role in Project:** Handles relational persistence with MySQL via Java Database Connectivity (JDBC).
- **Syllabus Mapping:**
  - **Java 25CSE0202 (Labs 10–16):**
    - `DriverManager.getConnection()` for establishing database connection sessions.
    - `PreparedStatement` with parameterized placeholders (`?`) to prevent SQL Injection and optimize execution plans.
    - `ResultSet` traversal with typed getters (`rs.getString()`, `rs.getDouble()`, `rs.getInt()`).
    - Transaction Management (`conn.setAutoCommit(false)`, `conn.commit()`, `conn.rollback()`) for fund transfer atomicity.
  - **DBMS 24CSE0209 (Relational Modeling & ACID):**
    - Primary key constraint on `accounts(acc_no)`.
    - Foreign key constraint on `transactions(acc_no)` referencing `accounts(acc_no)` with `ON DELETE CASCADE`.
    - Unique constraint on `accounts(email)` preventing duplicate customer profiles.
    - Decimal precision `DECIMAL(15,2)` for financial calculations.
- **Architectural Design (Graceful Fallback):**
  - ApexBank checks `db.properties` at startup.
  - If `database.enabled=true` and MySQL is reachable, it loads all existing accounts and transactions into memory and persists every transaction.
  - If MySQL or the JDBC driver is not present (`database.enabled=false`), it seamlessly defaults to high-speed in-memory operation without crashing or blocking the user.

---

### File 9: `Main.java` (Application Entry Point)
- **Role in Project:** Bootstraps the application.
- **Key Features:**
  - Starts `SimpleHttpServer` on port `8080`.
  - Supports dual modes:
    1. **Web Server Mode (`java Main 8080 web`)**: Uses `CountDownLatch(1).await()` to keep the lightweight background web server running continuously for browser users without opening a console prompt.
    2. **Console CLI Mode (`java Main`)**: Displays an interactive terminal menu with a `Scanner` loop, allowing professors or evaluators to test all banking operations directly in the terminal if desired.

---

## 3. High-Frequency Viva Questions & Model Answers

### Q1: "Why did you build your own HTTP server instead of using Spring Boot?"
> **Answer:** "Our 3rd-semester syllabus focuses strictly on Core Java SE, OOP principles, Collections, and Exception Handling. Using Spring Boot would introduce heavy third-party annotations and abstractions that hide how Core Java handles network sockets, input/output streams, and thread execution. By utilizing the built-in `com.sun.net.httpserver.HttpServer`, we demonstrate a thorough understanding of foundational Java networking and pure OOP architecture without relying on external frameworks."

### Q2: "What happens if two people transfer money at the exact same millisecond?"
> **Answer:** "In a multi-user environment, concurrent transfers can cause race conditions where two threads read the same balance and overwrite each other. In our Java backend, account updates are handled through synchronized methods inside `BankManager`. This ensures intrinsic lock acquisition so that transactions are executed sequentially for the affected accounts, preserving total transactional consistency and balance integrity."

### Q3: "Why did you store beneficiaries in `localStorage` instead of in Java memory?"
> **Answer:** "Beneficiaries are personalized client-side shortcuts (like speed-dial contacts on a mobile phone). Storing them in browser `localStorage` allows each user's browser to retain their frequent transfer contacts even if the browser is closed, without cluttering the bank's core in-memory ledger."

### Q4: "What is the difference between Method Overloading and Method Overriding in your project?"
> **Answer:**
> - **Method Overriding (Runtime Polymorphism):** Demonstrated in `SavingsAccount` and `CurrentAccount`, where both subclasses override the abstract `withdraw(double amt)` method of `Account` to apply their specific minimum balance and overdraft business rules.
> - **Method Overloading (Compile-time Polymorphism):** Demonstrated in constructors and display utilities where methods share the same name but have different parameter lists (e.g., opening an account with or without an overdraft limit).

### Q5: "How does your system prevent negative balance or illegal deposits?"
> **Answer:** "We use defensive programming with custom checked exceptions. In `Account.deposit()`, if `amt <= 0`, an `InvalidAmountException` is thrown. In `SavingsAccount.withdraw()`, if `balance - amt < minBal`, an `InsufficientBalanceException` is thrown. These exceptions are caught by `SimpleHttpServer`, which converts the exception message into a clean HTTP 400 JSON response displayed as an error toast on the user interface."

---

## 4. How to Run the Project for Evaluation

1. **One-Click Startup:**
   - Double-click `start_backend.bat`.
   - The script compiles all `.java` files into the `out/` folder and starts the server on port `8080`.
2. **Open in Browser:**
   - Open Chrome or Edge and navigate to: `http://localhost:8080`
3. **Run Terminal CLI Demo (Optional for Viva):**
   - Open PowerShell / Command Prompt and run:
     ```cmd
     javac *.java
     java Main
     ```
   - An interactive text-based banking menu will open with 8 numbered options.
