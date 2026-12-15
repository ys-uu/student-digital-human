"""入库服务配置：全部通过环境变量注入，不在代码或仓库中保存密钥。"""

import os


def _env(name: str, default: str = "") -> str:
    value = os.environ.get(name)
    return value.strip() if value is not None and value.strip() != "" else default


class Config:
    """从环境变量读取运行配置，测试可直接构造后覆盖字段。"""

    def __init__(self) -> None:
        # 服务监听（Docker 内为 0.0.0.0:8000，与 Nginx / Java 约定一致）
        self.host = _env("INGEST_HOST", "0.0.0.0")
        self.port = int(_env("INGEST_PORT", "8000"))

        # 服务间内部令牌，必须与 Java 端 aitutor.internal.token 一致
        self.internal_token = _env("AITUTOR_INTERNAL_TOKEN", "")
        # 回调 Java 的内部地址；本地开发默认 localhost:8080，Docker 内为 http://backend:8080
        self.java_base_url = _env("AITUTOR_JAVA_INTERNAL_BASE_URL", "http://localhost:8080").rstrip("/")

        # MinIO 只读凭证（独立账号，仅授予 documents 桶只读权限）
        self.minio_endpoint = _env("MINIO_ENDPOINT", "http://localhost:9000").rstrip("/")
        self.minio_access_key = _env("MINIO_INGEST_ACCESS_KEY", _env("MINIO_ACCESS_KEY", ""))
        self.minio_secret_key = _env("MINIO_INGEST_SECRET_KEY", _env("MINIO_SECRET_KEY", ""))
        self.minio_region = _env("MINIO_REGION", "us-east-1")
        self.minio_allowed_buckets = _env("MINIO_INGEST_ALLOWED_BUCKETS", "documents")

        # Embedding（Infinity，OpenAI 兼容接口，BAAI/bge-small-zh-v1.5 512 维）
        self.embedding_endpoint = _env(
            "AITUTOR_KNOWLEDGE_EMBEDDING_ENDPOINT", "http://localhost:8081"
        ).rstrip("/")
        self.embedding_model = _env(
            "AITUTOR_KNOWLEDGE_EMBEDDING_MODEL", "BAAI/bge-small-zh-v1.5"
        )
        self.embedding_dimensions = int(_env("AITUTOR_KNOWLEDGE_EMBEDDING_DIMENSIONS", "512"))
        self.embedding_batch_size = int(_env("INGEST_EMBEDDING_BATCH_SIZE", "16"))

        # Qdrant：collection 名携带 embedding 模型标识
        self.qdrant_endpoint = _env("AITUTOR_QDRANT_ENDPOINT", "http://localhost:6333").rstrip("/")
        self.qdrant_collection = _env(
            "AITUTOR_KNOWLEDGE_QDRANT_COLLECTION", "chunks_bge_small_zh"
        )

        # 切片参数：500~800 字符、50~100 重叠（架构设计文档 5.5 基线）
        self.chunk_size = int(_env("INGEST_CHUNK_SIZE", "500"))
        self.chunk_overlap = int(_env("INGEST_CHUNK_OVERLAP", "80"))

        # HTTP 超时与对象大小上限
        self.http_timeout = float(_env("INGEST_HTTP_TIMEOUT", "15"))
        self.max_object_bytes = int(_env("INGEST_MAX_OBJECT_BYTES", str(10 * 1024 * 1024)))

    def allowed_buckets(self) -> set:
        return {b.strip() for b in self.minio_allowed_buckets.split(",") if b.strip()}
