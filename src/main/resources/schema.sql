DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name = 'users' AND column_name = 'plan'
    ) THEN
        ALTER TABLE users ADD COLUMN plan VARCHAR(255) DEFAULT 'FREE';
        UPDATE users SET plan = 'FREE' WHERE plan IS NULL;
        ALTER TABLE users ALTER COLUMN plan SET NOT NULL;
    END IF;
END $$;
