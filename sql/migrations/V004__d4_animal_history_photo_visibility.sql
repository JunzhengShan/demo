-- New submissions retain the rejected rows and their original reviewer.
ALTER TABLE ani_rescue_application
    ADD COLUMN previous_application_id BIGINT NULL,
    ADD UNIQUE KEY uk_d4_rescue_id_owner (id,applicant_id),
    ADD UNIQUE KEY uk_d4_rescue_previous (previous_application_id),
    ADD KEY ix_d4_rescue_previous_owner (previous_application_id,applicant_id),
    ADD CONSTRAINT fk_d4_rescue_previous_owner FOREIGN KEY (previous_application_id,applicant_id)
        REFERENCES ani_rescue_application (id,applicant_id),
    ADD CONSTRAINT ck_d4_rescue_no_self_review CHECK (reviewer_id IS NULL OR reviewer_id <> applicant_id);

ALTER TABLE ani_medical
    ADD COLUMN previous_medical_id BIGINT NULL,
    ADD UNIQUE KEY uk_d4_medical_id_scope (id,animal_id,submitted_by),
    ADD UNIQUE KEY uk_d4_medical_previous (previous_medical_id),
    ADD KEY ix_d4_medical_previous_scope (previous_medical_id,animal_id,submitted_by),
    ADD CONSTRAINT fk_d4_medical_previous_scope FOREIGN KEY (previous_medical_id,animal_id,submitted_by)
        REFERENCES ani_medical (id,animal_id,submitted_by),
    ADD CONSTRAINT ck_d4_medical_no_self_review CHECK (reviewer_id IS NULL OR reviewer_id <> submitted_by);

ALTER TABLE ani_photo
    ADD COLUMN is_public TINYINT NOT NULL DEFAULT 0,
    ADD COLUMN cover_animal_id BIGINT GENERATED ALWAYS AS (CASE WHEN is_cover=1 THEN animal_id ELSE NULL END) STORED,
    ADD UNIQUE KEY uk_d4_photo_cover (cover_animal_id),
    ADD CONSTRAINT ck_d4_photo_public CHECK (is_public IN (0,1) AND (is_public=0 OR animal_id IS NOT NULL));

