-- Run manually on an existing Profile database during a controlled deployment.
-- Do not run this against a live database from the implementation workspace.
CREATE TABLE IF NOT EXISTS public.admin_account_audit (
    id               VARCHAR(255) NOT NULL PRIMARY KEY,
    actor_user_id    VARCHAR(255) NOT NULL,
    target_user_id   VARCHAR(255) NOT NULL,
    action           VARCHAR(80) NOT NULL,
    previous_status  VARCHAR(40),
    resulting_status VARCHAR(40),
    outcome          VARCHAR(40) NOT NULL,
    failure_code     VARCHAR(120),
    created_at       TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_admin_audit_target_time
    ON public.admin_account_audit (target_user_id, created_at);
