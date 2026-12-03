# D4 动物档案 API 接口

接口沿用 D2 的同源 Session、CSRF、`code/message/data` 和分页。分页用 `page,size`。提交成功返回 201，其他成功返回 200。除公开接口外，均要求管理员或有效志愿者角色，写操作在事务内重新校验账号及有效权限。

## 公众展示

| 方法与地址 | 功能 |
| --- | --- |
| GET `/api/public/animals/species` | 启用的动物种类，供浏览筛选 |
| GET `/api/public/animals` | 待领养列表，按 `species` 字典 ID、`gender` 筛选 |
| GET `/api/public/animals/{id}` | 只提供编号、名称、种类、品种、性别、估计月龄、性格、封面 ID 和 `occupied` |
| GET `/api/public/animals/{id}/photos` | 符合公开条件的照片 ID 列表 |
| GET `/api/public/animal-photos/{id}` | 当前符合公开条件的真实图片 |

`occupied` 读取有效申请占用位。D4 页面负责状态展示，领养申请入口明确保留给 D5。正式档案下架条件由当前状态及来源申请决定。

## 站内救助与档案

下表地址统一前缀为 `/api/staff/animals`。管理员审核、维护还需有效 ADMIN 角色。

| 方法与地址 | 数据及权限 |
| --- | --- |
| GET `/dictionaries/{type}` | 种类、品种和疫苗类型，值为 `ANIMAL_SPECIES`、`ANIMAL_BREED`、`VACCINE_TYPE` |
| POST `/rescues` | multipart `data={details,previousId}`，`files` 1–6 张。权限 `animal:rescue:submit` |
| GET `/rescues` | 按 `status` 与 `mine` 分页。默认本人。全量要求 `animal:rescue:review` |
| GET `/rescues/{id}`、`/rescues/{id}/photos` | 本人提交或有审核权的管理员可查 |
| POST `/rescues/{id}/review` | `approved` 布尔值，`reason` 最多 500 字符且驳回必填。权限 `animal:rescue:review` |
| GET `/archives`、`/archives/{id}` | `q` 检索编号或名称，`species,breed,status` 精确筛选，`rescueFrom,rescueTo` 按救助日期筛选（含起止日，格式 YYYY-MM-DD）。权限 `animal:internal:read` |
| PUT `/archives/{id}` | 基础档案资料 `details`。权限 `animal:archive:manage` |
| POST `/archives/{id}/status` | `status,reason`。权限 `animal:archive:manage`，依据状态机及依赖校验 |
| GET `/archives/{id}/history` | 分页返回生命周期历史，权限 `animal:internal:read` |
| GET / POST `/archives/{id}/photos` | 站内照片查询或 multipart 追加 `files` 1–6 张。查询要求 `animal:internal:read`，追加要求 `animal:archive:manage`，每份正式档案最多 20 张 |
| PUT `/archives/{animal}/photos/{id}` | `sortOrder` 0–9999、`cover`、`visible`。权限 `animal:archive:manage` |
| GET `/photos/{id}` | 按救助申请属主、审核权限或正式档案读取条件返回真实图 |

`details` 字段包括 `animalName,speciesId,breedId,gender,estimatedAgeMonths,rescueTime,rescueLocation,healthDescription,personality`。品种、预估月龄、性格可空，预估月龄范围为 0–600。日期时间输入采用 ISO 本地时间，站点时区为 Asia/Shanghai。草稿重提的 `previousId` 须指向本人已驳回且未产生直接继任的申请。

## 医疗与养护

| 方法与地址 | 数据及权限 |
| --- | --- |
| POST `/medical` | multipart `data` 含 `animalId,medicalType,vaccineTypeId,medicalTime,medicalTitle,medicalDescription,hospitalName,treatmentResult,nextDueDate,previousId`，凭证 `files` 0–4 张。权限 `animal:medical:submit` |
| GET `/medical`、`/medical/{id}` | 列表默认本人，支持 `status`。指定 `mine=false` 查看全量、或查看他人详情，须有 `animal:medical:review` |
| GET `/medical/{id}/attachments` | 按父记录属主或审核权限返回附件 ID、名称及大小 |
| GET `/medical-files/{id}` | 按父记录属主或审核权限下载，附件采用受控图片格式 |
| POST `/medical/{id}/review` | `approved,reason`，驳回必填，限制同救助审核。权限 `animal:medical:review` |
| GET `/archives/{id}/medical` | 只显示已审核通过的正式医疗摘要，权限 `animal:internal:read` |
| POST `/care` | `animalId,careTime,feedingStatus,mentalStatus,healthObservation,careContent,abnormal,abnormalDescription`，异常描述按标志必填。权限 `animal:care:create` |
| GET `/care` | `animal,abnormal` 过滤。管理员凭 `animal:archive:manage` 看全量，具录入权限的志愿者看本人记录 |

病例类型为 VACCINE、DEWORMING、STERILIZATION、TREATMENT。仅 VACCINE 可关联有效疫苗类型。下次到期日期可空，填写时须晚于或等于医疗日期。申请状态为 0 待审、1 通过、2 驳回。

multipart 中 `data` 以 `application/json` 提交，同名 `files` 可重复。超限返回 413，非法内容或字段返回 400，权限或 CSRF 拒绝返回 401 或 403，私有对象越权及不存在统一返回 404，终态、重复处理和依赖冲突返回 409。文件约束见 [受控附件方案](D4受控文件与访问权限说明.md)。

