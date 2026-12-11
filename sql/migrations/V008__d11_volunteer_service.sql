USE `animal_rescue_system`;

CREATE TABLE vol_service_task (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(100) NOT NULL,
    role_name VARCHAR(80) NOT NULL,
    starts_at DATETIME(3) NOT NULL,
    ends_at DATETIME(3) NOT NULL,
    capacity INT NOT NULL,
    content VARCHAR(4000) NOT NULL,
    location VARCHAR(255) NOT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'DRAFT',
    created_by BIGINT NOT NULL,
    KEY ix_service_task_schedule (status, starts_at),
    CONSTRAINT fk_service_task_creator FOREIGN KEY (created_by) REFERENCES sys_user(id),
    CONSTRAINT ck_service_task_time CHECK (ends_at > starts_at),
    CONSTRAINT ck_service_task_capacity CHECK (capacity BETWEEN 1 AND 500),
    CONSTRAINT ck_service_task_status CHECK (status IN ('DRAFT','PUBLISHED','CANCELLED'))
) ENGINE=InnoDB;

CREATE TABLE vol_service_booking (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    task_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'BOOKED',
    checked_in_at DATETIME(3),
    checked_out_at DATETIME(3),
    minutes INT,
    evaluation VARCHAR(1000),
    evaluated_by BIGINT,
    evaluated_at DATETIME(3),
    booked_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_service_booking (task_id,user_id),
    KEY ix_service_booking_user (user_id,status,task_id),
    CONSTRAINT fk_service_booking_task FOREIGN KEY (task_id) REFERENCES vol_service_task(id),
    CONSTRAINT fk_service_booking_volunteer FOREIGN KEY (user_id) REFERENCES vol_profile(user_id),
    CONSTRAINT fk_service_booking_evaluator FOREIGN KEY (evaluated_by) REFERENCES sys_user(id),
    CONSTRAINT ck_service_booking_status CHECK (status IN ('BOOKED','CANCELLED')),
    CONSTRAINT ck_service_booking_time CHECK (checked_out_at IS NULL OR (checked_in_at IS NOT NULL AND checked_out_at >= checked_in_at)),
    CONSTRAINT ck_service_booking_minutes CHECK (minutes BETWEEN 0 AND 1440)
) ENGINE=InnoDB;

CREATE TABLE vol_service_correction (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    booking_id BIGINT NOT NULL,
    old_minutes INT,
    new_minutes INT NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    operator_id BIGINT NOT NULL,
    corrected_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT fk_service_correction_booking FOREIGN KEY (booking_id) REFERENCES vol_service_booking(id),
    CONSTRAINT fk_service_correction_actor FOREIGN KEY (operator_id) REFERENCES sys_user(id),
    CONSTRAINT ck_service_correction_minutes CHECK (new_minutes BETWEEN 0 AND 1440)
) ENGINE=InnoDB;

CREATE TABLE vol_service_certificate (
    id CHAR(36) NOT NULL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    public_name VARCHAR(50) NOT NULL,
    from_date DATE NOT NULL,
    through_date DATE NOT NULL,
    minutes BIGINT NOT NULL,
    issued_at DATETIME(3) NOT NULL,
    CONSTRAINT fk_service_certificate_volunteer FOREIGN KEY (user_id) REFERENCES vol_profile(user_id),
    CONSTRAINT ck_service_certificate_period CHECK (through_date >= from_date),
    CONSTRAINT ck_service_certificate_minutes CHECK (minutes > 0)
) ENGINE=InnoDB;
