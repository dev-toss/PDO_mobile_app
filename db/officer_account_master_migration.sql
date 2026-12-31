-- Mobile officer authentication tables.
-- Citizen accounts and complaint data are intentionally untouched.
-- Role codes: PDO=36, EO=37, CEO=38, AE=39, JE=40, AEE=41, EE=42,
-- AD-NREGA=43, AD-PR=44, DS=45, PD=46, CPO=47.
USE KARNATAKA_PDO_MOBILE;

CREATE TABLE IF NOT EXISTS officer_account_master (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    mobile_number VARCHAR(20) NOT NULL,
    officer_name VARCHAR(200) NOT NULL,
    role_code SMALLINT NOT NULL,
    role_name VARCHAR(20) NOT NULL,
    password_ciphertext TEXT NOT NULL,
    status CHAR(1) NOT NULL DEFAULT 'A',
    reset_requested TINYINT(1) NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    last_login_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_officer_account_role_mobile (mobile_number, role_code),
    KEY idx_officer_account_status (status),
    KEY idx_officer_account_reset (reset_requested)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
