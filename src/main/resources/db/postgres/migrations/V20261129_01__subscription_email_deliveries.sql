CREATE TABLE IF NOT EXISTS public.subscription_email_deliveries (
    event_id        VARCHAR(255) NOT NULL,
    user_id         VARCHAR(255) NOT NULL,
    period_end      VARCHAR(80),
    status          VARCHAR(20) NOT NULL,
    attempt_count   INTEGER NOT NULL DEFAULT 0,
    claimed_at      TIMESTAMP(6) WITH TIME ZONE,
    next_attempt_at TIMESTAMP(6) WITH TIME ZONE,
    sent_at         TIMESTAMP(6) WITH TIME ZONE,
    last_error      VARCHAR(120),
    version         BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT subscription_email_deliveries_pkey PRIMARY KEY (event_id)
);

CREATE INDEX IF NOT EXISTS idx_subscription_email_delivery_retry
    ON public.subscription_email_deliveries (status, next_attempt_at);
