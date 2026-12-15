"""Qdrant REST 客户端：集合初始化、按 document_id 清理、批量 upsert、按 kb_id 过滤检索。"""

import logging
from typing import Dict, List, Optional

from . import http_utils
from .http_utils import HttpError

log = logging.getLogger("ingest.qdrant")


class QdrantClient:
    def __init__(self, endpoint: str, collection: str, dimensions: int = 512, timeout: float = 15.0) -> None:
        self.endpoint = endpoint.rstrip("/")
        self.collection = collection
        self.dimensions = dimensions
        self.timeout = timeout
        self._ensured = False

    def ensure_collection(self) -> None:
        if self._ensured:
            return
        try:
            http_utils.request_json(
                "GET", f"{self.endpoint}/collections/{self.collection}", timeout=self.timeout
            )
        except HttpError as exc:
            if exc.status != 404:
                raise
            http_utils.request_json(
                "PUT",
                f"{self.endpoint}/collections/{self.collection}",
                {"vectors": {"size": self.dimensions, "distance": "Cosine"}},
                timeout=self.timeout,
            )
            log.info("已创建 Qdrant collection=%s dim=%s", self.collection, self.dimensions)
        # payload 过滤字段建索引（失败不影响写入，仅记录调试日志）
        for field in ("kb_id", "document_id"):
            try:
                http_utils.request_json(
                    "PUT",
                    f"{self.endpoint}/collections/{self.collection}/index?wait=true",
                    {"field_name": field, "field_schema": "integer"},
                    timeout=self.timeout,
                )
            except Exception as exc:  # noqa: BLE001
                log.debug("创建 payload 索引跳过 field=%s: %s", field, exc)
        self._ensured = True

    def delete_by_document(self, document_id: int) -> None:
        """按 document_id 过滤删除该文档全部向量；集合不存在视为已清理。"""
        try:
            http_utils.request_json(
                "POST",
                f"{self.endpoint}/collections/{self.collection}/points/delete?wait=true",
                {
                    "filter": {
                        "must": [
                            {"key": "document_id", "match": {"value": int(document_id)}}
                        ]
                    }
                },
                timeout=self.timeout,
            )
        except HttpError as exc:
            if exc.status == 404:
                return
            raise

    def upsert_points(self, points: List[Dict]) -> None:
        if not points:
            return
        http_utils.request_json(
            "PUT",
            f"{self.endpoint}/collections/{self.collection}/points?wait=true",
            {"points": points},
            timeout=self.timeout,
        )

    def search(self, vector: List[float], kb_id: int, limit: int = 5) -> List[Dict]:
        """按 kb_id payload 过滤检索，供验收 / 自测核对「同库可召回、他库过滤」。"""
        _, body = http_utils.request_json(
            "POST",
            f"{self.endpoint}/collections/{self.collection}/points/query",
            {
                "query": vector,
                "limit": limit,
                "with_payload": True,
                "filter": {
                    "must": [{"key": "kb_id", "match": {"value": int(kb_id)}}]
                },
            },
            timeout=self.timeout,
        )
        result = body.get("result") if isinstance(body, dict) else None
        if isinstance(result, dict):
            return result.get("points", [])
        if isinstance(result, list):
            return result
        return []

    def count(self, document_id: Optional[int] = None, kb_id: Optional[int] = None) -> int:
        must = []
        if document_id is not None:
            must.append({"key": "document_id", "match": {"value": int(document_id)}})
        if kb_id is not None:
            must.append({"key": "kb_id", "match": {"value": int(kb_id)}})
        _, body = http_utils.request_json(
            "POST",
            f"{self.endpoint}/collections/{self.collection}/points/count",
            {"filter": {"must": must} if must else {}, "exact": True},
            timeout=self.timeout,
        )
        result = body.get("result") if isinstance(body, dict) else {}
        return int(result.get("count", 0))
