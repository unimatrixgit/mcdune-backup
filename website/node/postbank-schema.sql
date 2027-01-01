CREATE TABLE IF NOT EXISTS pb_entities (
 id CHAR(36) PRIMARY KEY, kind VARCHAR(16) NOT NULL, external_key VARCHAR(96) NOT NULL,
 display_name VARCHAR(160) NOT NULL, active INT NOT NULL DEFAULT 1, created_at BIGINT NOT NULL,
 UNIQUE KEY entity_source(kind,external_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_clients (
 client_number CHAR(12) PRIMARY KEY, entity_id CHAR(36) NOT NULL UNIQUE, created_at BIGINT NOT NULL,
 FOREIGN KEY(entity_id) REFERENCES pb_entities(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_packages (
 id CHAR(36) PRIMARY KEY, client_number CHAR(12) NOT NULL, package_key VARCHAR(32) NOT NULL,
 monthly_minor BIGINT NOT NULL, terms_version VARCHAR(64) NOT NULL, accepted_by CHAR(36) NOT NULL,
 accepted_at BIGINT NOT NULL, state VARCHAR(16) NOT NULL DEFAULT 'active',
 FOREIGN KEY(client_number) REFERENCES pb_clients(client_number)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_activations (
 entity_id CHAR(36) PRIMARY KEY, package_id CHAR(36) NOT NULL UNIQUE,
 FOREIGN KEY(entity_id) REFERENCES pb_entities(id), FOREIGN KEY(package_id) REFERENCES pb_packages(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_accounts (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY, account_number CHAR(16) UNIQUE,
 client_number CHAR(12) NULL, package_id CHAR(36) NULL, system_key VARCHAR(40) UNIQUE NULL, type_code CHAR(3) NOT NULL,
 display_name VARCHAR(160) NOT NULL, balance_minor BIGINT NOT NULL DEFAULT 0,
 reserved_minor BIGINT NOT NULL DEFAULT 0, state VARCHAR(16) NOT NULL DEFAULT 'active', created_at BIGINT NOT NULL,
 FOREIGN KEY(client_number) REFERENCES pb_clients(client_number), FOREIGN KEY(package_id) REFERENCES pb_packages(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_orders (
 id CHAR(36) PRIMARY KEY, actor_id CHAR(36) NOT NULL, source_id BIGINT UNSIGNED NOT NULL,
 target_id BIGINT UNSIGNED NOT NULL, fingerprint CHAR(64) NOT NULL, amount_minor BIGINT NOT NULL,
 memo VARCHAR(140) NOT NULL, mode VARCHAR(8) NOT NULL, state VARCHAR(16) NOT NULL,
 created_at BIGINT NOT NULL, posted_at BIGINT NULL, failure VARCHAR(160) NULL,
 FOREIGN KEY(source_id) REFERENCES pb_accounts(id), FOREIGN KEY(target_id) REFERENCES pb_accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_entries (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY, order_id CHAR(36) NOT NULL, account_id BIGINT UNSIGNED NOT NULL,
 amount_minor BIGINT NOT NULL, balance_after_minor BIGINT NOT NULL, created_at BIGINT NOT NULL,
 UNIQUE KEY order_leg(order_id,account_id), FOREIGN KEY(order_id) REFERENCES pb_orders(id), FOREIGN KEY(account_id) REFERENCES pb_accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_instant_usage (
 package_id CHAR(36) NOT NULL, month CHAR(7) NOT NULL, used INT NOT NULL DEFAULT 0,
 PRIMARY KEY(package_id,month), FOREIGN KEY(package_id) REFERENCES pb_packages(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_client_limits (
 client_number CHAR(12) PRIMARY KEY, last_instant_at BIGINT NOT NULL DEFAULT 0,
 FOREIGN KEY(client_number) REFERENCES pb_clients(client_number)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_audit (
 id CHAR(36) PRIMARY KEY, actor_id CHAR(36) NOT NULL, action VARCHAR(40) NOT NULL,
 entity_id CHAR(36) NULL, details TEXT NOT NULL, created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_payroll_runs (
 period CHAR(7) PRIMARY KEY, index_value INT NOT NULL, wage_minor BIGINT NOT NULL,
 state VARCHAR(16) NOT NULL, created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_payroll_items (
 period CHAR(7) NOT NULL, actor_id CHAR(36) NOT NULL, actor_name VARCHAR(80) NOT NULL,
 account_id BIGINT UNSIGNED NULL, order_id CHAR(36) NULL, amount_minor BIGINT NOT NULL,
 state VARCHAR(24) NOT NULL, created_at BIGINT NOT NULL,
 PRIMARY KEY(period,actor_id), FOREIGN KEY(period) REFERENCES pb_payroll_runs(period)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS pb_package_changes (
 request_id CHAR(36) PRIMARY KEY, actor_id CHAR(36) NOT NULL, entity_id CHAR(36) NOT NULL,
 package_id CHAR(36) NOT NULL, fingerprint CHAR(64) NOT NULL, from_key VARCHAR(32) NOT NULL,
 to_key VARCHAR(32) NOT NULL, created_at BIGINT NOT NULL,
 FOREIGN KEY(entity_id) REFERENCES pb_entities(id), FOREIGN KEY(package_id) REFERENCES pb_packages(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS pb_account_options (
 account_id BIGINT UNSIGNED PRIMARY KEY, balance_guard INT NOT NULL DEFAULT 0,
 monthly_minor BIGINT NOT NULL DEFAULT 0, accepted_by CHAR(36) NOT NULL,
 terms_version VARCHAR(64) NOT NULL, updated_at BIGINT NOT NULL,
 FOREIGN KEY(account_id) REFERENCES pb_accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS pb_beneficiaries (
 id CHAR(36) PRIMARY KEY, owner_id CHAR(36) NOT NULL, account_id BIGINT UNSIGNED NOT NULL,
 label VARCHAR(80) NOT NULL, created_at BIGINT NOT NULL, updated_at BIGINT NOT NULL,
 UNIQUE KEY owner_beneficiary(owner_id,account_id),
 FOREIGN KEY(account_id) REFERENCES pb_accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS pb_contact_locks (
 owner_id CHAR(36) PRIMARY KEY
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_statement_archives (
 account_id BIGINT UNSIGNED NOT NULL, month CHAR(7) NOT NULL,
 state VARCHAR(16) NOT NULL DEFAULT 'pending', claim_token CHAR(36) NULL,
 lease_until BIGINT NOT NULL DEFAULT 0, retry_at BIGINT NOT NULL DEFAULT 0,
 file_key VARCHAR(80) NULL, file_hash CHAR(64) NULL, file_size BIGINT NOT NULL DEFAULT 0,
 created_at BIGINT NOT NULL, generated_at BIGINT NULL,
 PRIMARY KEY(account_id,month), FOREIGN KEY(account_id) REFERENCES pb_accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_credit_loans (
 id CHAR(36) PRIMARY KEY, client_number CHAR(12) NOT NULL, entity_id CHAR(36) NOT NULL,
 account_id BIGINT UNSIGNED NOT NULL, collateral_account_id BIGINT UNSIGNED NULL,
 product_key VARCHAR(40) NOT NULL, state VARCHAR(32) NOT NULL, principal_minor BIGINT NOT NULL,
 outstanding_minor BIGINT NOT NULL DEFAULT 0, monthly_minor BIGINT NOT NULL,
 annual_bps INT NOT NULL, months INT NOT NULL, collateral_minor BIGINT NOT NULL DEFAULT 0, first_instalment_minor BIGINT NOT NULL DEFAULT 0,
 treasury_hold_minor BIGINT NOT NULL DEFAULT 0, created_by CHAR(36) NOT NULL,
 reviewed_by CHAR(36) NULL, motivation TEXT NOT NULL, decision_reason TEXT NULL,
 quote_json TEXT NOT NULL, score_json TEXT NOT NULL, refinance_json TEXT NULL,
 replaced_by CHAR(36) NULL, created_at BIGINT NOT NULL, updated_at BIGINT NOT NULL,
 accepted_at BIGINT NULL, accepted_by CHAR(36) NULL, queued_at BIGINT NULL, offer_expires_at BIGINT NULL, borrower_hold_minor BIGINT NOT NULL DEFAULT 0, next_due_at BIGINT NULL, version INT NOT NULL DEFAULT 1,
 FOREIGN KEY(client_number) REFERENCES pb_clients(client_number), FOREIGN KEY(entity_id) REFERENCES pb_entities(id),
 FOREIGN KEY(account_id) REFERENCES pb_accounts(id), FOREIGN KEY(collateral_account_id) REFERENCES pb_accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_credit_instalments (
 loan_id CHAR(36) NOT NULL, sequence_no INT NOT NULL, due_at BIGINT NOT NULL,
 principal_minor BIGINT NOT NULL, interest_minor BIGINT NOT NULL,
 paid_principal BIGINT NOT NULL DEFAULT 0, paid_interest BIGINT NOT NULL DEFAULT 0,
 state VARCHAR(16) NOT NULL DEFAULT 'pending', paid_at BIGINT NULL,
 accrual_at BIGINT NULL, accrual_remaining_minor BIGINT NULL, accrued_interest_minor BIGINT NOT NULL DEFAULT 0,
 PRIMARY KEY(loan_id,sequence_no), FOREIGN KEY(loan_id) REFERENCES pb_credit_loans(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_credit_events (
 request_id CHAR(36) PRIMARY KEY, loan_id CHAR(36) NULL, actor_id CHAR(36) NOT NULL,
 action VARCHAR(48) NOT NULL, fingerprint CHAR(64) NOT NULL, details TEXT NOT NULL,
 created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_credit_grants (
 client_number CHAR(12) PRIMARY KEY, loan_id CHAR(36) NOT NULL UNIQUE,
 FOREIGN KEY(client_number) REFERENCES pb_clients(client_number), FOREIGN KEY(loan_id) REFERENCES pb_credit_loans(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_credit_notices (
 id CHAR(36) PRIMARY KEY, client_number CHAR(12) NOT NULL, loan_id CHAR(36) NOT NULL,
 notice_key VARCHAR(96) NOT NULL UNIQUE, subject VARCHAR(180) NOT NULL, body TEXT NOT NULL,
 created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_credit_settings (
 setting_key VARCHAR(64) PRIMARY KEY, setting_value VARCHAR(160) NOT NULL,
 updated_by CHAR(36) NOT NULL, updated_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS pb_account_authorisations (
 id CHAR(36) PRIMARY KEY, account_id BIGINT UNSIGNED NOT NULL,
 grantee_kind VARCHAR(8) NOT NULL, grantee_key VARCHAR(40) NOT NULL,
 can_view INT NOT NULL DEFAULT 1, can_pay INT NOT NULL DEFAULT 0,
 starts_at BIGINT NOT NULL, expires_at BIGINT NULL, state VARCHAR(16) NOT NULL DEFAULT 'active',
 created_by CHAR(36) NOT NULL, created_at BIGINT NOT NULL, updated_at BIGINT NOT NULL,
 source_request CHAR(36) NULL, version INT NOT NULL DEFAULT 1,
 UNIQUE KEY account_grantee(account_id,grantee_kind,grantee_key), FOREIGN KEY(account_id) REFERENCES pb_accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_project_accounts (
 request_id CHAR(36) PRIMARY KEY, ticket_id BIGINT NOT NULL UNIQUE, entity_id CHAR(36) NOT NULL,
 client_number CHAR(12) NOT NULL UNIQUE, account_id BIGINT UNSIGNED NOT NULL UNIQUE,
 expires_at BIGINT NOT NULL, created_at BIGINT NOT NULL,
 FOREIGN KEY(entity_id) REFERENCES pb_entities(id), FOREIGN KEY(client_number) REFERENCES pb_clients(client_number),
 FOREIGN KEY(account_id) REFERENCES pb_accounts(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS pb_credit_actions (
 id CHAR(36) PRIMARY KEY, loan_id CHAR(36) NOT NULL, actor_id CHAR(36) NOT NULL,
 kind VARCHAR(16) NOT NULL, amount_minor BIGINT NOT NULL, state VARCHAR(16) NOT NULL,
 fingerprint CHAR(64) NOT NULL, reason VARCHAR(500) NOT NULL,
 created_at BIGINT NOT NULL, processed_at BIGINT NULL, failure VARCHAR(200) NULL,
 FOREIGN KEY(loan_id) REFERENCES pb_credit_loans(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_credit_concessions (
 event_key VARCHAR(96) PRIMARY KEY, loan_id CHAR(36) NOT NULL UNIQUE, created_at BIGINT NOT NULL,
 FOREIGN KEY(loan_id) REFERENCES pb_credit_loans(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_transfer_security (
 user_id CHAR(36) PRIMARY KEY, secret_salt CHAR(32) NULL, secret_hash CHAR(128) NULL,
 threshold_minor BIGINT NOT NULL DEFAULT 500000, enabled INT NOT NULL DEFAULT 1,
 version INT NOT NULL DEFAULT 0, failures INT NOT NULL DEFAULT 0,
 blocked_until BIGINT NOT NULL DEFAULT 0, updated_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_credit_support_jobs (
 loan_id CHAR(36) PRIMARY KEY, state VARCHAR(16) NOT NULL DEFAULT 'pending',
 ticket_id BIGINT NULL, ticket_number VARCHAR(64) NULL, attempts INT NOT NULL DEFAULT 0,
 next_attempt BIGINT NOT NULL DEFAULT 0, lease_token CHAR(36) NOT NULL DEFAULT '',
 lease_until BIGINT NOT NULL DEFAULT 0, last_error VARCHAR(200) NOT NULL DEFAULT ''
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_scheduler_tasks (
 task_key VARCHAR(64) PRIMARY KEY, last_slot BIGINT NOT NULL DEFAULT -1,
 succeeded_at BIGINT NOT NULL DEFAULT 0, lease_token CHAR(36) NOT NULL DEFAULT '',
 lease_until BIGINT NOT NULL DEFAULT 0, last_error VARCHAR(200) NOT NULL DEFAULT ''
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_service_compensations (
 request_id CHAR(36) PRIMARY KEY, original_order_id CHAR(36) NOT NULL,
 amount_minor BIGINT NOT NULL, funding VARCHAR(16) NOT NULL,
 reason VARCHAR(200) NOT NULL, created_at BIGINT NOT NULL,
 FOREIGN KEY(request_id) REFERENCES pb_orders(id), FOREIGN KEY(original_order_id) REFERENCES pb_orders(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_standing_instructions (
 instruction_key VARCHAR(64) PRIMARY KEY, source_key VARCHAR(40) NOT NULL,
 target_key VARCHAR(40) NOT NULL, amount_minor BIGINT NOT NULL,
 enabled INT NOT NULL DEFAULT 0, version INT NOT NULL DEFAULT 1,
 updated_by CHAR(36) NOT NULL, updated_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_financial_policies (
 policy_key VARCHAR(40) PRIMARY KEY, policy_json TEXT NOT NULL,
 version INT NOT NULL DEFAULT 1, updated_by CHAR(36) NOT NULL, updated_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_rate_publications (
 id CHAR(36) PRIMARY KEY, data_json TEXT NOT NULL, pdf_blob MEDIUMBLOB NULL,
 state VARCHAR(16) NOT NULL DEFAULT 'pending', lease_token CHAR(36) NOT NULL DEFAULT '',
 lease_until BIGINT NOT NULL DEFAULT 0, retry_at BIGINT NOT NULL DEFAULT 0,
 created_by CHAR(36) NOT NULL, created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_payroll_payslips (
 period CHAR(7) NOT NULL, actor_id CHAR(36) NOT NULL, details_json TEXT NOT NULL,
 PRIMARY KEY(period,actor_id), FOREIGN KEY(period) REFERENCES pb_payroll_runs(period)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_payroll_additional_runs (
 period CHAR(36) PRIMARY KEY, calendar_period CHAR(7) NOT NULL,
 requested_by CHAR(36) NOT NULL, index_value INT NOT NULL, wage_minor BIGINT NOT NULL,
 state VARCHAR(16) NOT NULL, created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_payroll_additional_items (
 period CHAR(36) NOT NULL, actor_id CHAR(36) NOT NULL, actor_name VARCHAR(80) NOT NULL,
 account_id BIGINT UNSIGNED NULL, order_id CHAR(36) NULL, amount_minor BIGINT NOT NULL,
 state VARCHAR(24) NOT NULL, created_at BIGINT NOT NULL,
 PRIMARY KEY(period,actor_id), FOREIGN KEY(period) REFERENCES pb_payroll_additional_runs(period)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_payroll_additional_payslips (
 period CHAR(36) NOT NULL, actor_id CHAR(36) NOT NULL, details_json TEXT NOT NULL,
 PRIMARY KEY(period,actor_id), FOREIGN KEY(period) REFERENCES pb_payroll_additional_runs(period)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_exchange_levies (
 purchase_id CHAR(36) PRIMARY KEY, payment_id CHAR(36) UNIQUE,
 policy_request_id CHAR(36), origin_world VARCHAR(32), percent INT NOT NULL,
 gross_minor BIGINT NOT NULL, tax_minor BIGINT NOT NULL, net_minor BIGINT NOT NULL,
 house_entity_id CHAR(36), target_id BIGINT UNSIGNED, created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS pb_organisation_quest_rewards (
 key_id CHAR(36) PRIMARY KEY, order_id CHAR(36) NOT NULL UNIQUE, target_id BIGINT UNSIGNED NOT NULL,
 organisation_kind VARCHAR(16) NOT NULL, organisation_id VARCHAR(64) NOT NULL,
 recipient_kind VARCHAR(16) NOT NULL, recipient_key VARCHAR(64) NOT NULL,
 basic_fallback INT NOT NULL, created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- A resale consumes purchased stock directly, never a second physical delivery.
CREATE TABLE IF NOT EXISTS pb_exchange_resales (
 purchase_id CHAR(36) PRIMARY KEY, buyer_account_id CHAR(36) NOT NULL,
 buyer_uuid CHAR(36) NOT NULL, listing_id BIGINT NOT NULL UNIQUE,
 unit_minor BIGINT NOT NULL, created_at BIGINT NOT NULL,
 FOREIGN KEY(purchase_id) REFERENCES pb_orders(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
