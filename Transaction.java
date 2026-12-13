import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class Transaction {
    int id;
    String accNo;
    String type;
    double amount;
    double remBal;
    String remark;
    LocalDateTime timestamp;

    public Transaction(int id, String accNo, String type, double amount, double remBal, String remark) {
        this(id, accNo, type, amount, remBal, remark, LocalDateTime.now());
    }

    public Transaction(int id, String accNo, String type, double amount, double remBal, String remark, LocalDateTime timestamp) {
        this.id = id;
        this.accNo = accNo;
        this.type = type;
        this.amount = amount;
        this.remBal = remBal;
        this.remark = remark;
        this.timestamp = timestamp == null ? LocalDateTime.now() : timestamp;
    }

    public String getFormattedTimestamp() {
        return timestamp.format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a"));
    }

    public void printTxn() {
        System.out.println("TXN#" + id + " | " + type + " | Amount: Rs " + amount
                + " | Balance: Rs " + remBal + " | " + remark + " | " + getFormattedTimestamp());
    }
}
