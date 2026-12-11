USE `animal_rescue_system`;

ALTER TABLE ani_animal ADD INDEX ix_reporting_rescue (rescue_time,species_id);
ALTER TABLE adp_relation ADD INDEX ix_reporting_adoption (animal_id,adopted_at);
ALTER TABLE inv_stock_log ADD INDEX ix_reporting_consumption (business_type,created_at,material_id);
ALTER TABLE donation ADD INDEX ix_reporting_donation (status,completed_at,kind);
