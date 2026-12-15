"""独立入库服务入口（标准库 ThreadingHTTPServer，可脱离 FastAPI 单独运行）。

接口：
  POST   /internal/ingest                         触发入库（17.6.4，异步执行，立即返回）
  DELETE /internal/documents/{documentId}/vectors 按 document_id 清理 Qdrant 向量
  GET    /health                                  存活检查（无令牌）

所有 /internal/** 请求必须携带 X-Internal-Token，缺失或错误返回 HTTP 401。

运行：在 ai-service 目录执行 `python -m ingest.server`（环境变量见 README.md）。
"""

import hmac
import json
import logging
import re
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from .callback_client import JavaCallbackClient
from .config import Config
from .embedding_client import EmbeddingClient
from .minio_reader import MinioReader
from .pipeline import IngestJob, IngestPipeline
from .qdrant_client import QdrantClient

log = logging.getLogger("ingest.server")

VECTORS_PATH = re.compile(r"^/internal/documents/(\d+)/vectors$")
MAX_BODY_BYTES = 1024 * 1024


class IngestHTTPServer(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True

    def __init__(self, address, config: Config, pipeline: IngestPipeline, qdrant: QdrantClient):
        super().__init__(address, IngestHandler)
        self.config = config
        self.pipeline = pipeline
        self.qdrant = qdrant


class IngestHandler(BaseHTTPRequestHandler):
    server_version = "aitutor-ingest/1.0"

    def log_message(self, format, *args):  # noqa: A002
        log.debug("%s - %s", self.address_string(), format % args)

    # ---------- 基础工具 ----------

    def _send_json(self, status: int, payload: dict) -> None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _error(self, status: int, code: int, msg: str) -> None:
        self._send_json(status, {"code": code, "msg": msg, "data": None})

    def _check_token(self) -> bool:
        expected = (self.server.config.internal_token or "").strip()
        actual = self.headers.get("X-Internal-Token")
        if not expected or actual is None or not hmac.compare_digest(expected, actual):
            log.warning("内部令牌校验失败 path=%s tokenPresent=%s", self.path, actual is not None)
            self._error(401, 1002, "内部令牌缺失或无效")
            return False
        return True

    def _read_json_body(self):
        try:
            length = int(self.headers.get("Content-Length") or 0)
        except ValueError:
            raise ValueError("Content-Length 非法")
        if length <= 0 or length > MAX_BODY_BYTES:
            raise ValueError("请求体为空或过大")
        raw = self.rfile.read(length)
        try:
            return json.loads(raw.decode("utf-8"))
        except (UnicodeDecodeError, ValueError) as exc:
            raise ValueError("请求体不是合法 JSON") from exc

    # ---------- 路由 ----------

    def do_GET(self):  # noqa: N802
        if self.path == "/health":
            self._send_json(200, {"status": "ok"})
            return
        if self.path.startswith("/internal/"):
            if not self._check_token():
                return
        self._error(404, 1005, "接口不存在")

    def do_POST(self):  # noqa: N802
        if self.path != "/internal/ingest":
            self._error(404, 1005, "接口不存在")
            return
        if not self._check_token():
            return
        try:
            payload = self._read_json_body()
            job = IngestJob.from_payload(payload)
        except ValueError as exc:
            self._error(400, 1001, str(exc))
            return

        # 立即返回，入库流水线在后台线程执行
        thread = threading.Thread(
            target=self.server.pipeline.run, args=(job,), daemon=True,
            name=f"ingest-{job.document_id}",
        )
        thread.start()
        log.info(
            "已接收入库任务 taskNo=%s documentId=%s kbId=%s", job.task_no, job.document_id, job.kb_id
        )
        self._send_json(
            200,
            {
                "code": 200,
                "msg": "accepted",
                "data": {"taskNo": job.task_no, "documentId": job.document_id},
            },
        )

    def do_DELETE(self):  # noqa: N802
        match = VECTORS_PATH.match(self.path)
        if not match:
            self._error(404, 1005, "接口不存在")
            return
        if not self._check_token():
            return
        document_id = int(match.group(1))
        try:
            self.server.qdrant.delete_by_document(document_id)
        except Exception as exc:  # noqa: BLE001
            log.exception("清理向量失败 documentId=%s", document_id)
            self._error(500, 9999, f"清理向量失败：{exc}")
            return
        log.info("已按 documentId=%s 清理向量", document_id)
        self._send_json(200, {"code": 200, "msg": "success", "data": {"documentId": document_id}})


def build_runtime(config: Config):
    minio = MinioReader(
        endpoint=config.minio_endpoint,
        access_key=config.minio_access_key,
        secret_key=config.minio_secret_key,
        region=config.minio_region,
        timeout=config.http_timeout,
        max_bytes=config.max_object_bytes,
        allowed_buckets=config.allowed_buckets(),
    )
    embedding = EmbeddingClient(
        endpoint=config.embedding_endpoint,
        model=config.embedding_model,
        dimensions=config.embedding_dimensions,
        batch_size=config.embedding_batch_size,
        timeout=config.http_timeout,
    )
    qdrant = QdrantClient(
        endpoint=config.qdrant_endpoint,
        collection=config.qdrant_collection,
        dimensions=config.embedding_dimensions,
        timeout=config.http_timeout,
    )
    callback = JavaCallbackClient(
        java_base_url=config.java_base_url,
        internal_token=config.internal_token,
        timeout=config.http_timeout,
    )
    pipeline = IngestPipeline(config, minio, embedding, qdrant, callback)
    return pipeline, qdrant


def main() -> None:
    logging.basicConfig(
        level=logging.INFO,
        format="%(asctime)s [%(threadName)s] %(levelname)s %(name)s - %(message)s",
    )
    config = Config()
    if not config.internal_token:
        log.warning("AITUTOR_INTERNAL_TOKEN 未配置：/internal/** 将全部拒绝（401）")
    pipeline, qdrant = build_runtime(config)
    server = IngestHTTPServer((config.host, config.port), config, pipeline, qdrant)
    log.info(
        "入库服务启动 http://%s:%s collection=%s embedding=%s/%s",
        config.host, config.port, config.qdrant_collection, config.embedding_endpoint, config.embedding_model,
    )
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        log.info("入库服务停止")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
