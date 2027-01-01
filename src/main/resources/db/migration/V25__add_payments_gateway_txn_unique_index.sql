-- V25: Prevent duplicate payment records for the same (payment_gateway, transaction_id).
-- Checks for existing duplicates first and fails safely without deleting any data.
-- Ignores NULL and '0' (VNPay sends '0' when a transaction has no gateway transaction number).
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM payments
        WHERE transaction_id IS NOT NULL
          AND transaction_id <> '0'
        GROUP BY payment_gateway, transaction_id
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Cannot create unique index uq_payments_gateway_transaction_id: duplicate (payment_gateway, transaction_id) rows exist in payments. Inspect and resolve manually before re-running migration.';
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_payments_gateway_transaction_id
    ON payments (payment_gateway, transaction_id)
    WHERE transaction_id IS NOT NULL AND transaction_id <> '0';
