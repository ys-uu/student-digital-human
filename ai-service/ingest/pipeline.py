"""入库流水线编排：MinIO 读取 → 解析 → 切片 → Embedding → Qdrant 写入 → 回调 Java。"""

import logging
import uuid
from dataclasses import dataclass
from typing import Any, Dict

from .callback_client import JavaCallbackClient
from .chunker import split_text
from .config import Config
from .embedding_client import EmbeddingClient
from .minio_reader import MinioReader
from .parser import parse_document
from .qdrant_client import QdrantClient

log = logging.getLogger("ingest.pipeline")


@dataclass
class IngestJob:
    document_id: int
    kb_id: int
    bucket_name: str
    object_key: str
    file_type: str
    task_no: str = ""

    @classmethod
    def from_payload(cls, payload: Dict[str, Any]) -> "IngestJob":
        if not isinstance(payload, dict):
            raise ValueError("请求体必须为 JSON 对象")
        document_id = _require_int(payload, "documentId", "document_id")
        kb_id = _require_int(payload, "kbId", "kb_id")
        bucket = str(payload.get("bucketName") or payload.get("bucket_name") or "").strip()
        object_key = str(payload.get("objectKey") or payload.get("object_key") or "").strip()
        file_type = str(payload.get("fileType") or payload.get("file_type") or "").strip()
        task_no = str(payload.get("taskNo") or payload.get("task_no") or "").strip()
        if not bucket:
            raise ValueError("bucketName 不能为空")
        if not object_key:
            raise ValueError("objectKey 不能为空")
        if not file_type:
            raise ValueError("fileType 不能为空")
        return cls(document_id, kb_id, bucket, object_key, file_type, task_no)


def _require_int(payload: Dict[str, Any], camel: str, snake: str) -> int:
    raw = payload.get(camel, payload.get(snake))
    if raw is None or raw == "":
        raise ValueError(f"{camel} 不能为空")
    try:
        value = int(raw)
    except (TypeError, ValueError) as exc:
        raise ValueError(f"{camel} 必须为整数") from exc
    if value <= 0:
        raise ValueError(f"{camel} 必须为正整数")
    return value


class IngestPipeline:
    def __init__(
        self,
        config: Config,
        minio_reader: MinioReader,
        embedding: EmbeddingClient,
        qdrant: QdrantClient,
        callback: JavaCallbackClient,
    ) -> None:
        self.config = config
        self.minio = minio_reader
        self.embedding = embedding
        self.qdrant = qdrant
        self.callback = callback

    def run(self, job: IngestJob) -> None:
        """执行一次入库（在后台线程调用）；成功或失败都会回调 Java。"""
        log.info(
            "开始入库 taskNo=%s documentId=%s kbId=%s bucket=%s key=%s",
            job.task_no, job.document_id, job.kb_id, job.bucket_name, job.object_key,
        )
        try:
            data = self.minio.get_object(job.bucket_name, job.object_key)
            parsed = parse_document(data, job.file_type, job.object_key)
            chunks = split_text(
                parsed.text,
                chunk_size=self.config.chunk_size,
                overlap=self.config.chunk_overlap,
                source_page=1,
            )
            if not chunks:
                raise ValueError("解析结果为空，无法切片")
            vectors = self.embedding.embed([chunk.content for chunk in chunks])
            if len(vectors) != len(chunks):
                raise RuntimeError("向量数量与切片数量不一致")

            self.qdrant.ensure_collection()
            # 重复入库 / 失败重试：先按 document_id 删旧向量，再写入新向量，保证索引不重复
            self.qdrant.delete_by_document(job.document_id)

            points = []
            callback_chunks = []
            for chunk, vector in zip(chunks, vectors):
                vector_id = str(uuid.uuid4())
                points.append(
                    {
                        "id": vector_id,
                        "vector": vector,
                        # 契约（与 app/services/rag_service.py 对齐）：
                        #   1) content —— 检索命中后直接拼进提示词，缺了会被 _to_chunks 丢弃，
                        #      表现为「向量相似度够、但永远检索无命中」；
                        #   2) is_deleted —— 检索侧 filter 强制要求 is_deleted=false，缺字段即被过滤掉。
                        # 注意 kb_id / document_id 保持整数：qdrant_client 的 payload 索引是
                        # integer，delete_by_document / count 也都按 int 过滤，类型必须一致。
                        "payload": {
                            "kb_id": job.kb_id,
                            "document_id": job.document_id,
                            "chunk_index": chunk.chunk_index,
                            "source_page": chunk.source_page,
                            "content": chunk.content,
                            "content_summary": chunk.content_summary,
                            "is_deleted": False,
                        },
                    }
                )
                callback_chunks.append(
                    {
                        "chunkIndex": chunk.chunk_index,
                        "content": chunk.content,
                        "contentSummary": chunk.content_summary,
                        "sourcePage": chunk.source_page,
                        "tokenCount": chunk.token_count,
                        "vectorId": vector_id,
                    }
                )
            try:
                self.qdrant.upsert_points(points)
            except Exception:
                self._safe_delete(job.document_id)
                raise

            self.callback.success(job.document_id, callback_chunks)
            log.info(
                "入库成功 taskNo=%s documentId=%s kbId=%s chunks=%s",
                job.task_no, job.document_id, job.kb_id, len(callback_chunks),
            )
        except Exception as exc:  # noqa: BLE001
            log.exception("入库失败 documentId=%s taskNo=%s err=%s", job.document_id, job.task_no, exc)
            self._safe_delete(job.document_id)
            try:
                self.callback.failure(job.document_id, str(exc))
            except Exception as callback_exc:  # noqa: BLE001
                log.error("入库失败回调也失败 documentId=%s err=%s", job.document_id, callback_exc)

    def _safe_delete(self, document_id: int) -> None:
        try:
            self.qdrant.delete_by_document(document_id)
        except Exception as exc:  # noqa: BLE001
            log.warning("清理文档向量失败 documentId=%s err=%s", document_id, exc)
