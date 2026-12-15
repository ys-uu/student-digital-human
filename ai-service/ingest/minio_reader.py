"""MinIO 只读对象读取：标准库实现 S3 SigV4 GET，支持独立只读凭证。"""

import datetime
import hashlib
import hmac
import urllib.parse
from urllib.parse import urlparse

from . import http_utils


class MinioReader:
    """按对象 key 读取 MinIO 对象字节；不列桶、不写入，凭证来自环境变量。"""

    def __init__(
        self,
        endpoint: str,
        access_key: str,
        secret_key: str,
        region: str = "us-east-1",
        timeout: float = 15.0,
        max_bytes: int = 10 * 1024 * 1024,
        allowed_buckets=None,
    ) -> None:
        if not access_key or not secret_key:
            raise ValueError("MinIO 只读凭证未配置（MINIO_INGEST_ACCESS_KEY / MINIO_INGEST_SECRET_KEY）")
        parsed = urlparse(endpoint)
        if parsed.scheme not in ("http", "https") or not parsed.netloc:
            raise ValueError(f"MinIO endpoint 非法：{endpoint}")
        self.scheme = parsed.scheme
        self.netloc = parsed.netloc
        self.access_key = access_key
        self.secret_key = secret_key
        self.region = region
        self.timeout = timeout
        self.max_bytes = max_bytes
        self.allowed_buckets = set(allowed_buckets) if allowed_buckets else None

    def _signing_key(self, date_stamp: str) -> bytes:
        k_date = hmac.new(
            ("AWS4" + self.secret_key).encode("utf-8"), date_stamp.encode("utf-8"), hashlib.sha256
        ).digest()
        k_region = hmac.new(k_date, self.region.encode("utf-8"), hashlib.sha256).digest()
        k_service = hmac.new(k_region, b"s3", hashlib.sha256).digest()
        return hmac.new(k_service, b"aws4_request", hashlib.sha256).digest()

    def get_object(self, bucket: str, object_key: str, timeout=None) -> bytes:
        if not bucket or not object_key:
            raise ValueError("bucket 与 objectKey 不能为空")
        if self.allowed_buckets is not None and bucket not in self.allowed_buckets:
            raise ValueError(f"桶不在只读白名单内：{bucket}")

        now = datetime.datetime.now(datetime.timezone.utc)
        amz_date = now.strftime("%Y%m%dT%H%M%SZ")
        date_stamp = now.strftime("%Y%m%d")
        payload_hash = hashlib.sha256(b"").hexdigest()

        canonical_uri = "/" + bucket + "/" + urllib.parse.quote(object_key, safe="/~")
        canonical_headers = (
            f"host:{self.netloc}\n"
            f"x-amz-content-sha256:{payload_hash}\n"
            f"x-amz-date:{amz_date}\n"
        )
        signed_headers = "host;x-amz-content-sha256;x-amz-date"
        canonical_request = (
            f"GET\n{canonical_uri}\n\n{canonical_headers}\n{signed_headers}\n{payload_hash}"
        )
        credential_scope = f"{date_stamp}/{self.region}/s3/aws4_request"
        string_to_sign = (
            "AWS4-HMAC-SHA256\n"
            f"{amz_date}\n"
            f"{credential_scope}\n"
            f"{hashlib.sha256(canonical_request.encode('utf-8')).hexdigest()}"
        )
        signature = hmac.new(
            self._signing_key(date_stamp), string_to_sign.encode("utf-8"), hashlib.sha256
        ).hexdigest()
        authorization = (
            f"AWS4-HMAC-SHA256 Credential={self.access_key}/{credential_scope}, "
            f"SignedHeaders={signed_headers}, Signature={signature}"
        )

        url = f"{self.scheme}://{self.netloc}{canonical_uri}"
        import urllib.request

        req = urllib.request.Request(url, method="GET")
        req.add_header("User-Agent", http_utils.USER_AGENT)
        req.add_header("Host", self.netloc)
        req.add_header("x-amz-content-sha256", payload_hash)
        req.add_header("x-amz-date", amz_date)
        req.add_header("Authorization", authorization)
        try:
            with urllib.request.urlopen(req, timeout=timeout or self.timeout) as resp:
                data = resp.read(self.max_bytes + 1)
        except Exception as exc:  # urllib.error.HTTPError / URLError
            raise RuntimeError(f"读取 MinIO 对象失败 bucket={bucket} key={object_key}: {exc}") from exc
        if len(data) > self.max_bytes:
            raise ValueError(f"文档超过大小上限 {self.max_bytes} 字节")
        return data
