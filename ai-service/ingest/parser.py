"""文档解析：一期支持 txt / md 纯文本格式，保留文档名与片段定位。"""

from dataclasses import dataclass

SUPPORTED_TYPES = {"txt", "md", "markdown"}


@dataclass(frozen=True)
class ParsedDocument:
    text: str
    page_count: int


def normalize_file_type(file_type: str, object_key: str = "") -> str:
    """统一扩展名：小写、去前导点；缺失时从 objectKey 后缀推断。"""
    value = (file_type or "").strip().lower().lstrip(".")
    if not value and object_key and "." in object_key:
        value = object_key.rsplit(".", 1)[1].strip().lower()
    return value


def is_supported(file_type: str, object_key: str = "") -> bool:
    return normalize_file_type(file_type, object_key) in SUPPORTED_TYPES


def parse_document(data: bytes, file_type: str, object_key: str = "") -> ParsedDocument:
    """解析 txt / md 文本，返回正文与逻辑页数（纯文本按单页处理，页码固定为 1）。"""
    kind = normalize_file_type(file_type, object_key)
    if kind not in SUPPORTED_TYPES:
        raise ValueError(f"暂不支持的文档格式：{kind or '未知'}（一期仅支持 txt / md）")
    if not data:
        raise ValueError("文档内容为空")
    text = _decode(data)
    text = text.replace("\r\n", "\n").replace("\r", "\n")
    lines = [line.rstrip() for line in text.split("\n")]
    cleaned = "\n".join(lines).strip()
    if not cleaned:
        raise ValueError("文档内容为空")
    return ParsedDocument(text=cleaned, page_count=1)


def _decode(data: bytes) -> str:
    for encoding in ("utf-8-sig", "utf-8", "gb18030"):
        try:
            return data.decode(encoding)
        except UnicodeDecodeError:
            continue
    return data.decode("utf-8", errors="replace")
