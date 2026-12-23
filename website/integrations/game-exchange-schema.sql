-- Apply to the existing MySQL game database. Both stock and bank must be InnoDB
-- on the same server; the bank application receives only these exchange grants.
CREATE TABLE IF NOT EXISTS dune_exchange_deliveries (
 id CHAR(36) PRIMARY KEY,buyer_uuid CHAR(36) NOT NULL,buyer_account_id CHAR(36) NOT NULL,
 seller_uuid CHAR(36) NOT NULL,listing_id BIGINT NOT NULL,quantity INT NOT NULL,
 unit_minor BIGINT NOT NULL,material VARCHAR(80) NOT NULL,payload MEDIUMTEXT NULL,
 payload_hash CHAR(64) NOT NULL,display_name VARCHAR(120) NOT NULL,origin VARCHAR(48) NOT NULL,
 state VARCHAR(16) NOT NULL,created_at BIGINT NOT NULL,delivered_at BIGINT NULL,
 INDEX exchange_delivery_pending(buyer_uuid,state,created_at),
 CHECK(quantity BETWEEN 1 AND 64),CHECK(unit_minor BETWEEN 1 AND 100000000)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS dune_exchange_inventory_ops (
 id CHAR(36) PRIMARY KEY,actor_uuid CHAR(36) NOT NULL,kind VARCHAR(16) NOT NULL,
 fingerprint CHAR(64) NOT NULL,listing_id BIGINT NOT NULL,created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
