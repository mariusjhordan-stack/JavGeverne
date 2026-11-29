ALTER TABLE orders ADD COLUMN email_language VARCHAR(2) NOT NULL DEFAULT 'en';
ALTER TABLE orders ADD CONSTRAINT chk_orders_email_language CHECK (email_language IN ('en', 'es'));
