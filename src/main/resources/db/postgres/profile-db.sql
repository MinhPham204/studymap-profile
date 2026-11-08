-- PROFILE-DB / PostgreSQL 17
-- Cau truc theo User.java, Invitation.java va cac enum hien tai.
-- Da doi chieu voi public.users va public.invitation trong profile_service cu.
-- Database profile_service da duoc doi ten thanh profile-db, giu nguyen du lieu.
-- File nay chi la baseline entity Profile cho database rong, KHONG phai data dump
-- hay schema day du cua phan AI dang dung chung database.
--
-- Chay tu thu muc goc StudyMap de khoi tao database rong:
-- Get-Content -Raw profile-service/src/main/resources/db/postgres/profile-db.sql | docker exec -i memap-postgres psql -U profile_user -d profile-db -v ON_ERROR_STOP=1
-- Database profile-db phai ton tai truoc khi chay.
-- File khong tu chay khi Spring Boot khoi dong (khong co schema.sql/Flyway).
-- Khong DROP, khong chen du lieu. Neu bang da ton tai, transaction bao loi
-- va rollback; day la baseline cho database rong, khong phai migration.
--
-- UUID duoc Java/Hibernate sinh va luu vao VARCHAR(255), khong phai SQL UUID.
-- LocalDateTime -> TIMESTAMP(6) WITHOUT TIME ZONE.
-- Enum hien tai khong co @Enumerated(STRING), duoc luu theo ordinal SMALLINT.
-- Password la @Transient: KHONG luu cot password; dang nhap do Keycloak quan ly.
-- Khong co foreign key trong entity hien tai. Cac tham chieu user/Keycloak
-- duoi day la quan he logic, khong ap them rang buoc chua co trong source.
-- Khong tao cac bang AI/chat tu database cu vi chung khong thuoc entity Profile.

BEGIN;

CREATE TABLE public.users (
    id          VARCHAR(255) NOT NULL,
    user_id     VARCHAR(255) NOT NULL, -- ID nguoi dung tren Keycloak
    username    VARCHAR(255) NOT NULL,
    email       VARCHAR(255) NOT NULL,
    first_name  VARCHAR(255),
    last_name   VARCHAR(255),
    gender      SMALLINT,             -- 0=MALE, 1=FEMALE, 2=OTHER
    avatar      VARCHAR(255),
    status      SMALLINT,             -- 0=ACTIVE, 1=REMOVED, 2=BANED (ten enum hien tai)
    role        SMALLINT NOT NULL,    -- 0=STUDENT, 1=TEACHER, 2=ADMIN
    join_at     TIMESTAMP(6) WITHOUT TIME ZONE,
    CONSTRAINT users_pkey PRIMARY KEY (id),
    CONSTRAINT uk6efs5vmce86ymf5q7lmvn2uuf UNIQUE (user_id),
    CONSTRAINT ukr43af9ap4edm43mmtq01oddj6 UNIQUE (username),
    CONSTRAINT uk6dotkott2kjsp8vw4d0m25fb7 UNIQUE (email),
    CONSTRAINT users_gender_check CHECK (gender BETWEEN 0 AND 2),
    CONSTRAINT users_status_check CHECK (status BETWEEN 0 AND 2),
    CONSTRAINT users_role_check CHECK (role BETWEEN 0 AND 2)
);

CREATE TABLE public.invitation (
    id              VARCHAR(255) NOT NULL,
    email           VARCHAR(255),
    role            SMALLINT NOT NULL, -- 0=STUDENT, 1=TEACHER, 2=ADMIN
    status          SMALLINT,          -- 0=PENDING, 1=ACCEPTED, 2=REVOKED, 3=EXPIRED
    token_hash      VARCHAR(255),
    expires_at      TIMESTAMP(6) WITHOUT TIME ZONE,
    accepted_at     TIMESTAMP(6) WITHOUT TIME ZONE,
    revoked_at      TIMESTAMP(6) WITHOUT TIME ZONE,
    revoked_by      VARCHAR(255),
    created_by      VARCHAR(255),
    invited_user_id VARCHAR(255),       -- ID nguoi duoc moi tren Keycloak
    created_at      TIMESTAMP(6) WITHOUT TIME ZONE, -- @CreatedDate
    updated_at      TIMESTAMP(6) WITHOUT TIME ZONE, -- @LastModifiedDate
    CONSTRAINT invitation_pkey PRIMARY KEY (id),
    CONSTRAINT invitation_role_check CHECK (role BETWEEN 0 AND 2),
    CONSTRAINT invitation_status_check CHECK (status BETWEEN 0 AND 3)
);

CREATE TABLE public.subscription_email_deliveries (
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

CREATE TABLE public.admin_account_audit (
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

-- Indexes khai bao trong @Table(indexes=...) cua hai entity.
-- Index email/user_id trung voi cot unique van duoc giu de khop source.
CREATE INDEX idx_user_userid ON public.users (user_id);
CREATE INDEX idx_user_email ON public.users (email);
CREATE INDEX idx_user_status ON public.users (status);
CREATE INDEX idx_user_email_status ON public.users (email, status);
CREATE INDEX idx_email ON public.invitation (email);
CREATE INDEX idx_subscription_email_delivery_retry
    ON public.subscription_email_deliveries (status, next_attempt_at);
CREATE INDEX idx_admin_audit_target_time
    ON public.admin_account_audit (target_user_id, created_at);

COMMENT ON TABLE public.users IS 'Profile nguoi dung; tai khoan va mat khau do Keycloak quan ly.';
COMMENT ON COLUMN public.users.user_id IS 'Keycloak user ID; unique; khong phai users.id.';
COMMENT ON COLUMN public.users.role IS 'ERole ordinal: 0=STUDENT, 1=TEACHER, 2=ADMIN.';
COMMENT ON COLUMN public.users.status IS 'EUserStatus ordinal: 0=ACTIVE, 1=REMOVED, 2=BANED.';
COMMENT ON COLUMN public.users.gender IS 'EGender ordinal: 0=MALE, 1=FEMALE, 2=OTHER.';
COMMENT ON TABLE public.invitation IS 'Loi moi nguoi dung; token_hash luu hash cua token moi.';
COMMENT ON COLUMN public.invitation.role IS 'ERole ordinal: 0=STUDENT, 1=TEACHER, 2=ADMIN.';
COMMENT ON COLUMN public.invitation.status IS 'EInvitationStatus ordinal: 0=PENDING, 1=ACCEPTED, 2=REVOKED, 3=EXPIRED.';
COMMENT ON COLUMN public.invitation.invited_user_id IS 'Keycloak user ID cua nguoi duoc moi; khong co FK trong entity.';
COMMENT ON TABLE public.subscription_email_deliveries IS 'Idempotency va retry email het han PRO theo eventId payment outbox.';
COMMENT ON TABLE public.admin_account_audit IS 'Nhat ky append-only thao tac vo hieu hoa tai khoan admin.';

COMMIT;
