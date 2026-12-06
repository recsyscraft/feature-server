# 贡献与测试

请先阅读 [README](README.md)和[开发说明](docs/development.md)。
项目目前是 Redis 在线特征服务骨架；保持协议包与服务实现分离，避免把电影模型计算放入存储层。

## 构建环境

支持 JDK 11/17。Maven Wrapper 与 RS Engine 一致：Wrapper 3.3.4、Maven 3.9.9，only-script 模式。
Unix 使用 `./mvnw`，Windows 使用 `mvnw.cmd`，无需预装 Maven；首次使用需要网络下载。

```bash
./mvnw clean verify
```

报告位于 `feature-service/target/surefire-reports`。默认真实 Redis 测试跳过，不能把默认构建成功解释为 Redis 已联调。
在独立测试 Redis 中验证存储层：

```bash
FEATURE_TEST_REDIS_URI=redis://localhost:6379/0 ./mvnw verify
```

PowerShell：

```powershell
$env:FEATURE_TEST_REDIS_URI = 'redis://localhost:6379/0'
./mvnw.cmd verify
```

集成测试只创建带随机 UUID 的 `fs-test:` key，结束时删除；不要使用生产 Redis。
CI 在 Linux/macOS/Windows 的 JDK 11，以及 Linux 的 JDK 17 构建；另一个 Linux job 使用 Redis 验证集成测试。

## 变更约定

- 保持 uid、trace、版本、剩余预算与 RS Engine 的边界一致。
- proto 修改保持字段编号和向后兼容，不重复使用已删除字段编号。
- 保持批量响应顺序；区分 MISSING、INVALID_ARGUMENT 和 UNAVAILABLE，故障不能伪装成缺失。
- Redis 连接是共享资源，不关闭自动 flush，不在共享连接上执行事务。
- 变更公开配置、key 格式或 JSON 表示时，同步 README 中英文、示例和对应测试。
- 提交说明写清问题、行为变化、验证和实际限制；提交前执行 `git diff --check`。

贡献按项目 [MIT License](LICENSE) 授权。保留第三方授权头；依赖与数据来源见 [THIRD_PARTY.md](THIRD_PARTY.md)。
