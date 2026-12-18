"""知识库文档入库流水线（成员 E）。

独立运行入口：python -m ingest.server
不依赖第三方 Python 包，仅使用标准库；MinIO / Embedding / Qdrant / Java 回调地址与令牌
均通过环境变量注入（见 ingest/config.py 与 ai-service/README.md）。
"""

__all__ = ["__version__"]
__version__ = "1.0.0"
