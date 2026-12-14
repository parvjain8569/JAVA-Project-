import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class BankManager {
    HashMap<String, Account> map = new HashMap<String, Account>();
    ArrayList<Transaction> txns = new ArrayList<Transaction>();
    HashMap<String, ArrayList<String[]>> beneficiaries = new HashMap<String, ArrayList<String[]>>();

    int accCount = 101;
    int txnCount = 1;
    DatabaseManager database;

    public BankManager() {
        database = new DatabaseManager();
        if (database.isEnabled()) {
            try {
                database.load(this);
                System.out.println("MySQL database connected. Existing ApexBank data loaded.");
            } catch (Exception e) {
                System.out.println("Could not connect to MySQL (" + e.getMessage() + "). Falling back to demo mode.");
                database.disable();
            }
        } else {
            System.out.println("Running in demo mode (in-memory). Configure db.properties to enable MySQL storage.");
        }
    }

    public synchronized Account openAccount(String name, String email, String pin, String type, double bal, double limit) throws Exception {
        if (name == null || name.trim().equals("")) {
            throw new Exception("Name cannot be empty!");
        }
        if (email == null || email.trim().equals("")) {
            throw new Exception("Email cannot be empty!");
        }
        if (pin == null || pin.trim().length() < 4) {
            throw new Exception("Security PIN must be at least 4 digits!");
        }

        for (Account existing : map.values()) {
            if (existing.email.equalsIgnoreCase(email.trim())) {
                throw new Exception("An account with email '" + email + "' already exists! (Account No: " + existing.accNo + ")");
            }
        }

        String accNo = "ACC" + accCount;
        accCount++;

        Account acc;
        if (type.equalsIgnoreCase("current")) {
            acc = new CurrentAccount(accNo, name.trim(), email.trim(), pin, bal, limit);
        } else {
            acc = new SavingsAccount(accNo, name.trim(), email.trim(), pin, bal);
        }

        map.put(accNo, acc);

        Transaction t = null;
        if (bal > 0) {
            t = new Transaction(txnCount++, accNo, "CREDIT", bal, bal, "Opening balance");
            txns.add(t);
        }

        if (database != null && database.isEnabled()) {
            database.saveAccount(acc, t);
        }
        return acc;
    }

    public synchronized Account findAccount(String accNo) throws AccountNotFoundException {
        if (accNo == null) {
            throw new AccountNotFoundException("Account number cannot be empty!");
        }
        String clean = accNo.trim().toUpperCase();
        if (map.containsKey(clean)) {
            return map.get(clean);
        } else {
            throw new AccountNotFoundException("Account " + clean + " does not exist!");
        }
    }

    public synchronized Account login(String accNo, String pin) throws Exception {
        Account a = findAccount(accNo);
        if (!a.verifyPin(pin)) {
            throw new Exception("Incorrect Security PIN / Password! Please try again.");
        }
        return a;
    }

    public synchronized void resetPin(String accNo, String registeredEmail, String newPin) throws Exception {
        Account a = findAccount(accNo);
        if (!a.email.equalsIgnoreCase(registeredEmail.trim())) {
            throw new Exception("Email does not match our records for account " + accNo.trim().toUpperCase() + "!");
        }
        if (newPin == null || newPin.trim().length() < 4) {
            throw new Exception("New Security PIN must be at least 4 digits!");
        }
        a.pin = newPin.trim();
        if (database != null && database.isEnabled()) {
            database.updatePin(a.accNo, a.pin);
        }
        System.out.println("PIN successfully updated for " + a.accNo);
    }

    public synchronized void doDeposit(String targetAccNo, double amt, String depositorName) throws Exception {
        Account a = findAccount(targetAccNo);
        a.deposit(amt);
        String note = (depositorName != null && !depositorName.trim().equals(""))
                ? "Deposit by " + depositorName
                : "Cash deposited";
        Transaction t = new Transaction(txnCount++, a.accNo, "DEPOSIT", amt, a.balance, note);
        txns.add(t);
        if (database != null && database.isEnabled()) {
            database.saveTransaction(a, t);
        }
    }

    public synchronized void doWithdraw(String accNo, double amt, String enteredPin) throws Exception {
        Account a = findAccount(accNo);
        if (!a.verifyPin(enteredPin)) {
            throw new Exception("Incorrect Security PIN! Withdrawal rejected.");
        }
        a.withdraw(amt);
        Transaction t = new Transaction(txnCount++, a.accNo, "WITHDRAW", amt, a.balance, "Self withdrawal");
        txns.add(t);
        if (database != null && database.isEnabled()) {
            database.saveTransaction(a, t);
        }
    }

    public synchronized void doTransfer(String from, String to, double amt, String senderPin) throws Exception {
        if (from.equalsIgnoreCase(to)) {
            throw new Exception("Source and destination account cannot be same!");
        }

        Account a1 = findAccount(from);
        Account a2 = findAccount(to);

        if (!a1.verifyPin(senderPin)) {
            throw new Exception("Incorrect Security PIN! Transfer aborted.");
        }

        a1.withdraw(amt);

        try {
            a2.deposit(amt);
        } catch (Exception e) {
            a1.deposit(amt);
            throw new Exception("Transfer failed: " + e.getMessage());
        }

        Transaction t1 = new Transaction(txnCount++, a1.accNo, "TRANSFER-OUT", amt, a1.balance, "Sent to " + a2.accNo);
        Transaction t2 = new Transaction(txnCount++, a2.accNo, "TRANSFER-IN", amt, a2.balance, "Received from " + a1.accNo);

        txns.add(t1);
        txns.add(t2);
        if (database != null && database.isEnabled()) {
            database.saveTransfer(a1, a2, t1, t2);
        }

        System.out.println("Transfer successful!");
    }

    public synchronized void showPassbook(String accNo) {
        System.out.println("\n--- Passbook for " + accNo + " ---");
        boolean found = false;
        for (int i = 0; i < txns.size(); i++) {
            Transaction t = txns.get(i);
            if (t.accNo.equalsIgnoreCase(accNo)) {
                t.printTxn();
                found = true;
            }
        }
        if (!found) {
            System.out.println("No transactions found for this account.");
        }
    }

    public synchronized void showSortedTransactions() {
        if (txns.size() == 0) {
            System.out.println("No transactions to sort.");
            return;
        }

        ArrayList<Transaction> list = new ArrayList<Transaction>(txns);
        list.sort((o1, o2) -> Double.compare(o2.amount, o1.amount));

        System.out.println("\n--- Transactions sorted by amount (High to Low) ---");
        for (int i = 0; i < list.size(); i++) {
            list.get(i).printTxn();
        }
    }

    public synchronized void showSummary() {
        System.out.println("\n--- Bank Report ---");
        System.out.println("Total Accounts: " + map.size());

        double totalCash = 0;
        for (Account a : map.values()) {
            totalCash = totalCash + a.balance;
        }
        System.out.println("Total Cash in Bank: Rs " + totalCash);
        System.out.println("Total Transactions Done: " + txns.size());
    }

    public synchronized void updateProfile(String accNo, String pin, String name, String email) throws Exception {
        Account account = login(accNo, pin);
        if (name == null || name.trim().isEmpty()) {
            throw new Exception("Name cannot be empty.");
        }
        if (email == null || !email.trim().contains("@") || !email.trim().contains(".")) {
            throw new Exception("Please enter a valid email address.");
        }
        for (Account other : map.values()) {
            if (!other.accNo.equalsIgnoreCase(account.accNo) && other.email.equalsIgnoreCase(email.trim())) {
                throw new Exception("That email address is already used by another account.");
            }
        }
        account.name = name.trim();
        account.email = email.trim();
        if (database != null && database.isEnabled()) {
            database.updateProfile(account.accNo, account.name, account.email);
        }
    }

    public synchronized void closeAccount(String accNo, String pin) throws Exception {
        Account account = login(accNo, pin);
        if (account.balance > 0.01 || account.balance < -0.01) {
            throw new Exception("Account can only be closed when its balance is exactly ₹0.00.");
        }
        map.remove(account.accNo);
        beneficiaries.remove(account.accNo);
        for (ArrayList<String[]> list : beneficiaries.values()) {
            for (int i = list.size() - 1; i >= 0; i--) {
                if (list.get(i)[0].equalsIgnoreCase(account.accNo)) {
                    list.remove(i);
                }
            }
        }
        for (int i = txns.size() - 1; i >= 0; i--) {
            if (txns.get(i).accNo.equalsIgnoreCase(account.accNo)) {
                txns.remove(i);
            }
        }
        if (database != null && database.isEnabled()) {
            database.deleteAccount(account.accNo);
        }
    }

    public synchronized void addBeneficiary(String ownerAccNo, String pin, String targetAccNo, String nickname) throws Exception {
        Account owner = login(ownerAccNo, pin);
        Account target = findAccount(targetAccNo);
        if (owner.accNo.equalsIgnoreCase(target.accNo)) {
            throw new Exception("You cannot add your own account as a beneficiary.");
        }
        String label = (nickname == null || nickname.trim().isEmpty()) ? target.name : nickname.trim();
        if (!beneficiaries.containsKey(owner.accNo)) {
            beneficiaries.put(owner.accNo, new ArrayList<String[]>());
        }
        ArrayList<String[]> list = beneficiaries.get(owner.accNo);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i)[0].equalsIgnoreCase(target.accNo)) {
                throw new Exception("This beneficiary is already saved.");
            }
        }
        list.add(new String[] { target.accNo, label, target.name });
        if (database != null && database.isEnabled()) {
            database.saveBeneficiary(owner.accNo, target.accNo, label);
        }
    }

    public synchronized void removeBeneficiary(String ownerAccNo, String pin, String targetAccNo) throws Exception {
        Account owner = login(ownerAccNo, pin);
        String cleanTarget = targetAccNo == null ? "" : targetAccNo.trim().toUpperCase();
        ArrayList<String[]> list = beneficiaries.get(owner.accNo);
        if (list != null) {
            for (int i = list.size() - 1; i >= 0; i--) {
                if (list.get(i)[0].equalsIgnoreCase(cleanTarget)) {
                    list.remove(i);
                }
            }
        }
        if (database != null && database.isEnabled()) {
            database.deleteBeneficiary(owner.accNo, cleanTarget);
        }
    }

    public synchronized ArrayList<String[]> getBeneficiaries(String ownerAccNo, String pin) throws Exception {
        Account owner = login(ownerAccNo, pin);
        ArrayList<String[]> list = beneficiaries.get(owner.accNo);
        if (list == null) return new ArrayList<String[]>();
        return new ArrayList<String[]>(list);
    }

    public synchronized Map<String, Object> getAnalytics(String accNo) {
        List<Transaction> own = txns.stream()
                .filter(t -> t.accNo.equalsIgnoreCase(accNo))
                .collect(Collectors.toList());

        double deposited = own.stream()
                .filter(t -> "DEPOSIT".equals(t.type) || "CREDIT".equals(t.type) || "TRANSFER-IN".equals(t.type))
                .mapToDouble(t -> t.amount)
                .sum();

        double withdrawn = own.stream()
                .filter(t -> "WITHDRAW".equals(t.type) || "TRANSFER-OUT".equals(t.type))
                .mapToDouble(t -> t.amount)
                .sum();

        double average = own.stream().mapToDouble(t -> t.amount).average().orElse(0);
        double highest = own.stream().mapToDouble(t -> t.amount).max().orElse(0);

        Map<String, Object> result = new HashMap<String, Object>();
        result.put("totalDeposited", deposited);
        result.put("totalWithdrawn", withdrawn);
        result.put("averageAmount", average);
        result.put("highestAmount", highest);
        result.put("transactionCount", own.size());
        return result;
    }

    public synchronized void exportTransactionsCsv(String fileName) throws IOException {
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(fileName))) {
            writer.write("Reference,Account,Type,Amount,Balance,Remark,Timestamp");
            writer.newLine();
            for (int i = 0; i < txns.size(); i++) {
                Transaction t = txns.get(i);
                writer.write(t.id + "," + csv(t.accNo) + "," + csv(t.type) + "," + t.amount + ","
                        + t.remBal + "," + csv(t.remark) + "," + csv(t.getFormattedTimestamp()));
                writer.newLine();
            }
        }
    }

    private String csv(String value) {
        String clean = value == null ? "" : value.replace("\"", "\"\"");
        return "\"" + clean + "\"";
    }

    public synchronized ArrayList<Transaction> getTransactionsForAccount(String accNo) {
        ArrayList<Transaction> list = new ArrayList<Transaction>();
        for (int i = 0; i < txns.size(); i++) {
            Transaction t = txns.get(i);
            if (t.accNo.equalsIgnoreCase(accNo)) {
                list.add(t);
            }
        }
        return list;
    }

    public synchronized ArrayList<Account> getAccountsSnapshot() {
        return new ArrayList<Account>(map.values());
    }
}
