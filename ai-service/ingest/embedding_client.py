"""Embedding 客户端：调用 Infinity 的 OpenAI 兼容 /embeddings 接口（bge-small-zh-v1.5，512 维）。"""

from typing import List

from . import http_utils


class EmbeddingClient:
    def __init__(
        self,
        endpoint: str,
        model: str,
        dimensions: int = 512,
        batch_size: int = 16,
        timeout: float = 15.0,
    ) -> None:
        self.endpoint = endpoint.rstrip("/")
        self.model = model
        self.dimensions = dimensions
        self.batch_size = max(1, batch_size)
        self.timeout = timeout

    def embed(self, texts: List[str]) -> List[List[float]]:
        if not texts:
            return []
        vectors: List[List[float]] = []
        for start in range(0, len(texts), self.batch_size):
            batch = texts[start : start + self.batch_size]
            vectors.extend(self._embed_batch(batch))
        if len(vectors) != len(texts):
            raise RuntimeError(f"Embedding 返回条数不一致：期望 {len(texts)}，实际 {len(vectors)}")
        return vectors

    def _embed_batch(self, batch: List[str]) -> List[List[float]]:
        status, body = http_utils.request_json(
            "POST",
            f"{self.endpoint}/embeddings",
            {"model": self.model, "input": batch},
            timeout=self.timeout,
        )
        if status < 200 or status >= 300:
            raise RuntimeError(f"Embedding 服务返回 HTTP {status}")
        data = body.get("data") if isinstance(body, dict) else None
        if not isinstance(data, list) or len(data) != len(batch):
            raise RuntimeError("Embedding 响应缺少 data 或条数不匹配")
        ordered = sorted(data, key=lambda item: item.get("index", 0))
        vectors: List[List[float]] = []
        for item in ordered:
            embedding = item.get("embedding")
            if not isinstance(embedding, list) or len(embedding) != self.dimensions:
                actual = len(embedding) if isinstance(embedding, list) else "N/A"
                raise RuntimeError(
                    f"Embedding 向量维度不一致：期望 {self.dimensions}，实际 {actual}"
                )
            vectors.append([float(x) for x in embedding])
        return vectors
