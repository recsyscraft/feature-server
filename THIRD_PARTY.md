# 第三方与数据来源

中文 | [English](THIRD_PARTY.en.md)

项目采用与 RS Engine 一致的 [MIT License](LICENSE)，Copyright (c) 2026 RecSys Craft。
该许可证不替代第三方组件的许可证。

mvnw/mvnw.cmd 与配置沿用 RS Engine 的 Apache Maven Wrapper 3.3.4，保留脚本 Apache-2.0 授权头。
Wrapper 从 Maven Central 下载 Maven 3.9.9，不在仓库中提交其二进制。

Java 运行/测试依赖及构建工具记录在各模块 pom.xml 中，包括 gRPC Java、Protocol Buffers、
Lettuce、Jackson、SLF4J、JUnit，以及 Maven 的协议生成、资源复制和打包插件。
依赖保留各自授权；可执行 JAR 包含依赖，发布二进制时应继续保留依赖中的许可证与 NOTICE。
`compose.yaml` 引用外部 Redis 容器镜像，不包含该镜像或 Redis 源码；Redis 使用条件以所选版本的上游声明为准。

本仓库没有复制 MovieLens 数据、配套 sample-data 或训练模型。
LoadSampleData 从调用者提供的目录读取 users_profile.jsonl 与 movie_stats.jsonl，
并在导入时将 user_id 映射为 uid。README 中的本地演示路径指向配套 recommender-systems/sample-data；
源仓库的 MIT 许可及数据声明仍适用于该来源，不因导入 Redis 而改变。
若加入实际 MovieLens 数据、模型或其他资产，应单独核对原始使用条件并保留来源声明。
