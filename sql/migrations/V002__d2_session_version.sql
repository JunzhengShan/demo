-- D2. Apply only to the authorized application schema on port 3307.
ALTER TABLE sys_user
    ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0 COMMENT '会话失效版本';

