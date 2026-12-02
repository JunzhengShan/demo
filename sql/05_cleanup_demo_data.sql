-- D1-A 仅清理原封演示集 6F86C2。批准后在独立演示库停写窗口执行。
-- 每表核对固定主键及稳定标记。任一标记缺失或变化时整个脚本不删除。
-- 外键保持启用。必须以遇错即停的批处理执行，外部引用报错时整事务回滚。
-- 该脚本不删除基础种子、业务文件或数据库对象。
SET NAMES utf8mb4;
USE `animal_rescue_system`;
START TRANSACTION;

SET @demo_cleanup_ready = (
    (SELECT COUNT(*) FROM sys_user
        WHERE (id = -910000101 AND username = 'demo_d1a_admin_6f86c2' AND status = 0)
        OR (id = -910000102 AND username = 'demo_d1a_vol_6f86c2' AND status = 0)
        OR (id = -910000103 AND username = 'demo_d1a_adopter_6f86c2' AND status = 0)
        OR (id = -910000104 AND username = 'demo_d1a_blocked_6f86c2' AND status = 0)) = 4
    AND
    (SELECT COUNT(*) FROM sys_user_identity
        WHERE (id = -910000201 AND user_id = -910000102 AND id_card_digest = '4b6c7949640f0b7d4e3a8c842ccfe1c6cf1a29d26da9baaec4d5ba7efe3996d6' AND cipher_key_version = 65535)
        OR (id = -910000202 AND user_id = -910000103 AND id_card_digest = '34ef4fa7453fdcfa145d63e5f5ee637e4b4406379874d25d30dfc91fcc15f4a4' AND cipher_key_version = 65535)) = 2
    AND
    (SELECT COUNT(*) FROM sys_user_role
        WHERE (id = -910000501 AND user_id = -910000101 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'ADMIN'))
        OR (id = -910000502 AND user_id = -910000102 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'ADOPTER'))
        OR (id = -910000503 AND user_id = -910000102 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'DONOR'))
        OR (id = -910000504 AND user_id = -910000102 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'VOLUNTEER'))
        OR (id = -910000505 AND user_id = -910000103 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'ADOPTER'))
        OR (id = -910000506 AND user_id = -910000103 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'DONOR'))
        OR (id = -910000507 AND user_id = -910000104 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'ADOPTER'))
        OR (id = -910000508 AND user_id = -910000104 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'DONOR'))) = 8
    AND
    (SELECT COUNT(*) FROM sys_notice
        WHERE (id = -910000901 AND title = 'DEMO-D1A-6F86C2 演示公告' AND publisher_id = -910000101)) = 1
    AND
    (SELECT COUNT(*) FROM sys_operation_log
        WHERE (id = -910001001 AND operator_id = -910000101 AND business_id = -910003001 AND operated_at = '2026-02-10 11:00:00.000')) = 1
    AND
    (SELECT COUNT(*) FROM vol_application
        WHERE (id = -910001101 AND application_no = 'DEMO-D1A-6F86C2-VOL-1' AND user_id = -910000102)) = 1
    AND
    (SELECT COUNT(*) FROM vol_profile
        WHERE (id = -910001201 AND volunteer_no = 'DEMO-D1A-6F86C2-PROFILE-1' AND user_id = -910000102 AND application_id = -910001101)) = 1
    AND
    (SELECT COUNT(*) FROM ani_rescue_application
        WHERE (id = -910001301 AND application_no = 'DEMO-D1A-6F86C2-RESCUE-1' AND applicant_id = -910000102)
        OR (id = -910001302 AND application_no = 'DEMO-D1A-6F86C2-RESCUE-2' AND applicant_id = -910000102)) = 2
    AND
    (SELECT COUNT(*) FROM ani_animal
        WHERE (id = -910001401 AND animal_no = 'DEMO-D1A-6F86C2-ANIMAL-1' AND rescue_application_id = -910001301)
        OR (id = -910001402 AND animal_no = 'DEMO-D1A-6F86C2-ANIMAL-2' AND rescue_application_id = -910001302)) = 2
    AND
    (SELECT COUNT(*) FROM ani_photo
        WHERE (id = -910001501 AND file_path = 'demo/d1a-6f86c2/animal-1.png' AND animal_id = -910001401 AND rescue_application_id = -910001301)) = 1
    AND
    (SELECT COUNT(*) FROM ani_medical
        WHERE (id = -910001601 AND medical_no = 'DEMO-D1A-6F86C2-MED-1' AND animal_id = -910001401)) = 1
    AND
    (SELECT COUNT(*) FROM ani_medical_attachment
        WHERE (id = -910001701 AND file_path = 'demo/d1a-6f86c2/medical-1.pdf' AND medical_id = -910001601)) = 1
    AND
    (SELECT COUNT(*) FROM ani_daily_care
        WHERE (id = -910001801 AND animal_id = -910001401 AND volunteer_id = -910000102 AND care_time = '2026-02-05 09:00:00.000')) = 1
    AND
    (SELECT COUNT(*) FROM ani_status_log
        WHERE (id = -910001901 AND animal_id = -910001401 AND previous_status IS NULL AND new_status = 0 AND changed_at = '2026-02-03 09:00:00.000')
        OR (id = -910001902 AND animal_id = -910001401 AND previous_status = 0 AND new_status = 1 AND changed_at = '2026-02-06 09:00:00.000')
        OR (id = -910001903 AND animal_id = -910001401 AND previous_status = 1 AND new_status = 2 AND changed_at = '2026-02-09 09:00:00.000')
        OR (id = -910001904 AND animal_id = -910001402 AND previous_status IS NULL AND new_status = 0 AND changed_at = '2026-02-03 09:00:00.000')
        OR (id = -910001905 AND animal_id = -910001402 AND previous_status = 0 AND new_status = 1 AND changed_at = '2026-02-06 09:00:00.000')) = 5
    AND
    (SELECT COUNT(*) FROM adp_application
        WHERE (id = -910002001 AND application_no = 'DEMO-D1A-6F86C2-ADOPT-1' AND animal_id = -910001401 AND applicant_id = -910000103 AND previous_application_id IS NULL)
        OR (id = -910002002 AND application_no = 'DEMO-D1A-6F86C2-ADOPT-2' AND animal_id = -910001402 AND applicant_id = -910000103 AND previous_application_id IS NULL)
        OR (id = -910002003 AND application_no = 'DEMO-D1A-6F86C2-ADOPT-3' AND animal_id = -910001402 AND applicant_id = -910000103 AND previous_application_id = -910002002)) = 3
    AND
    (SELECT COUNT(*) FROM adp_home_visit
        WHERE (id = -910002201 AND application_id = -910002001 AND scheduled_at = '2026-02-08 09:00:00.000' AND assigned_by = -910000101)) = 1
    AND
    (SELECT COUNT(*) FROM adp_review
        WHERE (id = -910002101 AND application_id = -910002001 AND review_stage = 1 AND reviewed_at = '2026-02-07 09:00:00.000')
        OR (id = -910002102 AND application_id = -910002001 AND review_stage = 2 AND reviewed_at = '2026-02-08 14:00:00.000')
        OR (id = -910002103 AND application_id = -910002001 AND review_stage = 3 AND reviewed_at = '2026-02-09 09:00:00.000')
        OR (id = -910002104 AND application_id = -910002002 AND review_stage = 1 AND reviewed_at = '2026-02-07 09:00:00.000')) = 4
    AND
    (SELECT COUNT(*) FROM adp_relation
        WHERE (id = -910002301 AND relation_no = 'DEMO-D1A-6F86C2-REL-1' AND application_id = -910002001 AND animal_id = -910001401 AND adopter_id = -910000103)) = 1
    AND
    (SELECT COUNT(*) FROM adp_followup
        WHERE (id = -910002401 AND relation_id = -910002301 AND planned_date = '2026-02-16' AND assigned_by = -910000101)) = 1
    AND
    (SELECT COUNT(*) FROM adp_attachment
        WHERE (id = -910002501 AND file_path = 'demo/d1a-6f86c2/adoption-1.png' AND application_id = -910002001 AND relation_id IS NULL AND home_visit_id IS NULL AND followup_id IS NULL)
        OR (id = -910002502 AND file_path = 'demo/d1a-6f86c2/adoption-2.png' AND application_id IS NULL AND relation_id IS NULL AND home_visit_id = -910002201 AND followup_id IS NULL)
        OR (id = -910002503 AND file_path = 'demo/d1a-6f86c2/adoption-3.png' AND application_id IS NULL AND relation_id = -910002301 AND home_visit_id IS NULL AND followup_id IS NULL)
        OR (id = -910002504 AND file_path = 'demo/d1a-6f86c2/adoption-4.png' AND application_id IS NULL AND relation_id IS NULL AND home_visit_id IS NULL AND followup_id = -910002401)) = 4
    AND
    (SELECT COUNT(*) FROM adp_blacklist
        WHERE (id = -910002601 AND user_id = -910000104 AND created_at = '2026-02-05 09:00:00.000')) = 1
    AND
    (SELECT COUNT(*) FROM inv_material
        WHERE (id = -910002701 AND material_no = 'DEMO-D1A-6F86C2-MAT-1' AND created_by = -910000101)) = 1
    AND
    (SELECT COUNT(*) FROM inv_inbound
        WHERE (id = -910002901 AND inbound_no = 'DEMO-D1A-6F86C2-IN-1' AND material_id = -910002701)
        OR (id = -910002902 AND inbound_no = 'DEMO-D1A-6F86C2-IN-2' AND material_id = -910002701)
        OR (id = -910002903 AND inbound_no = 'DEMO-D1A-6F86C2-IN-3' AND material_id = -910002701)) = 3
    AND
    (SELECT COUNT(*) FROM inv_batch
        WHERE (id = -910002801 AND batch_no = 'DEMO-D1A-6F86C2-BATCH-1' AND inbound_id = -910002901 AND material_id = -910002701)
        OR (id = -910002802 AND batch_no = 'DEMO-D1A-6F86C2-BATCH-2' AND inbound_id = -910002902 AND material_id = -910002701)
        OR (id = -910002803 AND batch_no = 'DEMO-D1A-6F86C2-BATCH-3' AND inbound_id = -910002903 AND material_id = -910002701)) = 3
    AND
    (SELECT COUNT(*) FROM inv_outbound
        WHERE (id = -910003001 AND outbound_no = 'DEMO-D1A-6F86C2-OUT-1' AND material_id = -910002701)
        OR (id = -910003002 AND outbound_no = 'DEMO-D1A-6F86C2-OUT-2' AND material_id = -910002701)) = 2
    AND
    (SELECT COUNT(*) FROM inv_batch_allocation
        WHERE (id = -910003101 AND outbound_id = -910003001 AND batch_id = -910002801 AND material_id = -910002701)
        OR (id = -910003102 AND outbound_id = -910003001 AND batch_id = -910002802 AND material_id = -910002701)
        OR (id = -910003103 AND outbound_id = -910003002 AND batch_id = -910002803 AND material_id = -910002701)) = 3
    AND
    (SELECT COUNT(*) FROM inv_stock_log
        WHERE (id = -910003201 AND batch_id = -910002801 AND business_type = 'INBOUND' AND business_id = -910002901)
        OR (id = -910003202 AND batch_id = -910002802 AND business_type = 'INBOUND' AND business_id = -910002902)
        OR (id = -910003203 AND batch_id = -910002803 AND business_type = 'INBOUND' AND business_id = -910002903)
        OR (id = -910003204 AND batch_id = -910002801 AND business_type = 'OUTBOUND' AND business_id = -910003001)
        OR (id = -910003205 AND batch_id = -910002802 AND business_type = 'OUTBOUND' AND business_id = -910003001)
        OR (id = -910003206 AND batch_id = -910002803 AND business_type = 'OUTBOUND' AND business_id = -910003002)) = 6
);
SELECT IF(@demo_cleanup_ready = 1, 'DEMO_MATCHED', 'SKIPPED_ABSENT_OR_CHANGED') AS cleanup_preflight;

DELETE FROM inv_stock_log
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910003206 AND batch_id = -910002803 AND business_type = 'OUTBOUND' AND business_id = -910003002)
        OR (id = -910003205 AND batch_id = -910002802 AND business_type = 'OUTBOUND' AND business_id = -910003001)
        OR (id = -910003204 AND batch_id = -910002801 AND business_type = 'OUTBOUND' AND business_id = -910003001)
        OR (id = -910003203 AND batch_id = -910002803 AND business_type = 'INBOUND' AND business_id = -910002903)
        OR (id = -910003202 AND batch_id = -910002802 AND business_type = 'INBOUND' AND business_id = -910002902)
        OR (id = -910003201 AND batch_id = -910002801 AND business_type = 'INBOUND' AND business_id = -910002901)
);

DELETE FROM inv_batch_allocation
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910003103 AND outbound_id = -910003002 AND batch_id = -910002803 AND material_id = -910002701)
        OR (id = -910003102 AND outbound_id = -910003001 AND batch_id = -910002802 AND material_id = -910002701)
        OR (id = -910003101 AND outbound_id = -910003001 AND batch_id = -910002801 AND material_id = -910002701)
);

DELETE FROM inv_outbound
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910003002 AND outbound_no = 'DEMO-D1A-6F86C2-OUT-2' AND material_id = -910002701)
        OR (id = -910003001 AND outbound_no = 'DEMO-D1A-6F86C2-OUT-1' AND material_id = -910002701)
);

DELETE FROM inv_batch
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910002803 AND batch_no = 'DEMO-D1A-6F86C2-BATCH-3' AND inbound_id = -910002903 AND material_id = -910002701)
        OR (id = -910002802 AND batch_no = 'DEMO-D1A-6F86C2-BATCH-2' AND inbound_id = -910002902 AND material_id = -910002701)
        OR (id = -910002801 AND batch_no = 'DEMO-D1A-6F86C2-BATCH-1' AND inbound_id = -910002901 AND material_id = -910002701)
);

DELETE FROM inv_inbound
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910002903 AND inbound_no = 'DEMO-D1A-6F86C2-IN-3' AND material_id = -910002701)
        OR (id = -910002902 AND inbound_no = 'DEMO-D1A-6F86C2-IN-2' AND material_id = -910002701)
        OR (id = -910002901 AND inbound_no = 'DEMO-D1A-6F86C2-IN-1' AND material_id = -910002701)
);

DELETE FROM inv_material
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910002701 AND material_no = 'DEMO-D1A-6F86C2-MAT-1' AND created_by = -910000101)
);

DELETE FROM adp_blacklist
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910002601 AND user_id = -910000104 AND created_at = '2026-02-05 09:00:00.000')
);

DELETE FROM adp_attachment
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910002504 AND file_path = 'demo/d1a-6f86c2/adoption-4.png' AND application_id IS NULL AND relation_id IS NULL AND home_visit_id IS NULL AND followup_id = -910002401)
        OR (id = -910002503 AND file_path = 'demo/d1a-6f86c2/adoption-3.png' AND application_id IS NULL AND relation_id = -910002301 AND home_visit_id IS NULL AND followup_id IS NULL)
        OR (id = -910002502 AND file_path = 'demo/d1a-6f86c2/adoption-2.png' AND application_id IS NULL AND relation_id IS NULL AND home_visit_id = -910002201 AND followup_id IS NULL)
        OR (id = -910002501 AND file_path = 'demo/d1a-6f86c2/adoption-1.png' AND application_id = -910002001 AND relation_id IS NULL AND home_visit_id IS NULL AND followup_id IS NULL)
);

DELETE FROM adp_followup
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910002401 AND relation_id = -910002301 AND planned_date = '2026-02-16' AND assigned_by = -910000101)
);

DELETE FROM adp_relation
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910002301 AND relation_no = 'DEMO-D1A-6F86C2-REL-1' AND application_id = -910002001 AND animal_id = -910001401 AND adopter_id = -910000103)
);

DELETE FROM adp_review
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910002104 AND application_id = -910002002 AND review_stage = 1 AND reviewed_at = '2026-02-07 09:00:00.000')
        OR (id = -910002103 AND application_id = -910002001 AND review_stage = 3 AND reviewed_at = '2026-02-09 09:00:00.000')
        OR (id = -910002102 AND application_id = -910002001 AND review_stage = 2 AND reviewed_at = '2026-02-08 14:00:00.000')
        OR (id = -910002101 AND application_id = -910002001 AND review_stage = 1 AND reviewed_at = '2026-02-07 09:00:00.000')
);

DELETE FROM adp_home_visit
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910002201 AND application_id = -910002001 AND scheduled_at = '2026-02-08 09:00:00.000' AND assigned_by = -910000101)
);

DELETE FROM adp_application
WHERE @demo_cleanup_ready = 1 AND (id = -910002003 AND application_no = 'DEMO-D1A-6F86C2-ADOPT-3' AND animal_id = -910001402 AND applicant_id = -910000103 AND previous_application_id = -910002002);

DELETE FROM adp_application
WHERE @demo_cleanup_ready = 1 AND (id = -910002002 AND application_no = 'DEMO-D1A-6F86C2-ADOPT-2' AND animal_id = -910001402 AND applicant_id = -910000103 AND previous_application_id IS NULL);

DELETE FROM adp_application
WHERE @demo_cleanup_ready = 1 AND (id = -910002001 AND application_no = 'DEMO-D1A-6F86C2-ADOPT-1' AND animal_id = -910001401 AND applicant_id = -910000103 AND previous_application_id IS NULL);

DELETE FROM ani_status_log
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910001905 AND animal_id = -910001402 AND previous_status = 0 AND new_status = 1 AND changed_at = '2026-02-06 09:00:00.000')
        OR (id = -910001904 AND animal_id = -910001402 AND previous_status IS NULL AND new_status = 0 AND changed_at = '2026-02-03 09:00:00.000')
        OR (id = -910001903 AND animal_id = -910001401 AND previous_status = 1 AND new_status = 2 AND changed_at = '2026-02-09 09:00:00.000')
        OR (id = -910001902 AND animal_id = -910001401 AND previous_status = 0 AND new_status = 1 AND changed_at = '2026-02-06 09:00:00.000')
        OR (id = -910001901 AND animal_id = -910001401 AND previous_status IS NULL AND new_status = 0 AND changed_at = '2026-02-03 09:00:00.000')
);

DELETE FROM ani_daily_care
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910001801 AND animal_id = -910001401 AND volunteer_id = -910000102 AND care_time = '2026-02-05 09:00:00.000')
);

DELETE FROM ani_medical_attachment
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910001701 AND file_path = 'demo/d1a-6f86c2/medical-1.pdf' AND medical_id = -910001601)
);

DELETE FROM ani_medical
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910001601 AND medical_no = 'DEMO-D1A-6F86C2-MED-1' AND animal_id = -910001401)
);

DELETE FROM ani_photo
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910001501 AND file_path = 'demo/d1a-6f86c2/animal-1.png' AND animal_id = -910001401 AND rescue_application_id = -910001301)
);

DELETE FROM ani_animal
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910001402 AND animal_no = 'DEMO-D1A-6F86C2-ANIMAL-2' AND rescue_application_id = -910001302)
        OR (id = -910001401 AND animal_no = 'DEMO-D1A-6F86C2-ANIMAL-1' AND rescue_application_id = -910001301)
);

DELETE FROM ani_rescue_application
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910001302 AND application_no = 'DEMO-D1A-6F86C2-RESCUE-2' AND applicant_id = -910000102)
        OR (id = -910001301 AND application_no = 'DEMO-D1A-6F86C2-RESCUE-1' AND applicant_id = -910000102)
);

DELETE FROM vol_profile
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910001201 AND volunteer_no = 'DEMO-D1A-6F86C2-PROFILE-1' AND user_id = -910000102 AND application_id = -910001101)
);

DELETE FROM vol_application
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910001101 AND application_no = 'DEMO-D1A-6F86C2-VOL-1' AND user_id = -910000102)
);

DELETE FROM sys_operation_log
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910001001 AND operator_id = -910000101 AND business_id = -910003001 AND operated_at = '2026-02-10 11:00:00.000')
);

DELETE FROM sys_notice
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910000901 AND title = 'DEMO-D1A-6F86C2 演示公告' AND publisher_id = -910000101)
);

DELETE FROM sys_user_role
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910000508 AND user_id = -910000104 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'DONOR'))
        OR (id = -910000507 AND user_id = -910000104 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'ADOPTER'))
        OR (id = -910000506 AND user_id = -910000103 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'DONOR'))
        OR (id = -910000505 AND user_id = -910000103 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'ADOPTER'))
        OR (id = -910000504 AND user_id = -910000102 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'VOLUNTEER'))
        OR (id = -910000503 AND user_id = -910000102 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'DONOR'))
        OR (id = -910000502 AND user_id = -910000102 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'ADOPTER'))
        OR (id = -910000501 AND user_id = -910000101 AND role_id = (SELECT id FROM sys_role WHERE role_code = 'ADMIN'))
);

DELETE FROM sys_user_identity
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910000202 AND user_id = -910000103 AND id_card_digest = '34ef4fa7453fdcfa145d63e5f5ee637e4b4406379874d25d30dfc91fcc15f4a4' AND cipher_key_version = 65535)
        OR (id = -910000201 AND user_id = -910000102 AND id_card_digest = '4b6c7949640f0b7d4e3a8c842ccfe1c6cf1a29d26da9baaec4d5ba7efe3996d6' AND cipher_key_version = 65535)
);

DELETE FROM sys_user
WHERE @demo_cleanup_ready = 1 AND (
        (id = -910000104 AND username = 'demo_d1a_blocked_6f86c2' AND status = 0)
        OR (id = -910000103 AND username = 'demo_d1a_adopter_6f86c2' AND status = 0)
        OR (id = -910000102 AND username = 'demo_d1a_vol_6f86c2' AND status = 0)
        OR (id = -910000101 AND username = 'demo_d1a_admin_6f86c2' AND status = 0)
);

COMMIT;
SELECT IF(@demo_cleanup_ready = 1, 'DEMO_REMOVED', 'NO_ROWS_REMOVED') AS cleanup_result;
SET @demo_cleanup_ready = NULL;

