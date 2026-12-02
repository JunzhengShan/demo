-- D1-A 固定虚构演示集 6F86C2。仅供获准的独立演示库使用。
-- 所有演示账号禁用。密码哈希由随机值生成，证件样本来自非证件字符串和废弃临时密钥。
-- 联系字段为不可联系占位。附件路径仅是元数据占位，不包含物理文件。
-- 负 ID 为本项目约定的演示保留空间。与目标记录冲突时整批停止，不覆盖已有数据。
-- 须先成功执行 02_initial_data.sql。由遇错即停的批处理客户端维护此事务。
SET NAMES utf8mb4;
USE `animal_rescue_system`;
START TRANSACTION;

INSERT INTO sys_user (id, username, password_hash, nickname, status, created_at) VALUES
    (-910000101, 'demo_d1a_admin_6f86c2', '$2a$12$n8jzhNZDNCSH5GfLkMLgzO0NhVfA4L4EC747fUD0rjNB218r2kI9m', '虚构管理员', 0, '2026-02-01 09:00:00.000'),
    (-910000102, 'demo_d1a_vol_6f86c2', '$2a$12$n8jzhNZDNCSH5GfLkMLgzO0NhVfA4L4EC747fUD0rjNB218r2kI9m', '虚构志愿者', 0, '2026-02-01 09:00:00.000'),
    (-910000103, 'demo_d1a_adopter_6f86c2', '$2a$12$n8jzhNZDNCSH5GfLkMLgzO0NhVfA4L4EC747fUD0rjNB218r2kI9m', '虚构领养申请人', 0, '2026-02-01 09:00:00.000'),
    (-910000104, 'demo_d1a_blocked_6f86c2', '$2a$12$n8jzhNZDNCSH5GfLkMLgzO0NhVfA4L4EC747fUD0rjNB218r2kI9m', '虚构风险账号', 0, '2026-02-01 09:00:00.000');

INSERT INTO sys_user_identity (id, user_id, real_name, id_card_encrypted, id_card_digest, bound_at, cipher_key_version) VALUES
    (-910000201, -910000102, '演示角色甲', UNHEX('016efab3076a5b7f734d9212652ef82d40ce321c443cf8a345d88495e3c7f68b9ebb2fb15d47e197c4275bbff05b66ccd1a403c63da7f5003db02f9334'), '4b6c7949640f0b7d4e3a8c842ccfe1c6cf1a29d26da9baaec4d5ba7efe3996d6', '2026-02-01 10:00:00.000', 65535),
    (-910000202, -910000103, '演示角色乙', UNHEX('01cb99a2369d7da97501b732614b964e8db29ff1f5ae4c013290af757715ae67f7c065d05e772e01264409c054bd95fd582f34cd01c2b823d721ac9d64'), '34ef4fa7453fdcfa145d63e5f5ee637e4b4406379874d25d30dfc91fcc15f4a4', '2026-02-01 10:00:00.000', 65535);

INSERT INTO sys_user_role (id, user_id, role_id, granted_by, granted_at) VALUES
    (-910000501, -910000101, (SELECT id FROM sys_role WHERE role_code = 'ADMIN'), NULL, '2026-02-01 09:00:00.000'),
    (-910000502, -910000102, (SELECT id FROM sys_role WHERE role_code = 'ADOPTER'), NULL, '2026-02-01 09:00:00.000'),
    (-910000503, -910000102, (SELECT id FROM sys_role WHERE role_code = 'DONOR'), NULL, '2026-02-01 09:00:00.000'),
    (-910000504, -910000102, (SELECT id FROM sys_role WHERE role_code = 'VOLUNTEER'), -910000101, '2026-02-02 09:00:00.000'),
    (-910000505, -910000103, (SELECT id FROM sys_role WHERE role_code = 'ADOPTER'), NULL, '2026-02-01 09:00:00.000'),
    (-910000506, -910000103, (SELECT id FROM sys_role WHERE role_code = 'DONOR'), NULL, '2026-02-01 09:00:00.000'),
    (-910000507, -910000104, (SELECT id FROM sys_role WHERE role_code = 'ADOPTER'), NULL, '2026-02-01 09:00:00.000'),
    (-910000508, -910000104, (SELECT id FROM sys_role WHERE role_code = 'DONOR'), NULL, '2026-02-01 09:00:00.000');

INSERT INTO sys_notice (id, title, content, notice_type, publisher_id, status, published_at, created_at) VALUES
    (-910000901, 'DEMO-D1A-6F86C2 演示公告', '仅用于 D1-A 结构和查询演示。', 'RESCUE', -910000101, 1, '2026-02-02 09:00:00.000', '2026-02-02 09:00:00.000');

INSERT INTO sys_operation_log (id, operator_id, operator_name, module_code, operation_type, business_type, business_id, operation_detail, result, operated_at) VALUES
    (-910001001, -910000101, '虚构管理员', 'INVENTORY', 'OUTBOUND_APPROVE', 'OUTBOUND', -910003001, '已审批虚构出库单', 1, '2026-02-10 11:00:00.000');

INSERT INTO vol_application (id, application_no, user_id, application_reason, status, reviewer_id, review_comment, reviewed_at, created_at) VALUES
    (-910001101, 'DEMO-D1A-6F86C2-VOL-1', -910000102, '虚构场景测试资格审批。', 1, -910000101, '演示通过', '2026-02-02 09:00:00.000', '2026-02-01 11:00:00.000');

INSERT INTO vol_profile (id, volunteer_no, user_id, application_id, joined_at, status) VALUES
    (-910001201, 'DEMO-D1A-6F86C2-PROFILE-1', -910000102, -910001101, '2026-02-02 09:00:00.000', 1);

INSERT INTO ani_rescue_application (id, application_no, applicant_id, animal_name, species_id, breed_id, gender, estimated_age_months, rescue_time, rescue_location, health_description, status, reviewer_id, review_comment, reviewed_at, created_at) VALUES
    (-910001301, 'DEMO-D1A-6F86C2-RESCUE-1', -910000102, '虚构动物1', (SELECT i.id FROM sys_dict_item AS i JOIN sys_dict_type AS d ON d.id = i.dict_type_id WHERE d.dict_code = 'ANIMAL_SPECIES' AND i.item_code = 'CAT'), (SELECT i.id FROM sys_dict_item AS i JOIN sys_dict_type AS d ON d.id = i.dict_type_id WHERE d.dict_code = 'ANIMAL_BREED' AND i.item_code = 'MIXED'), 0, 10, '2026-02-02 09:30:00.000', '虚构救助点（无实际地点）', '虚构健康观察', 1, -910000101, '演示通过', '2026-02-03 09:00:00.000', '2026-02-02 10:00:00.000'),
    (-910001302, 'DEMO-D1A-6F86C2-RESCUE-2', -910000102, '虚构动物2', (SELECT i.id FROM sys_dict_item AS i JOIN sys_dict_type AS d ON d.id = i.dict_type_id WHERE d.dict_code = 'ANIMAL_SPECIES' AND i.item_code = 'DOG'), (SELECT i.id FROM sys_dict_item AS i JOIN sys_dict_type AS d ON d.id = i.dict_type_id WHERE d.dict_code = 'ANIMAL_BREED' AND i.item_code = 'MIXED'), 0, 11, '2026-02-02 09:30:00.000', '虚构救助点（无实际地点）', '虚构健康观察', 1, -910000101, '演示通过', '2026-02-03 09:00:00.000', '2026-02-02 10:00:00.000');

INSERT INTO ani_animal (id, animal_no, rescue_application_id, animal_name, species_id, breed_id, gender, estimated_age_months, rescue_time, rescue_location, health_description, status, created_by, created_at) VALUES
    (-910001401, 'DEMO-D1A-6F86C2-ANIMAL-1', -910001301, '虚构动物1', (SELECT i.id FROM sys_dict_item AS i JOIN sys_dict_type AS d ON d.id = i.dict_type_id WHERE d.dict_code = 'ANIMAL_SPECIES' AND i.item_code = 'CAT'), (SELECT i.id FROM sys_dict_item AS i JOIN sys_dict_type AS d ON d.id = i.dict_type_id WHERE d.dict_code = 'ANIMAL_BREED' AND i.item_code = 'MIXED'), 0, 10, '2026-02-02 09:30:00.000', '虚构救助点（无实际地点）', '虚构健康观察', 2, -910000101, '2026-02-03 09:00:00.000'),
    (-910001402, 'DEMO-D1A-6F86C2-ANIMAL-2', -910001302, '虚构动物2', (SELECT i.id FROM sys_dict_item AS i JOIN sys_dict_type AS d ON d.id = i.dict_type_id WHERE d.dict_code = 'ANIMAL_SPECIES' AND i.item_code = 'DOG'), (SELECT i.id FROM sys_dict_item AS i JOIN sys_dict_type AS d ON d.id = i.dict_type_id WHERE d.dict_code = 'ANIMAL_BREED' AND i.item_code = 'MIXED'), 0, 11, '2026-02-02 09:30:00.000', '虚构救助点（无实际地点）', '虚构健康观察', 1, -910000101, '2026-02-03 09:00:00.000');

INSERT INTO ani_photo (id, rescue_application_id, animal_id, file_path, file_name, file_size, is_cover, sort_order, uploaded_by, created_at) VALUES
    (-910001501, -910001301, -910001401, 'demo/d1a-6f86c2/animal-1.png', 'animal-1.png', 12, 1, 10, -910000102, '2026-02-02 10:00:00.000');

INSERT INTO ani_medical (id, medical_no, animal_id, medical_type, vaccine_type_id, medical_time, medical_title, medical_description, submitted_by, status, reviewer_id, review_comment, reviewed_at, created_at) VALUES
    (-910001601, 'DEMO-D1A-6F86C2-MED-1', -910001401, 'VACCINE', (SELECT i.id FROM sys_dict_item AS i JOIN sys_dict_type AS d ON d.id = i.dict_type_id WHERE d.dict_code = 'VACCINE_TYPE' AND i.item_code = 'OTHER'), '2026-02-04 09:00:00.000', '虚构医疗记录', '结构演示，无实际诊疗。', -910000102, 1, -910000101, '演示通过', '2026-02-04 11:00:00.000', '2026-02-04 10:00:00.000');

INSERT INTO ani_medical_attachment (id, medical_id, file_name, file_path, file_type, file_size, uploaded_by, created_at) VALUES
    (-910001701, -910001601, 'medical-1.pdf', 'demo/d1a-6f86c2/medical-1.pdf', 'application/pdf', 12, -910000102, '2026-02-04 10:00:00.000');

INSERT INTO ani_daily_care (id, animal_id, volunteer_id, care_time, feeding_status, care_content, is_abnormal, created_at) VALUES
    (-910001801, -910001401, -910000102, '2026-02-05 09:00:00.000', '演示正常', '虚构养护记录', 0, '2026-02-05 10:00:00.000');

INSERT INTO ani_status_log (id, animal_id, previous_status, new_status, change_reason, business_type, business_id, operator_id, changed_at) VALUES
    (-910001901, -910001401, NULL, 0, '演示建档', 'RESCUE_APPLICATION', -910001301, -910000101, '2026-02-03 09:00:00.000'),
    (-910001902, -910001401, 0, 1, '演示完成康复', NULL, NULL, -910000101, '2026-02-06 09:00:00.000'),
    (-910001903, -910001401, 1, 2, '演示协议登记', 'ADOPTION_RELATION', -910002301, -910000101, '2026-02-09 09:00:00.000'),
    (-910001904, -910001402, NULL, 0, '演示建档', 'RESCUE_APPLICATION', -910001302, -910000101, '2026-02-03 09:00:00.000'),
    (-910001905, -910001402, 0, 1, '演示完成康复', NULL, NULL, -910000101, '2026-02-06 09:00:00.000');

INSERT INTO adp_application (id, application_no, animal_id, applicant_id, previous_application_id, real_name, phone, address, living_environment, pet_experience, adoption_reason, commitment, status, finish_reason, finished_at, created_at) VALUES
    (-910002001, 'DEMO-D1A-6F86C2-ADOPT-1', -910001401, -910000103, NULL, '演示角色乙', 'DEMO-NO-CONTACT', '演示地址占位（无实际地址）', '虚构环境说明', '虚构养宠经验', '演示申请', '仅为演示占位', 4, NULL, '2026-02-09 09:00:00.000', '2026-02-06 11:00:00.000'),
    (-910002002, 'DEMO-D1A-6F86C2-ADOPT-2', -910001402, -910000103, NULL, '演示角色乙', 'DEMO-NO-CONTACT', '演示地址占位（无实际地址）', '虚构环境说明', '虚构养宠经验', '演示申请', '仅为演示占位', 5, '演示材料需补充', '2026-02-07 09:00:00.000', '2026-02-06 12:00:00.000'),
    (-910002003, 'DEMO-D1A-6F86C2-ADOPT-3', -910001402, -910000103, -910002002, '演示角色乙', 'DEMO-NO-CONTACT', '演示地址占位（无实际地址）', '虚构环境说明', '虚构养宠经验', '演示申请', '仅为演示占位', 0, NULL, NULL, '2026-02-08 09:00:00.000');

INSERT INTO adp_home_visit (id, application_id, volunteer_id, assigned_by, scheduled_at, visit_at, visit_content, environment_evaluation, visit_result, status, created_at, executed_by) VALUES
    (-910002201, -910002001, -910000102, -910000101, '2026-02-08 09:00:00.000', '2026-02-08 09:00:00.000', '虚构家访记录', '虚构环境评估', 1, 3, '2026-02-07 10:00:00.000', -910000102);

INSERT INTO adp_review (id, application_id, review_stage, reviewer_id, review_result, review_comment, reviewed_at, home_visit_id) VALUES
    (-910002101, -910002001, 1, -910000101, 1, '演示通过', '2026-02-07 09:00:00.000', NULL),
    (-910002102, -910002001, 2, -910000101, 1, '演示通过', '2026-02-08 14:00:00.000', -910002201),
    (-910002103, -910002001, 3, -910000101, 1, '演示通过', '2026-02-09 09:00:00.000', NULL),
    (-910002104, -910002002, 1, -910000101, 0, '演示材料需补充', '2026-02-07 09:00:00.000', NULL);

INSERT INTO adp_relation (id, relation_no, application_id, animal_id, adopter_id, agreement_no, agreement_date, adopted_at, status, created_by) VALUES
    (-910002301, 'DEMO-D1A-6F86C2-REL-1', -910002001, -910001401, -910000103, 'DEMO-D1A-6F86C2-AGR-1', '2026-02-09', '2026-02-09 09:00:00.000', 1, -910000101);

INSERT INTO adp_followup (id, relation_id, volunteer_id, assigned_by, planned_date, actual_date, animal_condition, followup_content, is_abnormal, status, reviewer_id, review_comment, reviewed_at, created_at, executed_by) VALUES
    (-910002401, -910002301, -910000102, -910000101, '2026-02-16', '2026-02-16', '虚构状态正常', '虚构回访内容', 0, 3, -910000101, '演示通过', '2026-02-16 15:00:00.000', '2026-02-09 10:00:00.000', -910000102);

INSERT INTO adp_attachment (id, application_id, home_visit_id, relation_id, followup_id, file_name, file_path, file_type, file_size, uploaded_by, created_at) VALUES
    (-910002501, -910002001, NULL, NULL, NULL, 'adoption-1.png', 'demo/d1a-6f86c2/adoption-1.png', 'image/png', 12, -910000103, '2026-02-06 11:00:00.000'),
    (-910002502, NULL, -910002201, NULL, NULL, 'adoption-2.png', 'demo/d1a-6f86c2/adoption-2.png', 'image/png', 12, -910000102, '2026-02-08 09:00:00.000'),
    (-910002503, NULL, NULL, -910002301, NULL, 'adoption-3.png', 'demo/d1a-6f86c2/adoption-3.png', 'image/png', 12, -910000101, '2026-02-09 09:00:00.000'),
    (-910002504, NULL, NULL, NULL, -910002401, 'adoption-4.png', 'demo/d1a-6f86c2/adoption-4.png', 'image/png', 12, -910000102, '2026-02-16 09:00:00.000');

INSERT INTO adp_blacklist (id, user_id, reason, status, created_by, created_at) VALUES
    (-910002601, -910000104, '虚构名单记录', 1, -910000101, '2026-02-05 09:00:00.000');

INSERT INTO inv_material (id, material_no, material_name, category_id, unit_id, specification, storage_location, safety_stock, created_by, created_at) VALUES
    (-910002701, 'DEMO-D1A-6F86C2-MAT-1', '虚构救助物资', (SELECT i.id FROM sys_dict_item AS i JOIN sys_dict_type AS d ON d.id = i.dict_type_id WHERE d.dict_code = 'MATERIAL_CATEGORY' AND i.item_code = 'FOOD'), (SELECT i.id FROM sys_dict_item AS i JOIN sys_dict_type AS d ON d.id = i.dict_type_id WHERE d.dict_code = 'MATERIAL_UNIT' AND i.item_code = 'KG'), '演示规格', '虚构库位', 0, -910000101, '2026-02-02 09:00:00.000');

INSERT INTO inv_inbound (id, inbound_no, material_id, source_type, source_description, quantity, production_date, expiry_date, storage_location, applicant_id, status, reviewer_id, review_comment, reviewed_at, created_at) VALUES
    (-910002901, 'DEMO-D1A-6F86C2-IN-1', -910002701, 1, '虚构来源', 5, '2026-01-01', '2026-08-01', '虚构库位', -910000102, 1, -910000101, '演示通过', '2026-02-04 11:00:00.000', '2026-02-04 10:00:00.000'),
    (-910002902, 'DEMO-D1A-6F86C2-IN-2', -910002701, 2, '虚构来源', 8, '2026-01-01', '2026-12-01', '虚构库位', -910000102, 1, -910000101, '演示通过', '2026-02-05 11:00:00.000', '2026-02-05 10:00:00.000'),
    (-910002903, 'DEMO-D1A-6F86C2-IN-3', -910002701, 1, '虚构来源', 4, '2025-01-15', '2026-02-08', '虚构库位', -910000102, 1, -910000101, '演示通过', '2026-02-06 11:00:00.000', '2026-02-06 10:00:00.000');

INSERT INTO inv_batch (id, batch_no, material_id, inbound_id, initial_quantity, remaining_quantity, production_date, expiry_date, storage_location, inbound_at) VALUES
    (-910002801, 'DEMO-D1A-6F86C2-BATCH-1', -910002701, -910002901, 5, 0, '2026-01-01', '2026-08-01', '虚构库位', '2026-02-04 11:00:00.000'),
    (-910002802, 'DEMO-D1A-6F86C2-BATCH-2', -910002701, -910002902, 8, 6, '2026-01-01', '2026-12-01', '虚构库位', '2026-02-05 11:00:00.000'),
    (-910002803, 'DEMO-D1A-6F86C2-BATCH-3', -910002701, -910002903, 4, 3, '2025-01-15', '2026-02-08', '虚构库位', '2026-02-06 11:00:00.000');

INSERT INTO inv_outbound (id, outbound_no, material_id, quantity, purpose, recipient_id, applicant_id, outbound_type, target_batch_id, status, reviewer_id, review_comment, reviewed_at, created_at) VALUES
    (-910003001, 'DEMO-D1A-6F86C2-OUT-1', -910002701, 7, '演示跨批领用', -910000102, -910000102, 1, NULL, 1, -910000101, '演示通过', '2026-02-10 11:00:00.000', '2026-02-10 10:00:00.000'),
    (-910003002, 'DEMO-D1A-6F86C2-OUT-2', -910002701, 1, '演示过期批次处置', -910000102, -910000102, 2, -910002803, 1, -910000101, '演示通过', '2026-02-11 11:00:00.000', '2026-02-11 10:00:00.000');

INSERT INTO inv_batch_allocation (id, outbound_id, batch_id, quantity, created_at, material_id) VALUES
    (-910003101, -910003001, -910002801, 5, '2026-02-10 11:00:00.000', -910002701),
    (-910003102, -910003001, -910002802, 2, '2026-02-10 11:00:00.000', -910002701),
    (-910003103, -910003002, -910002803, 1, '2026-02-11 11:00:00.000', -910002701);

INSERT INTO inv_stock_log (id, material_id, batch_id, business_type, business_id, change_quantity, before_quantity, after_quantity, operator_id, created_at, inbound_id, outbound_id) VALUES
    (-910003201, -910002701, -910002801, 'INBOUND', -910002901, 5, 0, 5, -910000101, '2026-02-04 11:00:00.000', -910002901, NULL),
    (-910003202, -910002701, -910002802, 'INBOUND', -910002902, 8, 0, 8, -910000101, '2026-02-05 11:00:00.000', -910002902, NULL),
    (-910003203, -910002701, -910002803, 'INBOUND', -910002903, 4, 0, 4, -910000101, '2026-02-06 11:00:00.000', -910002903, NULL),
    (-910003204, -910002701, -910002801, 'OUTBOUND', -910003001, -5, 5, 0, -910000101, '2026-02-10 11:00:00.000', NULL, -910003001),
    (-910003205, -910002701, -910002802, 'OUTBOUND', -910003001, -2, 8, 6, -910000101, '2026-02-10 11:00:00.000', NULL, -910003001),
    (-910003206, -910002701, -910002803, 'OUTBOUND', -910003002, -1, 4, 3, -910000101, '2026-02-11 11:00:00.000', NULL, -910003002);

COMMIT;

