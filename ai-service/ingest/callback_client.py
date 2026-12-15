"""入库结果回调 Java（17.6.5）：成功 / 失败均回调，带 X-Internal-Token。"""

import logging
import time
from typing import Dict, List

from . import http_utils

log = logging.getLogger("ingest.callback")


class JavaCallbackClient:
    def __init__(self, java_base_url: str, internal_token: str, timeout: float = 15.0, retries: int = 2) -> None:
        self.java_base_url = java_base_url.rstrip("/")
        self.internal_token = internal_token
        self.timeout = timeout
        self.retries = max(1, retries)

    def success(self, document_id: int, chunks: List[Dict]) -> Dict:
        return self._callback(
            document_id,
            {"ingestStatus": 2, "ingestError": None, "chunks": chunks},
        )

    def failure(self, document_id: int, reason: str) -> Dict:
        message = (reason or "入库失败").strip()
        if len(message) > 240:
            message = message[:240]
        return self._callback(
            document_id,
            {"ingestStatus": 3, "ingestError": message, "chunks": []},
        )

    def _callback(self, document_id: int, payload: Dict) -> Dict:
        url = f"{self.java_base_url}/internal/documents/{int(document_id)}/ingest-callback"
        last_error = None
        for attempt in range(self.retries):
            try:
                _, body = http_utils.request_json(
                    "PUT",
                    url,
                    payload,
                    headers={"X-Internal-Token": self.internal_token},
                    timeout=self.timeout,
                )
                if isinstance(body, dict) and body.get("code") not in (None, 200):
                    raise RuntimeError(f"Java 回调返回业务码 {body.get('code')}：{body.get('msg')}")
                return body
            except Exception as exc:  # noqa: BLE001
                last_error = exc
                log.warning(
                    "回调 Java 失败 documentId=%s attempt=%s/%s err=%s",
                    document_id, attempt + 1, self.retries, exc,
                )
                if attempt + 1 < self.retries:
                    time.sleep(0.5)
        raise RuntimeError(f"回调 Java 失败（已重试 {self.retries} 次）：{last_error}")
