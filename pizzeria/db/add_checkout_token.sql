-- Apply once to an existing database before enabling checkout.
ALTER TABLE customer_order ADD COLUMN checkout_token VARCHAR(36) NULL UNIQUE AFTER id;
