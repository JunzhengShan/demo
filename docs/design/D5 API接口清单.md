# D5 领养、家访与回访 API

沿用 D2 的 Session、CSRF、JSON 响应及 `page,size` 分页。写请求需要 CSRF 头。multipart 的 JSON 部件名为 `data`，附件同名部件为 `files`。所有时间按站点本地时间提交。冲突返回 409，越权返回 403，属主不符时按受控资源返回 404。身份快照只在有权的申请人本人及后台资料接口返回。

## 本人领养

前缀 `/api/me/adoption`。

| 方法和路径 | 用途与权限 |
| --- | --- |
| POST `/applications` | multipart。字段 `animalId,previousId,phone,address,environment,experience,reason,commitment`；可选申请图片。权限 `adoption:apply`，校验账号、实名、黑名单、待领养及有效占用。 |
| GET `/applications`、`/applications/{id}`、`/applications/{id}/reviews` | 本人申请列表（可按 `status` 筛选）、详情及三级历史。权限 `adoption:own:read`。 |
| POST `/applications/{id}/withdraw` | `{reason}`，仅本人有效申请。权限 `adoption:withdraw`。 |
| GET `/relations`、`/relations/{id}` | 本人正式及结束关系列表、详情。权限 `adoption:own:read`。 |
| GET `/attachments/{kind}/{id}`、`/files/{id}` | 根据申请或关系的属主权限列出附件和下载，列表含文件 ID、显示名称和大小。 |

## 管理员

前缀 `/api/admin/adoption`，均需要有效 ADMIN 及相应功能权限。

| 方法和路径 | 功能或请求 |
| --- | --- |
| GET `/applications`、`/applications/{id}`、`/applications/{id}/reviews` | 待办、完整资料、历史，支持状态分页。权限 `adoption:case:read`。 |
| POST `/applications/{id}/review/{stage}` | multipart，`stage=1/2/3` 依次为资质初审、家访复核、协议登记。JSON 有 `approved,reason`，第三级批准另需 `agreementNo,agreementDate` 及至少一张协议扫描图。权限 `adoption:review`。 |
| POST `/applications/{id}/home` | 创建或重派家访。JSON 有 `assignee,scheduledAt,reason`。权限 `adoption:home-visit:assign`。 |
| GET `/homes`、`/homes/{id}`、`/homes/{id}/history` | 家访任务（可按 `application` 过滤）、必要执行资料及变更历史。家访分配或审批权限。 |
| GET `/relations`、`/relations/{id}` | 正式领养关系及历史。权限 `adoption:relation:manage`。 |
| POST `/relations/{id}/return` | `{reason}`，结束关系并回到救治。权限 `adoption:relation:manage`。 |
| POST `/relations/{id}/followups` | `{assignee,plannedDate,reason}`，创建回访计划。权限 `adoption:followup:manage`。 |
| GET `/followups`、`/followups/{id}`、`/followups/{id}/history` | 回访列表（可按 `relation` 过滤）、详情及附表历史。权限 `adoption:followup:manage`。 |
| POST `/followups/{id}/assign` | 重派，JSON 同计划，并必填原因。权限 `adoption:followup:manage`。 |
| POST `/followups/{id}/review` | `{approved,reason}`，退回补充时必填原因。权限 `adoption:followup:manage`。 |
| GET `/candidates?home=true` | 可执行家访或回访的候选人员。权限取决于任务类型。 |
| GET / POST `/blacklist`、POST `/blacklist/{id}/release` | 历史查询、登记 `{userId,reason}`、解除 `{reason}`。权限 `adoption:blacklist:manage`。 |
| POST `/animals/{id}/incident` | `{status,reason}`，0 为待领养患病回救治，3 为离世。权限 `animal:archive:manage`。 |
| GET `/attachments/{kind}/{id}`、`/files/{id}` | 依所属申请、家访、关系或回访验证对应管理权限。 |

## 获派人员

前缀 `/api/adoption/tasks`。管理员在本人执行页同样只能读获派任务。任务 DTO 不包含申请人实名、地址、联系方式等字段。

| 方法和路径 | 功能 |
| --- | --- |
| GET `/homes`、`/homes/{id}`、`/homes/{id}/history` | 查询本人获派的家访任务及本人相关执行历史。权限 `adoption:home-visit:execute`。 |
| POST `/homes/{id}/submit` | multipart。JSON `visitAt,content,environment,recommendation`，至少一张照片。权限 `adoption:home-visit:execute`。 |
| GET `/followups`、`/followups/{id}`、`/followups/{id}/history` | 查询本人获派回访、审核结果和本人相关历次提交。权限 `adoption:followup:execute`。 |
| POST `/followups/{id}/submit` | multipart。JSON `actualDate,condition,content,abnormal,abnormalDescription`。异常时必填说明，可上传图片。权限 `adoption:followup:execute`。 |
| GET `/attachments/{kind}/{id}`、`/files/{id}` | 当事执行者需仍为任务当前获派人，并且只读取本人上传的任务附件。 |

D5 文件区域复用 D4 的 PNG/JPEG 实际解码、重编码、命名、目录校验和事务回滚清理。每次最多 4 张，每张最多 5 MiB，文件只经鉴权接口下载。公众 `/api/public/animals/{id}` 继续只提供占用布尔值等公开字段。

