USE KARNATAKA_PDO;

CREATE TABLE IF NOT EXISTS pdo_ticket_audit (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  ticket_id VARCHAR(20) NOT NULL,
  action_type VARCHAR(50) NOT NULL,
  action_by VARCHAR(200) NOT NULL,
  previous_status VARCHAR(60) NULL,
  new_status VARCHAR(60) NULL,
  media_type VARCHAR(30) NULL,
  media_path VARCHAR(500) NULL,
  server_recorded_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY idx_ticket_audit (ticket_id, server_recorded_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
