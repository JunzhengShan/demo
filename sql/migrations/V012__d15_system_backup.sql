USE `animal_rescue_system`;

CREATE TABLE sys_backup (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL PRIMARY KEY,
    audit_id BIGINT NOT NULL AUTO_INCREMENT UNIQUE,
    operator_id BIGINT NOT NULL,
    started_at DATETIME(3) NOT NULL,
    finished_at DATETIME(3),
    status VARCHAR(10) NOT NULL,
    file_size BIGINT,
    sha256 CHAR(64) CHARACTER SET ascii COLLATE ascii_bin,
    KEY ix_backup_started (started_at),
    CONSTRAINT fk_backup_operator FOREIGN KEY (operator_id) REFERENCES sys_user(id),
    CONSTRAINT ck_backup_status CHECK (
        (status='RUNNING' AND finished_at IS NULL AND file_size IS NULL AND sha256 IS NULL)
        OR (status='FAILED' AND finished_at IS NOT NULL AND file_size IS NULL AND sha256 IS NULL)
        OR (status='SUCCESS' AND finished_at IS NOT NULL AND file_size > 0 AND sha256 IS NOT NULL)
    )
) ENGINE=InnoDB;

INSERT INTO sys_permission(permission_code,permission_name,module_code,description)
    VALUES ('system:backup:manage','管理数据库备份','SYSTEM','手动备份数据库及受控配置，查询并获取备份');
INSERT INTO sys_role_permission(role_id,permission_id)
    SELECT r.id,p.id FROM sys_role r CROSS JOIN sys_permission p
    WHERE r.role_code='ADMIN' AND p.permission_code='system:backup:manage';
