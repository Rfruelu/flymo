# 飞牛服装 · 商品上新工作流（后端）

飞牛服装商品上新工作流后端服务，基于 [ruoyi-vue-pro](https://gitee.com/zhijiantianya/ruoyi-vue-pro) 稳定版本 `v2026.10(jdk17/21)` 二次开发，使用 Spring Boot 3.5、Flowable 8、MyBatis Plus、Redis/Redisson 与阿里百炼、火山方舟等 AI 能力，落地服装商品上新的流程编排、节点任务、AI 内容生产、样衣流转和过程报表。

项目当前聚焦「服装商品上新」这一条业务主线，不扩展无关模块。前端管理端仓库：[flymo-ui-admin-vue3](https://github.com/Rfruelu/flymo-ui-admin-vue3)。

## 业务功能

- **上新流程编排**：按商品上新 BPMN 流程驱动样衣交付、确认样衣、静物拍摄、搭配方案、文案、视频、修图、页面制作、商品上新等 31 个主线节点和 5 个手动支线节点，支持并行分支、顺序/并行会签、平台并行多实例、定时启动、页面整改回退、静物图补拍、视频审核冻结上新和流程终止。
- **款式与节点输出**：在静物拍摄阶段确认款号、颜色等款式信息；节点表单支持组件输出汇总和数据引用，下游节点按当前流程、来源节点、来源组件和款式范围解析上游图片/视频结果。
- **AI 提示词与模型能力**：提供结构化视觉需求单、带版本的提示词模板、变量替换、提示词扩写，以及按模型声明的参数、参考素材角色和互斥规则组成的能力矩阵；请求参数必须在能力矩阵中声明。
- **AI 图片生成**：支持通义万相 `wanx2.1-t2i-plus/turbo` 生图与 `wanx2.1-imageedit` 图片编辑（换色、局部重绘等）；4K 档位采用「原生最高 1440 生成 + `wanx2.1-imageedit` 超分」方案，超分失败不静默降级。
- **AI 视频生成**：通过 `VideoGenerationAdapterRouter` 按模型平台路由到 `SeedanceVideoAdapter`（火山方舟/豆包）或 `BailianVideoAdapter`（阿里百炼），异步提交、定时轮询、指数退避，支持首帧/尾帧/参考素材等模型声明字段。
- **生成兜底与成本控制**：所有付费调用经过 `AiGenerationCallService` 调用账本，支持请求指纹去重、重复请求复用、结果未知 `OUTCOME_UNKNOWN` 守卫、人工确认后重试、按任务/计划汇总调用次数；批量生成先预览落计划，超过阈值的计划需要二次审批，重跑支持仅重试失败项或确认后覆盖成功项。
- **候选结果与人工把关**：AI 生成结果先转存素材库并登记为候选，支持人工选用、弃用、上传精修替换；选定候选后回写节点输出，AI 节点提交审批前校验最新批次已有选用结果。
- **素材与提示词管理**：素材分类、模特/场景/道具/服装图等素材库、提示词分类与模板管理。
- **样衣台账与盘点**：样衣档案、借出、拍摄、归还、退板流转留痕，超期未还筛选，以及盘点建单、实盘录入、差异统计与盘点完成。
- **进度台账与效率日报**：按款号/颜色查看全链路进度、节点逾期和冲突；按自然日事件时间聚合流程、节点、AI 产出、样衣等指标，支持页面查询和 Excel 导出。

## 技术栈

| 类别 | 选型 |
| --- | --- |
| 运行环境 | JDK 17/21、Maven 3.9+ |
| 框架 | Spring Boot 3.5.15、Spring Security |
| 工作流 | Flowable 8.0.0 |
| 数据访问 | MySQL 8、MyBatis Plus 3.5.17、mybatis-plus-join 1.5.9 |
| 缓存与锁 | Redis、Redisson 4.8.0 |
| AI | 阿里百炼通义万相、火山方舟 Seedance |
| 文件存储 | 复用芋道 infra 文件存储（本地/S3 兼容对象存储） |
| 测试 | JUnit 5、Mockito、H2 内存数据库、Mock HTTP Client |

基线版本记录在 [`BASE_COMMIT.txt`](BASE_COMMIT.txt)。

## 工程结构

当前根 `pom.xml` 启用的核心模块：

```text
flymo/
├── flymo-dependencies/      依赖版本管理
├── flymo-framework/         框架基础封装
├── flymo-server/            Spring Boot 启动模块与配置
├── flymo-module-system/     用户、角色、菜单、权限、租户
├── flymo-module-infra/      文件、定时任务、配置等基础设施
├── flymo-module-bpm/        Flowable 工作流与表单
├── flymo-module-ai/         AI 模型配置与基础能力
├── flymo-module-flymo/      服装商品上新业务模块
└── sql/mysql/flymo/         商品上新业务 DDL 与菜单脚本
```

`flymo-module-flymo` 包路径为 `cn.iocoder.flymo.module.flymo`，主要分层：

```text
controller/admin/
  aigeneration/    AI 生成任务、计划、候选、能力矩阵
  ledger/          款号全链路进度台账
  report/          上新效率日报
  sample/          样衣档案、流转、盘点
  task/            上新任务、节点计划
  process/         上新流程
  style/           款式确认
  material/        素材与分类
  prompt/          提示词与分类
  health/          健康检查
service/
  aigeneration/    AI 生成执行器、轮询、账本、候选、提示词扩写
  ...
job/               AiGenerationPollJob 视频/AI 任务轮询
listener/          流程节点、节点计划、平台审核监听
dal/dataobject/    业务实体（flymo_* 表）
```

业务表前缀为 `flymo_`，主要实体包括流程、款式、节点计划、节点输出、素材、提示词、AI 生成任务/计划/候选/调用账本、样衣档案/流水/盘点单等。

## 本地运行

前置环境：

- JDK 17 或 21
- Maven 3.9+
- MySQL 8
- Redis

步骤：

1. 创建 MySQL 数据库（默认配置示例为 `ruoyi-vue-pro`），导入基础数据库脚本 `sql/mysql/ruoyi-vue-pro.sql`。
2. 按编号顺序执行 `sql/mysql/flymo/` 下的 DDL 和菜单脚本，初始化商品上新业务表、菜单权限和初始配置。已有库升级时同样按编号补齐未执行的脚本。
3. 按本机环境调整 `flymo-server/src/main/resources/application-local.yaml` 中的 MySQL、Redis 等连接配置；不要把真实密钥提交到仓库。
4. 编译并启动服务（默认激活 `local` profile、端口 `48080`）：

```bash
mvn -DskipTests clean install

cd flymo-server
mvn spring-boot:run
```

服务启动后可通过以下接口做基础冒烟：

```text
GET http://127.0.0.1:48080/admin-api/flymo/health
```

返回 `UP` 表示业务模块已装配。

## AI 配置说明

商品上新相关配置前缀为 `flymo`，默认值定义在 `FlymoProperties`，可在 `application-*.yaml`、配置中心或环境变量中覆盖：

- `flymo.ai.image-executor.*`：图片生成线程池，默认 core=2、max=4、queue=50；
- `flymo.ai.image.*`：图片档位与原生单边上限，1K=1024、2K=1440、4K=3840，默认原生上限 1440，生图+超分总超时 10 分钟；
- `flymo.ai.upscale.*`：4K 超分开关、服务商、`modelId`、最大倍率、重试与轮询配置；使用超分时需要在模型配置中登记 `wanx2.1-imageedit` 并配置 `flymo.ai.upscale.model-id`；
- `flymo.ai.poll-video-seconds`、`flymo.ai.video-timeout-minutes`：视频轮询起始间隔和任务总超时；
- `flymo.ai.plan.max-items`、`flymo.ai.plan.approval-threshold`：批量计划最大条目数（默认 100）和二次审批阈值（默认 8）；
- `flymo.sample.*`：样衣退板日期与销量规则。

AI 服务商密钥应在模型配置页/配置中心或环境变量中维护，禁止写入 `application.properties` 等明文配置文件；真实付费调用前请确认对应账号、额度和白名单环境。

## 测试

```bash
mvn -pl flymo-module-flymo -am test
```

测试使用 H2 内存数据库，并 Mock 视频/图片 HTTP 客户端，不发起真实付费 AI 请求。核心用例覆盖流程节点处理、AI 任务状态机、调用账本与结果未知守卫、批量计划审批与选择性重跑、候选回写、样衣流转与盘点、进度台账和效率日报等。

## 数据库与部署注意事项

- 生产发布前按发布清单核对 `sql/mysql/flymo/` 中尚未执行的迁移脚本和菜单 SQL，不能只依赖旧版基础脚本。
- AI 轮询任务 `AiGenerationPollJob` 依赖 infra 定时任务记录，多节点部署下使用 Redisson 全局锁和任务级锁保证同一任务不并发轮询；上线时需在目标环境启用并确认执行节点。
- 真实付费 Provider（图片、4K 超分、视频）上线前需在目标环境完成冒烟验证；本地单测和 Mock 验证不等同于真实厂商接口验收。

## License

本项目基于 ruoyi-vue-pro 二次开发，沿用仓库原有 [LICENSE](LICENSE) 许可。
