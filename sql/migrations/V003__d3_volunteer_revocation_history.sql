-- Preserve revocation reasons across restoration without placing them in general audit logs.
CREATE TABLE vol_qualification_revocation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    application_id BIGINT NOT NULL,
    revoked_by BIGINT NULL,
    revocation_reason VARCHAR(500) NOT NULL,
    revoked_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_vqr_application (application_id),
    KEY ix_vqr_user_time (user_id, revoked_at, id),
    KEY ix_vqr_application_user (application_id, user_id),
    KEY ix_vqr_actor (revoked_by),
    CONSTRAINT fk_vqr_profile_user FOREIGN KEY (user_id) REFERENCES vol_profile (user_id),
    CONSTRAINT fk_vqr_application_user FOREIGN KEY (application_id, user_id)
        REFERENCES vol_application (id, user_id),
    CONSTRAINT fk_vqr_actor FOREIGN KEY (revoked_by) REFERENCES sys_user (id),
    CONSTRAINT ck_vqr_reason CHECK (CHAR_LENGTH(TRIM(revocation_reason)) > 0)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Existing cancelled profiles hold the last known cancellation, without a reliable actor column.
INSERT INTO vol_qualification_revocation(user_id,application_id,revocation_reason,revoked_at)
SELECT p.user_id,p.application_id,p.revoke_reason,p.revoked_at
FROM vol_profile p WHERE p.status=0
  AND NOT EXISTS (SELECT 1 FROM vol_qualification_revocation h WHERE h.application_id=p.application_id);

