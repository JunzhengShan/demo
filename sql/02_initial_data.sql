-- D1-A 一次性初始化，先确认 01_schema.sql 已全部成功且种子表为空。
-- 匿名访客无角色记录。注册默认角色、志愿者资格授予和管理员初始化均由相应流程处理。
-- 该文件不创建账号和演示数据。使用遇错即停的批处理客户端。
SET NAMES utf8mb4;
USE `animal_rescue_system`;
START TRANSACTION;

INSERT INTO sys_role (role_code, role_name, description) VALUES
    ('ADOPTER', '领养申请人', '注册默认授予，限本人数据'),
    ('DONOR', '捐赠人', '注册默认授予，第一轮仅公共及本人能力'),
    ('VOLUNTEER', '志愿者', '资格审核通过后叠加，须同时满足有效资格'),
    ('ADMIN', '管理员', '管理端按权限及数据范围操作');

INSERT INTO sys_permission (permission_code, permission_name, module_code) VALUES
    ('account:self', '本人资料和账号操作', 'SYSTEM'),
    ('account:identity:bind', '本人实名绑定', 'SYSTEM'),
    ('system:user:manage', '账号维护及重置密码', 'SYSTEM'),
    ('system:role:manage', '角色及权限分配', 'SYSTEM'),
    ('system:dict:manage', '字典维护', 'SYSTEM'),
    ('system:notice:manage', '公告维护', 'SYSTEM'),
    ('system:log:read', '审计日志查询', 'SYSTEM'),
    ('volunteer:apply', '志愿者资格本人申请与查询', 'VOLUNTEER'),
    ('volunteer:task:own', '查看本人受派任务', 'VOLUNTEER'),
    ('volunteer:record:own', '查看本人业务记录', 'VOLUNTEER'),
    ('volunteer:review', '志愿者资格审核', 'VOLUNTEER'),
    ('volunteer:profile:manage', '志愿者档案及取消资格', 'VOLUNTEER'),
    ('animal:internal:read', '站内动物档案非敏感查询', 'ANIMAL'),
    ('animal:rescue:submit', '提交救助建档', 'ANIMAL'),
    ('animal:rescue:review', '审核救助建档', 'ANIMAL'),
    ('animal:care:create', '录入日常养护', 'ANIMAL'),
    ('animal:medical:submit', '提交医疗记录', 'ANIMAL'),
    ('animal:medical:review', '审核医疗记录', 'ANIMAL'),
    ('animal:archive:manage', '动物档案及状态维护', 'ANIMAL'),
    ('adoption:apply', '提交及重提本人领养申请', 'ADOPTION'),
    ('adoption:own:read', '查看本人领养申请进度', 'ADOPTION'),
    ('adoption:withdraw', '撤回本人领养申请', 'ADOPTION'),
    ('adoption:review', '领养三级审批', 'ADOPTION'),
    ('adoption:home-visit:assign', '分配家访任务', 'ADOPTION'),
    ('adoption:home-visit:execute', '执行获派家访', 'ADOPTION'),
    ('adoption:followup:manage', '规划分配和审核回访', 'ADOPTION'),
    ('adoption:followup:execute', '执行获派回访', 'ADOPTION'),
    ('adoption:blacklist:manage', '管理领养黑名单', 'ADOPTION'),
    ('adoption:relation:manage', '管理领养关系及退养', 'ADOPTION'),
    ('adoption:case:read', '查看获授权的领养业务资料', 'ADOPTION'),
    ('inventory:read', '物资批次及库存查询', 'INVENTORY'),
    ('inventory:own:read', '查看本人出入库单据', 'INVENTORY'),
    ('inventory:material:manage', '物资档案维护', 'INVENTORY'),
    ('inventory:inbound:apply', '提交入库申请', 'INVENTORY'),
    ('inventory:outbound:apply', '提交出库申请', 'INVENTORY'),
    ('inventory:inbound:review', '入库审核', 'INVENTORY'),
    ('inventory:outbound:review', '出库审核', 'INVENTORY'),
    ('inventory:ledger:read', '查询库存台账与流水', 'INVENTORY');

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role AS r
JOIN sys_permission AS p ON p.permission_code IN (
    'account:self',
    'account:identity:bind',
    'volunteer:apply',
    'adoption:apply',
    'adoption:own:read',
    'adoption:withdraw'
)
WHERE r.role_code = 'ADOPTER';

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role AS r
JOIN sys_permission AS p ON p.permission_code IN (
    'account:self'
)
WHERE r.role_code = 'DONOR';

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role AS r
JOIN sys_permission AS p ON p.permission_code IN (
    'volunteer:task:own',
    'volunteer:record:own',
    'animal:internal:read',
    'animal:rescue:submit',
    'animal:care:create',
    'animal:medical:submit',
    'adoption:home-visit:execute',
    'adoption:followup:execute',
    'inventory:read',
    'inventory:own:read',
    'inventory:inbound:apply',
    'inventory:outbound:apply'
)
WHERE r.role_code = 'VOLUNTEER';

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role AS r
JOIN sys_permission AS p ON p.permission_code IN (
    'account:self',
    'account:identity:bind',
    'system:user:manage',
    'system:role:manage',
    'system:dict:manage',
    'system:notice:manage',
    'system:log:read',
    'volunteer:review',
    'volunteer:profile:manage',
    'animal:internal:read',
    'animal:rescue:submit',
    'animal:rescue:review',
    'animal:care:create',
    'animal:medical:submit',
    'animal:medical:review',
    'animal:archive:manage',
    'adoption:review',
    'adoption:home-visit:assign',
    'adoption:home-visit:execute',
    'adoption:followup:manage',
    'adoption:followup:execute',
    'adoption:blacklist:manage',
    'adoption:relation:manage',
    'adoption:case:read',
    'inventory:read',
    'inventory:own:read',
    'inventory:material:manage',
    'inventory:inbound:apply',
    'inventory:outbound:apply',
    'inventory:inbound:review',
    'inventory:outbound:review',
    'inventory:ledger:read'
)
WHERE r.role_code = 'ADMIN';

INSERT INTO sys_dict_type (dict_code, dict_name) VALUES
    ('ANIMAL_SPECIES', '动物种类'),
    ('ANIMAL_BREED', '动物品种'),
    ('ANIMAL_GENDER', '动物性别'),
    ('ANIMAL_STATUS', '动物状态'),
    ('MEDICAL_TYPE', '医疗类型'),
    ('VACCINE_TYPE', '疫苗类型'),
    ('MATERIAL_CATEGORY', '物资分类'),
    ('MATERIAL_UNIT', '计量单位'),
    ('INBOUND_SOURCE', '入库来源'),
    ('VOLUNTEER_POST', '志愿岗位');

-- 动物种类
INSERT INTO sys_dict_item (dict_type_id, item_code, item_label, sort_order)
VALUES
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'ANIMAL_SPECIES'), 'CAT', '猫', 10),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'ANIMAL_SPECIES'), 'DOG', '犬', 20),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'ANIMAL_SPECIES'), 'OTHER', '其他', 30);

-- 动物品种
INSERT INTO sys_dict_item (dict_type_id, item_code, item_label, sort_order)
VALUES
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'ANIMAL_BREED'), 'UNKNOWN', '未识别', 10),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'ANIMAL_BREED'), 'MIXED', '混种', 20);

-- 动物性别
INSERT INTO sys_dict_item (dict_type_id, item_code, item_label, sort_order)
VALUES
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'ANIMAL_GENDER'), '0', '未知', 10),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'ANIMAL_GENDER'), '1', '雄性', 20),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'ANIMAL_GENDER'), '2', '雌性', 30);

-- 动物状态
INSERT INTO sys_dict_item (dict_type_id, item_code, item_label, sort_order)
VALUES
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'ANIMAL_STATUS'), '0', '救治中', 10),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'ANIMAL_STATUS'), '1', '待领养', 20),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'ANIMAL_STATUS'), '2', '已领养', 30),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'ANIMAL_STATUS'), '3', '离世', 40);

-- 医疗类型
INSERT INTO sys_dict_item (dict_type_id, item_code, item_label, sort_order)
VALUES
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'MEDICAL_TYPE'), 'VACCINE', '疫苗', 10),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'MEDICAL_TYPE'), 'DEWORMING', '驱虫', 20),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'MEDICAL_TYPE'), 'STERILIZATION', '绝育', 30),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'MEDICAL_TYPE'), 'TREATMENT', '治疗', 40);

-- 疫苗类型
INSERT INTO sys_dict_item (dict_type_id, item_code, item_label, sort_order)
VALUES
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'VACCINE_TYPE'), 'RABIES', '狂犬疫苗', 10),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'VACCINE_TYPE'), 'FELINE_COMBO', '猫联苗', 20),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'VACCINE_TYPE'), 'CANINE_COMBO', '犬联苗', 30),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'VACCINE_TYPE'), 'OTHER', '其他', 40);

-- 物资分类
INSERT INTO sys_dict_item (dict_type_id, item_code, item_label, sort_order)
VALUES
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'MATERIAL_CATEGORY'), 'FOOD', '食品', 10),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'MATERIAL_CATEGORY'), 'MEDICINE', '药品', 20),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'MATERIAL_CATEGORY'), 'SUPPLIES', '耗材', 30),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'MATERIAL_CATEGORY'), 'OTHER', '其他', 40);

-- 计量单位
INSERT INTO sys_dict_item (dict_type_id, item_code, item_label, sort_order)
VALUES
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'MATERIAL_UNIT'), 'KG', '千克', 10),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'MATERIAL_UNIT'), 'PIECE', '件', 20),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'MATERIAL_UNIT'), 'PACK', '包', 30),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'MATERIAL_UNIT'), 'BOX', '箱', 40),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'MATERIAL_UNIT'), 'BOTTLE', '瓶', 50);

-- 入库来源
INSERT INTO sys_dict_item (dict_type_id, item_code, item_label, sort_order)
VALUES
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'INBOUND_SOURCE'), '1', '采购', 10),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'INBOUND_SOURCE'), '2', '捐赠', 20);

-- 志愿岗位
INSERT INTO sys_dict_item (dict_type_id, item_code, item_label, sort_order)
VALUES
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'VOLUNTEER_POST'), 'RESCUE', '救助', 10),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'VOLUNTEER_POST'), 'CARE', '养护', 20),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'VOLUNTEER_POST'), 'VISIT', '家访与回访', 30),
    ((SELECT id FROM sys_dict_type WHERE dict_code = 'VOLUNTEER_POST'), 'WAREHOUSE', '物资', 40);

COMMIT;

