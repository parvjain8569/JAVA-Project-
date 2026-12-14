import java.io.FileInputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

public class DatabaseManager {
    private String url;
    private String username;
    private String password;
    private boolean enabled;

    public DatabaseManager() {
        Properties props = new Properties();
        try (FileInputStream in = new FileInputStream("db.properties")) {
            props.load(in);
            enabled = Boolean.parseBoolean(props.getProperty("database.enabled", "false"));
            url = props.getProperty("database.url", "jdbc:mysql://localhost:3306/apexbank?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC");
            username = props.getProperty("database.username", props.getProperty("database.user", "root"));
            password = props.getProperty("database.password", "");
            if (enabled) {
                Class.forName("com.mysql.cj.jdbc.Driver");
            }
        } catch (ClassNotFoundException e) {
            System.out.println("MySQL JDBC driver not found. Running in demo mode.");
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

    private void createTables(Connection conn) throws Exception {
        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS accounts (" +
                    "account_no VARCHAR(20) PRIMARY KEY, " +
                    "customer_name VARCHAR(100) NOT NULL, " +
                    "email VARCHAR(150) NOT NULL UNIQUE, " +
                    "pin VARCHAR(20) NOT NULL, " +
                    "account_type VARCHAR(20) NOT NULL, " +
                    "balance DECIMAL(14,2) NOT NULL, " +
                    "overdraft_limit DECIMAL(14,2) NOT NULL DEFAULT 0)");
            stmt.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS transactions (" +
                    "id INT PRIMARY KEY, " +
                    "account_no VARCHAR(20) NOT NULL, " +
                    "type VARCHAR(30) NOT NULL, " +
                    "amount DECIMAL(14,2) NOT NULL, " +
                    "remaining_balance DECIMAL(14,2) NOT NULL, " +
                    "remark VARCHAR(255), " +
                    "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                    "FOREIGN KEY (account_no) REFERENCES accounts(account_no) ON DELETE CASCADE)");
            stmt.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS beneficiaries (" +
                    "id INT PRIMARY KEY AUTO_INCREMENT, " +
                    "owner_account_no VARCHAR(20) NOT NULL, " +
                    "beneficiary_account_no VARCHAR(20) NOT NULL, " +
                    "nickname VARCHAR(100) NOT NULL, " +
                    "FOREIGN KEY (owner_account_no) REFERENCES accounts(account_no) ON DELETE CASCADE, " +
                    "FOREIGN KEY (beneficiary_account_no) REFERENCES accounts(account_no) ON DELETE CASCADE)");
        }
    }

    public void load(BankManager bank) throws Exception {
        if (!enabled) return;
        try (Connection conn = connect()) {
            createTables(conn);
            bank.map.clear();
            bank.txns.clear();
            bank.beneficiaries.clear();
            int maxAcc = 100;
            int maxTxn = 0;

            String accSql = "SELECT account_no, customer_name, email, pin, account_type, balance, overdraft_limit FROM accounts ORDER BY account_no";
            try (Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(accSql)) {
                while (rs.next()) {
                    String accNo = rs.getString("account_no");
                    String type = rs.getString("account_type");
                    Account acc;
                    if ("CURRENT".equalsIgnoreCase(type)) {
                        acc = new CurrentAccount(
                                accNo,
                                rs.getString("customer_name"),
                                rs.getString("email"),
                                rs.getString("pin"),
                                rs.getDouble("balance"),
                                rs.getDouble("overdraft_limit"));
                    } else {
                        acc = new SavingsAccount(
                                accNo,
                                rs.getString("customer_name"),
                                rs.getString("email"),
                                rs.getString("pin"),
                                rs.getDouble("balance"));
                    }
                    bank.map.put(accNo, acc);
                    if (accNo.startsWith("ACC")) {
                        try {
                            int num = Integer.parseInt(accNo.substring(3));
                            if (num > maxAcc) maxAcc = num;
                        } catch (Exception ignored) { }
                    }
                }
            }

            String txnSql = "SELECT id, account_no, type, amount, remaining_balance, remark, created_at FROM transactions ORDER BY id";
            try (Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(txnSql)) {
                while (rs.next()) {
                    int id = rs.getInt("id");
                    Timestamp created = rs.getTimestamp("created_at");
                    LocalDateTime ts = created == null ? LocalDateTime.now() : created.toLocalDateTime();
                    bank.txns.add(new Transaction(
                            id,
                            rs.getString("account_no"),
                            rs.getString("type"),
                            rs.getDouble("amount"),
                            rs.getDouble("remaining_balance"),
                            rs.getString("remark"),
                            ts));
                    if (id > maxTxn) maxTxn = id;
                }
            }

            bank.accCount = maxAcc + 1;
            bank.txnCount = maxTxn + 1;

            String benSql = "SELECT b.owner_account_no, b.beneficiary_account_no, b.nickname, a.customer_name " +
                            "FROM beneficiaries b INNER JOIN accounts a ON b.beneficiary_account_no = a.account_no ORDER BY b.id";
            try (Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(benSql)) {
                while (rs.next()) {
                    String owner = rs.getString("owner_account_no");
                    String target = rs.getString("beneficiary_account_no");
                    String nickname = rs.getString("nickname");
                    String holder = rs.getString("customer_name");
                    if (!bank.beneficiaries.containsKey(owner)) {
                        bank.beneficiaries.put(owner, new ArrayList<String[]>());
                    }
                    bank.beneficiaries.get(owner).add(new String[] { target, nickname, holder });
                }
            }
        }
    }

    public void saveAccount(Account acc, Transaction openingTxn) throws Exception {
        if (!enabled) return;
        Connection conn = connect();
        try {
            conn.setAutoCommit(false);

            String accSql = "INSERT INTO accounts(account_no, customer_name, email, pin, account_type, balance, overdraft_limit) VALUES (?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(accSql)) {
                ps.setString(1, acc.accNo);
                ps.setString(2, acc.name);
                ps.setString(3, acc.email);
                ps.setString(4, acc.pin);
                ps.setString(5, acc.getAccountType());
                ps.setDouble(6, acc.balance);
                ps.setDouble(7, acc instanceof CurrentAccount ? ((CurrentAccount) acc).limit : 0);
                ps.executeUpdate();
            }

            if (openingTxn != null) {
                insertTransaction(conn, openingTxn);
            }

            conn.commit();
        } catch (Exception e) {
            try { conn.rollback(); } catch (Exception ignored) { }
            throw e;
        } finally {
            try { conn.setAutoCommit(true); } catch (Exception ignored) { }
            try { conn.close(); } catch (Exception ignored) { }
        }
    }

    public void saveTransaction(Account acc, Transaction t) throws Exception {
        if (!enabled) return;
        Connection conn = connect();
        try {
            conn.setAutoCommit(false);

            String updateSql = "UPDATE accounts SET balance = ? WHERE account_no = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setDouble(1, acc.balance);
                ps.setString(2, acc.accNo);
                ps.executeUpdate();
            }

            insertTransaction(conn, t);
            conn.commit();
        } catch (Exception e) {
            try { conn.rollback(); } catch (Exception ignored) { }
            throw e;
        } finally {
            try { conn.setAutoCommit(true); } catch (Exception ignored) { }
            try { conn.close(); } catch (Exception ignored) { }
        }
    }

    public void saveTransfer(Account fromAcc, Account toAcc, Transaction t1, Transaction t2) throws Exception {
        if (!enabled) return;
        Connection conn = connect();
        try {
            conn.setAutoCommit(false);

            String updateSql = "UPDATE accounts SET balance = ? WHERE account_no = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setDouble(1, fromAcc.balance);
                ps.setString(2, fromAcc.accNo);
                ps.executeUpdate();

                ps.setDouble(1, toAcc.balance);
                ps.setString(2, toAcc.accNo);
                ps.executeUpdate();
            }

            insertTransaction(conn, t1);
            insertTransaction(conn, t2);
            conn.commit();
        } catch (Exception e) {
            try { conn.rollback(); } catch (Exception ignored) { }
            throw e;
        } finally {
            try { conn.setAutoCommit(true); } catch (Exception ignored) { }
            try { conn.close(); } catch (Exception ignored) { }
        }
    }

    private void insertTransaction(Connection conn, Transaction t) throws Exception {
        String sql = "INSERT INTO transactions(id, account_no, type, amount, remaining_balance, remark, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, t.id);
            ps.setString(2, t.accNo);
            ps.setString(3, t.type);
            ps.setDouble(4, t.amount);
            ps.setDouble(5, t.remBal);
            ps.setString(6, t.remark);
            ps.setTimestamp(7, Timestamp.valueOf(t.timestamp));
            ps.executeUpdate();
        }
    }

    public void updatePin(String accNo, String newPin) throws Exception {
        if (!enabled) return;
        String sql = "UPDATE accounts SET pin = ? WHERE account_no = ?";
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newPin);
            ps.setString(2, accNo);
            ps.executeUpdate();
        }
    }

    public void updateProfile(String accNo, String name, String email) throws Exception {
        if (!enabled) return;
        String sql = "UPDATE accounts SET customer_name = ?, email = ? WHERE account_no = ?";
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, email);
            ps.setString(3, accNo);
            ps.executeUpdate();
        }
    }

    public void deleteAccount(String accNo) throws Exception {
        if (!enabled) return;
        String sql = "DELETE FROM accounts WHERE account_no = ?";
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, accNo);
            ps.executeUpdate();
        }
    }

    public void saveBeneficiary(String ownerAccNo, String targetAccNo, String nickname) throws Exception {
        if (!enabled) return;
        String sql = "INSERT INTO beneficiaries(owner_account_no, beneficiary_account_no, nickname) VALUES (?, ?, ?)";
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ownerAccNo);
            ps.setString(2, targetAccNo);
            ps.setString(3, nickname);
            ps.executeUpdate();
        }
    }

    public void deleteBeneficiary(String ownerAccNo, String targetAccNo) throws Exception {
        if (!enabled) return;
        String sql = "DELETE FROM beneficiaries WHERE owner_account_no = ? AND beneficiary_account_no = ?";
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ownerAccNo);
            ps.setString(2, targetAccNo);
            ps.executeUpdate();
        }
    }

    public Map<String, Double> getTypeTotalsFromDb(String accountNo) throws Exception {
        Map<String, Double> totals = new LinkedHashMap<String, Double>();
        if (!enabled) return totals;
        String sql = "SELECT type, SUM(amount) AS total_amount FROM transactions WHERE account_no = ? GROUP BY type";
        try (Connection conn = connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, accountNo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    totals.put(rs.getString("type"), rs.getDouble("total_amount"));
                }
            }
        }
        return totals;
    }
}
