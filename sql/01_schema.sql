-- D1-A 第一次建表。仅用于已授权且确认空置的 animal_rescue_system。
-- 请在 MySQL 客户端遇错即停。DDL 隐式提交。失败时保留现场并核对已创建对象。
-- 外键采用 InnoDB 默认 RESTRICT/NO ACTION。创建顺序已按被引用表在前排列。
SET NAMES utf8mb4;
USE `animal_rescue_system`;

-- 01 用户账号
CREATE TABLE `sys_user` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `username` VARCHAR(50) NOT NULL COMMENT '登录账号',
    `password_hash` VARCHAR(255) NOT NULL COMMENT 'BCrypt密码哈希',
    `nickname` VARCHAR(50) NOT NULL COMMENT '昵称',
    `phone` VARCHAR(20) NULL COMMENT '电话',
    `email` VARCHAR(100) NULL COMMENT '邮箱',
    `avatar` VARCHAR(500) NULL COMMENT '头像路径',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '0禁用，1正常',
    `last_login_time` DATETIME(3) NULL COMMENT '最后登录',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_user_username` (`username`),
    CONSTRAINT `ck_sys_user_status_domain` CHECK (status IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '用户账号';

-- 02 实名信息
CREATE TABLE `sys_user_identity` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `user_id` BIGINT NOT NULL COMMENT '用户',
    `real_name` VARCHAR(50) NOT NULL COMMENT '姓名',
    `id_card_encrypted` VARBINARY(255) NOT NULL COMMENT '加密证件号',
    `id_card_digest` CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'HMAC唯一校验值',
    `bound_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '绑定',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    `cipher_key_version` SMALLINT UNSIGNED NOT NULL COMMENT '加密密钥版本，密钥留在数据库之外',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_user_identity_user_id` (`user_id`),
    UNIQUE KEY `uk_sys_user_identity_id_card_digest` (`id_card_digest`),
    CONSTRAINT `fk_sys_user_identity_user_id` FOREIGN KEY (`user_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_sys_user_identity_cipher_envelope` CHECK (OCTET_LENGTH(id_card_encrypted) >= 29 AND cipher_key_version > 0),
    CONSTRAINT `ck_sys_user_identity_digest_hex` CHECK (OCTET_LENGTH(id_card_digest) = 64
            AND id_card_digest = LOWER(id_card_digest) AND UNHEX(id_card_digest) IS NOT NULL)
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '实名信息';

-- 03 角色
CREATE TABLE `sys_role` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `role_code` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '角色编码',
    `role_name` VARCHAR(50) NOT NULL COMMENT '名称',
    `description` VARCHAR(255) NULL COMMENT '说明',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_role_role_code` (`role_code`),
    CONSTRAINT `ck_sys_role_status_domain` CHECK (status IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '角色';

-- 04 权限
CREATE TABLE `sys_permission` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `permission_code` VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '权限编码',
    `permission_name` VARCHAR(100) NOT NULL COMMENT '名称',
    `module_code` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '所属模块',
    `description` VARCHAR(255) NULL COMMENT '说明',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_permission_permission_code` (`permission_code`),
    CONSTRAINT `ck_sys_permission_status_domain` CHECK (status IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '权限';

-- 05 用户角色关联
CREATE TABLE `sys_user_role` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `user_id` BIGINT NOT NULL COMMENT '用户',
    `role_id` BIGINT NOT NULL COMMENT '角色',
    `granted_by` BIGINT NULL COMMENT '授权人，系统授权可空',
    `granted_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '授权时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_user_role_user_role` (`user_id`, `role_id`),
    KEY `ix_sys_user_role_ref_granted_by` (`granted_by`),
    KEY `ix_sys_user_role_ref_role_id` (`role_id`),
    CONSTRAINT `fk_sys_user_role_user_id` FOREIGN KEY (`user_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_sys_user_role_granted_by` FOREIGN KEY (`granted_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_sys_user_role_role_id` FOREIGN KEY (`role_id`)
        REFERENCES `sys_role` (`id`)
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '用户角色关联';

-- 06 角色权限关联
CREATE TABLE `sys_role_permission` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `role_id` BIGINT NOT NULL COMMENT '角色',
    `permission_id` BIGINT NOT NULL COMMENT '权限',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_role_permission_role_permission` (`role_id`, `permission_id`),
    KEY `ix_sys_role_permission_ref_permission_id` (`permission_id`),
    CONSTRAINT `fk_sys_role_permission_role_id` FOREIGN KEY (`role_id`)
        REFERENCES `sys_role` (`id`),
    CONSTRAINT `fk_sys_role_permission_permission_id` FOREIGN KEY (`permission_id`)
        REFERENCES `sys_permission` (`id`)
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '角色权限关联';

-- 07 字典类型
CREATE TABLE `sys_dict_type` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `dict_code` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '类型编码',
    `dict_name` VARCHAR(100) NOT NULL COMMENT '类型名称',
    `description` VARCHAR(255) NULL COMMENT '说明',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_dict_type_dict_code` (`dict_code`),
    CONSTRAINT `ck_sys_dict_type_status_domain` CHECK (status IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '字典类型';

-- 08 字典数据
CREATE TABLE `sys_dict_item` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `dict_type_id` BIGINT NOT NULL COMMENT '字典类型',
    `item_code` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '字典项编码',
    `item_label` VARCHAR(100) NOT NULL COMMENT '显示名称',
    `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_dict_item_type_code` (`dict_type_id`, `item_code`),
    KEY `ix_sys_dict_item_display_order` (`dict_type_id`, `status`, `sort_order`),
    CONSTRAINT `fk_sys_dict_item_dict_type_id` FOREIGN KEY (`dict_type_id`)
        REFERENCES `sys_dict_type` (`id`),
    CONSTRAINT `ck_sys_dict_item_status_domain` CHECK (status IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '字典数据';

-- 09 公告
CREATE TABLE `sys_notice` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `title` VARCHAR(200) NOT NULL COMMENT '标题',
    `content` TEXT NOT NULL COMMENT '正文',
    `notice_type` VARCHAR(50) NOT NULL COMMENT '类型',
    `publisher_id` BIGINT NOT NULL COMMENT '发布人',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '草稿、发布、下架',
    `published_at` DATETIME(3) NULL COMMENT '发布时间',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    PRIMARY KEY (`id`),
    KEY `ix_sys_notice_published` (`status`, `published_at`),
    KEY `ix_sys_notice_ref_publisher_id` (`publisher_id`),
    CONSTRAINT `fk_sys_notice_publisher_id` FOREIGN KEY (`publisher_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_sys_notice_status_domain` CHECK (status IN (0, 1, 2)),
    CONSTRAINT `ck_sys_notice_publication` CHECK (status <> 1 OR published_at IS NOT NULL)
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '公告';

-- 10 操作日志
CREATE TABLE `sys_operation_log` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `operator_id` BIGINT NULL COMMENT '操作用户',
    `operator_name` VARCHAR(50) NULL COMMENT '账号快照',
    `module_code` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '模块',
    `operation_type` VARCHAR(50) NOT NULL COMMENT '操作类型',
    `business_type` VARCHAR(50) NULL COMMENT '业务类型',
    `business_id` BIGINT NULL COMMENT '业务记录ID',
    `operation_detail` TEXT NULL COMMENT '脱敏内容',
    `result` TINYINT NOT NULL COMMENT '操作结果',
    `operated_at` DATETIME(3) NOT NULL COMMENT '操作时间',
    PRIMARY KEY (`id`),
    KEY `ix_sys_operation_log_module_time` (`module_code`, `operated_at`),
    KEY `ix_sys_operation_log_business` (`business_type`, `business_id`),
    KEY `ix_sys_operation_log_ref_operator_id` (`operator_id`),
    CONSTRAINT `fk_sys_operation_log_operator_id` FOREIGN KEY (`operator_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_sys_operation_log_result_domain` CHECK (result IN (0, 1)),
    CONSTRAINT `ck_sys_operation_log_business_pair` CHECK ((business_id IS NULL) = (business_type IS NULL))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '操作日志';

-- 11 志愿者申请
CREATE TABLE `vol_application` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `application_no` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '申请编号',
    `user_id` BIGINT NOT NULL COMMENT '申请人',
    `application_reason` TEXT NOT NULL COMMENT '申请原因',
    `service_experience` TEXT NULL COMMENT '服务经验',
    `status` TINYINT NOT NULL COMMENT '0待审、1通过、2驳回',
    `reviewer_id` BIGINT NULL COMMENT '审核人',
    `review_comment` VARCHAR(500) NULL COMMENT '审核意见',
    `reviewed_at` DATETIME(3) NULL COMMENT '审核时间',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '申请时间',
    `pending_user_id` BIGINT GENERATED ALWAYS AS (CASE WHEN status = 0 THEN user_id ELSE NULL END) STORED COMMENT '待审时占用用户唯一位',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_vol_application_application_no` (`application_no`),
    UNIQUE KEY `uk_vol_application_pending_user_id` (`pending_user_id`),
    UNIQUE KEY `uk_vol_application_id_user` (`id`, `user_id`),
    KEY `ix_vol_application_user_time` (`user_id`, `created_at`),
    KEY `ix_vol_application_review_queue` (`status`, `created_at`),
    KEY `ix_vol_application_ref_reviewer_id` (`reviewer_id`),
    CONSTRAINT `fk_vol_application_user_id` FOREIGN KEY (`user_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_vol_application_reviewer_id` FOREIGN KEY (`reviewer_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_vol_application_status_domain` CHECK (status IN (0, 1, 2)),
    CONSTRAINT `ck_vol_application_review_fields` CHECK ((status = 0 AND reviewer_id IS NULL AND reviewed_at IS NULL)
            OR (status IN (1, 2) AND reviewer_id IS NOT NULL AND reviewed_at IS NOT NULL)),
    CONSTRAINT `ck_vol_application_rejection_reason` CHECK (status <> 2 OR (review_comment IS NOT NULL AND CHAR_LENGTH(TRIM(review_comment)) > 0))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '志愿者申请';

-- 12 志愿者档案
CREATE TABLE `vol_profile` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `volunteer_no` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '志愿者编号',
    `user_id` BIGINT NOT NULL COMMENT '用户',
    `application_id` BIGINT NOT NULL COMMENT '最近通过申请',
    `joined_at` DATETIME(3) NOT NULL COMMENT '首次加入',
    `status` TINYINT NOT NULL COMMENT '0资格取消、1正常',
    `revoked_at` DATETIME(3) NULL COMMENT '取消时间',
    `revoke_reason` VARCHAR(500) NULL COMMENT '取消原因',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_vol_profile_volunteer_no` (`volunteer_no`),
    UNIQUE KEY `uk_vol_profile_user_id` (`user_id`),
    KEY `ix_vol_profile_ref_application_user` (`application_id`, `user_id`),
    CONSTRAINT `fk_vol_profile_user_id` FOREIGN KEY (`user_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_vol_profile_application_user` FOREIGN KEY (`application_id`, `user_id`)
        REFERENCES `vol_application` (`id`, `user_id`),
    CONSTRAINT `ck_vol_profile_status_domain` CHECK (status IN (0, 1)),
    CONSTRAINT `ck_vol_profile_revocation_fields` CHECK ((status = 1 AND revoked_at IS NULL AND revoke_reason IS NULL)
            OR (status = 0 AND revoked_at IS NOT NULL AND revoke_reason IS NOT NULL AND CHAR_LENGTH(TRIM(revoke_reason)) > 0))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '志愿者档案';

-- 13 救助建档申请
CREATE TABLE `ani_rescue_application` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `application_no` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '申请编号',
    `applicant_id` BIGINT NOT NULL COMMENT '提交人',
    `animal_name` VARCHAR(50) NOT NULL COMMENT '动物名称',
    `species_id` BIGINT NOT NULL COMMENT '种类',
    `breed_id` BIGINT NULL COMMENT '品种',
    `gender` TINYINT NOT NULL COMMENT '性别',
    `estimated_age_months` INT NULL COMMENT '预估月龄',
    `rescue_time` DATETIME(3) NOT NULL COMMENT '救助时间',
    `rescue_location` VARCHAR(255) NOT NULL COMMENT '救助地点',
    `health_description` TEXT NOT NULL COMMENT '初始健康情况',
    `personality` TEXT NULL COMMENT '性格描述',
    `status` TINYINT NOT NULL COMMENT '0待审、1通过、2驳回',
    `reviewer_id` BIGINT NULL COMMENT '审核人',
    `review_comment` VARCHAR(500) NULL COMMENT '审核意见',
    `reviewed_at` DATETIME(3) NULL COMMENT '审核时间',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '提交',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ani_rescue_application_application_no` (`application_no`),
    KEY `ix_ani_rescue_application_review_queue` (`status`, `created_at`),
    KEY `ix_ani_rescue_application_ref_species_id` (`species_id`),
    KEY `ix_ani_rescue_application_ref_breed_id` (`breed_id`),
    KEY `ix_ani_rescue_application_ref_applicant_id` (`applicant_id`),
    KEY `ix_ani_rescue_application_ref_reviewer_id` (`reviewer_id`),
    CONSTRAINT `fk_ani_rescue_application_species_id` FOREIGN KEY (`species_id`)
        REFERENCES `sys_dict_item` (`id`),
    CONSTRAINT `fk_ani_rescue_application_breed_id` FOREIGN KEY (`breed_id`)
        REFERENCES `sys_dict_item` (`id`),
    CONSTRAINT `fk_ani_rescue_application_applicant_id` FOREIGN KEY (`applicant_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_ani_rescue_application_reviewer_id` FOREIGN KEY (`reviewer_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_ani_rescue_application_gender_domain` CHECK (gender IN (0, 1, 2)),
    CONSTRAINT `ck_ani_rescue_application_age` CHECK (estimated_age_months IS NULL OR estimated_age_months >= 0),
    CONSTRAINT `ck_ani_rescue_application_status_domain` CHECK (status IN (0, 1, 2)),
    CONSTRAINT `ck_ani_rescue_application_review_fields` CHECK ((status = 0 AND reviewer_id IS NULL AND reviewed_at IS NULL)
            OR (status IN (1, 2) AND reviewer_id IS NOT NULL AND reviewed_at IS NOT NULL)),
    CONSTRAINT `ck_ani_rescue_application_rejection_reason` CHECK (status <> 2 OR (review_comment IS NOT NULL AND CHAR_LENGTH(TRIM(review_comment)) > 0))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '救助建档申请';

-- 14 正式动物档案
CREATE TABLE `ani_animal` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `animal_no` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '唯一动物编号',
    `rescue_application_id` BIGINT NOT NULL COMMENT '来源建档申请',
    `animal_name` VARCHAR(50) NOT NULL COMMENT '名称',
    `species_id` BIGINT NOT NULL COMMENT '种类',
    `breed_id` BIGINT NULL COMMENT '品种',
    `gender` TINYINT NOT NULL COMMENT '性别',
    `estimated_age_months` INT NULL COMMENT '建档时月龄',
    `rescue_time` DATETIME(3) NOT NULL COMMENT '救助时间',
    `rescue_location` VARCHAR(255) NOT NULL COMMENT '救助地点',
    `health_description` TEXT NULL COMMENT '初始健康情况',
    `personality` TEXT NULL COMMENT '性格',
    `status` TINYINT NOT NULL COMMENT '0救治、1待领养、2已领养、3离世',
    `created_by` BIGINT NOT NULL COMMENT '建档管理员',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ani_animal_animal_no` (`animal_no`),
    UNIQUE KEY `uk_ani_animal_rescue_application_id` (`rescue_application_id`),
    UNIQUE KEY `uk_ani_animal_id_application` (`id`, `rescue_application_id`),
    KEY `ix_ani_animal_status_species_date` (`status`, `species_id`, `rescue_time`),
    KEY `ix_ani_animal_breed_status_date` (`breed_id`, `status`, `rescue_time`),
    KEY `ix_ani_animal_ref_species_id` (`species_id`),
    KEY `ix_ani_animal_ref_created_by` (`created_by`),
    CONSTRAINT `fk_ani_animal_species_id` FOREIGN KEY (`species_id`)
        REFERENCES `sys_dict_item` (`id`),
    CONSTRAINT `fk_ani_animal_breed_id` FOREIGN KEY (`breed_id`)
        REFERENCES `sys_dict_item` (`id`),
    CONSTRAINT `fk_ani_animal_created_by` FOREIGN KEY (`created_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_ani_animal_rescue_application_id` FOREIGN KEY (`rescue_application_id`)
        REFERENCES `ani_rescue_application` (`id`),
    CONSTRAINT `ck_ani_animal_gender_domain` CHECK (gender IN (0, 1, 2)),
    CONSTRAINT `ck_ani_animal_age` CHECK (estimated_age_months IS NULL OR estimated_age_months >= 0),
    CONSTRAINT `ck_ani_animal_status_domain` CHECK (status IN (0, 1, 2, 3))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '正式动物档案';

-- 15 动物照片
CREATE TABLE `ani_photo` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `rescue_application_id` BIGINT NULL COMMENT '建档申请',
    `animal_id` BIGINT NULL COMMENT '正式动物（至少一个）',
    `file_path` VARCHAR(500) NOT NULL COMMENT '受控路径',
    `file_name` VARCHAR(255) NOT NULL COMMENT '原始文件名',
    `file_size` BIGINT NOT NULL COMMENT '文件大小',
    `is_cover` TINYINT NOT NULL COMMENT '是否封面',
    `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序',
    `uploaded_by` BIGINT NOT NULL COMMENT '上传人',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '上传时间',
    PRIMARY KEY (`id`),
    KEY `ix_ani_photo_animal_order` (`animal_id`, `sort_order`),
    KEY `ix_ani_photo_ref_rescue_application_id` (`rescue_application_id`),
    KEY `ix_ani_photo_ref_uploaded_by` (`uploaded_by`),
    KEY `ix_ani_photo_ref_animal_source` (`animal_id`, `rescue_application_id`),
    CONSTRAINT `fk_ani_photo_rescue_application_id` FOREIGN KEY (`rescue_application_id`)
        REFERENCES `ani_rescue_application` (`id`),
    CONSTRAINT `fk_ani_photo_animal_id` FOREIGN KEY (`animal_id`)
        REFERENCES `ani_animal` (`id`),
    CONSTRAINT `fk_ani_photo_uploaded_by` FOREIGN KEY (`uploaded_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_ani_photo_animal_source` FOREIGN KEY (`animal_id`, `rescue_application_id`)
        REFERENCES `ani_animal` (`id`, `rescue_application_id`),
    CONSTRAINT `ck_ani_photo_owner` CHECK (rescue_application_id IS NOT NULL OR animal_id IS NOT NULL),
    CONSTRAINT `ck_ani_photo_size` CHECK (file_size > 0),
    CONSTRAINT `ck_ani_photo_is_cover_domain` CHECK (is_cover IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '动物照片';

-- 16 健康医疗记录
CREATE TABLE `ani_medical` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `medical_no` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '记录编号',
    `animal_id` BIGINT NOT NULL COMMENT '动物',
    `medical_type` VARCHAR(30) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '医疗类别',
    `vaccine_type_id` BIGINT NULL COMMENT '疫苗类型',
    `medical_time` DATETIME(3) NOT NULL COMMENT '医疗时间',
    `medical_title` VARCHAR(100) NOT NULL COMMENT '事项名称',
    `medical_description` TEXT NOT NULL COMMENT '详细情况',
    `hospital_name` VARCHAR(100) NULL COMMENT '医疗机构',
    `treatment_result` TEXT NULL COMMENT '治疗结果',
    `next_due_date` DATE NULL COMMENT '下次到期日期',
    `submitted_by` BIGINT NOT NULL COMMENT '提交人',
    `status` TINYINT NOT NULL COMMENT '0待审、1通过、2驳回',
    `reviewer_id` BIGINT NULL COMMENT '审核人',
    `review_comment` VARCHAR(500) NULL COMMENT '审核意见',
    `reviewed_at` DATETIME(3) NULL COMMENT '审核时间',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ani_medical_medical_no` (`medical_no`),
    KEY `ix_ani_medical_animal_history` (`animal_id`, `status`, `medical_time`),
    KEY `ix_ani_medical_review_queue` (`status`, `created_at`),
    KEY `ix_ani_medical_ref_vaccine_type_id` (`vaccine_type_id`),
    KEY `ix_ani_medical_ref_submitted_by` (`submitted_by`),
    KEY `ix_ani_medical_ref_reviewer_id` (`reviewer_id`),
    CONSTRAINT `fk_ani_medical_animal_id` FOREIGN KEY (`animal_id`)
        REFERENCES `ani_animal` (`id`),
    CONSTRAINT `fk_ani_medical_vaccine_type_id` FOREIGN KEY (`vaccine_type_id`)
        REFERENCES `sys_dict_item` (`id`),
    CONSTRAINT `fk_ani_medical_submitted_by` FOREIGN KEY (`submitted_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_ani_medical_reviewer_id` FOREIGN KEY (`reviewer_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_ani_medical_status_domain` CHECK (status IN (0, 1, 2)),
    CONSTRAINT `ck_ani_medical_review_fields` CHECK ((status = 0 AND reviewer_id IS NULL AND reviewed_at IS NULL)
            OR (status IN (1, 2) AND reviewer_id IS NOT NULL AND reviewed_at IS NOT NULL)),
    CONSTRAINT `ck_ani_medical_rejection_reason` CHECK (status <> 2 OR (review_comment IS NOT NULL AND CHAR_LENGTH(TRIM(review_comment)) > 0)),
    CONSTRAINT `ck_ani_medical_medical_type` CHECK (medical_type IN ('VACCINE', 'DEWORMING', 'STERILIZATION', 'TREATMENT'))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '健康医疗记录';

-- 17 医疗附件
CREATE TABLE `ani_medical_attachment` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `medical_id` BIGINT NOT NULL COMMENT '医疗记录',
    `file_name` VARCHAR(255) NOT NULL COMMENT '文件名',
    `file_path` VARCHAR(500) NOT NULL COMMENT '文件路径',
    `file_type` VARCHAR(50) NOT NULL COMMENT '类型',
    `file_size` BIGINT NOT NULL COMMENT '大小',
    `uploaded_by` BIGINT NOT NULL COMMENT '上传人',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '上传时间',
    PRIMARY KEY (`id`),
    KEY `ix_ani_medical_attachment_ref_medical_id` (`medical_id`),
    KEY `ix_ani_medical_attachment_ref_uploaded_by` (`uploaded_by`),
    CONSTRAINT `fk_ani_medical_attachment_medical_id` FOREIGN KEY (`medical_id`)
        REFERENCES `ani_medical` (`id`),
    CONSTRAINT `fk_ani_medical_attachment_uploaded_by` FOREIGN KEY (`uploaded_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_ani_medical_attachment_size` CHECK (file_size > 0)
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '医疗附件';

-- 18 日常养护
CREATE TABLE `ani_daily_care` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `animal_id` BIGINT NOT NULL COMMENT '动物',
    `volunteer_id` BIGINT NOT NULL COMMENT '记录人用户ID',
    `care_time` DATETIME(3) NOT NULL COMMENT '养护时间',
    `feeding_status` VARCHAR(100) NULL COMMENT '饮食',
    `mental_status` VARCHAR(100) NULL COMMENT '精神状态',
    `health_observation` TEXT NULL COMMENT '健康观察',
    `care_content` TEXT NOT NULL COMMENT '养护内容',
    `is_abnormal` TINYINT NOT NULL COMMENT '是否异常',
    `abnormal_description` TEXT NULL COMMENT '异常描述',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    PRIMARY KEY (`id`),
    KEY `ix_ani_daily_care_animal_time` (`animal_id`, `care_time`),
    KEY `ix_ani_daily_care_volunteer_time` (`volunteer_id`, `care_time`),
    CONSTRAINT `fk_ani_daily_care_animal_id` FOREIGN KEY (`animal_id`)
        REFERENCES `ani_animal` (`id`),
    CONSTRAINT `fk_ani_daily_care_volunteer_id` FOREIGN KEY (`volunteer_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_ani_daily_care_is_abnormal_domain` CHECK (is_abnormal IN (0, 1)),
    CONSTRAINT `ck_ani_daily_care_abnormal_detail` CHECK (is_abnormal = 0 OR (abnormal_description IS NOT NULL AND CHAR_LENGTH(TRIM(abnormal_description)) > 0))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '日常养护';

-- 19 动物状态历史
CREATE TABLE `ani_status_log` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `animal_id` BIGINT NOT NULL COMMENT '动物',
    `previous_status` TINYINT NULL COMMENT '原状态，初建可空',
    `new_status` TINYINT NOT NULL COMMENT '新状态',
    `change_reason` VARCHAR(500) NOT NULL COMMENT '变更原因',
    `business_type` VARCHAR(50) NULL COMMENT '关联业务类型',
    `business_id` BIGINT NULL COMMENT '关联业务ID',
    `operator_id` BIGINT NULL COMMENT '操作人',
    `changed_at` DATETIME(3) NOT NULL COMMENT '变更时间',
    PRIMARY KEY (`id`),
    KEY `ix_ani_status_log_animal_time` (`animal_id`, `changed_at`),
    KEY `ix_ani_status_log_ref_operator_id` (`operator_id`),
    CONSTRAINT `fk_ani_status_log_animal_id` FOREIGN KEY (`animal_id`)
        REFERENCES `ani_animal` (`id`),
    CONSTRAINT `fk_ani_status_log_operator_id` FOREIGN KEY (`operator_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_ani_status_log_previous_status_domain` CHECK (previous_status IN (0, 1, 2, 3)),
    CONSTRAINT `ck_ani_status_log_new_status_domain` CHECK (new_status IN (0, 1, 2, 3)),
    CONSTRAINT `ck_ani_status_log_status_change` CHECK ((previous_status IS NULL AND new_status = 0)
            OR (previous_status IS NOT NULL AND ((previous_status = 0 AND new_status IN (1, 3))
                OR (previous_status = 1 AND new_status IN (0, 2, 3)) OR (previous_status = 2 AND new_status IN (0, 3))))),
    CONSTRAINT `ck_ani_status_log_business_pair` CHECK ((business_id IS NULL) = (business_type IS NULL))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '动物状态历史';

-- 20 领养申请
CREATE TABLE `adp_application` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `application_no` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '申请编号',
    `animal_id` BIGINT NOT NULL COMMENT '动物',
    `applicant_id` BIGINT NOT NULL COMMENT '申请人',
    `previous_application_id` BIGINT NULL COMMENT '上一被驳回申请',
    `real_name` VARCHAR(50) NOT NULL COMMENT '姓名快照',
    `phone` VARCHAR(20) NOT NULL COMMENT '联系方式',
    `address` VARCHAR(500) NOT NULL COMMENT '居住地址',
    `living_environment` TEXT NOT NULL COMMENT '居住环境',
    `pet_experience` TEXT NOT NULL COMMENT '养宠经验',
    `adoption_reason` TEXT NOT NULL COMMENT '领养原因',
    `commitment` TEXT NOT NULL COMMENT '承诺',
    `status` TINYINT NOT NULL COMMENT '申请状态',
    `finish_reason` VARCHAR(500) NULL COMMENT '结束原因',
    `finished_at` DATETIME(3) NULL COMMENT '结束时间',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '申请',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    `active_animal_id` BIGINT GENERATED ALWAYS AS (CASE WHEN status IN (0, 1, 2, 3) THEN animal_id ELSE NULL END) STORED COMMENT '有效申请占用动物唯一位',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_adp_application_application_no` (`application_no`),
    UNIQUE KEY `uk_adp_application_id_animal_applicant` (`id`, `animal_id`, `applicant_id`),
    UNIQUE KEY `uk_adp_application_active_animal_id` (`active_animal_id`),
    KEY `ix_adp_application_applicant_time` (`applicant_id`, `created_at`),
    KEY `ix_adp_application_animal_status` (`animal_id`, `status`),
    KEY `ix_adp_application_review_queue` (`status`, `created_at`),
    KEY `ix_adp_application_ref_previous_owner` (`previous_application_id`, `animal_id`, `applicant_id`),
    CONSTRAINT `fk_adp_application_animal_id` FOREIGN KEY (`animal_id`)
        REFERENCES `ani_animal` (`id`),
    CONSTRAINT `fk_adp_application_applicant_id` FOREIGN KEY (`applicant_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_adp_application_previous_owner` FOREIGN KEY (`previous_application_id`, `animal_id`, `applicant_id`)
        REFERENCES `adp_application` (`id`, `animal_id`, `applicant_id`),
    CONSTRAINT `ck_adp_application_status_domain` CHECK (status IN (0, 1, 2, 3, 4, 5, 6, 7)),
    CONSTRAINT `ck_adp_application_finished_time` CHECK ((status IN (0, 1, 2, 3) AND finished_at IS NULL)
            OR (status IN (4, 5, 6, 7) AND finished_at IS NOT NULL)),
    CONSTRAINT `ck_adp_application_finish_reason` CHECK (status NOT IN (5, 7) OR (finish_reason IS NOT NULL AND CHAR_LENGTH(TRIM(finish_reason)) > 0))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '领养申请';

-- 22 家访任务
CREATE TABLE `adp_home_visit` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `application_id` BIGINT NOT NULL COMMENT '领养申请',
    `volunteer_id` BIGINT NULL COMMENT '执行人，未分配可空',
    `assigned_by` BIGINT NOT NULL COMMENT '分配管理员',
    `scheduled_at` DATETIME(3) NOT NULL COMMENT '计划时间',
    `visit_at` DATETIME(3) NULL COMMENT '实际时间',
    `visit_content` TEXT NULL COMMENT '家访记录',
    `environment_evaluation` TEXT NULL COMMENT '环境评价',
    `visit_result` TINYINT NULL COMMENT '建议结果',
    `status` TINYINT NOT NULL COMMENT '任务状态',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    `executed_by` BIGINT NULL COMMENT '实际执行人，允许记录获准代办的管理员',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_adp_home_visit_id_application` (`id`, `application_id`),
    KEY `ix_adp_home_visit_assignee_queue` (`volunteer_id`, `status`, `scheduled_at`),
    KEY `ix_adp_home_visit_ref_application_id` (`application_id`),
    KEY `ix_adp_home_visit_ref_assigned_by` (`assigned_by`),
    KEY `ix_adp_home_visit_ref_executed_by` (`executed_by`),
    CONSTRAINT `fk_adp_home_visit_application_id` FOREIGN KEY (`application_id`)
        REFERENCES `adp_application` (`id`),
    CONSTRAINT `fk_adp_home_visit_volunteer_id` FOREIGN KEY (`volunteer_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_adp_home_visit_assigned_by` FOREIGN KEY (`assigned_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_adp_home_visit_executed_by` FOREIGN KEY (`executed_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_adp_home_visit_status_domain` CHECK (status IN (0, 1, 2, 3, 4, 5)),
    CONSTRAINT `ck_adp_home_visit_executed_fields` CHECK (status NOT IN (2, 3, 4) OR (executed_by IS NOT NULL AND visit_at IS NOT NULL)),
    CONSTRAINT `ck_adp_home_visit_visit_result_domain` CHECK (visit_result IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '家访任务';

-- 21 领养审批历史
CREATE TABLE `adp_review` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `application_id` BIGINT NOT NULL COMMENT '申请',
    `review_stage` TINYINT NOT NULL COMMENT '初审、家访复核、协议登记',
    `reviewer_id` BIGINT NOT NULL COMMENT '审批管理员',
    `review_result` TINYINT NOT NULL COMMENT '通过或驳回',
    `review_comment` TEXT NOT NULL COMMENT '审批意见',
    `reviewed_at` DATETIME(3) NOT NULL COMMENT '审核时间',
    `home_visit_id` BIGINT NULL COMMENT '家访复核关联的同一申请任务',
    PRIMARY KEY (`id`),
    KEY `ix_adp_review_application_history` (`application_id`, `review_stage`, `reviewed_at`),
    KEY `ix_adp_review_ref_reviewer_id` (`reviewer_id`),
    KEY `ix_adp_review_ref_home_visit_application` (`home_visit_id`, `application_id`),
    CONSTRAINT `fk_adp_review_application_id` FOREIGN KEY (`application_id`)
        REFERENCES `adp_application` (`id`),
    CONSTRAINT `fk_adp_review_reviewer_id` FOREIGN KEY (`reviewer_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_adp_review_home_visit_application` FOREIGN KEY (`home_visit_id`, `application_id`)
        REFERENCES `adp_home_visit` (`id`, `application_id`),
    CONSTRAINT `ck_adp_review_review_stage_domain` CHECK (review_stage IN (1, 2, 3)),
    CONSTRAINT `ck_adp_review_review_result_domain` CHECK (review_result IN (0, 1)),
    CONSTRAINT `ck_adp_review_comment` CHECK (CHAR_LENGTH(TRIM(review_comment)) > 0),
    CONSTRAINT `ck_adp_review_home_visit_stage` CHECK ((home_visit_id IS NULL OR review_stage = 2)
            AND (review_stage <> 2 OR review_result <> 1 OR home_visit_id IS NOT NULL))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '领养审批历史';

-- 23 正式领养关系
CREATE TABLE `adp_relation` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `relation_no` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '关系编号',
    `application_id` BIGINT NOT NULL COMMENT '来源申请',
    `animal_id` BIGINT NOT NULL COMMENT '动物',
    `adopter_id` BIGINT NOT NULL COMMENT '领养人',
    `agreement_no` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '协议编号',
    `agreement_date` DATE NOT NULL COMMENT '协议登记日期',
    `adopted_at` DATETIME(3) NOT NULL COMMENT '正式领养时间',
    `status` TINYINT NOT NULL COMMENT '有效、退养、离世终止',
    `end_reason` TEXT NULL COMMENT '终止原因',
    `ended_at` DATETIME(3) NULL COMMENT '终止时间',
    `created_by` BIGINT NOT NULL COMMENT '经办管理员',
    `active_animal_id` BIGINT GENERATED ALWAYS AS (CASE WHEN status = 1 THEN animal_id ELSE NULL END) STORED COMMENT '有效领养关系占用动物唯一位',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_adp_relation_relation_no` (`relation_no`),
    UNIQUE KEY `uk_adp_relation_application_id` (`application_id`),
    UNIQUE KEY `uk_adp_relation_agreement_no` (`agreement_no`),
    UNIQUE KEY `uk_adp_relation_active_animal_id` (`active_animal_id`),
    KEY `ix_adp_relation_adopter_status` (`adopter_id`, `status`),
    KEY `ix_adp_relation_ref_created_by` (`created_by`),
    KEY `ix_adp_relation_ref_animal_id` (`animal_id`),
    KEY `ix_adp_relation_ref_application_match` (`application_id`, `animal_id`, `adopter_id`),
    CONSTRAINT `fk_adp_relation_adopter_id` FOREIGN KEY (`adopter_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_adp_relation_created_by` FOREIGN KEY (`created_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_adp_relation_animal_id` FOREIGN KEY (`animal_id`)
        REFERENCES `ani_animal` (`id`),
    CONSTRAINT `fk_adp_relation_application_match` FOREIGN KEY (`application_id`, `animal_id`, `adopter_id`)
        REFERENCES `adp_application` (`id`, `animal_id`, `applicant_id`),
    CONSTRAINT `ck_adp_relation_status_domain` CHECK (status IN (1, 2, 3)),
    CONSTRAINT `ck_adp_relation_closure` CHECK ((status = 1 AND ended_at IS NULL AND end_reason IS NULL)
            OR (status IN (2, 3) AND ended_at IS NOT NULL AND end_reason IS NOT NULL AND CHAR_LENGTH(TRIM(end_reason)) > 0))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '正式领养关系';

-- 24 回访计划及记录
CREATE TABLE `adp_followup` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `relation_id` BIGINT NOT NULL COMMENT '领养关系',
    `volunteer_id` BIGINT NULL COMMENT '执行人',
    `assigned_by` BIGINT NOT NULL COMMENT '安排管理员',
    `planned_date` DATE NOT NULL COMMENT '计划日期',
    `actual_date` DATE NULL COMMENT '实际日期',
    `animal_condition` TEXT NULL COMMENT '生活及健康情况',
    `followup_content` TEXT NULL COMMENT '详细记录',
    `is_abnormal` TINYINT NOT NULL COMMENT '是否异常',
    `abnormal_description` TEXT NULL COMMENT '异常说明',
    `status` TINYINT NOT NULL COMMENT '任务状态',
    `reviewer_id` BIGINT NULL COMMENT '审核人',
    `review_comment` TEXT NULL COMMENT '审核意见',
    `reviewed_at` DATETIME(3) NULL COMMENT '审核时间',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    `executed_by` BIGINT NULL COMMENT '实际执行人，允许记录获准代办的管理员',
    PRIMARY KEY (`id`),
    KEY `ix_adp_followup_assignee_queue` (`volunteer_id`, `status`, `planned_date`),
    KEY `ix_adp_followup_relation_plan` (`relation_id`, `planned_date`),
    KEY `ix_adp_followup_ref_assigned_by` (`assigned_by`),
    KEY `ix_adp_followup_ref_executed_by` (`executed_by`),
    KEY `ix_adp_followup_ref_reviewer_id` (`reviewer_id`),
    CONSTRAINT `fk_adp_followup_volunteer_id` FOREIGN KEY (`volunteer_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_adp_followup_assigned_by` FOREIGN KEY (`assigned_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_adp_followup_executed_by` FOREIGN KEY (`executed_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_adp_followup_relation_id` FOREIGN KEY (`relation_id`)
        REFERENCES `adp_relation` (`id`),
    CONSTRAINT `fk_adp_followup_reviewer_id` FOREIGN KEY (`reviewer_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_adp_followup_status_domain` CHECK (status IN (0, 1, 2, 3, 4, 5)),
    CONSTRAINT `ck_adp_followup_executed_fields` CHECK (status NOT IN (2, 3, 4) OR (executed_by IS NOT NULL AND actual_date IS NOT NULL)),
    CONSTRAINT `ck_adp_followup_is_abnormal_domain` CHECK (is_abnormal IN (0, 1)),
    CONSTRAINT `ck_adp_followup_abnormal_detail` CHECK (is_abnormal = 0 OR (abnormal_description IS NOT NULL AND CHAR_LENGTH(TRIM(abnormal_description)) > 0)),
    CONSTRAINT `ck_adp_followup_review_fields` CHECK (status NOT IN (3, 4) OR (reviewer_id IS NOT NULL AND reviewed_at IS NOT NULL)),
    CONSTRAINT `ck_adp_followup_rejection_reason` CHECK (status <> 4 OR (review_comment IS NOT NULL AND CHAR_LENGTH(TRIM(review_comment)) > 0))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '回访计划及记录';

-- 25 领养业务附件
CREATE TABLE `adp_attachment` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `application_id` BIGINT NULL COMMENT '申请',
    `home_visit_id` BIGINT NULL COMMENT '家访',
    `relation_id` BIGINT NULL COMMENT '领养关系',
    `followup_id` BIGINT NULL COMMENT '回访',
    `file_name` VARCHAR(255) NOT NULL COMMENT '原始文件名',
    `file_path` VARCHAR(500) NOT NULL COMMENT '存储路径',
    `file_type` VARCHAR(50) NOT NULL COMMENT '文件类型',
    `file_size` BIGINT NOT NULL COMMENT '大小',
    `uploaded_by` BIGINT NOT NULL COMMENT '上传人',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '上传时间',
    PRIMARY KEY (`id`),
    KEY `ix_adp_attachment_ref_application_id` (`application_id`),
    KEY `ix_adp_attachment_ref_home_visit_id` (`home_visit_id`),
    KEY `ix_adp_attachment_ref_relation_id` (`relation_id`),
    KEY `ix_adp_attachment_ref_followup_id` (`followup_id`),
    KEY `ix_adp_attachment_ref_uploaded_by` (`uploaded_by`),
    CONSTRAINT `fk_adp_attachment_application_id` FOREIGN KEY (`application_id`)
        REFERENCES `adp_application` (`id`),
    CONSTRAINT `fk_adp_attachment_home_visit_id` FOREIGN KEY (`home_visit_id`)
        REFERENCES `adp_home_visit` (`id`),
    CONSTRAINT `fk_adp_attachment_relation_id` FOREIGN KEY (`relation_id`)
        REFERENCES `adp_relation` (`id`),
    CONSTRAINT `fk_adp_attachment_followup_id` FOREIGN KEY (`followup_id`)
        REFERENCES `adp_followup` (`id`),
    CONSTRAINT `fk_adp_attachment_uploaded_by` FOREIGN KEY (`uploaded_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_adp_attachment_one_owner` CHECK (((application_id IS NOT NULL) + (home_visit_id IS NOT NULL)
            + (relation_id IS NOT NULL) + (followup_id IS NOT NULL)) = 1),
    CONSTRAINT `ck_adp_attachment_size` CHECK (file_size > 0)
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '领养业务附件';

-- 26 领养黑名单
CREATE TABLE `adp_blacklist` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `user_id` BIGINT NOT NULL COMMENT '风险账号',
    `reason` TEXT NOT NULL COMMENT '加入原因',
    `status` TINYINT NOT NULL COMMENT '是否生效',
    `created_by` BIGINT NOT NULL COMMENT '登记管理员',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '登记时间',
    `removed_by` BIGINT NULL COMMENT '解除人',
    `removed_at` DATETIME(3) NULL COMMENT '解除时间',
    `remove_reason` TEXT NULL COMMENT '解除原因',
    `active_user_id` BIGINT GENERATED ALWAYS AS (CASE WHEN status = 1 THEN user_id ELSE NULL END) STORED COMMENT '生效名单占用用户唯一位',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_adp_blacklist_active_user_id` (`active_user_id`),
    KEY `ix_adp_blacklist_user_history` (`user_id`, `created_at`),
    KEY `ix_adp_blacklist_ref_created_by` (`created_by`),
    KEY `ix_adp_blacklist_ref_removed_by` (`removed_by`),
    CONSTRAINT `fk_adp_blacklist_user_id` FOREIGN KEY (`user_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_adp_blacklist_created_by` FOREIGN KEY (`created_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_adp_blacklist_removed_by` FOREIGN KEY (`removed_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_adp_blacklist_status_domain` CHECK (status IN (0, 1)),
    CONSTRAINT `ck_adp_blacklist_decision_reason` CHECK (CHAR_LENGTH(TRIM(reason)) > 0),
    CONSTRAINT `ck_adp_blacklist_removal_fields` CHECK ((status = 1 AND removed_by IS NULL AND removed_at IS NULL AND remove_reason IS NULL)
            OR (status = 0 AND removed_by IS NOT NULL AND removed_at IS NOT NULL
                AND remove_reason IS NOT NULL AND CHAR_LENGTH(TRIM(remove_reason)) > 0))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '领养黑名单';

-- 27 物资档案
CREATE TABLE `inv_material` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `material_no` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '物资编号',
    `material_name` VARCHAR(100) NOT NULL COMMENT '名称',
    `category_id` BIGINT NOT NULL COMMENT '分类',
    `unit_id` BIGINT NOT NULL COMMENT '单位',
    `specification` VARCHAR(100) NOT NULL COMMENT '规格',
    `shelf_life_days` INT NULL COMMENT '默认保质期',
    `storage_location` VARCHAR(200) NOT NULL COMMENT '默认存放位置',
    `safety_stock` DECIMAL(12,3) NOT NULL COMMENT '安全库存下限',
    `description` TEXT NULL COMMENT '说明',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态',
    `created_by` BIGINT NOT NULL COMMENT '创建人',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inv_material_material_no` (`material_no`),
    KEY `ix_inv_material_ref_category_id` (`category_id`),
    KEY `ix_inv_material_ref_unit_id` (`unit_id`),
    KEY `ix_inv_material_ref_created_by` (`created_by`),
    CONSTRAINT `fk_inv_material_category_id` FOREIGN KEY (`category_id`)
        REFERENCES `sys_dict_item` (`id`),
    CONSTRAINT `fk_inv_material_unit_id` FOREIGN KEY (`unit_id`)
        REFERENCES `sys_dict_item` (`id`),
    CONSTRAINT `fk_inv_material_created_by` FOREIGN KEY (`created_by`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_inv_material_status_domain` CHECK (status IN (0, 1)),
    CONSTRAINT `ck_inv_material_shelf_life` CHECK (shelf_life_days IS NULL OR shelf_life_days > 0),
    CONSTRAINT `ck_inv_material_safety_stock` CHECK (safety_stock >= 0)
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '物资档案';

-- 29 入库单
CREATE TABLE `inv_inbound` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `inbound_no` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '单号',
    `material_id` BIGINT NOT NULL COMMENT '物资',
    `source_type` TINYINT NOT NULL COMMENT '采购、捐赠',
    `source_description` VARCHAR(255) NOT NULL COMMENT '来源说明',
    `quantity` DECIMAL(12,3) NOT NULL COMMENT '入库数量',
    `production_date` DATE NULL COMMENT '生产',
    `expiry_date` DATE NULL COMMENT '到期日期',
    `storage_location` VARCHAR(200) NOT NULL COMMENT '位置',
    `applicant_id` BIGINT NOT NULL COMMENT '申请人',
    `status` TINYINT NOT NULL COMMENT '0待审、1通过、2驳回',
    `reviewer_id` BIGINT NULL COMMENT '审核人',
    `review_comment` TEXT NULL COMMENT '审核意见',
    `reviewed_at` DATETIME(3) NULL COMMENT '审核时间',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '提交',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inv_inbound_inbound_no` (`inbound_no`),
    UNIQUE KEY `uk_inv_inbound_id_material` (`id`, `material_id`),
    KEY `ix_inv_inbound_review_queue` (`status`, `created_at`),
    KEY `ix_inv_inbound_material_time` (`material_id`, `created_at`),
    KEY `ix_inv_inbound_applicant_time` (`applicant_id`, `created_at`),
    KEY `ix_inv_inbound_ref_reviewer_id` (`reviewer_id`),
    CONSTRAINT `fk_inv_inbound_material_id` FOREIGN KEY (`material_id`)
        REFERENCES `inv_material` (`id`),
    CONSTRAINT `fk_inv_inbound_applicant_id` FOREIGN KEY (`applicant_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_inv_inbound_reviewer_id` FOREIGN KEY (`reviewer_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_inv_inbound_status_domain` CHECK (status IN (0, 1, 2)),
    CONSTRAINT `ck_inv_inbound_review_fields` CHECK ((status = 0 AND reviewer_id IS NULL AND reviewed_at IS NULL)
            OR (status IN (1, 2) AND reviewer_id IS NOT NULL AND reviewed_at IS NOT NULL)),
    CONSTRAINT `ck_inv_inbound_rejection_reason` CHECK (status <> 2 OR (review_comment IS NOT NULL AND CHAR_LENGTH(TRIM(review_comment)) > 0)),
    CONSTRAINT `ck_inv_inbound_separate_reviewer` CHECK (reviewer_id IS NULL OR reviewer_id <> applicant_id),
    CONSTRAINT `ck_inv_inbound_positive_quantity` CHECK (quantity > 0),
    CONSTRAINT `ck_inv_inbound_source_type_domain` CHECK (source_type IN (1, 2)),
    CONSTRAINT `ck_inv_inbound_date_order` CHECK (production_date IS NULL OR expiry_date IS NULL OR expiry_date >= production_date)
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '入库单';

-- 28 库存批次
CREATE TABLE `inv_batch` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `batch_no` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '批次编号',
    `material_id` BIGINT NOT NULL COMMENT '物资',
    `inbound_id` BIGINT NOT NULL COMMENT '来源入库单',
    `initial_quantity` DECIMAL(12,3) NOT NULL COMMENT '初始数量',
    `remaining_quantity` DECIMAL(12,3) NOT NULL COMMENT '余额',
    `production_date` DATE NULL COMMENT '生产',
    `expiry_date` DATE NULL COMMENT '到期日期',
    `storage_location` VARCHAR(200) NOT NULL COMMENT '实际位置',
    `inbound_at` DATETIME(3) NOT NULL COMMENT '入库',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inv_batch_batch_no` (`batch_no`),
    UNIQUE KEY `uk_inv_batch_inbound_id` (`inbound_id`),
    UNIQUE KEY `uk_inv_batch_id_material` (`id`, `material_id`),
    UNIQUE KEY `uk_inv_batch_id_inbound` (`id`, `inbound_id`),
    KEY `ix_inv_batch_pick_order` (`material_id`, `expiry_date`, `inbound_at`, `id`),
    KEY `ix_inv_batch_ref_inbound_material` (`inbound_id`, `material_id`),
    CONSTRAINT `fk_inv_batch_material_id` FOREIGN KEY (`material_id`)
        REFERENCES `inv_material` (`id`),
    CONSTRAINT `fk_inv_batch_inbound_material` FOREIGN KEY (`inbound_id`, `material_id`)
        REFERENCES `inv_inbound` (`id`, `material_id`),
    CONSTRAINT `ck_inv_batch_date_order` CHECK (production_date IS NULL OR expiry_date IS NULL OR expiry_date >= production_date),
    CONSTRAINT `ck_inv_batch_balance` CHECK (initial_quantity > 0 AND remaining_quantity >= 0 AND remaining_quantity <= initial_quantity)
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '库存批次';

-- 30 出库单
CREATE TABLE `inv_outbound` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `outbound_no` VARCHAR(50) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '单号',
    `material_id` BIGINT NOT NULL COMMENT '物资',
    `quantity` DECIMAL(12,3) NOT NULL COMMENT '出库数量',
    `purpose` TEXT NOT NULL COMMENT '用途',
    `recipient_id` BIGINT NOT NULL COMMENT '领用人',
    `applicant_id` BIGINT NOT NULL COMMENT '申请人',
    `outbound_type` TINYINT NOT NULL COMMENT '正常领用、过期处置',
    `target_batch_id` BIGINT NULL COMMENT '处置指定批次',
    `status` TINYINT NOT NULL COMMENT '0待审、1通过、2驳回',
    `reviewer_id` BIGINT NULL COMMENT '审核人',
    `review_comment` TEXT NULL COMMENT '审核意见',
    `reviewed_at` DATETIME(3) NULL COMMENT '审核时间',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '提交',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inv_outbound_outbound_no` (`outbound_no`),
    UNIQUE KEY `uk_inv_outbound_id_material` (`id`, `material_id`),
    KEY `ix_inv_outbound_review_queue` (`status`, `created_at`),
    KEY `ix_inv_outbound_material_time` (`material_id`, `created_at`),
    KEY `ix_inv_outbound_applicant_time` (`applicant_id`, `created_at`),
    KEY `ix_inv_outbound_ref_reviewer_id` (`reviewer_id`),
    KEY `ix_inv_outbound_ref_recipient_id` (`recipient_id`),
    KEY `ix_inv_outbound_ref_target_material` (`target_batch_id`, `material_id`),
    CONSTRAINT `fk_inv_outbound_material_id` FOREIGN KEY (`material_id`)
        REFERENCES `inv_material` (`id`),
    CONSTRAINT `fk_inv_outbound_applicant_id` FOREIGN KEY (`applicant_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_inv_outbound_reviewer_id` FOREIGN KEY (`reviewer_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_inv_outbound_recipient_id` FOREIGN KEY (`recipient_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_inv_outbound_target_material` FOREIGN KEY (`target_batch_id`, `material_id`)
        REFERENCES `inv_batch` (`id`, `material_id`),
    CONSTRAINT `ck_inv_outbound_status_domain` CHECK (status IN (0, 1, 2)),
    CONSTRAINT `ck_inv_outbound_review_fields` CHECK ((status = 0 AND reviewer_id IS NULL AND reviewed_at IS NULL)
            OR (status IN (1, 2) AND reviewer_id IS NOT NULL AND reviewed_at IS NOT NULL)),
    CONSTRAINT `ck_inv_outbound_rejection_reason` CHECK (status <> 2 OR (review_comment IS NOT NULL AND CHAR_LENGTH(TRIM(review_comment)) > 0)),
    CONSTRAINT `ck_inv_outbound_separate_reviewer` CHECK (reviewer_id IS NULL OR reviewer_id <> applicant_id),
    CONSTRAINT `ck_inv_outbound_positive_quantity` CHECK (quantity > 0),
    CONSTRAINT `ck_inv_outbound_outbound_type_domain` CHECK (outbound_type IN (1, 2)),
    CONSTRAINT `ck_inv_outbound_target_batch` CHECK ((outbound_type = 1 AND target_batch_id IS NULL) OR (outbound_type = 2 AND target_batch_id IS NOT NULL))
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '出库单';

-- 31 批次扣减明细
CREATE TABLE `inv_batch_allocation` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `outbound_id` BIGINT NOT NULL COMMENT '出库单',
    `batch_id` BIGINT NOT NULL COMMENT '批次',
    `quantity` DECIMAL(12,3) NOT NULL COMMENT '实际扣减数量',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '扣减时间',
    `material_id` BIGINT NOT NULL COMMENT '物资一致性键',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inv_batch_allocation_outbound_batch` (`outbound_id`, `batch_id`),
    KEY `ix_inv_batch_allocation_ref_outbound_material` (`outbound_id`, `material_id`),
    KEY `ix_inv_batch_allocation_ref_batch_material` (`batch_id`, `material_id`),
    CONSTRAINT `fk_inv_batch_allocation_outbound_material` FOREIGN KEY (`outbound_id`, `material_id`)
        REFERENCES `inv_outbound` (`id`, `material_id`),
    CONSTRAINT `fk_inv_batch_allocation_batch_material` FOREIGN KEY (`batch_id`, `material_id`)
        REFERENCES `inv_batch` (`id`, `material_id`),
    CONSTRAINT `ck_inv_batch_allocation_positive_quantity` CHECK (quantity > 0)
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '批次扣减明细';

-- 32 库存流水
CREATE TABLE `inv_stock_log` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '自增主键',
    `material_id` BIGINT NOT NULL COMMENT '物资',
    `batch_id` BIGINT NOT NULL COMMENT '批次',
    `business_type` VARCHAR(30) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '入库、出库等',
    `business_id` BIGINT NOT NULL COMMENT '对应单据',
    `change_quantity` DECIMAL(12,3) NOT NULL COMMENT '有符号变动量',
    `before_quantity` DECIMAL(12,3) NOT NULL COMMENT '变动前后数量',
    `after_quantity` DECIMAL(12,3) NOT NULL COMMENT '变动前后数量',
    `operator_id` BIGINT NOT NULL COMMENT '经办人',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '变动时间',
    `inbound_id` BIGINT NULL COMMENT '入库来源外键，入库时填',
    `outbound_id` BIGINT NULL COMMENT '出库来源外键，出库时填',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inv_stock_log_movement_source` (`business_type`, `business_id`, `batch_id`),
    KEY `ix_inv_stock_log_batch_time` (`batch_id`, `created_at`, `id`),
    KEY `ix_inv_stock_log_ref_batch_material` (`batch_id`, `material_id`),
    KEY `ix_inv_stock_log_ref_batch_inbound` (`batch_id`, `inbound_id`),
    KEY `ix_inv_stock_log_ref_allocation_source` (`outbound_id`, `batch_id`),
    KEY `ix_inv_stock_log_ref_operator_id` (`operator_id`),
    CONSTRAINT `fk_inv_stock_log_batch_material` FOREIGN KEY (`batch_id`, `material_id`)
        REFERENCES `inv_batch` (`id`, `material_id`),
    CONSTRAINT `fk_inv_stock_log_batch_inbound` FOREIGN KEY (`batch_id`, `inbound_id`)
        REFERENCES `inv_batch` (`id`, `inbound_id`),
    CONSTRAINT `fk_inv_stock_log_allocation_source` FOREIGN KEY (`outbound_id`, `batch_id`)
        REFERENCES `inv_batch_allocation` (`outbound_id`, `batch_id`),
    CONSTRAINT `fk_inv_stock_log_operator_id` FOREIGN KEY (`operator_id`)
        REFERENCES `sys_user` (`id`),
    CONSTRAINT `ck_inv_stock_log_source` CHECK ((business_type = 'INBOUND' AND inbound_id IS NOT NULL AND outbound_id IS NULL
                AND business_id = inbound_id AND change_quantity > 0 AND before_quantity = 0)
            OR (business_type = 'OUTBOUND' AND outbound_id IS NOT NULL AND inbound_id IS NULL
                AND business_id = outbound_id AND change_quantity < 0)),
    CONSTRAINT `ck_inv_stock_log_balance_equation` CHECK (before_quantity >= 0 AND after_quantity >= 0
            AND after_quantity = before_quantity + change_quantity)
) ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '库存流水';

