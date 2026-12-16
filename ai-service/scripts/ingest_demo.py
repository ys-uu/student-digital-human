# -*- coding: utf-8 -*-
"""演示用文档入库脚本（临时工具，等 E 组正式流水线就绪后替换）。

流水线：
    建课程知识库 → 读文档 → 分块 → Embedding → 写 Qdrant → 写 MySQL

与规范 17.6.4 / 17.6.5 的对应关系：
    · 本脚本模拟 E 组的入库实现（E 负责解析/切片/Embedding/写 Qdrant/回调 Java）
    · 入参与 Qdrant payload 结构严格遵循《RAG与向量检索实现方案》第 2、3 章

用法：
    python scripts/ingest_demo.py --file docs/samples/极限.md --course-id 1

依赖：
    pip install httpx pymysql
"""
from __future__ import annotations

import argparse
import os
import re
import sys
import uuid
from dataclasses import dataclass

import httpx
import pymysql

# ---------------- 配置 ----------------
EMBEDDING_URL = os.getenv("EMBEDDING_URL", "http://127.0.0.1:8081")
EMBEDDING_MODEL = os.getenv("EMBEDDING_MODEL", "BAAI/bge-small-zh-v1.5")
QDRANT_URL = os.getenv("QDRANT_URL", "http://127.0.0.1:6333")
COLLECTION = os.getenv("QDRANT_COLLECTION", "knowledge_chunks")

MYSQL = dict(
    host=os.getenv("MYSQL_HOST", "127.0.0.1"),
    port=int(os.getenv("MYSQL_PORT", "3307")),
    user=os.getenv("MYSQL_USER", "root"),
    password=os.getenv("MYSQL_PASSWORD", "123456"),
    database=os.getenv("MYSQL_DB", "ai_tutor"),
    charset="utf8mb4",
)

CHUNK_SIZE = 500
CHUNK_OVERLAP = 50
MIN_CHUNK = 50
EMBED_BATCH = 32

# 入库状态（与 knowledge_document.ingest_status 对应）
INGEST_OK = 2
INGEST_FAIL = 3


@dataclass
class Chunk:
    index: int
    content: str
    summary: str


# ---------------- 分块 ----------------
def split_paragraphs(text: str) -> list[str]:
    """按空行分段，过滤空段。"""
    return [p.strip() for p in re.split(r"\n\s*\n", text) if p.strip()]


def split_sentences(para: str) -> list[str]:
    """按中英文句末标点切句，保留标点。"""
    parts = re.split(r"(?<=[。！？；.!?;])\s*", para)
    return [p.strip() for p in parts if p.strip()]


def hard_split(text: str, size: int) -> list[str]:
    """超长文本硬切。"""
    return [text[i:i + size] for i in range(0, len(text), size)] if text else []


def split_by_heading(text: str) -> list[str]:
    """按 Markdown 标题切分，让每个小节独立成块。

    为什么优先按标题切：
        要点型文档（如「常见错误与考点」）里，多个知识点挤在同一个 500 字块中，
        具体考点会被平均掉，检索得分显著下降。按标题切能让「一个块 = 一个语义单元」。
    """
    # 匹配 1~4 级标题行
    pattern = re.compile(r"^(#{1,4})\s+(.+)$", re.MULTILINE)
    matches = list(pattern.finditer(text))
    if not matches:
        return [text]

    sections: list[str] = []
    # 第一个标题之前的内容（通常是文档序言）单独成段
    if matches[0].start() > 0:
        head = text[:matches[0].start()].strip()
        if head:
            sections.append(head)

    for i, m in enumerate(matches):
        end = matches[i + 1].start() if i + 1 < len(matches) else len(text)
        body = text[m.start():end].strip()
        if body:
            sections.append(body)
    return sections


def chunk_text(text: str) -> list[Chunk]:
    """分块：标题 → 段落 → 句子 → 硬切。

    策略：
        1. 先按 Markdown 标题切成小节（一节的标题会保留在块内，增强语义）
        2. 单节超过 CHUNK_SIZE 时，再按段落/句子细分
        3. 过短的小节不跨节合并——标题本身就是独立语义单元，合并会污染检索
    """
    pieces: list[str] = []

    for section in split_by_heading(text):
        if len(section) <= CHUNK_SIZE:
            pieces.append(section)
            continue

        # 单节过长：拆出标题行单独保留在前，再按段落切
        lines = section.split("\n", 1)
        heading = lines[0] if lines[0].startswith("#") else ""
        rest = lines[1] if len(lines) > 1 else section

        buf = ""
        for para in split_paragraphs(rest):
            if len(para) > CHUNK_SIZE:
                # 段落仍过长：按句子拼
                if buf:
                    pieces.append((heading + "\n" + buf) if heading else buf)
                    buf = ""
                sbuf = ""
                for sent in split_sentences(para):
                    if len(sent) > CHUNK_SIZE:
                        if sbuf:
                            pieces.append(sbuf)
                            sbuf = ""
                        pieces.extend(hard_split(sent, CHUNK_SIZE))
                    elif len(sbuf) + len(sent) > CHUNK_SIZE:
                        pieces.append(sbuf)
                        sbuf = sent
                    else:
                        sbuf += sent
                if sbuf:
                    pieces.append(sbuf)
                continue

            if len(buf) + len(para) > CHUNK_SIZE:
                pieces.append((heading + "\n" + buf) if heading else buf)
                buf = para
            else:
                buf = (buf + "\n" + para) if buf else para
        if buf:
            pieces.append((heading + "\n" + buf) if heading else buf)

    # 叠加重叠：仅在同一小节被拆开时才有意义，这里按相邻块尾部拼接
    chunks: list[Chunk] = []
    for i, p in enumerate(pieces):
        content = p
        if i > 0 and CHUNK_OVERLAP > 0 and len(p) > MIN_CHUNK:
            # 上一块若与本块属于同一小节（首尾无标题），补尾部上下文
            prev_has_heading = pieces[i - 1].lstrip().startswith("#")
            if not prev_has_heading:
                content = pieces[i - 1][-CHUNK_OVERLAP:] + "\n" + p
        summary = (p[:60] + "…") if len(p) > 60 else p
        chunks.append(Chunk(index=i, content=content, summary=summary))
    return chunks


# ---------------- Embedding ----------------
def embed(texts: list[str]) -> list[list[float]]:
    """分批调用 Infinity 的 OpenAI 兼容接口。"""
    out: list[list[float]] = []
    with httpx.Client(timeout=60) as client:
        for i in range(0, len(texts), EMBED_BATCH):
            batch = texts[i:i + EMBED_BATCH]
            resp = client.post(
                f"{EMBEDDING_URL}/embeddings",
                json={"model": EMBEDDING_MODEL, "input": batch},
            )
            resp.raise_for_status()
            data = resp.json()["data"]
            # 接口不保证顺序，按 index 排
            data.sort(key=lambda d: d["index"])
            out.extend([d["embedding"] for d in data])
    return out


# ---------------- Qdrant ----------------
def ensure_collection(client: httpx.Client) -> None:
    r = client.get(f"{QDRANT_URL}/collections/{COLLECTION}")
    if r.status_code == 200:
        info = r.json()["result"]
        size = info["config"]["params"]["vectors"]["size"]
        print(f"  collection 已存在，维度={size}")
        if size != 512:
            raise SystemExit(f"维度不匹配：collection={size}，期望 512")
        return
    client.put(
        f"{QDRANT_URL}/collections/{COLLECTION}",
        json={"vectors": {"size": 512, "distance": "Cosine"}},
    ).raise_for_status()
    print("  collection 已创建")
    for field, schema in (("kb_id", "keyword"), ("document_id", "integer"),
                          ("is_deleted", "bool"), ("course_id", "integer")):
        client.put(
            f"{QDRANT_URL}/collections/{COLLECTION}/index",
            json={"field_name": field, "field_schema": schema},
        )


def delete_doc_points(client: httpx.Client, document_id: int) -> None:
    """幂等：重复入库前先清理该文档的旧向量。"""
    client.post(
        f"{QDRANT_URL}/collections/{COLLECTION}/points/delete?wait=true",
        json={"filter": {"must": [{"key": "document_id", "match": {"value": document_id}}]}},
    ).raise_for_status()


def upsert_points(client: httpx.Client, points: list[dict]) -> None:
    client.put(
        f"{QDRANT_URL}/collections/{COLLECTION}/points?wait=true",
        json={"points": points},
    ).raise_for_status()


# ---------------- MySQL ----------------
def get_or_create_kb(conn, course_id: int, owner_id: int) -> tuple[int, str]:
    """每个课程对应一个 visibility=3 的课程库。"""
    with conn.cursor() as cur:
        cur.execute(
            "select id, kb_name from knowledge_base "
            "where course_id=%s and visibility=3 and is_deleted=0 limit 1",
            (course_id,),
        )
        row = cur.fetchone()
        if row:
            return row[0], row[1]

        cur.execute("select course_name from course where id=%s", (course_id,))
        crow = cur.fetchone()
        course_name = crow[0] if crow else f"课程{course_id}"
        kb_name = f"{course_name} 课程库"
        cur.execute(
            "insert into knowledge_base (kb_name, description, owner_id, visibility, course_id) "
            "values (%s, %s, %s, 3, %s)",
            (kb_name, f"{course_name} 的教材与课件资料", owner_id, course_id),
        )
        conn.commit()
        return cur.lastrowid, kb_name


def create_document(conn, kb_id: int, course_id: int, name: str,
                    file_type: str, size: int, uploader: int) -> int:
    with conn.cursor() as cur:
        cur.execute(
            "insert into knowledge_document "
            "(course_id, kb_id, doc_name, doc_type, file_type, file_size, uploader_id, ingest_status) "
            "values (%s, %s, %s, 1, %s, %s, %s, 1)",
            (course_id, kb_id, name, file_type, size, uploader),
        )
        conn.commit()
        return cur.lastrowid


def write_chunks(conn, doc_id: int, course_id: int, items: list[tuple]) -> None:
    with conn.cursor() as cur:
        cur.executemany(
            "insert into knowledge_chunk "
            "(document_id, course_id, chunk_index, content, content_summary, token_count, vector_id) "
            "values (%s, %s, %s, %s, %s, %s, %s)",
            [(doc_id, course_id, i, content, summary, len(content), vid)
             for i, content, summary, vid in items],
        )
        conn.commit()


def update_ingest_status(conn, doc_id: int, status: int, error: str | None = None) -> None:
    with conn.cursor() as cur:
        cur.execute(
            "update knowledge_document set ingest_status=%s, ingest_error=%s where id=%s",
            (status, error, doc_id),
        )
        conn.commit()


# ---------------- 主流程 ----------------
def main() -> int:
    ap = argparse.ArgumentParser(description="演示文档入库")
    ap.add_argument("--file", required=True, help="待入库文件（txt/md）")
    ap.add_argument("--course-id", type=int, default=1)
    ap.add_argument("--uploader", type=int, default=1, help="上传者 user_id（知识库 owner）")
    args = ap.parse_args()

    path = args.file
    if not os.path.isfile(path):
        print(f"文件不存在: {path}")
        return 1

    with open(path, encoding="utf-8") as f:
        text = f.read()
    print(f"读取 {path}：{len(text)} 字")

    chunks = chunk_text(text)
    total_len = sum(len(c.content) for c in chunks)
    print(f"分块：{len(chunks)} 块，平均 {total_len // max(1, len(chunks))} 字")

    conn = pymysql.connect(**MYSQL)
    client = httpx.Client(timeout=60)
    doc_id = None
    try:
        ensure_collection(client)
        kb_id, kb_name = get_or_create_kb(conn, args.course_id, args.uploader)
        print(f"知识库：id={kb_id} name={kb_name}")

        name = os.path.basename(path)
        doc_id = create_document(conn, kb_id, args.course_id, name,
                                 os.path.splitext(name)[1].lstrip("."),
                                 len(text.encode("utf-8")), args.uploader)
        print(f"文档：id={doc_id}")

        # 幂等：先清旧向量
        delete_doc_points(client, doc_id)

        print("向量化中…")
        vectors = embed([c.content for c in chunks])

        points = []
        rows = []
        for c, vec in zip(chunks, vectors):
            vid = str(uuid.uuid4())
            points.append({
                "id": vid,
                "vector": vec,
                "payload": {
                    "kb_id": str(kb_id),
                    "document_id": doc_id,
                    "chunk_index": c.index,
                    "content": c.content,
                    "content_summary": c.summary,
                    "course_id": args.course_id,
                    "is_deleted": False,
                },
            })
            rows.append((c.index, c.content, c.summary, vid))

        upsert_points(client, points)
        write_chunks(conn, doc_id, args.course_id, rows)

        with conn.cursor() as cur:
            cur.execute("update knowledge_base set doc_count=doc_count+1 where id=%s", (kb_id,))
        conn.commit()
        update_ingest_status(conn, doc_id, INGEST_OK)

        print(f"\n✅ 入库完成：{len(points)} 个向量，kb_id={kb_id}，document_id={doc_id}")
        return 0

    except Exception as exc:  # noqa: BLE001
        print(f"\n❌ 入库失败：{type(exc).__name__}: {exc}")
        if doc_id:
            try:
                update_ingest_status(conn, doc_id, INGEST_FAIL, str(exc)[:250])
            except Exception:  # noqa: BLE001
                pass
        return 1
    finally:
        client.close()
        conn.close()


if __name__ == "__main__":
    sys.exit(main())