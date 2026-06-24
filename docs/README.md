# MyRTD 文档索引

半导体实时派工系统（Node.js + Node-RED）文档。建议按顺序阅读。

| 文档 | 内容 | 状态 |
|------|------|------|
| [system-overview.md](system-overview.md) | **系统总览**：架构 / 目录 / 数据模型 / 派工流程 / 生命周期 / Node-RED 集成 / 多库数据源 / 门户 / REST API / 运行 | ✅ 当前实现（权威） |
| [msg-schema.md](msg-schema.md) | flow 中 `msg` 消息结构约定（ctx / candidates / trace / payload） | ✅ 当前实现 |
| [rule-model.md](rule-model.md) | **算子 × 因子** 规则元模型（规则怎么建模、扩展法则） | ✅ 通用 |
| [cookbook.md](cookbook.md) | **规则配置示例集**：各算子 JSON / factor vs attr / IN-NOT IN / 多步 / 完整范例 / 因子清单 | ✅ 当前实现 |
| [waferview-whatnext.md](waferview-whatnext.md) | WaferView What-Next 规则（多步查询+过滤，对标 tx13A） | ✅ 当前实现 |
| [nodered-decision.md](nodered-decision.md) | 技术决策：为何用 Node-RED + 自定义领域节点 | ✅ 当前实现 |
| [architecture.md](architecture.md) | 早期概念架构（Java 版语境）：设计目标 / NFR / 分层 / 选型权衡 | ⚠️ 历史参考 |
| [industry-benchmark.md](industry-benchmark.md) | 业界派工实践与 KPI 综述 | 参考 |
| `SiView Introduction - RTD.v1.1.pptx` | IBM SiView RTD 产品介绍（对标参照） | 参考 |

> 旧 Java/Spring 实现归档于 [`../legacy-java/`](../legacy-java/)（与 `lib/` 1:1 对照，回归基准）。
> 上手与命令见根目录 [`../README.md`](../README.md)。
