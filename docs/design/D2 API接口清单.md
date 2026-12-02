# D2 API 接口清单

所有路径使用同源 HTTP，服务默认监听 `127.0.0.1:8080`。成功响应含 `code: "OK"`、`message` 和 `data`。业务错误统一返回 JSON，状态包括 400 参数错误、401 会话或凭据无效、403 权限或 CSRF 错误、404 资源不存在、409 冲突、500 内部错误、503 无法核验会话。分页响应为 `items, total, page, size`，页码从 1 开始，每页 1–100 条。除说明为 201 的创建接口外，成功返回 200。

客户端先读取 `GET /api/auth/csrf`，将返回的 `data.token` 放入 `data.header` 指定的请求头。提交包含数据的请求使用 `Content-Type: application/json`。登录轮换 Session ID 和 CSRF 令牌，退出与修改本人密码后会话结束。管理员重置密码、禁用再恢复账号时，既有会话仍失效。

| 方法与路径 | 功能或请求体 | 权限或可见性 |
| --- | --- | --- |
| GET `/api/auth/csrf` | 当前请求可使用的 CSRF 令牌 | 公开 |
| GET `/api/auth/session` | 登录状态、本人 ID、角色及权限并集 | 公开 |
| POST `/api/auth/register` | `username,nickname,password`，创建 201 | 公开、CSRF |
| POST `/api/auth/login` | `username,password` | 公开、CSRF |
| POST `/api/auth/logout` | 注销当前 Session | 已登录 |
| GET / PATCH `/api/me` | 查询、更新 `nickname,phone,email` | `account:self`，仅本人 |
| PUT `/api/me/password` | `currentPassword,newPassword` | `account:self`，仅本人 |
| GET / POST `/api/me/identity` | 查询状态；提交 `realName,idNumber` | `account:identity:bind`，仅本人，输出脱敏 |
| GET `/api/public/notices` | 已发布公告分页，支持 `q` | 公开 |
| GET `/api/public/notices/{id}` | 已发布公告详情 | 公开；草稿、下架返回 404 |
| GET `/api/volunteer/entry` | 本人志愿者入口 | 有效 VOLUNTEER 角色且资格有效 |

管理员接口统一前缀为 `/api/admin`，均须有效 ADMIN 角色和下表所列功能权限。

| 方法与相对路径 | 查询参数或请求体 | 功能权限 |
| --- | --- | --- |
| GET `/users` | `q,status,page,size` | `system:user:manage` |
| GET `/users/{id}` | 账号详情，电话、邮箱脱敏，仅提供实名登记状态 | `system:user:manage` |
| POST `/users` | `username,nickname,password`，创建 201 | `system:user:manage` |
| PATCH `/users/{id}/status` | `status` 0 或 1 | `system:user:manage` |
| PUT `/users/{id}/password` | `newPassword` | `system:user:manage` |
| GET / POST `/users/{id}/roles` | 查询关联；提交 `roleCode` | `system:role:manage` |
| DELETE `/users/{id}/roles/{code}` | 撤销指定角色，使目标账号旧会话失效 | `system:role:manage` |
| GET `/roles`、`/permissions` | 角色清单、权限清单 | `system:role:manage` |
| GET / PUT `/roles/{code}/permissions` | 查询矩阵；`permissions` 数组整体替换 | `system:role:manage` |
| GET / POST `/dictionary/types` | `q,page,size`；`code,name,description,status`，创建 201 | `system:dict:manage` |
| PUT `/dictionary/types/{id}` | `name,description,status`，已有编码固定 | `system:dict:manage` |
| GET / POST `/dictionary/types/{type}/items` | `page,size`；`code,label,sortOrder,status`，创建 201 | `system:dict:manage` |
| PUT `/dictionary/types/{type}/items/{id}` | `label,sortOrder,status`，按所属类型定位 | `system:dict:manage` |
| GET / POST `/notices` | `q,page,size`；`title,content,noticeType`，草稿创建 201 | `system:notice:manage` |
| GET / PUT `/notices/{id}` | 详情；`title,content,noticeType` | `system:notice:manage` |
| POST `/notices/{id}/publish` / `/withdraw` | 发布 / 下架 | `system:notice:manage` |
| GET `/logs` | `module,result,page,size` | `system:log:read` |

公告正文按纯文本显示。通用角色分配允许 ADOPTER、DONOR、ADMIN，志愿者关联由 D3 资格审核事务维护。本人接口从 Session 获取对象 ID，管理员和普通用户接口分别鉴权。基础日志仅提供查询接口。

