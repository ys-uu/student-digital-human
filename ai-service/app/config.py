# -*- coding: utf-8 -*-
"""集中配置：全部从环境变量读取，缺失关键项时启动直接失败。

对应规范：
- 17.7 跨服务认证契约：JWT_SECRET 必须与 Java 完全一致；X-Internal-Token 由环境变量注入
- 17.6 内部接口：走后端容器网络
"""
from __future__ import annotations

from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict

# .env 在 ai-service 根目录（app/ 的上一级）
# 必须用绝对路径：pydantic 的 env_file 是相对「进程工作目录」的，
# 从别的工作目录启动（如 pytest、PyCharm）时会静默读不到配置。
_ENV_FILE = Path(__file__).resolve().parents[1] / ".env"


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=str(_ENV_FILE),
        env_file_encoding="utf-8",
        extra="ignore",
    )

    # ----- 服务自身 -----
    APP_NAME: str = "aitutor-ai-service"
    # 容器内固定 8000：Nginx 的 location /api/v1/ai/ 直接 proxy 到 ai-service:8000
    APP_PORT: int = 8000

    # ----- 鉴权（17.7）-----
    # 必须与 Java 的 jwt.secret 完全一致（application-dev.yaml:13，Java 端有 32 字节长度校验）
    JWT_SECRET: str
    JWT_ALGORITHM: str = "HS256"
    # 服务间调用凭证（17.6），Java 侧校验
    INTERNAL_TOKEN: str

    # ----- Redis：token 黑名单（退出登录后立即失效）-----
    REDIS_HOST: str = "redis"
    REDIS_PORT: int = 6379          # 容器内是 6379；宿主机映射端口是 6381
    REDIS_DB: int = 0
    REDIS_PASSWORD: str = ""
    # 与 backend/common/RedisKeys.java:16 的 TOKEN_BLACKLIST 严格一致
    BLACKLIST_KEY_TEMPLATE: str = "ai_tutor:auth:blacklist:{token}"

    # ----- Java 主服务（17.6.1 / 17.6.2）-----
    JAVA_BASE_URL: str = "http://backend:8080"
    JAVA_TIMEOUT_SEC: float = 10.0

    # ----- 第三方大模型（DeepSeek，OpenAI 兼容协议）-----
    LLM_BASE_URL: str = "https://api.deepseek.com/v1"
    LLM_API_KEY: str
    LLM_MODEL: str = "deepseek-chat"
    LLM_TEMPERATURE: float = 0.7
    # 连接超时 / 读取超时（秒）。读取超时需小于 Nginx 的 proxy_read_timeout(300s)
    LLM_CONNECT_TIMEOUT: float = 10.0
    LLM_READ_TIMEOUT: float = 120.0
    # 仅连接阶段允许重试；已输出过 delta 绝不重试（否则会重复回答）
    LLM_MAX_RETRIES: int = 1

    # ----- 图片搜题：视觉模型（FR-03）-----
    # 图片消息改由支持 image 输入的模型直接看图作答，不再走 OCR。
    # 必须是提供 input_modalities 含 "image" 的模型（如 deepseek-flash）。
    VISION_MODEL: str = "deepseek-flash"
    # 视觉模型的输出上限。注意：该模型会先花大量 token 在 reasoning 上，
    # 给太小会出现「有 usage 但 content 为空」，所以独立设一个较大的值。
    VISION_MAX_TOKENS: int = 3000
    # 单张图片 base64 后的大小上限（字节），超过时提示用户压缩
    VISION_MAX_IMAGE_BYTES: int = 4 * 1024 * 1024

    # ----- 图片搜题：按 objectKey 直读 MinIO -----
    # 为什么不用预签名 URL：URL 里的 host 是给浏览器用的（localhost:9000），
    # 而本服务在容器里，容器内的 localhost 指向自身；且 SigV4 把 Host 计入签名，
    # 改 host 会导致 403。因此改为用只读凭证按 objectKey 直接取对象。
    # 与 ingest 流水线复用同一套环境变量与 MinioReader 实现（零额外依赖）。
    MINIO_ENDPOINT: str = "http://minio:9000"
    MINIO_INGEST_ACCESS_KEY: str = ""
    MINIO_INGEST_SECRET_KEY: str = ""
    MINIO_REGION: str = "us-east-1"
    # 浏览器能访问的 MinIO 地址（签发可显示 URL 时用；容器内地址 minio:9000 浏览器打不开）
    MINIO_PUBLIC_ENDPOINT: str = "http://localhost:9000"
    # 与 ingest 保持一致：只允许读这个桶
    MINIO_INGEST_ALLOWED_BUCKETS: str = "documents"

    # ----- 上下文与流控 -----
    # 拉取的历史消息条数上限，避免上下文过长挤爆 token
    CONTEXT_MESSAGE_LIMIT: int = 20
    # 首 token 前的心跳间隔（秒），防止中间层把空闲连接掐断
    SSE_HEARTBEAT_SEC: float = 15.0

    # ----- 系统提示词 -----
    SYSTEM_PROMPT: str = (
        "你是「大学生辅助学习 AI 数字人系统」里的学习伴侣，面向大学生答疑。"
        "要求：1) 用中文回答，语气温和耐心；"
        "2) 先给出思路，再给步骤，不要只丢结论；"
        "3) 涉及数学公式时使用 LaTeX 写法；"
        "4) 不确定的内容要如实说明，不要编造。"
    )

    # ----- RAG 检索（接口文档 17.5.1 / 方案《RAG与向量检索实现方案》）-----
    # 总开关：检索出问题时可立即关闭，退化为通用回答
    RAG_ENABLED: bool = True

    # Embedding（Infinity，OpenAI 兼容）
    # Docker 内用服务名 embedding:7997；宿主机直连用 127.0.0.1:8081（容器端口映射）
    EMBEDDING_URL: str = "http://embedding:7997"
    EMBEDDING_MODEL: str = "BAAI/bge-small-zh-v1.5"
    EMBEDDING_TIMEOUT: float = 10.0

    # Qdrant
    # Docker 内用服务名 qdrant:6333；宿主机直连用 127.0.0.1:6333
    QDRANT_URL: str = "http://qdrant:6333"
    QDRANT_COLLECTION: str = "knowledge_chunks"
    QDRANT_TIMEOUT: float = 10.0

    # 检索参数
    RAG_TOP_K: int = 5
    # 低于此分视为不相关，不进入上下文（实测无关问题通常 < 0.5）
    RAG_SCORE_THRESHOLD: float = 0.5
    # 拼进提示词的参考片段总字数上限，防止挤爆 token 预算
    RAG_MAX_CONTEXT_CHARS: int = 3000
    # 查询改写生成的变体数上限（1 = 不改写；3 = 原问题 + 2 个变体）
    RAG_MAX_QUERY_VARIANTS: int = 3

    # ----- 联网搜索（可选增强，默认关闭）-----
    # 定位：知识库未命中时的降级补充，不是主路径。
    # 答辩教室可能断网，默认关闭；需要时在 .env 里改为 true。
    WEB_SEARCH_ENABLED: bool = False
    # 供应商：bocha（博查，中文好）/ serper（Google 代理）
    WEB_SEARCH_PROVIDER: str = "bocha"
    WEB_SEARCH_API_KEY: str = ""
    # 超时要短：联网是增强，不能拖慢对话
    WEB_SEARCH_TIMEOUT: float = 5.0
    WEB_SEARCH_MAX_RESULTS: int = 3
    # 联网结果拼进提示词的总字数上限
    WEB_SEARCH_MAX_CHARS: int = 1500


settings = Settings()  # 缺失 JWT_SECRET / INTERNAL_TOKEN / LLM_API_KEY 时此处直接抛错