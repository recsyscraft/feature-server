# Feature Server

中文 | [English](README.en.md)

使用 Java 11 / Maven 构建的 Redis 在线特征服务，提供用户与电影的批量 gRPC 查询。
设计依据：`../recommender-articles/zh/architecture/07-pipeline.md` 第 4 章、
`../recommender-systems/README.md`、`docs/Design.md` 与 `docs/Features.md`，
并采用 RS Engine 的 `uid`、trace、版本和剩余预算约定。

## 范围与结构

- `feature-api`：v1 proto 与生成的 Java stub，可独立供 RS Engine 引用；proto 同时打入 JAR。
- `feature-service`：gRPC 服务、输入验证、异步批量 Redis HGETALL、FeatureStore 存储扩展接口。
- `LoadSampleData`：从离线 JSONL 导入 Redis 用户和电影特征，供本机联调。

首期不实现 HBase、本地缓存、交叉特征、特征向量拼接、实时 pipeline、默认值填充和自动版本切换。
交叉特征与模型输入顺序仍由 RS Engine Feature Processor 管理；电影 embedding 在 Milvus。
未来可通过 FeatureStore 增加存储/缓存适配层，服务层增加融合与默认值策略。

## 快速运行

需要 JDK 11/17；提供与 RS Engine 相同的 Maven Wrapper（Maven 3.9.9），无需预装 Maven。首次运行需要网络。Windows 使用 `mvnw.cmd`。Redis 可自行启动，或使用 Docker Compose：

```bash
./mvnw verify
# 以下命令在 feature-server 目录执行
docker compose up -d redis
java -cp feature-service/target/feature-service-1.0-SNAPSHOT.jar \
  org.recsyscraft.feature.tools.LoadSampleData ../recommender-systems/sample-data
java -jar feature-service/target/feature-service-1.0-SNAPSHOT.jar
```

另一个终端，使用 grpcurl（服务已启用 reflection）：

```bash
grpcurl -plaintext -d '{"uid":"u_1","movie_ids":["m_260","m_missing"],"trace_id":"demo_1"}' \
  localhost:9090 recsyscraft.feature.v1.FeatureService/GetFeatures
```

缺失实体保留 ID 和 `MISSING` 状态，不会从列表中消失；空 uid 表示匿名，只读电影。
默认构建包含无外部依赖的 gRPC 测试；真实 Redis 测试需要显式配置：

```bash
FEATURE_TEST_REDIS_URI=redis://localhost:6379/0 ./mvnw verify
```

## 配置

| 环境变量 | 默认 | 说明 |
| --- | --- | --- |
| REDIS_URI | redis://localhost:6379/0 | Lettuce URI，支持认证/TLS；不要提交凭据 |
| REDIS_TIMEOUT_MS | 100 | Redis 命令超时，正整数 |
| GRPC_HOST | 127.0.0.1 | 本地默认监听地址；容器部署设为 0.0.0.0 |
| GRPC_PORT | 9090 | gRPC 端口 |
| FEATURE_DEFAULT_VERSION | v1 | 请求未指定时使用的版本 |
| FEATURE_ALLOWED_VERSIONS | v1 | 逗号分隔版本白名单，必须包含默认版本 |

当前 Redis 适配只支持单节点，Cluster/Sentinel 是后续扩展。
Redis 启动不可连接时进程启动失败；运行期间读取失败返回 UNAVAILABLE，客户端负责明确降级。
服务是明文 gRPC，无鉴权，面向本地/可信内网联调；正式部署需要补充 TLS、鉴权、限流与监控。

## Redis 与协议契约

v1 使用 hash key：`uf:{uid}`、`mf:{movie_id}`（花括号为占位符，不是 key 字面量）。
其它版本采用 `fs:{version}:uf:{uid}`、`fs:{version}:mf:{movie_id}`。
查询前校验版本白名单，一次请求固定版本。首期通过请求显式选择版本，或修改默认配置并重启；
这不提供跨实例原子切换。后续可新增版本指针及发布/回滚控制面。
新版本导入示例：`LoadSampleData DATA_DIR v2`，随后将 v2 加入服务白名单。
数据导入逐实体原子替换，整个数据集不具备事务；导入失败可能已有部分实体写入。
导入 v1 会覆盖既有同名实体，联调建议使用独立 Redis database。

每个 hash field 的 value 必须是 JSON literal：数字 `25`、字符串 `"M"`、数组 `["Drama"]`、对象 `{"Drama":0.5}`。
`fields_json` 原样返回该表示；服务不负责特征 schema/类型转换，写入方须遵守此约定。
导入工具将源数据 `user_id` 字段映射为 `uid`；电影字段保持 `movie_id`。
`recent_rated_movie_ids` 只有最近 20 条，不能替代完整已评分历史的过滤数据源。
模型维度以 `feature_names.json` 为准，不能使用 map 迭代顺序。

GetFeatures 单次最多 1000 个唯一 movie_ids，结果保持请求顺序，可同时查询一个用户。
ID 为不透明字符串，不 trim、不改大小写，长度 1..128，不接受控制字符。
trace_id 可为空，或为 1..64 个字母/数字/下划线/连字符，响应回传。
无实体、重复/空 movie ID、非法 trace 或不支持版本返回 INVALID_ARGUMENT。
数据缺失返回 MISSING；Redis 错误/超时返回 UNAVAILABLE，不伪装为空特征成功。
客户端超时返回 DEADLINE_EXCEEDED；服务在请求取消后停止发送响应，已经发出的 Redis 命令
仍受 Redis 超时约束，不承诺后端命令取消或跨实体一致性快照。

## RS Engine 接入

RS Engine 从同步的 proto 副本生成 stub。在线运行时按[接入指南](https://github.com/recsyscraft/rs-engine/blob/HEAD/docs/p8-movielens-online.md)配置 `FEATURE_TARGET` 和 `FEATURE_VERSION`。其他 Java 客户端可以构建并使用 `org.recsyscraft:feature-api:1.0-SNAPSHOT`。

## 贡献与许可证

开发与测试见 [CONTRIBUTING.md](CONTRIBUTING.md)、[开发说明](docs/development.md)。
项目采用与 RS Engine 一致的 [MIT License](LICENSE)；第三方及数据来源见 [THIRD_PARTY.md](THIRD_PARTY.md)。
