-- =======================================================
-- ApexBank Database Schema (DBMS 24CSE0209 & Java 25CSE0202)
-- Relational database design using standard SQL DDL
-- =======================================================

CREATE DATABASE IF NOT EXISTS apexbank;
USE apexbank;

-- 1. Accounts Table (Primary Entity)
CREATE TABLE IF NOT EXISTS accounts (
    account_no VARCHAR(20) PRIMARY KEY,
    customer_name VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    pin VARCHAR(20) NOT NULL,
    account_type VARCHAR(20) NOT NULL,
    balance DECIMAL(14, 2) NOT NULL DEFAULT 0.00,
    overdraft_limit DECIMAL(14, 2) NOT NULL DEFAULT 0.00
);

-- 2. Transactions Table (Transaction Log)
CREATE TABLE IF NOT EXISTS transactions (
    id INT PRIMARY KEY,
    account_no VARCHAR(20) NOT NULL,
    type VARCHAR(30) NOT NULL,
    amount DECIMAL(14, 2) NOT NULL,
    remaining_balance DECIMAL(14, 2) NOT NULL,
    remark VARCHAR(255),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_transactions_account FOREIGN KEY (account_no) REFERENCES accounts(account_no) ON DELETE CASCADE
);

-- 3. Beneficiaries Table (DBMS 3NF + Foreign Keys Demo)
CREATE TABLE IF NOT EXISTS beneficiaries (
    id INT PRIMARY KEY AUTO_INCREMENT,
    owner_account_no VARCHAR(20) NOT NULL,
    beneficiary_account_no VARCHAR(20) NOT NULL,
    nickname VARCHAR(100) NOT NULL,
    CONSTRAINT fk_ben_owner FOREIGN KEY (owner_account_no) REFERENCES accounts(account_no) ON DELETE CASCADE,
    CONSTRAINT fk_ben_target FOREIGN KEY (beneficiary_account_no) REFERENCES accounts(account_no) ON DELETE CASCADE
);

-- 4. Index for faster passbook lookups
CREATE INDEX idx_txn_account ON transactions(account_no);

-- 5. View summarizing accounts and transaction counts
CREATE OR REPLACE VIEW account_overview AS
SELECT a.account_no, a.customer_name, a.account_type, a.balance, COUNT(t.id) AS total_transactions
FROM accounts a
LEFT JOIN transactions t ON a.account_no = t.account_no
GROUP BY a.account_no, a.customer_name, a.account_type, a.balance;

-- 6. Audit Log & Triggers (PIN change & Account closure)
CREATE TABLE IF NOT EXISTS audit_log (
    log_id INT PRIMARY KEY AUTO_INCREMENT,
    account_no VARCHAR(20) NOT NULL,
    action VARCHAR(100) NOT NULL,
    logged_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

DELIMITER //
CREATE TRIGGER trg_pin_change AFTER UPDATE ON accounts
FOR EACH ROW
BEGIN
    IF OLD.pin <> NEW.pin THEN
        INSERT INTO audit_log(account_no, action) VALUES (NEW.account_no, 'Security PIN updated');
    END IF;
END //

CREATE TRIGGER trg_account_close AFTER DELETE ON accounts
FOR EACH ROW
BEGIN
    INSERT INTO audit_log(account_no, action) VALUES (OLD.account_no, 'Account closed');
END //
DELIMITER ;
