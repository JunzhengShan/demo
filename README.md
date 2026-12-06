# 城市社区流浪动物救助站一体化管理信息系统

本项目由甲方第 6 组和乙方第 1 组协作。本目录是用于开发协作的第一轮 V1.2 开发副本，应用版本为 `1.2.0`。包含公众、志愿者、管理员三端和 D8-A 本地演示初始化工具。乙方组员独立验收及甲方规则确认仍待执行。

## 开发环境

- JDK 17、Maven 3.9.x 和浏览器，实测使用 Temurin 17.0.15、Maven 3.9.9 和 Edge。
- 本机独立 MySQL 8.4 LTS 或兼容的 9.x，原交付实测 MySQL 9.7.4。准备有权建立新库、新账号的本机管理凭据。应用由独立的普通数据库账号运行。
- Python 3.10+，仅用于本仓库的本地构建辅助脚本。运行 Maven 构建本身只需 JDK 和 Maven。

检查 `java -version` 和 `mvn -v`，确认 Maven 实际使用 Java 17。Maven 首次构建可能需要下载项目依赖。

## Windows 从源码构建并启动

在项目根目录打开 PowerShell，依次运行以下命令。

~~~powershell
mvn -B -ntp clean package -DskipTests
python tools/prepare.py demo
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .demo-local/windows/launch.ps1 -Action Initialize
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .demo-local/windows/launch.ps1 -Action Start
~~~

初始化会提示本机 MySQL 端口（默认 3307）、浏览器端口（默认 8080）、演示账号共用密码以及当前实例的管理凭据。工具新建独立演示库、应用 V002–V007 并生成合成业务场景。演示库配置存于当前 Windows 用户的加密本地文件。启动后访问脚本显示的地址，使用 `demo_public`、`demo_vol`、`demo_admin` 分别登录三端，密码为初始化时自己设置的演示密码。

用 `-Action Stop` 停止本地应用，`-Action Reset` 恢复演示场景。重置需要照提示确认当前演示库名，新库校验完成后才切换。旧演练记录保留。HTTP 端口占用时可给 `-Action Start` 追加 `-WebPort 8081`。

修改源码后先停止应用，重新执行 Maven 构建和 `python tools/prepare.py demo`，随后重新启动。重建工具和 JAR 会保留 `.demo-local/windows/local` 下已初始化的数据指针。修改数据库结构时，新环境使用更新后的 SQL，既有演示库需单独应用新迁移或在更新初始化校验后重新初始化。

### 直接运行及配置

开发者可在自备的隔离演示库上使用 [配置模板](config/application-dev.example.yml)。自备数据库应按 `01_schema.sql`、`02_initial_data.sql`、V002–V007 的顺序执行，并将历史脚本中的逻辑库名替换为自己的独立库名。设置本机进程变量 `AR_DB_PORT`、`AR_DB_SCHEMA`、`AR_DB_USER`、`AR_DB_PASSWORD`、`AR_UPLOAD_ROOT`、`AR_ENCRYPTION_KEY` 和 `AR_HMAC_KEY`。两种实名密钥分别生成独立随机 32 字节并作 Base64 编码，后续使用同一个库时沿用原密钥。密码和密钥在本机输入或保存在已忽略的本地配置中。

将模板复制到 `.demo-local/application-dev.yml` 后，可使用 `java -jar target/animal-rescue-system-1.2.0.jar --spring.config.additional-location=file:./.demo-local/application-dev.yml`。首次为空库建立应用管理员时，可按本地安全方式临时设置 `AR_BOOTSTRAP_ADMIN_USERNAME` 和 `AR_BOOTSTRAP_ADMIN_PASSWORD`，启动后移除这两个变量。Windows 演示流程会处理上述初始化。

## 自动化测试

`mvn -DskipTests package` 会编译主代码及测试代码。实际运行自动化回归和捐赠集成测试需要独立 MySQL，测试套件会验证库名、账号及端口。完整配置和运行方式见 [集成测试说明](docs/集成测试说明.md)。

## 项目资料

- `src/main` 保存 Java 后端、MyBatis XML 和原生 HTML、CSS、JavaScript。`src/test` 保存 D2–D10 回归和集成测试。
- `sql` 保存初始化、合成样例、核验、样例清理及迁移脚本。
- `tools` 保存可从源码生成开发演示运行目录的辅助工具。生成文件和个人本地配置位于 `.demo-local` 或 `target`。
- [详细需求 V1.1](docs/requirements/城市社区流浪动物救助站_第一轮需求与系统设计说明书_综合完善版.docx) · [数据字典](docs/design/数据库数据字典.md) · [E-R 图](docs/design/数据库E-R图.md) · [验收追踪](docs/design/需求—功能—测试追踪矩阵.md)

- [甲方原始需求](<docs/requirements/城市社区流浪动物救助站一体化管理信息系统 甲方需求规格说明书(1).docx>) · [历史基线 V1.0](docs/design/城市社区流浪动物救助站_第一轮需求与系统设计说明书_V1.0.docx) · [基线 SHA-256 校验值](docs/design/实施基线清单.sha256)
- [D8-A 预验收报告](docs/evidence/D8-A全面审查与预验收报告.md) · [甲方待确认事项](docs/requirements/甲方待确认事项.md)



## 第一轮 V1.2 捐赠管理

从公众导航进入「爱心捐赠」，提交资金或单物资捐赠。管理员审核、确认实际到账或实际收货。物资接收后由授权工作人员生成关联入库申请，再由另一管理员审核。完成后由管理员核验公开文案并发布。

独立演示目录按上面的 Build、Initialize 和 Start 操作自动应用 V007，并创建待处理及已完成的合成捐赠。沿用已初始化的 V1.1 本地演示时，请使用新的独立演示目录完成初始化。旧库作为历史保留。

参见 [D10 捐赠设计](docs/design/D10捐赠设计.md) 及 [D10 API 说明](docs/design/D10捐赠API.md)。

[V1.2 组员验证报告](docs/evidence/d10/D10组员验证报告.md)
