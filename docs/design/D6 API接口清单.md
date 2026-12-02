# D6 物资批次库存 API

通过 `/inventory.html` 进入页面。接口基址为 `/api/inventory`。沿用 Session 和现有 API 响应结构。POST、PUT 必须带会话对应的 CSRF 请求头。列表返回 `items,total,page,size`，默认第一页、每页 10 条。数量最多 9 位整数和 3 位小数，可传十进制字符串。

| 方法及路径 | 输入与用途 | 权限 |
| --- | --- | --- |
| GET `/dictionaries/{type}` | `MATERIAL_CATEGORY` 或 `MATERIAL_UNIT`，仅返回启用项 | 库存查询 |
| GET `/recipients` | 可代为选择的有效站内人员 | 有出库提交权的管理员 |
| GET `/materials` | `q` 物资编号或名称，`category,status,page,size` | 库存查询 |
| GET `/materials/{id}` | 档案、总库存、正常可领用量、已过期量、业务日期 | 库存查询 |
| POST `/materials`，PUT `/materials/{id}` | `name,categoryId,unitId,specification,shelfLifeDays,storageLocation,safetyStock,description,status`。创建返回 201 和 ID | 物资维护管理员 |
| GET `/batches`，GET `/batches/{id}` | 列表按 `material,q,expired,page,size`。详情包含对应入库单号、初始及剩余量、生产及到期日、库位与时间 | 库存查询 |
| GET `/inbounds`，GET `/inbounds/{id}` | 本人或管理台账，列表按 `mine,status,material,q,from,to,page,size`；详情包括审核、上次驳回单 ID、批次 ID | 本人单据，或对应审核／台账管理员 |
| POST `/inbounds` | `materialId,sourceType,sourceDescription,quantity,productionDate,expiryDate,storageLocation,previousId`。来源 1 采购、2 捐赠 | 入库提交 |
| POST `/inbounds/{id}/review` | `approved,reason`。通过返回批次 ID；驳回必填原因 | 入库审核管理员 |
| GET `/outbounds`，GET `/outbounds/{id}` | 筛选与入库一致，可加 `type`。包含领用人、用途、指定批次及审核历史 | 本人单据，或对应审核／台账管理员 |
| POST `/outbounds` | `materialId,quantity,purpose,outboundType,targetBatchId,recipientId,previousId`。类型 1 正常领用、2 过期处置。志愿者限本人领用 | 出库提交 |
| GET `/availability` | `material,quantity,type,target`，返回业务日期、可用量、是否足额和预计分配 | 出库提交 |
| GET `/outbounds/{id}/preview` | `mine`，待审单的预计分配 | 同出库详情 |
| POST `/outbounds/{id}/review` | `approved,reason`，审核根据锁内库存重新分配 | 出库审核管理员 |
| GET `/outbounds/{id}/allocations` | `mine`，实际批次扣减列表 | 同出库详情 |
| GET `/movements` | `material,batch,kind,q,from,to,page,size`。`kind` 为 INBOUND、OUTBOUND 或 DISPOSAL，`q` 支持编号和物资名称 | 台账管理员 |
| GET `/reconciliation` | 核对批次余额和流水、前后衔接、已通过单据是否有相符记录 | 台账管理员 |
| GET `/queue` | 返回可审核范围内的入库与出库待审条数，由管理工作台使用 | 对应审核管理员 |

`mine` 默认 true。只有具备对应审核或台账权限的管理员可以使用 false。列表日期使用 `YYYY-MM-DD`，包含首尾日期，以站点业务日为准。单据状态 0 待审、1 通过、2 驳回。当前申请人和审核人从会话取得。普通访客和公众账号无法读取站内库存接口。

常见结果包括 400 参数或业务字段无效，401 未登录或会话已失效，403 缺少权限或自审，404 不存在或本人范围内不可见，409 状态已变化或当前库存不足。暂时缺货时单据保留待审。服务和日志采用现有脱敏响应。库存页、管理员待办和志愿者入口见 启动与操作。

