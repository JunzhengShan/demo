-- D1-A 只读验证。通过授权连接，并在 01 与 02 成功后由执行者运行。
-- 各 missing / invalid / mismatch 结果集期望零行。元数据摘要需核对预期值。
-- 正例、拒绝样例、并发和回滚必须另做实际测试。空结果不能证明这些测试通过。
SET NAMES utf8mb4;
USE `animal_rescue_system`;

SELECT VERSION() AS server_version, CURRENT_USER() AS authenticated_account,
       DATABASE() AS checked_schema, @@SESSION.transaction_isolation AS isolation_level,
       @@SESSION.sql_mode AS sql_mode;

SELECT s.SCHEMA_NAME, s.DEFAULT_CHARACTER_SET_NAME, s.DEFAULT_COLLATION_NAME
FROM INFORMATION_SCHEMA.SCHEMATA AS s
WHERE s.SCHEMA_NAME = DATABASE();

SELECT COUNT(*) AS actual_table_count, 32 AS expected_table_count,
       SUM(t.ENGINE = 'InnoDB') AS actual_innodb_count
FROM INFORMATION_SCHEMA.TABLES AS t
WHERE t.TABLE_SCHEMA = DATABASE() AND t.TABLE_TYPE = 'BASE TABLE';

WITH expected_tables AS (
    SELECT 'sys_user' AS table_name
    UNION ALL SELECT 'sys_user_identity'
    UNION ALL SELECT 'sys_role'
    UNION ALL SELECT 'sys_permission'
    UNION ALL SELECT 'sys_user_role'
    UNION ALL SELECT 'sys_role_permission'
    UNION ALL SELECT 'sys_dict_type'
    UNION ALL SELECT 'sys_dict_item'
    UNION ALL SELECT 'sys_notice'
    UNION ALL SELECT 'sys_operation_log'
    UNION ALL SELECT 'vol_application'
    UNION ALL SELECT 'vol_profile'
    UNION ALL SELECT 'ani_rescue_application'
    UNION ALL SELECT 'ani_animal'
    UNION ALL SELECT 'ani_photo'
    UNION ALL SELECT 'ani_medical'
    UNION ALL SELECT 'ani_medical_attachment'
    UNION ALL SELECT 'ani_daily_care'
    UNION ALL SELECT 'ani_status_log'
    UNION ALL SELECT 'adp_application'
    UNION ALL SELECT 'adp_home_visit'
    UNION ALL SELECT 'adp_review'
    UNION ALL SELECT 'adp_relation'
    UNION ALL SELECT 'adp_followup'
    UNION ALL SELECT 'adp_attachment'
    UNION ALL SELECT 'adp_blacklist'
    UNION ALL SELECT 'inv_material'
    UNION ALL SELECT 'inv_inbound'
    UNION ALL SELECT 'inv_batch'
    UNION ALL SELECT 'inv_outbound'
    UNION ALL SELECT 'inv_batch_allocation'
    UNION ALL SELECT 'inv_stock_log'
),
actual_tables AS (
    SELECT TABLE_NAME, ENGINE, TABLE_COLLATION
    FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE = 'BASE TABLE'
)
SELECT 'missing_table' AS violation, e.table_name
FROM expected_tables AS e
LEFT JOIN actual_tables AS a ON a.TABLE_NAME = e.table_name
WHERE a.TABLE_NAME IS NULL
UNION ALL
SELECT 'unexpected_table', a.TABLE_NAME
FROM actual_tables AS a
LEFT JOIN expected_tables AS e ON e.table_name = a.TABLE_NAME
WHERE e.table_name IS NULL
UNION ALL
SELECT 'wrong_engine_or_collation', a.TABLE_NAME
FROM actual_tables AS a
WHERE a.ENGINE <> 'InnoDB' OR a.TABLE_COLLATION <> 'utf8mb4_0900_ai_ci';

SELECT 'constraint_counts' AS report,
       SUM(CONSTRAINT_TYPE = 'PRIMARY KEY') AS primary_keys, 32 AS expected_primary_keys,
       SUM(CONSTRAINT_TYPE = 'UNIQUE') AS unique_keys, 39 AS expected_unique_keys,
       SUM(CONSTRAINT_TYPE = 'FOREIGN KEY') AS foreign_keys, 81 AS expected_foreign_keys,
       SUM(CONSTRAINT_TYPE = 'CHECK' AND ENFORCED = 'YES') AS enforced_checks,
       83 AS expected_enforced_checks
FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS
WHERE CONSTRAINT_SCHEMA = DATABASE();

SELECT 'unsafe_fk_action' AS violation, TABLE_NAME, CONSTRAINT_NAME, UPDATE_RULE, DELETE_RULE
FROM INFORMATION_SCHEMA.REFERENTIAL_CONSTRAINTS
WHERE CONSTRAINT_SCHEMA = DATABASE()
  AND (UPDATE_RULE NOT IN ('RESTRICT', 'NO ACTION') OR DELETE_RULE NOT IN ('RESTRICT', 'NO ACTION'));

WITH expected_keys AS (
    SELECT 'sys_user' AS table_name, 'uk_sys_user_username' AS index_name, 'username' AS key_columns
    UNION ALL SELECT 'sys_user_identity', 'uk_sys_user_identity_user_id', 'user_id'
    UNION ALL SELECT 'sys_role', 'uk_sys_role_role_code', 'role_code'
    UNION ALL SELECT 'sys_permission', 'uk_sys_permission_permission_code', 'permission_code'
    UNION ALL SELECT 'sys_user_role', 'uk_sys_user_role_user_role', 'user_id,role_id'
    UNION ALL SELECT 'sys_role_permission', 'uk_sys_role_permission_role_permission', 'role_id,permission_id'
    UNION ALL SELECT 'sys_dict_type', 'uk_sys_dict_type_dict_code', 'dict_code'
    UNION ALL SELECT 'sys_dict_item', 'uk_sys_dict_item_type_code', 'dict_type_id,item_code'
    UNION ALL SELECT 'vol_application', 'uk_vol_application_application_no', 'application_no'
    UNION ALL SELECT 'vol_application', 'uk_vol_application_pending_user_id', 'pending_user_id'
    UNION ALL SELECT 'vol_profile', 'uk_vol_profile_volunteer_no', 'volunteer_no'
    UNION ALL SELECT 'vol_profile', 'uk_vol_profile_user_id', 'user_id'
    UNION ALL SELECT 'ani_rescue_application', 'uk_ani_rescue_application_application_no', 'application_no'
    UNION ALL SELECT 'ani_animal', 'uk_ani_animal_animal_no', 'animal_no'
    UNION ALL SELECT 'ani_animal', 'uk_ani_animal_rescue_application_id', 'rescue_application_id'
    UNION ALL SELECT 'ani_medical', 'uk_ani_medical_medical_no', 'medical_no'
    UNION ALL SELECT 'adp_application', 'uk_adp_application_application_no', 'application_no'
    UNION ALL SELECT 'adp_application', 'uk_adp_application_active_animal_id', 'active_animal_id'
    UNION ALL SELECT 'adp_relation', 'uk_adp_relation_relation_no', 'relation_no'
    UNION ALL SELECT 'adp_relation', 'uk_adp_relation_application_id', 'application_id'
    UNION ALL SELECT 'adp_relation', 'uk_adp_relation_agreement_no', 'agreement_no'
    UNION ALL SELECT 'adp_relation', 'uk_adp_relation_active_animal_id', 'active_animal_id'
    UNION ALL SELECT 'adp_blacklist', 'uk_adp_blacklist_active_user_id', 'active_user_id'
    UNION ALL SELECT 'inv_material', 'uk_inv_material_material_no', 'material_no'
    UNION ALL SELECT 'inv_batch', 'uk_inv_batch_batch_no', 'batch_no'
    UNION ALL SELECT 'inv_batch', 'uk_inv_batch_inbound_id', 'inbound_id'
    UNION ALL SELECT 'inv_inbound', 'uk_inv_inbound_inbound_no', 'inbound_no'
    UNION ALL SELECT 'inv_outbound', 'uk_inv_outbound_outbound_no', 'outbound_no'
    UNION ALL SELECT 'inv_batch_allocation', 'uk_inv_batch_allocation_outbound_batch', 'outbound_id,batch_id'
    UNION ALL SELECT 'inv_stock_log', 'uk_inv_stock_log_movement_source', 'business_type,business_id,batch_id'
),
actual_keys AS (
    SELECT TABLE_NAME, INDEX_NAME,
           GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX SEPARATOR ',') AS key_columns
    FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND NON_UNIQUE = 0
    GROUP BY TABLE_NAME, INDEX_NAME
)
SELECT 'missing_or_different_unique_key' AS violation, e.*
FROM expected_keys AS e
LEFT JOIN actual_keys AS a
  ON a.TABLE_NAME = e.table_name AND a.INDEX_NAME = e.index_name AND a.key_columns = e.key_columns
WHERE a.INDEX_NAME IS NULL;

WITH expected_guards AS (
    SELECT 'vol_application' AS table_name, 'pending_user_id' AS column_name
    UNION ALL SELECT 'adp_application', 'active_animal_id'
    UNION ALL SELECT 'adp_relation', 'active_animal_id'
    UNION ALL SELECT 'adp_blacklist', 'active_user_id'
)
SELECT 'invalid_generated_guard' AS violation, e.*
FROM expected_guards AS e
LEFT JOIN INFORMATION_SCHEMA.COLUMNS AS c
  ON c.TABLE_SCHEMA = DATABASE() AND c.TABLE_NAME = e.table_name AND c.COLUMN_NAME = e.column_name
WHERE c.COLUMN_NAME IS NULL OR c.EXTRA NOT LIKE '%STORED GENERATED%'
   OR c.IS_NULLABLE <> 'YES' OR c.GENERATION_EXPRESSION IS NULL OR c.GENERATION_EXPRESSION = '';

SELECT TABLE_NAME, COLUMN_NAME, GENERATION_EXPRESSION
FROM INFORMATION_SCHEMA.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND (TABLE_NAME, COLUMN_NAME) IN (('vol_application', 'pending_user_id'),
      ('adp_application', 'active_animal_id'), ('adp_relation', 'active_animal_id'),
      ('adp_blacklist', 'active_user_id'))
ORDER BY TABLE_NAME;

WITH expected_roles AS (
    SELECT 'ADOPTER' AS role_code UNION ALL SELECT 'DONOR'
    UNION ALL SELECT 'VOLUNTEER' UNION ALL SELECT 'ADMIN'
)
SELECT 'missing_seed_role' AS violation, e.role_code
FROM expected_roles AS e
LEFT JOIN sys_role AS r ON r.role_code = e.role_code
WHERE r.id IS NULL
UNION ALL
SELECT 'unexpected_guest_role', r.role_code
FROM sys_role AS r WHERE r.role_code = 'GUEST';

WITH expected_dictionary_types AS (
    SELECT 'ANIMAL_SPECIES' AS dict_code
    UNION ALL SELECT 'ANIMAL_BREED'
    UNION ALL SELECT 'ANIMAL_GENDER'
    UNION ALL SELECT 'ANIMAL_STATUS'
    UNION ALL SELECT 'MEDICAL_TYPE'
    UNION ALL SELECT 'VACCINE_TYPE'
    UNION ALL SELECT 'MATERIAL_CATEGORY'
    UNION ALL SELECT 'MATERIAL_UNIT'
    UNION ALL SELECT 'INBOUND_SOURCE'
    UNION ALL SELECT 'VOLUNTEER_POST'
)
SELECT 'missing_or_empty_seed_dictionary' AS violation, e.dict_code
FROM expected_dictionary_types AS e
LEFT JOIN sys_dict_type AS d ON d.dict_code = e.dict_code
WHERE d.id IS NULL OR NOT EXISTS (SELECT 1 FROM sys_dict_item AS i WHERE i.dict_type_id = d.id);

WITH expected_role_permissions AS (
    SELECT 'ADOPTER' AS role_code, 'account:self' AS permission_code
    UNION ALL SELECT 'ADOPTER', 'account:identity:bind'
    UNION ALL SELECT 'ADOPTER', 'volunteer:apply'
    UNION ALL SELECT 'ADOPTER', 'adoption:apply'
    UNION ALL SELECT 'ADOPTER', 'adoption:own:read'
    UNION ALL SELECT 'ADOPTER', 'adoption:withdraw'
    UNION ALL SELECT 'DONOR', 'account:self'
    UNION ALL SELECT 'VOLUNTEER', 'volunteer:task:own'
    UNION ALL SELECT 'VOLUNTEER', 'volunteer:record:own'
    UNION ALL SELECT 'VOLUNTEER', 'animal:internal:read'
    UNION ALL SELECT 'VOLUNTEER', 'animal:rescue:submit'
    UNION ALL SELECT 'VOLUNTEER', 'animal:care:create'
    UNION ALL SELECT 'VOLUNTEER', 'animal:medical:submit'
    UNION ALL SELECT 'VOLUNTEER', 'adoption:home-visit:execute'
    UNION ALL SELECT 'VOLUNTEER', 'adoption:followup:execute'
    UNION ALL SELECT 'VOLUNTEER', 'inventory:read'
    UNION ALL SELECT 'VOLUNTEER', 'inventory:own:read'
    UNION ALL SELECT 'VOLUNTEER', 'inventory:inbound:apply'
    UNION ALL SELECT 'VOLUNTEER', 'inventory:outbound:apply'
    UNION ALL SELECT 'ADMIN', 'account:self'
    UNION ALL SELECT 'ADMIN', 'account:identity:bind'
    UNION ALL SELECT 'ADMIN', 'system:user:manage'
    UNION ALL SELECT 'ADMIN', 'system:role:manage'
    UNION ALL SELECT 'ADMIN', 'system:dict:manage'
    UNION ALL SELECT 'ADMIN', 'system:notice:manage'
    UNION ALL SELECT 'ADMIN', 'system:log:read'
    UNION ALL SELECT 'ADMIN', 'volunteer:review'
    UNION ALL SELECT 'ADMIN', 'volunteer:profile:manage'
    UNION ALL SELECT 'ADMIN', 'animal:internal:read'
    UNION ALL SELECT 'ADMIN', 'animal:rescue:submit'
    UNION ALL SELECT 'ADMIN', 'animal:rescue:review'
    UNION ALL SELECT 'ADMIN', 'animal:care:create'
    UNION ALL SELECT 'ADMIN', 'animal:medical:submit'
    UNION ALL SELECT 'ADMIN', 'animal:medical:review'
    UNION ALL SELECT 'ADMIN', 'animal:archive:manage'
    UNION ALL SELECT 'ADMIN', 'adoption:review'
    UNION ALL SELECT 'ADMIN', 'adoption:home-visit:assign'
    UNION ALL SELECT 'ADMIN', 'adoption:home-visit:execute'
    UNION ALL SELECT 'ADMIN', 'adoption:followup:manage'
    UNION ALL SELECT 'ADMIN', 'adoption:followup:execute'
    UNION ALL SELECT 'ADMIN', 'adoption:blacklist:manage'
    UNION ALL SELECT 'ADMIN', 'adoption:relation:manage'
    UNION ALL SELECT 'ADMIN', 'adoption:case:read'
    UNION ALL SELECT 'ADMIN', 'inventory:read'
    UNION ALL SELECT 'ADMIN', 'inventory:own:read'
    UNION ALL SELECT 'ADMIN', 'inventory:material:manage'
    UNION ALL SELECT 'ADMIN', 'inventory:inbound:apply'
    UNION ALL SELECT 'ADMIN', 'inventory:outbound:apply'
    UNION ALL SELECT 'ADMIN', 'inventory:inbound:review'
    UNION ALL SELECT 'ADMIN', 'inventory:outbound:review'
    UNION ALL SELECT 'ADMIN', 'inventory:ledger:read'
)
SELECT 'missing_seed_grant' AS violation, e.role_code, e.permission_code
FROM expected_role_permissions AS e
LEFT JOIN sys_role AS r ON r.role_code = e.role_code
LEFT JOIN sys_permission AS p ON p.permission_code = e.permission_code
LEFT JOIN sys_role_permission AS rp ON rp.role_id = r.id AND rp.permission_id = p.id
WHERE rp.id IS NULL;

SELECT 'non_admin_approval_grant' AS violation, r.role_code, p.permission_code
FROM sys_role_permission AS rp
JOIN sys_role AS r ON r.id = rp.role_id
JOIN sys_permission AS p ON p.id = rp.permission_id
WHERE r.role_code IN ('ADOPTER', 'DONOR', 'VOLUNTEER')
  AND (p.permission_code LIKE '%:review' OR p.permission_code IN
      ('system:user:manage', 'system:role:manage', 'adoption:case:read'));

SELECT 'active_volunteer_role_mismatch' AS violation, u.id AS entity_id
FROM sys_user AS u
WHERE EXISTS (
        SELECT 1 FROM vol_profile AS v WHERE v.user_id = u.id AND v.status = 1
    ) <> EXISTS (
        SELECT 1 FROM sys_user_role AS ur
        JOIN sys_role AS r ON r.id = ur.role_id
        WHERE ur.user_id = u.id AND r.role_code = 'VOLUNTEER'
    )
UNION ALL
SELECT 'profile_refers_to_unapproved_application', v.id
FROM vol_profile AS v
JOIN vol_application AS a ON a.id = v.application_id
WHERE a.status <> 1
UNION ALL
SELECT 'pending_volunteer_missing_identity', a.id
FROM vol_application AS a
WHERE a.status = 0 AND NOT EXISTS (
    SELECT 1 FROM sys_user_identity AS i WHERE i.user_id = a.user_id
);

SELECT 'active_adoption_unavailable_or_blacklisted' AS violation, a.id AS entity_id
FROM adp_application AS a
JOIN ani_animal AS n ON n.id = a.animal_id
WHERE a.status IN (0, 1, 2, 3) AND (
       n.status <> 1 OR NOT EXISTS (SELECT 1 FROM sys_user_identity AS i WHERE i.user_id = a.applicant_id)
    OR EXISTS (SELECT 1 FROM adp_blacklist AS b WHERE b.user_id = a.applicant_id AND b.status = 1)
)
UNION ALL
SELECT 'resubmission_previous_invalid', a.id
FROM adp_application AS a
JOIN adp_application AS p ON p.id = a.previous_application_id
WHERE p.id = a.id OR p.status <> 5 OR p.applicant_id <> a.applicant_id OR p.animal_id <> a.animal_id
   OR p.finished_at > a.created_at
UNION ALL
SELECT 'successful_application_without_relation', a.id
FROM adp_application AS a
LEFT JOIN adp_relation AS r ON r.application_id = a.id
WHERE a.status = 4 AND r.id IS NULL
UNION ALL
SELECT 'relation_application_not_successful', r.id
FROM adp_relation AS r
JOIN adp_application AS a ON a.id = r.application_id
WHERE a.status <> 4
UNION ALL
SELECT 'animal_active_relation_mismatch', n.id
FROM ani_animal AS n
WHERE (n.status = 2) <> EXISTS (
    SELECT 1 FROM adp_relation AS r WHERE r.animal_id = n.id AND r.status = 1
);

SELECT 'self_visit_or_closed_application_task' AS violation, h.id AS entity_id
FROM adp_home_visit AS h
JOIN adp_application AS a ON a.id = h.application_id
WHERE h.volunteer_id = a.applicant_id OR h.executed_by = a.applicant_id
   OR (h.status IN (0, 1, 2) AND a.status NOT IN (0, 1, 2, 3))
UNION ALL
SELECT 'self_followup_or_closed_relation_task', f.id
FROM adp_followup AS f
JOIN adp_relation AS r ON r.id = f.relation_id
WHERE f.volunteer_id = r.adopter_id OR f.executed_by = r.adopter_id
   OR (f.status IN (0, 1, 2) AND r.status <> 1)
UNION ALL
SELECT 'rejected_home_review_without_closed_application', r.id
FROM adp_review AS r
JOIN adp_application AS a ON a.id = r.application_id
WHERE r.review_stage = 2 AND r.review_result = 0 AND a.status <> 5
UNION ALL
SELECT 'passing_home_review_without_passed_task', r.id
FROM adp_review AS r
LEFT JOIN adp_home_visit AS h ON h.id = r.home_visit_id
WHERE r.review_stage = 2 AND r.review_result = 1 AND (h.id IS NULL OR h.status <> 3)
UNION ALL
SELECT 'adoption_attachment_owner_count', f.id
FROM adp_attachment AS f
WHERE ((f.application_id IS NOT NULL) + (f.home_visit_id IS NOT NULL)
       + (f.relation_id IS NOT NULL) + (f.followup_id IS NOT NULL)) <> 1
UNION ALL
SELECT 'animal_photo_missing_or_wrong_source', p.id
FROM ani_photo AS p
LEFT JOIN ani_animal AS n ON n.id = p.animal_id
WHERE (p.animal_id IS NULL AND p.rescue_application_id IS NULL)
   OR (p.animal_id IS NOT NULL AND p.rescue_application_id IS NOT NULL
       AND n.rescue_application_id <> p.rescue_application_id);

SELECT 'inbound_batch_mismatch' AS violation, i.id AS entity_id
FROM inv_inbound AS i
LEFT JOIN inv_batch AS b ON b.inbound_id = i.id
WHERE (i.status = 1 AND (b.id IS NULL OR b.initial_quantity <> i.quantity OR b.material_id <> i.material_id))
   OR (i.status <> 1 AND b.id IS NOT NULL)
UNION ALL
SELECT 'outbound_allocation_total', o.id
FROM inv_outbound AS o
LEFT JOIN (
    SELECT outbound_id, SUM(quantity) AS allocated
    FROM inv_batch_allocation GROUP BY outbound_id
) AS a ON a.outbound_id = o.id
WHERE (o.status = 1 AND COALESCE(a.allocated, 0) <> o.quantity)
   OR (o.status <> 1 AND a.outbound_id IS NOT NULL)
UNION ALL
SELECT 'outbound_batch_inconsistent', a.id
FROM inv_batch_allocation AS a
JOIN inv_outbound AS o ON o.id = a.outbound_id
JOIN inv_batch AS b ON b.id = a.batch_id
WHERE a.material_id <> b.material_id OR a.material_id <> o.material_id
   OR (o.outbound_type = 2 AND
       (o.target_batch_id <> b.id OR b.expiry_date IS NULL OR b.expiry_date >= DATE(o.reviewed_at)))
   OR (o.outbound_type = 1 AND b.expiry_date < DATE(o.reviewed_at));
-- D1-B 乙方暂定：按审核时间记录的业务日期，次日起过期。到期当天可领用且不能作过期处置。

SELECT 'batch_missing_or_wrong_inbound_movement' AS violation, b.id AS entity_id
FROM inv_batch AS b
LEFT JOIN inv_stock_log AS l ON l.batch_id = b.id AND l.inbound_id = b.inbound_id
WHERE l.id IS NULL OR l.change_quantity <> b.initial_quantity
UNION ALL
SELECT 'allocation_missing_or_wrong_outbound_movement', a.id
FROM inv_batch_allocation AS a
LEFT JOIN inv_stock_log AS l ON l.outbound_id = a.outbound_id AND l.batch_id = a.batch_id
WHERE l.id IS NULL OR l.change_quantity <> -a.quantity
UNION ALL
SELECT 'batch_balance_inconsistent', b.id
FROM inv_batch AS b
LEFT JOIN (
    SELECT batch_id, SUM(change_quantity) AS movement_net
    FROM inv_stock_log GROUP BY batch_id
) AS l ON l.batch_id = b.id
WHERE l.movement_net IS NULL OR b.remaining_quantity <> l.movement_net
   OR b.remaining_quantity < 0 OR b.remaining_quantity > b.initial_quantity;

WITH movement_chain AS (
    SELECT l.id, l.batch_id, l.before_quantity,
           LAG(l.after_quantity) OVER (PARTITION BY l.batch_id ORDER BY l.created_at, l.id) AS previous_balance
    FROM inv_stock_log AS l
)
SELECT 'stock_movement_chain_gap' AS violation, id AS entity_id, batch_id
FROM movement_chain
WHERE before_quantity <> COALESCE(previous_balance, 0);

