# 开发说明

## 模块边界

`feature-api` 保存唯一的 v1 proto 来源，Maven 生成 Java gRPC stub，JAR 内同时携带 proto。
RS Engine 依赖该 API artifact 和 gRPC transport，不依赖 `feature-service`。

`feature-service` 中 FeatureGrpcService 校验请求、选定版本、生成 key、组装有序响应。
FeatureStore 定义异步读取边界：结果与输入 key 一一对应，空 map 表示缺失，存储失败以异常完成。
RedisFeatureStore 使用共享 Lettuce 连接发出异步 HGETALL，启用命令超时和有限命令队列。
这不是跨 key 的快照读取，也不提供多副本、Cluster 或 Sentinel 管理。

LoadSampleData 使用独立连接，逐实体通过 MULTI/EXEC 替换 hash；不具备整个数据集事务。
它是本地 bootstrap 工具，不能代替正式 Feeder、批量版本发布或回滚控制面。

## 验证

| 测试 | 覆盖 |
| --- | --- |
| FeatureGrpcServiceTest | 实际 in-process gRPC 调用、顺序、缺失、JSON 原样返回、匿名、版本、输入验证、错误与客户端 deadline |
| RedisFeatureStoreTest | 显式配置 Redis 后验证真实 hash 读取、复杂字段和缺失 |

`./mvnw clean verify` 会重新生成协议代码、运行测试并构建可执行 JAR。
需要本地 Redis 的启动、数据导入和 grpcurl 查询步骤见 [README](../README.md)。
默认测试不需要 Redis；集成测试需要 `FEATURE_TEST_REDIS_URI`，CI 的独立 Redis job 会设置此变量。

## 扩展方向

通过 FeatureStore 新增存储适配、缓存装饰器或路由层；先定义一致性、超时和失效语义，再新增实现。
版本目前由请求或启动配置选择；全量发布需要另建经过校验的原子指针切换控制面。
实时/批量融合、默认特征策略、鉴权与可观测性尚未实现。
