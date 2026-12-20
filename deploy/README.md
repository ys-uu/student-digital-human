# 本地演示镜像构建

交付目录为 delivery/AiTutor，启动和验收见 [演示说明](run/演示说明.md)。该目录和镜像归档不提交 Git。使用独立项目 aitutor-show，开发用 compose 文件保持原样。

在仓库根目录使用 PowerShell 7.4 或更新版本，运行 ./deploy/rebuild.ps1。脚本要求新的 delivery 目录，先另存以往产物。构建机需要 JDK 17、Maven、Node.js、已安装前端依赖、Docker Desktop Linux amd64 和 Compose v2。可用 -Maven 指定 mvn.cmd。构建用到以下本地资源。

- docker-compose.demo.yml 提供数据库和初始化脚本顺序，docker-compose.yml 提供第三方服务定义。预先准备其中的 MySQL、MongoDB、Redis、Kafka、MinIO、Elasticsearch IK、Qdrant、Infinity 镜像，以及 nginx:1.28-alpine 和 eclipse-temurin:17-jre-alpine。
- aitutor-ai-service:local 用作 Python 依赖基础镜像，构建时覆盖为当前 app 和 ingest。依赖发生变化时先从 ai-service/Dockerfile 重建该基础镜像。
- 从运行中的 aitutor-embedding 提取 BAAI/bge-small-zh-v1.5 模型目录，可通过 -ModelContainer 指定来源。仅复制模型，避免打包凭据或整个缓存卷。
- Maven 在隔离目录中构建，排除 application-dev.yaml，使用公共模板加容器环境变量。打包跳过单元测试，另用 verify.cmd 做登录验收。

分发时只打包 delivery/AiTutor，排除启动后产生的 .env。应使用支持 ZIP64 的工具。压缩包内不需要源码、构建缓存、开发者私有配置或已有数据库卷。
