CREATE TABLE donation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    donation_no VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    donor_id BIGINT NOT NULL,
    previous_id BIGINT NULL,
    kind TINYINT NOT NULL,
    status TINYINT NOT NULL DEFAULT 0,
    contact VARCHAR(100) NOT NULL,
    anonymous TINYINT NOT NULL,
    intent VARCHAR(255) NULL,
    remarks VARCHAR(500) NULL,
    declared_amount DECIMAL(12,2) NULL,
    material_name VARCHAR(100) NULL,
    category_id BIGINT NULL,
    declared_quantity DECIMAL(12,3) NULL,
    unit_id BIGINT NULL,
    specification VARCHAR(100) NULL,
    production_date DATE NULL,
    expiry_date DATE NULL,
    handoff VARCHAR(255) NULL,
    reviewer_id BIGINT NULL,
    review_note VARCHAR(500) NULL,
    reviewed_at DATETIME(3) NULL,
    actual_amount DECIMAL(12,2) NULL,
    actual_material_id BIGINT NULL,
    actual_quantity DECIMAL(12,3) NULL,
    actual_specification VARCHAR(100) NULL,
    actual_production_date DATE NULL,
    actual_expiry_date DATE NULL,
    storage_location VARCHAR(200) NULL,
    confirmation_note VARCHAR(500) NULL,
    handler_id BIGINT NULL,
    actual_at DATETIME(3) NULL,
    completed_at DATETIME(3) NULL,
    published TINYINT NOT NULL DEFAULT 0,
    public_name VARCHAR(50) NULL,
    public_purpose VARCHAR(255) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_don_no(donation_no),
    UNIQUE KEY uk_don_previous(previous_id),
    UNIQUE KEY uk_don_scope(id,donor_id,kind),
    KEY ix_don_owner(donor_id,created_at,id),
    KEY ix_don_queue(status,kind,created_at,id),
    KEY ix_don_public(published,status,completed_at,id),
    FOREIGN KEY(donor_id) REFERENCES sys_user(id),
    FOREIGN KEY(previous_id,donor_id,kind) REFERENCES donation(id,donor_id,kind),
    FOREIGN KEY(category_id) REFERENCES sys_dict_item(id),
    FOREIGN KEY(unit_id) REFERENCES sys_dict_item(id),
    FOREIGN KEY(reviewer_id) REFERENCES sys_user(id),
    FOREIGN KEY(handler_id) REFERENCES sys_user(id),
    FOREIGN KEY(actual_material_id) REFERENCES inv_material(id),
    CONSTRAINT ck_don_state CHECK (status BETWEEN 0 AND 5 AND kind IN (1,2) AND (status<>2 OR kind=2)),
    CONSTRAINT ck_don_input CHECK (
        (kind=1 AND declared_amount IS NOT NULL AND declared_amount>0 AND material_name IS NULL
            AND category_id IS NULL AND declared_quantity IS NULL AND unit_id IS NULL AND handoff IS NULL)
        OR (kind=2 AND declared_amount IS NULL AND material_name IS NOT NULL
            AND category_id IS NOT NULL AND declared_quantity IS NOT NULL AND declared_quantity>0
            AND unit_id IS NOT NULL AND specification IS NOT NULL AND handoff IS NOT NULL)),
    CONSTRAINT ck_don_review CHECK (
        (status IN (0,5) AND reviewer_id IS NULL AND reviewed_at IS NULL)
        OR (status IN (1,2,3,4) AND reviewer_id IS NOT NULL AND reviewer_id<>donor_id AND reviewed_at IS NOT NULL)),
    CONSTRAINT ck_don_actual CHECK (
        (status IN (0,1,4,5) AND actual_amount IS NULL AND actual_material_id IS NULL AND actual_quantity IS NULL
            AND handler_id IS NULL AND actual_at IS NULL)
        OR (kind=1 AND status=3 AND actual_amount IS NOT NULL AND actual_amount>0
            AND actual_material_id IS NULL AND actual_quantity IS NULL AND handler_id IS NOT NULL AND actual_at IS NOT NULL)
        OR (kind=2 AND status IN (2,3) AND actual_amount IS NULL AND actual_material_id IS NOT NULL
            AND actual_quantity IS NOT NULL AND actual_quantity>0 AND actual_specification IS NOT NULL
            AND storage_location IS NOT NULL AND handler_id IS NOT NULL AND actual_at IS NOT NULL)),
    CONSTRAINT ck_don_completed CHECK ((status=3 AND completed_at IS NOT NULL) OR (status<>3 AND completed_at IS NULL)),
    CONSTRAINT ck_don_public CHECK (anonymous IN (0,1) AND published IN (0,1)
        AND (published=0 OR (status=3 AND public_name IS NOT NULL AND public_purpose IS NOT NULL))),
    CONSTRAINT ck_don_dates CHECK ((production_date IS NULL OR expiry_date IS NULL OR production_date<=expiry_date)
        AND (actual_production_date IS NULL OR actual_expiry_date IS NULL OR actual_production_date<=actual_expiry_date))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE don_history (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    donation_id BIGINT NOT NULL,
    actor_id BIGINT NOT NULL,
    event_code VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    old_status TINYINT NULL,
    new_status TINYINT NOT NULL,
    note VARCHAR(500) NULL,
    inbound_id BIGINT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_don_history(donation_id,id),
    FOREIGN KEY(donation_id) REFERENCES donation(id),
    FOREIGN KEY(actor_id) REFERENCES sys_user(id),
    FOREIGN KEY(inbound_id) REFERENCES inv_inbound(id),
    CONSTRAINT ck_don_history_state CHECK ((old_status IS NULL OR old_status BETWEEN 0 AND 5) AND new_status BETWEEN 0 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE don_attachment (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    donation_id BIGINT NOT NULL,
    file_path VARCHAR(200) NOT NULL,
    file_name VARCHAR(120) NOT NULL,
    file_size BIGINT NOT NULL,
    UNIQUE KEY uk_don_file(file_path),
    KEY ix_don_attachment(donation_id,id),
    FOREIGN KEY(donation_id) REFERENCES donation(id),
    CONSTRAINT ck_don_file_size CHECK (file_size BETWEEN 1 AND 5242880)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE inv_inbound
    ADD COLUMN donation_id BIGINT NULL,
    ADD COLUMN active_donation_id BIGINT GENERATED ALWAYS AS (CASE WHEN status IN (0,1) THEN donation_id ELSE NULL END) STORED,
    ADD UNIQUE KEY uk_inbound_active_donation(active_donation_id),
    ADD KEY ix_inbound_donation(donation_id,id),
    ADD CONSTRAINT fk_inbound_donation FOREIGN KEY(donation_id) REFERENCES donation(id),
    ADD CONSTRAINT ck_inbound_donation_source CHECK (donation_id IS NULL OR source_type=2);

INSERT INTO sys_permission(permission_code,permission_name,module_code) VALUES
 ('donation:submit','提交本人捐赠','DONATION'),
 ('donation:own:read','查看本人捐赠','DONATION'),
 ('donation:admin:read','查询捐赠台账和受控凭证','DONATION'),
 ('donation:review','审核捐赠','DONATION'),
 ('donation:confirm','确认到账收货','DONATION'),
 ('donation:publish','管理捐赠公示','DONATION'),
 ('donation:stats','查看捐赠统计','DONATION'),
 ('donation:inbound:create','创建捐赠关联入库单','DONATION');

INSERT INTO sys_role_permission(role_id,permission_id)
SELECT r.id,p.id FROM sys_role r CROSS JOIN sys_permission p
WHERE p.module_code='DONATION' AND (
  (r.role_code='DONOR' AND p.permission_code IN ('donation:submit','donation:own:read'))
  OR (r.role_code='VOLUNTEER' AND p.permission_code='donation:inbound:create')
  OR (r.role_code='ADMIN' AND p.permission_code NOT IN ('donation:submit','donation:own:read')));
