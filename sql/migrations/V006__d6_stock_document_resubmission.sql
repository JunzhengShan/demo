-- Preserve a rejected document and link a fresh application with the same material and applicant.
ALTER TABLE inv_inbound
    ADD COLUMN previous_inbound_id BIGINT NULL,
    ADD UNIQUE KEY uk_d6_inbound_owner_scope (id,material_id,applicant_id),
    ADD UNIQUE KEY uk_d6_inbound_previous (previous_inbound_id),
    ADD KEY ix_d6_inbound_previous_scope (previous_inbound_id,material_id,applicant_id),
    ADD CONSTRAINT fk_d6_inbound_previous_scope
        FOREIGN KEY (previous_inbound_id,material_id,applicant_id) REFERENCES inv_inbound (id,material_id,applicant_id);

ALTER TABLE inv_outbound
    ADD COLUMN previous_outbound_id BIGINT NULL,
    ADD UNIQUE KEY uk_d6_outbound_owner_scope (id,material_id,applicant_id),
    ADD UNIQUE KEY uk_d6_outbound_previous (previous_outbound_id),
    ADD KEY ix_d6_outbound_previous_scope (previous_outbound_id,material_id,applicant_id),
    ADD CONSTRAINT fk_d6_outbound_previous_scope
        FOREIGN KEY (previous_outbound_id,material_id,applicant_id) REFERENCES inv_outbound (id,material_id,applicant_id);

