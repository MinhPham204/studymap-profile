CREATE TABLE IF NOT EXISTS public.admin_audit_events (
    id VARCHAR(36) PRIMARY KEY,
    event_id VARCHAR(255) NOT NULL UNIQUE,
    source VARCHAR(30) NOT NULL,
    actor_id VARCHAR(255) NOT NULL,
    target_type VARCHAR(60) NOT NULL,
    target_id VARCHAR(255) NOT NULL,
    action VARCHAR(80) NOT NULL,
    before_json TEXT,
    after_json TEXT,
    outcome VARCHAR(20) NOT NULL,
    error_code VARCHAR(100),
    correlation_id VARCHAR(255),
    occurred_at TIMESTAMPTZ NOT NULL,
    projected_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_admin_audit_event_time ON public.admin_audit_events (occurred_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_admin_audit_event_target_time ON public.admin_audit_events (target_type, target_id, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_admin_audit_event_actor_time ON public.admin_audit_events (actor_id, occurred_at DESC);

-- Idempotently seed the unified projection from the existing P0 account audit.
-- The source table remains the system of record for its original entries.
INSERT INTO public.admin_audit_events (
    id, event_id, source, actor_id, target_type, target_id, action,
    before_json, after_json, outcome, error_code, correlation_id, occurred_at, projected_at
)
SELECT
    md5('profile.account.' || a.id),
    'profile.account.' || a.id,
    'PROFILE',
    a.actor_user_id,
    'USER',
    a.target_user_id,
    'ACCOUNT_DEACTIVATE',
    CASE WHEN a.previous_status IS NULL THEN NULL
         ELSE jsonb_build_object('status', a.previous_status)::text END,
    CASE WHEN a.resulting_status IS NULL THEN NULL
         ELSE jsonb_build_object('status', a.resulting_status)::text END,
    CASE WHEN a.outcome IN ('SUCCESS', 'FAILURE', 'REJECTED') THEN a.outcome ELSE 'SUCCESS' END,
    CASE WHEN a.failure_code ~ '^[A-Z0-9_.-]{1,100}$' THEN a.failure_code ELSE NULL END,
    'profile.account.' || a.id,
    a.created_at AT TIME ZONE 'Asia/Ho_Chi_Minh',
    now()
FROM public.admin_account_audit a
ON CONFLICT (event_id) DO NOTHING;
