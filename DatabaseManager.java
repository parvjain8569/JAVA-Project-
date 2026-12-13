import java.io.FileInputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Properties;

/** Optional MySQL persistence layer via JDBC. Configure db.properties to enable it. */
public class DatabaseManager {
    private String url;
    private String username;
    private String password;
    private boolean enabled;

    public DatabaseManager() {
        Properties properties = new Properties();
        try (FileInputStream input = new FileInputStream("db.properties")) {
            properties.load(input);
            enabled = Boolean.parseBoolean(properties.getProperty("database.enabled", "false"));
            url = properties.getProperty("database.url", "jdbc:mysql://localhost:3306/apexbank?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC");
            username = properties.getProperty("database.username", properties.getProperty("database.user", "root"));
            password = properties.getProperty("database.password", "");
            if (enabled) {
                Class.forName("com.mysql.cj.jdbc.Driver");
            }
        } catch (ClassNotFoundException e) {
            System.out.println("[DatabaseManager] MySQL JDBC driver not found. Operating in demo (in-memory) mode.");
            enabled = false;
        } catch (Exception e) {
            enabled = false;
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void disable() {
        this.enabled = false;
    }

    private Connection connect() throws Exception {
        if (!enabled) return null;
        return DriverManager.getConnection(url, username, password);
    }

    public void load(BankManager bank) throws Exception {
        if (!enabled) return;
        try (Connection connection = connect()) {
            createTables(connection);
            bank.map.clear();
            bank.txns.clear();
            int highestAccount = 100;
            int highestTransaction = 0;

            try (Statement accountStatement = connection.createStatement();
                 ResultSet accounts = accountStatement.executeQuery(
                         "SELECT account_no, customer_name, email, pin, account_type, balance, overdraft_limit FROM accounts ORDER BY account_no")) {
                while (accounts.next()) {
                    String accountNo = accounts.getString("account_no");
                    String type = accounts.getString("account_type");
                    Account account;
                    if ("CURRENT".equalsIgnoreCase(type)) {
                        account = new CurrentAccount(
                                accountNo,
                                accounts.getString("customer_name"),
                                accounts.getString("email"),
                                accounts.getString("pin"),
                                accounts.getDouble("balance"),
                                accounts.getDouble("overdraft_limit"));
                    } else {
                        account = new SavingsAccount(
                                accountNo,
                                accounts.getString("customer_name"),
                                accounts.getString("email"),
                                accounts.getString("pin"),
                                accounts.getDouble("balance"));
                    }
                    bank.map.put(accountNo, account);
                    try {
                        highestAccount = Math.max(highestAccount, Integer.parseInt(accountNo.replaceAll("[^0-9]", "")));
                    } catch (Exception ignored) { }
                }
            }

            try (Statement transactionStatement = connection.createStatement();
                 ResultSet transactions = transactionStatement.executeQuery(
                         "SELECT id, account_no, type, amount, remaining_balance, remark, created_at FROM transactions ORDER BY id")) {
                while (transactions.next()) {
                    int id = transactions.getInt("id");
                    Timestamp created = transactions.getTimestamp("created_at");
                    LocalDateTime timestamp = created == null ? LocalDateTime.now() : created.toLocalDateTime();
                    bank.txns.add(new Transaction(
                            id,
                            transactions.getString("account_no"),
                            transactions.getString("type"),
                            transactions.getDouble("amount"),
                            transactions.getDouble("remaining_balance"),
                            transactions.getString("remark"),
                            timestamp));
                    highestTransaction = Math.max(highestTransaction, id);
                }
            }

            bank.accCount = highestAccount + 1;
            bank.txnCount = highestTransaction + 1;
        }
    }

    private void createTables(Connection connection) throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS accounts (" +
                    "account_no VARCHAR(20) PRIMARY KEY, " +
                    "customer_name VARCHAR(100) NOT NULL, " +
                    "email VARCHAR(150) NOT NULL UNIQUE, " +
                    "pin VARCHAR(20) NOT NULL, " +
                    "account_type VARCHAR(20) NOT NULL, " +
                    "balance DECIMAL(14,2) NOT NULL, " +
                    "overdraft_limit DECIMAL(14,2) NOT NULL DEFAULT 0)");
            statement.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS transactions (" +
                    "id INT PRIMARY KEY, " +
                    "account_no VARCHAR(20) NOT NULL, " +
                    "type VARCHAR(30) NOT NULL, " +
                    "amount DECIMAL(14,2) NOT NULL, " +
                    "remaining_balance DECIMAL(14,2) NOT NULL, " +
                    "remark VARCHAR(255), " +
                    "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "CONSTRAINT fk_transactions_account FOREIGN KEY (account_no) REFERENCES accounts(account_no) ON DELETE CASCADE)");
        }
    }

    /** Saves the in-memory collections as one ACID database transaction for this single-user classroom simulator. */
    public void save(BankManager bank) throws Exception {
        if (!enabled) return;
        Connection connection = connect();
        try {
            createTables(connection);
            connection.setAutoCommit(false);

            java.util.Set<String> liveAccounts = new java.util.HashSet<String>();
            try (PreparedStatement accountInsert = connection.prepareStatement(
                    "INSERT INTO accounts(account_no, customer_name, email, pin, account_type, balance, overdraft_limit) VALUES(?,?,?,?,?,?,?) " +
                    "ON DUPLICATE KEY UPDATE customer_name=VALUES(customer_name), email=VALUES(email), pin=VALUES(pin), account_type=VALUES(account_type), balance=VALUES(balance), overdraft_limit=VALUES(overdraft_limit)")) {
                for (Account account : bank.map.values()) {
                    liveAccounts.add(account.accNo);
                    accountInsert.setString(1, account.accNo);
                    accountInsert.setString(2, account.name);
                    accountInsert.setString(3, account.email);
                    accountInsert.setString(4, account.pin);
                    accountInsert.setString(5, account.getAccountType());
                    accountInsert.setDouble(6, account.balance);
                    accountInsert.setDouble(7, account instanceof CurrentAccount ? ((CurrentAccount) account).limit : 0);
                    accountInsert.addBatch();
                }
                accountInsert.executeBatch();
            }

            java.util.Set<Integer> liveTransactions = new java.util.HashSet<Integer>();
            try (PreparedStatement transactionInsert = connection.prepareStatement(
                    "INSERT INTO transactions(id, account_no, type, amount, remaining_balance, remark, created_at) VALUES(?,?,?,?,?,?,?) " +
                    "ON DUPLICATE KEY UPDATE account_no=VALUES(account_no), type=VALUES(type), amount=VALUES(amount), remaining_balance=VALUES(remaining_balance), remark=VALUES(remark), created_at=VALUES(created_at)")) {
                for (Transaction transaction : bank.txns) {
                    liveTransactions.add(transaction.id);
                    transactionInsert.setInt(1, transaction.id);
                    transactionInsert.setString(2, transaction.accNo);
                    transactionInsert.setString(3, transaction.type);
                    transactionInsert.setDouble(4, transaction.amount);
                    transactionInsert.setDouble(5, transaction.remBal);
                    transactionInsert.setString(6, transaction.remark);
                    transactionInsert.setTimestamp(7, Timestamp.valueOf(transaction.timestamp));
                    transactionInsert.addBatch();
                }
                transactionInsert.executeBatch();
            }

            java.util.List<Integer> staleTransactions = new java.util.ArrayList<Integer>();
            try (Statement s = connection.createStatement();
                 ResultSet oldTransactions = s.executeQuery("SELECT id FROM transactions")) {
                while (oldTransactions.next()) {
                    int oldId = oldTransactions.getInt(1);
                    if (!liveTransactions.contains(oldId)) staleTransactions.add(oldId);
                }
            }
            try (PreparedStatement deleteTransaction = connection.prepareStatement("DELETE FROM transactions WHERE id=?")) {
                for (Integer oldId : staleTransactions) {
                    deleteTransaction.setInt(1, oldId);
                    deleteTransaction.addBatch();
                }
                deleteTransaction.executeBatch();
            }

            java.util.List<String> staleAccounts = new java.util.ArrayList<String>();
            try (Statement s = connection.createStatement();
                 ResultSet oldAccounts = s.executeQuery("SELECT account_no FROM accounts")) {
                while (oldAccounts.next()) {
                    String oldAccount = oldAccounts.getString(1);
                    if (!liveAccounts.contains(oldAccount)) staleAccounts.add(oldAccount);
                }
            }
            try (PreparedStatement deleteAccount = connection.prepareStatement("DELETE FROM accounts WHERE account_no=?")) {
                for (String oldAccount : staleAccounts) {
                    deleteAccount.setString(1, oldAccount);
                    deleteAccount.addBatch();
                }
                deleteAccount.executeBatch();
            }

            connection.commit();
        } catch (Exception e) {
            try { connection.rollback(); } catch (Exception ignored) { }
            throw e;
        } finally {
            try { connection.setAutoCommit(true); } catch (Exception ignored) { }
            try { connection.close(); } catch (Exception ignored) { }
        }
    }
}
