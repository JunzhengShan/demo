USE `animal_rescue_system`;

CREATE TABLE inv_stocktake (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    material_id BIGINT NOT NULL,
    snapshot_movement BIGINT NOT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'DRAFT',
    created_by BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    reviewed_by BIGINT,
    reviewed_at DATETIME(3),
    review_note VARCHAR(1000),
    UNIQUE KEY uk_stocktake_material (id,material_id),
    KEY ix_stocktake_status (status,created_at),
    CONSTRAINT fk_stocktake_material FOREIGN KEY (material_id) REFERENCES inv_material(id),
    CONSTRAINT fk_stocktake_creator FOREIGN KEY (created_by) REFERENCES sys_user(id),
    CONSTRAINT fk_stocktake_reviewer FOREIGN KEY (reviewed_by) REFERENCES sys_user(id),
    CONSTRAINT ck_stocktake_status CHECK (status IN ('DRAFT','SUBMITTED','APPROVED','REJECTED')),
    CONSTRAINT ck_stocktake_review CHECK (
        (status IN ('DRAFT','SUBMITTED') AND reviewed_by IS NULL AND reviewed_at IS NULL) OR
        (status IN ('APPROVED','REJECTED') AND reviewed_by IS NOT NULL AND reviewed_by <> created_by AND reviewed_at IS NOT NULL))
) ENGINE=InnoDB;

CREATE TABLE inv_stocktake_line (
    stocktake_id BIGINT NOT NULL,
    batch_id BIGINT NOT NULL,
    material_id BIGINT NOT NULL,
    book_quantity DECIMAL(12,3) NOT NULL,
    actual_quantity DECIMAL(12,3),
    expiry_date DATE,
    PRIMARY KEY (stocktake_id,batch_id),
    CONSTRAINT fk_stocktake_line_sheet FOREIGN KEY (stocktake_id,material_id) REFERENCES inv_stocktake(id,material_id),
    CONSTRAINT fk_stocktake_line_batch FOREIGN KEY (batch_id,material_id) REFERENCES inv_batch(id,material_id),
    CONSTRAINT ck_stocktake_line_quantity CHECK (book_quantity >= 0 AND (actual_quantity IS NULL OR actual_quantity >= 0))
) ENGINE=InnoDB;

ALTER TABLE inv_batch DROP CHECK ck_inv_batch_balance,
    ADD COLUMN counted_increase DECIMAL(20,3) NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_inv_batch_balance CHECK (initial_quantity > 0 AND counted_increase >= 0
        AND remaining_quantity >= 0 AND remaining_quantity <= initial_quantity + counted_increase);

ALTER TABLE inv_stock_log DROP CHECK ck_inv_stock_log_source,
    ADD COLUMN stocktake_id BIGINT,
    ADD KEY ix_stock_log_material_version (material_id,id),
    ADD CONSTRAINT fk_stock_log_stocktake FOREIGN KEY (stocktake_id,batch_id) REFERENCES inv_stocktake_line(stocktake_id,batch_id),
    ADD CONSTRAINT ck_inv_stock_log_source CHECK (
        (business_type='INBOUND' AND inbound_id IS NOT NULL AND outbound_id IS NULL AND stocktake_id IS NULL
         AND business_id=inbound_id AND change_quantity>0 AND before_quantity=0)
        OR (business_type='OUTBOUND' AND outbound_id IS NOT NULL AND inbound_id IS NULL AND stocktake_id IS NULL
         AND business_id=outbound_id AND change_quantity<0)
        OR (business_type='STOCKTAKE' AND stocktake_id IS NOT NULL AND inbound_id IS NULL AND outbound_id IS NULL
         AND business_id=stocktake_id AND change_quantity<>0));
