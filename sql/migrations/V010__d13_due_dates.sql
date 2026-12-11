USE `animal_rescue_system`;

ALTER TABLE ani_medical ADD INDEX ix_medical_vaccine_schedule
    (medical_type,status,animal_id,vaccine_type_id,medical_time,id);
ALTER TABLE adp_followup ADD INDEX ix_followup_due (status,planned_date,volunteer_id);
