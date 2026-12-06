# V1.2 捐赠 API

原生页面调用与其他模块一致。写操作使用 Session 与 CSRF，成功返回统一响应，列表的 `page` 从 1 开始。待审、已通过待线下确认、物资已收待入库、完成、驳回、撤回的值分别为 0–5。资金类型为 1、物资为 2。

| 方法和路径 | 使用者 | 含义 |
|---|---|---|
| GET /api/public/donations | 访客 | 按完成时间倒序，month 可用 YYYY-MM，page、size 分页。仅返回公开名称或匿名、类型、实收、完成时间和公开用途等公示字段 |
| GET /api/me/donations | 捐赠人 | 本人列表，可筛 kind、status |
| POST /api/me/donations | 捐赠人 | multipart。data 是 JSON，files 可选 PNG/JPEG，最多 4 张，每张 5 MiB。驳回补充可以带 previousId |
| GET /api/me/donations/choices/{type} | 捐赠人 | MATERIAL_CATEGORY 或 MATERIAL_UNIT 启用字典 |
| GET /api/me/donations/{id} | 本人 | 登记和线下确认详情 |
| GET /api/me/donations/{id}/history | 本人 | 各状态事件、处理意见和关联入库单编号 |
| GET /api/me/donations/{id}/attachments | 本人 | 凭证元数据 |
| GET /api/me/donations/files/{id} | 本人 | 受控下载 |
| POST /api/me/donations/{id}/withdraw | 本人 | 只能撤回待审登记 |
| GET /api/admin/donations | 管理员 | kind、status、q、from、to。q 匹配捐赠人账号或昵称、编号和物资 |
| GET /api/admin/donations/{id}、/{id}/history、/{id}/attachments、/files/{id} | 管理员 | 管理端详情、历史和私有附件 |
| POST /api/admin/donations/{id}/review | 审核管理员 | approved、reason。驳回须填写原因，禁止自审 |
| POST /api/admin/donations/{id}/funds | 到账确认管理员 | amount、receivedAt、note。实际到账金额独立于登记金额 |
| POST /api/admin/donations/{id}/goods | 收货确认管理员 | materialId、quantity、specification、productionDate、expiryDate、storageLocation、receivedAt、note。单位来自库存物资档案 |
| GET /api/donation/inbound | 授权站内人员 | 最小化物资交接清单，不含捐赠人隐私 |
| POST /api/donation/inbound/{id} | 有捐赠关联权限及库存入库申请权限的工作人员 | 创建正式库存模块的关联待审入库单。驳回后由原申请人按库存规则重提 |
| POST /api/inventory/inbounds/{id}/review | 独立入库审核管理员 | 审核生效后同步更新现有批次、流水和捐赠完成 |
| POST /api/admin/donations/{id}/publication | 公示管理员 | published、publicName、purpose。完成后可发布，匿名时强制显示匿名 |
| GET /api/admin/donations/stats | 统计管理员 | from、to 为闭合日期。完成笔数按完成日期，待办按登记日期，物资按档案和单位分组 |
| GET /api/workbench/admin | 管理员 | 保留原 13 类，新增 donationReview、donationFunds、donationGoods、donationInbound |

金额采用 DECIMAL(12,2)，数量采用 DECIMAL(12,3)，均为正。冲突状态和重复操作返回 409，他人私有记录返回 404，权限不足返回 403。日期与时间按系统配置的 Asia/Shanghai 业务时区处理。
