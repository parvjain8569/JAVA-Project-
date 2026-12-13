import java.io.FileInputStream;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

/**
 * DatabaseManager handles standard JDBC operations for ApexBank.
 * Strictly follows the 25CSE0202 (Java) and 24CSE0209 (DBMS) syllabi:
 * - DriverManager for Connection management
 * - PreparedStatement with parameterized queries (?)
 * - ResultSet traversal and typed getters
 * - Transaction management (setAutoCommit, commit, rollback)
 * - Graceful fallback to in-memory mode if DB is unavailable
 */
public class DatabaseManager {
    private boolean enabled = false;
    private String url = "jdbc:mysql://localhost:3306/apexbank?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
    private String user = "root";
    private String password = "";

    public DatabaseManager() {
        loadConfig();
        if (enabled) {
            initDatabase();
        }
    }

    private void loadConfig() {
        Properties props = new Properties();
        try (InputStream in = new FileInputStream("db.properties")) {
            props.load(in);
            enabled = Boolean.parseBoolean(props.getProperty("database.enabled", "false"));
            url = props.getProperty("database.url", url);
            user = props.getProperty("database.user", user);
            password = props.getProperty("database.password", password);
        } catch (Exception e) {
            // If file missing or unreadable, default is in-memory
            enabled = false;
        }
    }

    private void initDatabase() {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            try (Connection conn = getConnection()) {
                if (conn != null) {
                    System.out.println("[DatabaseManager] Connected to MySQL database successfully.");
                }
            }
        } catch (ClassNotFoundException e) {
            System.out.println("[DatabaseManager] MySQL JDBC Driver not found. Operating in In-Memory mode.");
            enabled = false;
        } catch (SQLException e) {
            System.out.println("[DatabaseManager] Database connection failed (" + e.getMessage() + "). Operating in In-Memory mode.");
            enabled = false;
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Connection getConnection() throws SQLException {
        if (!enabled) return null;
        return DriverManager.getConnection(url, user, password);
    }

    // 1. Load all accounts and transactions into BankManager at startup
    public void loadData(BankManager bank) {
        if (!enabled) return;

        try (Connection conn = getConnection()) {
            if (conn == null) return;

            // Load Accounts using Statement and ResultSet
            String accSql = "SELECT acc_no, name, email, pin, type, balance, overdraft_limit FROM accounts";
            try (Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(accSql)) {
                
                int maxAccNum = 100;
                while (rs.next()) {
                    String accNo = rs.getString("acc_no");
                    String name = rs.getString("name");
                    String email = rs.getString("email");
                    String pin = rs.getString("pin");
                    String type = rs.getString("type");
                    double balance = rs.getDouble("balance");
                    double limit = rs.getDouble("overdraft_limit");

                    Account acc;
                    if ("CURRENT".equalsIgnoreCase(type)) {
                        acc = new CurrentAccount(accNo, name, email, pin, balance, limit);
                    } else {
                        acc = new SavingsAccount(accNo, name, email, pin, balance);
                    }
                    bank.map.put(accNo, acc);

                    // Track maximum account sequence number
                    if (accNo.startsWith("ACC")) {
                        try {
                            int num = Integer.parseInt(accNo.substring(3));
                            if (num > maxAccNum) maxAccNum = num;
                        } catch (NumberFormatException ignored) {}
                    }
                }
                bank.accCount = maxAccNum + 1;
            }

            // Load Transactions using Statement and ResultSet
            String txnSql = "SELECT id, acc_no, type, amount, balance, remark FROM transactions ORDER BY id ASC";
            try (Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(txnSql)) {
                
                int maxTxnId = 0;
                while (rs.next()) {
                    int id = rs.getInt("id");
                    String accNo = rs.getString("acc_no");
                    String type = rs.getString("type");
                    double amount = rs.getDouble("amount");
                    double balance = rs.getDouble("balance");
                    String remark = rs.getString("remark");

                    Transaction t = new Transaction(id, accNo, type, amount, balance, remark);
                    bank.txns.add(t);
                    if (id > maxTxnId) maxTxnId = id;
                }
                bank.txnCount = maxTxnId + 1;
            }

            System.out.println("[DatabaseManager] Loaded " + bank.map.size() + " accounts and " + bank.txns.size() + " transactions from MySQL.");
        } catch (Exception e) {
            System.out.println("[DatabaseManager] Warning: Error loading from database: " + e.getMessage());
        }
    }

    // 2. Save a newly opened account using PreparedStatement
    public void saveAccount(Account a, double limit) {
        if (!enabled) return;

        String sql = "INSERT INTO accounts (acc_no, name, email, pin, type, balance, overdraft_limit) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, a.accNo);
            ps.setString(2, a.name);
            ps.setString(3, a.email);
            ps.setString(4, a.pin);
            ps.setString(5, a.getAccountType().toUpperCase());
            ps.setDouble(6, a.balance);
            ps.setDouble(7, limit);

            ps.executeUpdate();
        } catch (SQLException e) {
            System.out.println("[DatabaseManager] Error saving account " + a.accNo + ": " + e.getMessage());
        }
    }

    // 3. Update account balance and record a transaction
    public void updateBalanceAndRecordTxn(Account a, Transaction t) {
        if (!enabled) return;

        Connection conn = null;
        try {
            conn = getConnection();
            if (conn == null) return;

            // Start SQL transaction (ACID properties & Lab 16)
            conn.setAutoCommit(false);

            // Update balance
            String updateSql = "UPDATE accounts SET balance = ? WHERE acc_no = ?";
            try (PreparedStatement psUpdate = conn.prepareStatement(updateSql)) {
                psUpdate.setDouble(1, a.balance);
                psUpdate.setString(2, a.accNo);
                psUpdate.executeUpdate();
            }

            // Insert transaction
            String insertSql = "INSERT INTO transactions (id, acc_no, type, amount, balance, remark) VALUES (?, ?, ?, ?, ?, ?)";
            try (PreparedStatement psInsert = conn.prepareStatement(insertSql)) {
                psInsert.setInt(1, t.id);
                psInsert.setString(2, t.accNo);
                psInsert.setString(3, t.type);
                psInsert.setDouble(4, t.amount);
                psInsert.setDouble(5, t.remBal);
                psInsert.setString(6, t.remark);
                psInsert.executeUpdate();
            }

            conn.commit(); // Commit transaction
        } catch (SQLException e) {
            if (conn != null) {
                try { conn.rollback(); } catch (SQLException ignored) {}
            }
            System.out.println("[DatabaseManager] Transaction rollback on account update: " + e.getMessage());
        } finally {
            if (conn != null) {
                try { conn.setAutoCommit(true); conn.close(); } catch (SQLException ignored) {}
            }
        }
    }

    // 4. Update PIN
    public void updatePin(String accNo, String newPin) {
        if (!enabled) return;

        String sql = "UPDATE accounts SET pin = ? WHERE acc_no = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newPin);
            ps.setString(2, accNo);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.out.println("[DatabaseManager] Error updating PIN for " + accNo + ": " + e.getMessage());
        }
    }

    // 5. Transfer between accounts with full ACID transaction management (Lab 16)
    public void recordTransfer(Account sender, Account receiver, Transaction tSender, Transaction tReceiver) {
        if (!enabled) return;

        Connection conn = null;
        try {
            conn = getConnection();
            if (conn == null) return;

            conn.setAutoCommit(false); // Begin transaction

            // Update sender balance
            String updateSql = "UPDATE accounts SET balance = ? WHERE acc_no = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setDouble(1, sender.balance);
                ps.setString(2, sender.accNo);
                ps.executeUpdate();

                ps.setDouble(1, receiver.balance);
                ps.setString(2, receiver.accNo);
                ps.executeUpdate();
            }

            // Insert sender transaction record
            String insertSql = "INSERT INTO transactions (id, acc_no, type, amount, balance, remark) VALUES (?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                ps.setInt(1, tSender.id);
                ps.setString(2, tSender.accNo);
                ps.setString(3, tSender.type);
                ps.setDouble(4, tSender.amount);
                ps.setDouble(5, tSender.remBal);
                ps.setString(6, tSender.remark);
                ps.executeUpdate();

                ps.setInt(1, tReceiver.id);
                ps.setString(2, tReceiver.accNo);
                ps.setString(3, tReceiver.type);
                ps.setDouble(4, tReceiver.amount);
                ps.setDouble(5, tReceiver.remBal);
                ps.setString(6, tReceiver.remark);
                ps.executeUpdate();
            }

            conn.commit(); // Both succeeded -> Commit
        } catch (SQLException e) {
            if (conn != null) {
                try { conn.rollback(); } catch (SQLException ignored) {} // Failure -> Rollback
            }
            System.out.println("[DatabaseManager] Transfer transaction rollback: " + e.getMessage());
        } finally {
            if (conn != null) {
                try { conn.setAutoCommit(true); conn.close(); } catch (SQLException ignored) {}
            }
        }
    }
}
