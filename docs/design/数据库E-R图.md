# 数据库 E-R 图

[查看 D6 正式库 34 表、93 条外键完整图](数据库E-R图_D6.svg)。历史快照包括 [D5](数据库E-R图_D5.svg)、[D4](数据库E-R图_D4.svg)和 [D1-B](数据库E-R图.svg)。下面的分模块图和关系列表采用物理表名。线由父表指向子表。父端 `||` 表示必有父记录，`o|` 表示可空引用。子端 `o|` 表示父记录最多有一条子记录，`o{` 表示可有多条。组合外键列顺序以关系列表为准。

D1-B 明确了家访复核驳回和回访审核退回补充的处理方式。申请、审批、家访、回访和领养关系的表及外键保持原结构，流程见[事务与权限边界](数据库事务与权限边界.md)。

## 系统管理

```mermaid
erDiagram
    sys_user {
        BIGINT id PK
    }
    sys_user_identity {
        BIGINT id PK
    }
    sys_role {
        BIGINT id PK
    }
    sys_permission {
        BIGINT id PK
    }
    sys_user_role {
        BIGINT id PK
    }
    sys_role_permission {
        BIGINT id PK
    }
    sys_dict_type {
        BIGINT id PK
    }
    sys_dict_item {
        BIGINT id PK
    }
    sys_notice {
        BIGINT id PK
    }
    sys_operation_log {
        BIGINT id PK
    }
    sys_user ||..o| sys_user_identity : "user_id"
    sys_user ||..o{ sys_user_role : "user_id"
    sys_user o|..o{ sys_user_role : "granted_by"
    sys_role ||..o{ sys_user_role : "role_id"
    sys_role ||..o{ sys_role_permission : "role_id"
    sys_permission ||..o{ sys_role_permission : "permission_id"
    sys_dict_type ||..o{ sys_dict_item : "dict_type_id"
    sys_user ||..o{ sys_notice : "publisher_id"
    sys_user o|..o{ sys_operation_log : "operator_id"
```

| 父表 | 子表 | 子表引用列 | 父表键 |
| --- | --- | --- | --- |
| `sys_user` | `sys_user_identity` | `user_id` | `id` |
| `sys_user` | `sys_user_role` | `user_id` | `id` |
| `sys_user` | `sys_user_role` | `granted_by` | `id` |
| `sys_role` | `sys_user_role` | `role_id` | `id` |
| `sys_role` | `sys_role_permission` | `role_id` | `id` |
| `sys_permission` | `sys_role_permission` | `permission_id` | `id` |
| `sys_dict_type` | `sys_dict_item` | `dict_type_id` | `id` |
| `sys_user` | `sys_notice` | `publisher_id` | `id` |
| `sys_user` | `sys_operation_log` | `operator_id` | `id` |

## 志愿者

```mermaid
erDiagram
    vol_application {
        BIGINT id PK
    }
    vol_profile {
        BIGINT id PK
    }
    vol_qualification_revocation {
        BIGINT id PK
        BIGINT application_id UK
    }
    sys_user ||..o{ vol_application : "user_id"
    sys_user o|..o{ vol_application : "reviewer_id"
    sys_user ||..o| vol_profile : "user_id"
    vol_application ||..o| vol_profile : "application_user"
    vol_profile ||..o{ vol_qualification_revocation : "user_id"
    vol_application ||..o| vol_qualification_revocation : "application_user"
    sys_user o|..o{ vol_qualification_revocation : "revoked_by"
```

| 父表 | 子表 | 子表引用列 | 父表键 |
| --- | --- | --- | --- |
| `sys_user` | `vol_application` | `user_id` | `id` |
| `sys_user` | `vol_application` | `reviewer_id` | `id` |
| `sys_user` | `vol_profile` | `user_id` | `id` |
| `vol_application` | `vol_profile` | `application_id`、`user_id` | `id`、`user_id` |
| `vol_profile` | `vol_qualification_revocation` | `user_id` | `user_id` |
| `vol_application` | `vol_qualification_revocation` | `application_id`、`user_id` | `id`、`user_id` |
| `sys_user` | `vol_qualification_revocation` | `revoked_by` | `id` |

## 动物档案

```mermaid
erDiagram
    ani_rescue_application {
        BIGINT id PK
    }
    ani_animal {
        BIGINT id PK
    }
    ani_photo {
        BIGINT id PK
    }
    ani_medical {
        BIGINT id PK
    }
    ani_medical_attachment {
        BIGINT id PK
    }
    ani_daily_care {
        BIGINT id PK
    }
    ani_status_log {
        BIGINT id PK
    }
    sys_dict_item ||..o{ ani_rescue_application : "species_id"
    sys_dict_item o|..o{ ani_rescue_application : "breed_id"
    sys_user ||..o{ ani_rescue_application : "applicant_id"
    sys_user o|..o{ ani_rescue_application : "reviewer_id"
    ani_rescue_application o|..o| ani_rescue_application : "previous_application_owner"
    sys_dict_item ||..o{ ani_animal : "species_id"
    sys_dict_item o|..o{ ani_animal : "breed_id"
    sys_user ||..o{ ani_animal : "created_by"
    ani_rescue_application ||..o| ani_animal : "rescue_application_id"
    ani_rescue_application o|..o{ ani_photo : "rescue_application_id"
    ani_animal o|..o{ ani_photo : "animal_id"
    sys_user ||..o{ ani_photo : "uploaded_by"
    ani_animal o|..o{ ani_photo : "animal_source"
    ani_animal ||..o{ ani_medical : "animal_id"
    sys_dict_item o|..o{ ani_medical : "vaccine_type_id"
    sys_user ||..o{ ani_medical : "submitted_by"
    sys_user o|..o{ ani_medical : "reviewer_id"
    ani_medical o|..o| ani_medical : "previous_medical_scope"
    ani_medical ||..o{ ani_medical_attachment : "medical_id"
    sys_user ||..o{ ani_medical_attachment : "uploaded_by"
    ani_animal ||..o{ ani_daily_care : "animal_id"
    sys_user ||..o{ ani_daily_care : "volunteer_id"
    ani_animal ||..o{ ani_status_log : "animal_id"
    sys_user o|..o{ ani_status_log : "operator_id"
```

| 父表 | 子表 | 子表引用列 | 父表键 |
| --- | --- | --- | --- |
| `sys_dict_item` | `ani_rescue_application` | `species_id` | `id` |
| `sys_dict_item` | `ani_rescue_application` | `breed_id` | `id` |
| `sys_user` | `ani_rescue_application` | `applicant_id` | `id` |
| `sys_user` | `ani_rescue_application` | `reviewer_id` | `id` |
| `ani_rescue_application` | `ani_rescue_application` | `previous_application_id`、`applicant_id` | `id`、`applicant_id` |
| `sys_dict_item` | `ani_animal` | `species_id` | `id` |
| `sys_dict_item` | `ani_animal` | `breed_id` | `id` |
| `sys_user` | `ani_animal` | `created_by` | `id` |
| `ani_rescue_application` | `ani_animal` | `rescue_application_id` | `id` |
| `ani_rescue_application` | `ani_photo` | `rescue_application_id` | `id` |
| `ani_animal` | `ani_photo` | `animal_id` | `id` |
| `sys_user` | `ani_photo` | `uploaded_by` | `id` |
| `ani_animal` | `ani_photo` | `animal_id`、`rescue_application_id` | `id`、`rescue_application_id` |
| `ani_animal` | `ani_medical` | `animal_id` | `id` |
| `sys_dict_item` | `ani_medical` | `vaccine_type_id` | `id` |
| `sys_user` | `ani_medical` | `submitted_by` | `id` |
| `sys_user` | `ani_medical` | `reviewer_id` | `id` |
| `ani_medical` | `ani_medical` | `previous_medical_id`、`animal_id`、`submitted_by` | `id`、`animal_id`、`submitted_by` |
| `ani_medical` | `ani_medical_attachment` | `medical_id` | `id` |
| `sys_user` | `ani_medical_attachment` | `uploaded_by` | `id` |
| `ani_animal` | `ani_daily_care` | `animal_id` | `id` |
| `sys_user` | `ani_daily_care` | `volunteer_id` | `id` |
| `ani_animal` | `ani_status_log` | `animal_id` | `id` |
| `sys_user` | `ani_status_log` | `operator_id` | `id` |

## 领养与回访

```mermaid
erDiagram
    adp_application {
        BIGINT id PK
    }
    adp_review {
        BIGINT id PK
    }
    adp_home_visit {
        BIGINT id PK
    }
    adp_relation {
        BIGINT id PK
    }
    adp_followup {
        BIGINT id PK
    }
    adp_attachment {
        BIGINT id PK
    }
    adp_blacklist {
        BIGINT id PK
    }
    adp_task_history {
        BIGINT id PK
    }
    ani_animal ||..o{ adp_application : "animal_id"
    sys_user ||..o{ adp_application : "applicant_id"
    adp_application o|..o{ adp_application : "previous_owner"
    adp_application ||..o{ adp_review : "application_id"
    sys_user ||..o{ adp_review : "reviewer_id"
    adp_home_visit o|..o{ adp_review : "home_visit_application"
    adp_application ||..o{ adp_home_visit : "application_id"
    sys_user o|..o{ adp_home_visit : "volunteer_id"
    sys_user ||..o{ adp_home_visit : "assigned_by"
    sys_user o|..o{ adp_home_visit : "executed_by"
    sys_user ||..o{ adp_relation : "adopter_id"
    sys_user ||..o{ adp_relation : "created_by"
    ani_animal ||..o{ adp_relation : "animal_id"
    adp_application ||..o| adp_relation : "application_match"
    sys_user o|..o{ adp_followup : "volunteer_id"
    sys_user ||..o{ adp_followup : "assigned_by"
    sys_user o|..o{ adp_followup : "executed_by"
    adp_relation ||..o{ adp_followup : "relation_id"
    sys_user o|..o{ adp_followup : "reviewer_id"
    adp_application o|..o{ adp_attachment : "application_id"
    adp_home_visit o|..o{ adp_attachment : "home_visit_id"
    adp_relation o|..o{ adp_attachment : "relation_id"
    adp_followup o|..o{ adp_attachment : "followup_id"
    sys_user ||..o{ adp_attachment : "uploaded_by"
    sys_user ||..o{ adp_blacklist : "user_id"
    sys_user ||..o{ adp_blacklist : "created_by"
    sys_user o|..o{ adp_blacklist : "removed_by"
    adp_home_visit o|..o{ adp_task_history : "home_visit_id"
    adp_followup o|..o{ adp_task_history : "followup_id"
    sys_user o|..o{ adp_task_history : "previous_assignee_id"
    sys_user o|..o{ adp_task_history : "new_assignee_id"
    sys_user ||..o{ adp_task_history : "operator_id"
```

| 父表 | 子表 | 子表引用列 | 父表键 |
| --- | --- | --- | --- |
| `ani_animal` | `adp_application` | `animal_id` | `id` |
| `sys_user` | `adp_application` | `applicant_id` | `id` |
| `adp_application` | `adp_application` | `previous_application_id`、`animal_id`、`applicant_id` | `id`、`animal_id`、`applicant_id` |
| `adp_application` | `adp_review` | `application_id` | `id` |
| `sys_user` | `adp_review` | `reviewer_id` | `id` |
| `adp_home_visit` | `adp_review` | `home_visit_id`、`application_id` | `id`、`application_id` |
| `adp_application` | `adp_home_visit` | `application_id` | `id` |
| `sys_user` | `adp_home_visit` | `volunteer_id` | `id` |
| `sys_user` | `adp_home_visit` | `assigned_by` | `id` |
| `sys_user` | `adp_home_visit` | `executed_by` | `id` |
| `sys_user` | `adp_relation` | `adopter_id` | `id` |
| `sys_user` | `adp_relation` | `created_by` | `id` |
| `ani_animal` | `adp_relation` | `animal_id` | `id` |
| `adp_application` | `adp_relation` | `application_id`、`animal_id`、`adopter_id` | `id`、`animal_id`、`applicant_id` |
| `sys_user` | `adp_followup` | `volunteer_id` | `id` |
| `sys_user` | `adp_followup` | `assigned_by` | `id` |
| `sys_user` | `adp_followup` | `executed_by` | `id` |
| `adp_relation` | `adp_followup` | `relation_id` | `id` |
| `sys_user` | `adp_followup` | `reviewer_id` | `id` |
| `adp_application` | `adp_attachment` | `application_id` | `id` |
| `adp_home_visit` | `adp_attachment` | `home_visit_id` | `id` |
| `adp_relation` | `adp_attachment` | `relation_id` | `id` |
| `adp_followup` | `adp_attachment` | `followup_id` | `id` |
| `sys_user` | `adp_attachment` | `uploaded_by` | `id` |
| `sys_user` | `adp_blacklist` | `user_id` | `id` |
| `sys_user` | `adp_blacklist` | `created_by` | `id` |
| `sys_user` | `adp_blacklist` | `removed_by` | `id` |
| `adp_home_visit` | `adp_task_history` | `home_visit_id` | `id` |
| `adp_followup` | `adp_task_history` | `followup_id` | `id` |
| `sys_user` | `adp_task_history` | `previous_assignee_id` | `id` |
| `sys_user` | `adp_task_history` | `new_assignee_id` | `id` |
| `sys_user` | `adp_task_history` | `operator_id` | `id` |

## 物资库存

```mermaid
erDiagram
    inv_material {
        BIGINT id PK
    }
    inv_batch {
        BIGINT id PK
    }
    inv_inbound {
        BIGINT id PK
    }
    inv_outbound {
        BIGINT id PK
    }
    inv_batch_allocation {
        BIGINT id PK
    }
    inv_stock_log {
        BIGINT id PK
    }
    sys_dict_item ||..o{ inv_material : "category_id"
    sys_dict_item ||..o{ inv_material : "unit_id"
    sys_user ||..o{ inv_material : "created_by"
    inv_material ||..o{ inv_batch : "material_id"
    inv_inbound ||..o| inv_batch : "inbound_material"
    inv_material ||..o{ inv_inbound : "material_id"
    inv_inbound o|..o| inv_inbound : "previous_inbound_scope"
    sys_user ||..o{ inv_inbound : "applicant_id"
    sys_user o|..o{ inv_inbound : "reviewer_id"
    inv_material ||..o{ inv_outbound : "material_id"
    inv_outbound o|..o| inv_outbound : "previous_outbound_scope"
    sys_user ||..o{ inv_outbound : "applicant_id"
    sys_user o|..o{ inv_outbound : "reviewer_id"
    sys_user ||..o{ inv_outbound : "recipient_id"
    inv_batch o|..o{ inv_outbound : "target_material"
    inv_outbound ||..o{ inv_batch_allocation : "outbound_material"
    inv_batch ||..o{ inv_batch_allocation : "batch_material"
    inv_batch ||..o{ inv_stock_log : "batch_material"
    inv_batch o|..o{ inv_stock_log : "batch_inbound"
    inv_batch_allocation o|..o{ inv_stock_log : "allocation_source"
    sys_user ||..o{ inv_stock_log : "operator_id"
```

| 父表 | 子表 | 子表引用列 | 父表键 |
| --- | --- | --- | --- |
| `sys_dict_item` | `inv_material` | `category_id` | `id` |
| `sys_dict_item` | `inv_material` | `unit_id` | `id` |
| `sys_user` | `inv_material` | `created_by` | `id` |
| `inv_material` | `inv_batch` | `material_id` | `id` |
| `inv_inbound` | `inv_batch` | `inbound_id`、`material_id` | `id`、`material_id` |
| `inv_material` | `inv_inbound` | `material_id` | `id` |
| `inv_inbound` | `inv_inbound` | `previous_inbound_id`、`material_id`、`applicant_id` | `id`、`material_id`、`applicant_id` |
| `sys_user` | `inv_inbound` | `applicant_id` | `id` |
| `sys_user` | `inv_inbound` | `reviewer_id` | `id` |
| `inv_material` | `inv_outbound` | `material_id` | `id` |
| `inv_outbound` | `inv_outbound` | `previous_outbound_id`、`material_id`、`applicant_id` | `id`、`material_id`、`applicant_id` |
| `sys_user` | `inv_outbound` | `applicant_id` | `id` |
| `sys_user` | `inv_outbound` | `reviewer_id` | `id` |
| `sys_user` | `inv_outbound` | `recipient_id` | `id` |
| `inv_batch` | `inv_outbound` | `target_batch_id`、`material_id` | `id`、`material_id` |
| `inv_outbound` | `inv_batch_allocation` | `outbound_id`、`material_id` | `id`、`material_id` |
| `inv_batch` | `inv_batch_allocation` | `batch_id`、`material_id` | `id`、`material_id` |
| `inv_batch` | `inv_stock_log` | `batch_id`、`material_id` | `id`、`material_id` |
| `inv_batch` | `inv_stock_log` | `batch_id`、`inbound_id` | `id`、`inbound_id` |
| `inv_batch_allocation` | `inv_stock_log` | `outbound_id`、`batch_id` | `outbound_id`、`batch_id` |
| `sys_user` | `inv_stock_log` | `operator_id` | `id` |


## V1.2 捐赠扩展

系统原有 34 张表见上面的 D6 全图。V007 追加以下业务关系，D10 验证库共 37 张表、105 条外键及 98 条启用 CHECK。

```mermaid
erDiagram
    sys_user ||--o{ donation : "登记、审核、线下经办"
    sys_dict_item o|--o{ donation : "申报物资分类与单位"
    inv_material o|--o{ donation : "实际接收档案"
    donation o|--o| donation : "驳回后重提"
    donation ||--o{ don_history : "状态及业务事件"
    sys_user ||--o{ don_history : "操作者"
    donation ||--o{ don_attachment : "受控凭证"
    donation o|--o{ inv_inbound : "保留驳回历史，最多一条待审或生效"
    inv_inbound o|--o{ don_history : "关联入库事件"
    inv_inbound ||--o| inv_batch : "审核生成"
    inv_batch ||--o{ inv_stock_log : "库存流水"
```

## V2.0 第二轮关系

V012 应用后共有 44 张业务表、119 条外键和 111 条生效 CHECK。新增结构见下图，既有关系见上图与 V007 补充。

```mermaid
erDiagram
  SYS_USER ||--o{ VOL_SERVICE_TASK : creates
  VOL_PROFILE ||--o{ VOL_SERVICE_BOOKING : joins
  VOL_SERVICE_TASK ||--o{ VOL_SERVICE_BOOKING : contains
  SYS_USER o|--o{ VOL_SERVICE_BOOKING : evaluates
  VOL_SERVICE_BOOKING ||--o{ VOL_SERVICE_CORRECTION : corrects
  SYS_USER ||--o{ VOL_SERVICE_CORRECTION : records
  VOL_PROFILE ||--o{ VOL_SERVICE_CERTIFICATE : holds
  INV_MATERIAL ||--o{ INV_STOCKTAKE : snapshots
  SYS_USER ||--o{ INV_STOCKTAKE : initiates
  SYS_USER o|--o{ INV_STOCKTAKE : reviews
  INV_STOCKTAKE ||--|{ INV_STOCKTAKE_LINE : contains
  INV_BATCH ||--o{ INV_STOCKTAKE_LINE : counts
  INV_STOCKTAKE_LINE o|--o| INV_STOCK_LOG : adjusts
  SYS_USER ||--o{ SYS_BACKUP : operates
```
