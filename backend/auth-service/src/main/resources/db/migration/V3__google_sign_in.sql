-- Firebase user id of accounts created with Google. Accounts with a password have none.
ALTER TABLE users ADD COLUMN google_subject VARCHAR(128) UNIQUE;
