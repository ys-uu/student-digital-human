"""文本切片：固定窗口 + 标点/换行边界优先 + 重叠，结果可复现。"""

from dataclasses import dataclass
from typing import List

BOUNDARY_CHARS = "。！？；!?;\n."


@dataclass(frozen=True)
class TextChunk:
    chunk_index: int
    content: str
    content_summary: str
    source_page: int
    token_count: int


def split_text(
    text: str,
    chunk_size: int = 500,
    overlap: int = 80,
    source_page: int = 1,
    start_index: int = 0,
) -> List[TextChunk]:
    """把正文切成有序切片。

    - 长度超过 chunk_size 时优先在窗口后半段的标点/换行处断开，避免截断句子；
    - 相邻切片保留 overlap 字符重叠，便于检索召回；
    - token_count 采用字符数近似（与中文一字约一 token 的保守估算一致），可复现；
    - content_summary 取切片前 80 字符，压缩换行。
    """
    if not text or not text.strip():
        return []
    if chunk_size <= 0:
        raise ValueError("chunk_size 必须大于 0")
    if overlap < 0 or overlap >= chunk_size:
        raise ValueError("chunk_overlap 必须满足 0 <= overlap < chunk_size")

    chunks: List[TextChunk] = []
    length = len(text)
    pos = 0
    index = start_index
    while pos < length:
        end = min(pos + chunk_size, length)
        if end < length:
            boundary = _find_boundary(text, pos, end)
            if boundary is not None:
                end = boundary
        piece = text[pos:end].strip()
        if piece:
            chunks.append(
                TextChunk(
                    chunk_index=index,
                    content=piece,
                    content_summary=summarize(piece),
                    source_page=source_page,
                    token_count=len(piece),
                )
            )
            index += 1
        if end >= length:
            break
        next_pos = end - overlap
        if next_pos <= pos:
            next_pos = pos + 1
        pos = next_pos
    return chunks


def _find_boundary(text: str, start: int, end: int):
    """在窗口后半段寻找断句点，找不到返回 None（按窗口硬切）。"""
    floor = start + (end - start) // 2
    for cursor in range(end - 1, floor - 1, -1):
        if text[cursor] in BOUNDARY_CHARS:
            return cursor + 1
    return None


def summarize(content: str, limit: int = 80) -> str:
    flat = " ".join(content.split())
    if len(flat) <= limit:
        return flat
    return flat[:limit] + "…"
