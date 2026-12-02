# D3 志愿者 API 接口清单

以 D2 的 Session、CSRF 和统一 JSON 响应为基础。写请求在请求头提交 `GET /api/auth/csrf` 返回的令牌。分页参数为 `page` 和 `size`。成功返回 `{code,message,data}`，创建申请返回 201，其余成功返回 200。

| 方法与路径 | 请求与返回 | 访问条件 |
| --- | --- | --- |
| GET `/api/me/volunteer/qualification` | 当前资格、实名状态、是否可申请、最近申请状态及既有档案 | 本人，`volunteer:apply` 或有效志愿者角色 |
| GET `/api/me/volunteer/applications` | 分页查询本人历史申请及审核结果 | 同上 |
| GET `/api/me/volunteer/applications/{id}` | 本人申请详情，包含审核意见及时间 | 同上，路径 ID 与会话用户共同限定 |
| POST `/api/me/volunteer/applications` | `reason` 必填，`experience` 选填，均最多 4000 字符。生成编号后返回新申请 | 本人，`volunteer:apply`，账号启用、已实名、无有效资格且无待审申请 |
| GET `/api/me/volunteer/revocations` | 分页查询本人历次取消记录 | 本人，`volunteer:apply` 或有效志愿者角色 |
| GET `/api/volunteer/profile` | 本人志愿者档案及当前资格 | 有效 VOLUNTEER 和 `volunteer:record:own`，再核验资格 |

下列接口均要求有效 ADMIN 角色及指定功能权限。表中路径以 `/api/admin/volunteer` 为前缀。

| 方法与相对路径 | 请求与返回 | 功能权限 |
| --- | --- | --- |
| GET `/applications` | `q` 搜索编号、账号或昵称，`status` 可取 0、1、2，`reviewed=true` 限已审核 | `volunteer:review` |
| GET `/applications/{id}` | 返回受权限控制的申请详情 | `volunteer:review` |
| POST `/applications/{id}/review` | `approved` 为必填布尔值，`comment` 最多 500 字符，驳回必填。批准须有有效实名和申请原因 | 在事务内复核 `volunteer:review`，仅待审允许审核，禁止审核本人 |
| GET `/profiles` | `q` 搜索编号、账号或昵称，`status` 可取 0、1 | `volunteer:profile:manage` |
| GET `/profiles/{id}` | 该志愿者的基础档案和现时资格 | `volunteer:profile:manage` |
| GET `/profiles/{id}/applications` | 该档案关联账号的申请历史 | `volunteer:profile:manage` |
| GET `/profiles/{id}/revocations` | 该档案关联账号的资格取消历史 | `volunteer:profile:manage` |
| POST `/profiles/{id}/revoke` | `reason` 必填且最多 500 字符，返回取消后的档案 | 在事务内复核 `volunteer:profile:manage`，仅取消当前有效资格 |

申请状态为 0 待审、1 通过、2 驳回。档案状态为 0 取消、1 有效。未登录或会话过期返回 401，权限与业务资格不足返回 403，无法访问的本人以外申请返回 404，重复申请、审核及取消返回 409，参数无效返回 400。普通档案和申请响应只提供账号与昵称等所需数据，实名证件内容不参与该模块实体查询。

