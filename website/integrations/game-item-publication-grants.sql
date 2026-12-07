-- Apply to the existing Postbank application principal on the shared MySQL server.
-- HQ publication inserts its stock and idempotency receipt in one transaction.
GRANT INSERT (seller,seller_name,origin,category,material,quantity,price,payload,display_name)
 ON dunegameplay.dune_exchange_listings TO 'dune_postbank'@'127.0.0.1';
GRANT INSERT (id,actor_uuid,kind,fingerprint,listing_id,created_at)
 ON dunegameplay.dune_exchange_inventory_ops TO 'dune_postbank'@'127.0.0.1';
