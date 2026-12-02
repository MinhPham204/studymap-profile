-- Run manually during a controlled Profile database deployment. Do not apply from the implementation workspace.
ALTER TABLE public.invitation
    ADD COLUMN IF NOT EXISTS email_delivery_status VARCHAR(20),
    ADD COLUMN IF NOT EXISTS email_delivery_attempt_id VARCHAR(36),
    ADD COLUMN IF NOT EXISTS email_delivery_error_code VARCHAR(80),
    ADD COLUMN IF NOT EXISTS email_sent_at TIMESTAMP(6) WITHOUT TIME ZONE;

CREATE INDEX IF NOT EXISTS idx_invitation_delivery_status
    ON public.invitation (email_delivery_status);
