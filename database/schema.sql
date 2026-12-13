-- =======================================================
-- ApexBank Database Schema (DBMS 24CSE0209 & Java 25CSE0202)
-- Relational database design using standard SQL DDL
-- =======================================================

CREATE DATABASE IF NOT EXISTS apexbank;
USE apexbank;

-- 1. Accounts Table (Primary Entity)
-- Stores customer account details with constraints:
-- acc_no (Primary Key), email (Unique constraint)
CREATE TABLE IF NOT EXISTS accounts (
    acc_no VARCHAR(20) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(100) NOT NULL UNIQUE,
    pin VARCHAR(10) NOT NULL,
    type VARCHAR(20) NOT NULL,
    balance DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    overdraft_limit DECIMAL(15, 2) DEFAULT 0.00
);

-- 2. Transactions Table (Transaction Log)
-- Foreign Key constraint links acc_no to accounts(acc_no)
CREATE TABLE IF NOT EXISTS transactions (
    id INT PRIMARY KEY AUTO_INCREMENT,
    acc_no VARCHAR(20) NOT NULL,
    type VARCHAR(20) NOT NULL,
    amount DECIMAL(15, 2) NOT NULL,
    balance DECIMAL(15, 2) NOT NULL,
    remark VARCHAR(255),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (acc_no) REFERENCES accounts(acc_no) ON DELETE CASCADE
);
