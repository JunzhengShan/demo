# 城市社区流浪动物救助站一体化管理信息系统 V2.0

甲方第 6 组 · 乙方第 1 组。系统提供公众、志愿者及管理员入口，覆盖救助建档、领养、物资、捐赠、志愿服务和运营统计。V2.0 从 V1.2 提交 `b18570c4f9cfee63ad944a70990f5f7711091800` 开发。

## V2.0 新增功能

- 志愿服务排班、报名、签到签退、异常工时补录与评价，支持服务时长证明打印或另存 PDF。
- 按批次盘点、独立审核、库存调整流水、安全库存和临期预警。
- 疫苗后续接种与领养回访到期提醒。
- 运营数据看板及救助、领养、物资消耗、捐赠、志愿工时五类 Excel 导出。
- 手动数据库备份、附件归档和加密恢复配置。隔离库恢复流程见使用手册。

## 从源码构建与演示

准备 JDK 17、Maven、Python 3.10+、Edge 和独立的 MySQL 8.4 LTS 或兼容 MySQL 9.x。先用 `mvn -v` 确认 Maven 在使用 Java 17。首次构建需要下载 Maven 依赖。

在项目根目录执行：

~~~powershell
mvn -B -ntp clean package -DskipTests
python tools/prepare.py demo
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .demo-local/windows/launch.ps1 -Action Initialize
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .demo-local/windows/launch.ps1 -Action Start
~~~

初始化默认提示使用 MySQL 3313 和网页 8113。录入本机建库授权账号、数据库密码及演示账号共用密码。启动后打开 [V2.0 首页](http://127.0.0.1:8113/)。合成账号为 `demo_public`、`demo_vol`、`demo_admin` 和 `demo_reviewer`，依次用于公众、志愿者、管理员、盘点独立审核。初始化会创建带随机后缀的新架构和最小权限应用账号，执行 V002–V012 并生成合成业务数据。V002–V007 为原有迁移，V008–V012 新增 V2.0 数据结构与索引，迁移完成后共 44 张业务表。

启停与重置均使用同一脚本。使用 `-Action Stop` 停止 Java 应用。HTTP 端口占用时用 `-Action Start -WebPort 8114`。使用 `-Action Reset` 创建新演示库并在验核后切换，旧演示库保留。组员收到独立运行包时，从其根目录直接执行 `launch.ps1`，步骤相同。

## 直接启动及测试

可按 [开发配置模板](config/application-dev.example.yml) 连接自己新建的独立 MySQL 架构。按顺序执行 `01_schema.sql`、`02_initial_data.sql` 和 V002–V012，将 SQL 内逻辑库名替换为该新库。应用账号只授权项目范围。设置 `AR_DB_PORT`、`AR_DB_SCHEMA`、`AR_DB_USER`、`AR_DB_PASSWORD`、`AR_UPLOAD_ROOT`、`AR_ENCRYPTION_KEY` 和 `AR_HMAC_KEY`。实名加密与 HMAC 各使用随机 32 字节的 Base64 值，后续同一数据库沿用原密钥。首次创建管理员时可临时设置 `AR_BOOTSTRAP_ADMIN_USERNAME` 和 `AR_BOOTSTRAP_ADMIN_PASSWORD`。运行 `java -jar target/animal-rescue-system-2.0.0.jar`。

配置 `AR_MYSQLDUMP` 和 `AR_BACKUP_RECOVERY_KEY` 启用手动备份。Windows 演示启动器会尝试发现本地 mysqldump，并为每套演示生成本地 DPAPI 保护的恢复密钥。跨机恢复需在备份前设置并妥善保管独立恢复密钥。备份和恢复步骤见[使用手册](docs/V2.0系统使用说明书.md)。

[集成测试说明](docs/集成测试说明.md)列有隔离测试准备和完整 Maven 验证命令。测试库与演示库相互独立。清理、覆盖或复用业务历史数据库均不属于初始化流程。

## 验收结果

V2.0 验收中，Maven 全量回归 115 项全部通过。已通过 Microsoft Edge 三端验证、五类 Excel 逐行校验，以及隔离数据库恢复验证。[测试报告与证据](docs/evidence/V2.0测试与验收报告.md)

## 交付资料

- [完整需求说明](docs/requirements/V2.0需求说明书.md)及[甲方原始规格](<docs/requirements/城市社区流浪动物救助站一体化管理信息系统 甲方需求规格说明书(1).docx>)
- [完整系统设计](docs/design/V2.0系统设计说明书.md)、[API](docs/design/V2.0接口清单.md)、[数据字典](docs/design/数据库数据字典.md)及 [E-R 图](docs/design/数据库E-R图.md)
- [V2.0 需求追踪矩阵](docs/design/V2.0需求追踪矩阵.md)及[第一轮追踪矩阵](docs/design/需求—功能—测试追踪矩阵.md)
- [两轮迭代与开发日志](docs/iteration/V2.0迭代与开发日志.md)和[原确认清单](docs/requirements/甲方待确认事项.md)
- [系统使用说明书](docs/V2.0系统使用说明书.md)及[测试验收报告](docs/evidence/V2.0测试与验收报告.md)
