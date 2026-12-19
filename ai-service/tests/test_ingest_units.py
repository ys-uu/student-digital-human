"""入库模块单元测试（标准库 unittest）：解析、切片、流水线成功/重复入库/失败回调。"""

import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from ingest.callback_client import JavaCallbackClient  # noqa: E402
from ingest.chunker import split_text  # noqa: E402
from ingest.config import Config  # noqa: E402
from ingest.embedding_client import EmbeddingClient  # noqa: E402
from ingest.minio_reader import MinioReader  # noqa: E402
from ingest.parser import parse_document, normalize_file_type  # noqa: E402
from ingest.pipeline import IngestJob, IngestPipeline  # noqa: E402
from ingest.qdrant_client import QdrantClient  # noqa: E402


class FakeMinio:
    def __init__(self, data: bytes, error: Exception = None):
        self.data = data
        self.error = error

    def get_object(self, bucket, key):
        if self.error:
            raise self.error
        return self.data


class FakeEmbedding:
    def __init__(self, dims=4, fail=False):
        self.dims = dims
        self.fail = fail
        self.calls = 0

    def embed(self, texts):
        self.calls += 1
        if self.fail:
            raise RuntimeError("embedding down")
        return [[0.1] * self.dims for _ in texts]


class FakeQdrant:
    def __init__(self, fail_upsert=False):
        self.store = {}
        self.fail_upsert = fail_upsert
        self.ensured = 0

    def ensure_collection(self):
        self.ensured += 1

    def delete_by_document(self, document_id):
        self.store = {k: v for k, v in self.store.items() if v["payload"]["document_id"] != document_id}

    def upsert_points(self, points):
        if self.fail_upsert:
            raise RuntimeError("qdrant down")
        for p in points:
            self.store[p["id"]] = p

    def count(self, document_id=None, kb_id=None):
        return sum(
            1 for v in self.store.values()
            if (document_id is None or v["payload"]["document_id"] == document_id)
            and (kb_id is None or v["payload"]["kb_id"] == kb_id)
        )


class FakeCallback:
    def __init__(self):
        self.successes = []
        self.failures = []

    def success(self, document_id, chunks):
        self.successes.append((document_id, chunks))

    def failure(self, document_id, reason):
        self.failures.append((document_id, reason))


class ParserChunkerTest(unittest.TestCase):
    def test_normalize_type(self):
        self.assertEqual(normalize_file_type(".MD"), "md")
        self.assertEqual(normalize_file_type("", "kb/a/b.txt"), "txt")

    def test_parse_txt_and_unsupported(self):
        parsed = parse_document("第一段\r\n\r\n第二段".encode("utf-8"), "txt")
        self.assertEqual(parsed.text, "第一段\n\n第二段")
        self.assertEqual(parsed.page_count, 1)
        with self.assertRaises(ValueError):
            parse_document(b"%PDF", "pdf")
        with self.assertRaises(ValueError):
            parse_document(b"   ", "md")

    def test_split_is_reproducible_and_indexed(self):
        text = "线性表是最基础的数据结构。" * 80
        chunks = split_text(text, chunk_size=200, overlap=30)
        self.assertGreater(len(chunks), 1)
        self.assertEqual([c.chunk_index for c in chunks], list(range(len(chunks))))
        self.assertTrue(all(c.source_page == 1 for c in chunks))
        self.assertTrue(all(c.token_count == len(c.content) for c in chunks))
        self.assertTrue(all(0 < len(c.content) <= 200 for c in chunks))
        again = split_text(text, chunk_size=200, overlap=30)
        self.assertEqual([c.content for c in chunks], [c.content for c in again])

    def test_split_short_text(self):
        chunks = split_text("只有一句话。", chunk_size=500, overlap=80)
        self.assertEqual(len(chunks), 1)
        self.assertEqual(chunks[0].content, "只有一句话。")
        self.assertEqual(chunks[0].chunk_index, 0)


class PipelineTest(unittest.TestCase):
    def make_pipeline(self, data=b"hello world.\n\nsecond paragraph.", minio_error=None,
                      embed_fail=False, qdrant_fail=False):
        cfg = Config()
        cfg.chunk_size = 200
        cfg.chunk_overlap = 20
        minio = FakeMinio(data, minio_error)
        embedding = FakeEmbedding(fail=embed_fail)
        qdrant = FakeQdrant(fail_upsert=qdrant_fail)
        callback = FakeCallback()
        pipeline = IngestPipeline(cfg, minio, embedding, qdrant, callback)
        return pipeline, qdrant, callback, embedding

    def test_success_writes_points_and_callback_chunks(self):
        pipeline, qdrant, callback, _ = self.make_pipeline()
        job = IngestJob(10, 1, "documents", "kb/demo.md", "md", "TASK1")
        pipeline.run(job)

        self.assertEqual(len(callback.successes), 1)
        self.assertEqual(callback.failures, [])
        doc_id, chunks = callback.successes[0]
        self.assertEqual(doc_id, 10)
        self.assertEqual(len(chunks), 1)
        self.assertEqual(chunks[0]["chunkIndex"], 0)
        self.assertEqual(chunks[0]["sourcePage"], 1)
        self.assertTrue(chunks[0]["vectorId"])
        points = list(qdrant.store.values())
        self.assertEqual(len(points), 1)
        self.assertEqual(points[0]["payload"]["document_id"], 10)
        self.assertEqual(points[0]["payload"]["kb_id"], 1)
        self.assertEqual(points[0]["payload"]["chunk_index"], 0)

    def test_reingest_replaces_old_vectors_without_duplicates(self):
        pipeline, qdrant, callback, _ = self.make_pipeline()
        job = IngestJob(10, 1, "documents", "kb/demo.md", "md", "TASK1")
        pipeline.run(job)
        first_count = len(qdrant.store)
        pipeline.run(job)
        self.assertEqual(len(qdrant.store), first_count)
        self.assertEqual(len(callback.successes), 2)
        self.assertNotEqual(callback.successes[0][1][0]["vectorId"], callback.successes[1][1][0]["vectorId"])

    def test_failure_from_minio_calls_failure_callback(self):
        pipeline, qdrant, callback, _ = self.make_pipeline(minio_error=RuntimeError("object not found"))
        pipeline.run(IngestJob(11, 1, "documents", "kb/missing.md", "md", "TASK2"))
        self.assertEqual(callback.successes, [])
        self.assertEqual(len(callback.failures), 1)
        self.assertIn("object not found", callback.failures[0][1])
        self.assertEqual(len(qdrant.store), 0)

    def test_failure_from_embedding_calls_failure_callback_and_clears_vectors(self):
        pipeline, qdrant, callback, _ = self.make_pipeline(embed_fail=True)
        qdrant.store["old"] = {"id": "old", "payload": {"document_id": 12, "kb_id": 1}}
        pipeline.run(IngestJob(12, 1, "documents", "kb/demo.md", "md", "TASK3"))
        self.assertEqual(len(callback.failures), 1)
        self.assertIn("embedding down", callback.failures[0][1])
        self.assertEqual(qdrant.count(document_id=12), 0)


class ContractTest(unittest.TestCase):
    def test_job_validation(self):
        with self.assertRaises(ValueError):
            IngestJob.from_payload({"kbId": 1, "bucketName": "documents", "objectKey": "a", "fileType": "md"})
        job = IngestJob.from_payload(
            {"documentId": "9", "kbId": "2", "bucketName": "documents", "objectKey": "kb/a.md", "fileType": "md"}
        )
        self.assertEqual((job.document_id, job.kb_id), (9, 2))

    def test_clients_require_credentials_and_validate(self):
        with self.assertRaises(ValueError):
            MinioReader("http://localhost:9000", "", "", "us-east-1")
        # 默认 collection 必须与答疑服务（app/config.py）一致，否则入库写入的向量检索不到
        self.assertEqual(Config().qdrant_collection, "knowledge_chunks")
        self.assertTrue(JavaCallbackClient("http://localhost:8080", "t").java_base_url.startswith("http"))
        self.assertEqual(EmbeddingClient("http://localhost:8081", "m").dimensions, 512)
        self.assertEqual(QdrantClient("http://localhost:6333", "c").collection, "c")

    def test_minio_reader_signs_get_request_and_reads_bytes(self):
        from unittest import mock

        class FakeResponse:
            status = 200

            def __enter__(self):
                return self

            def __exit__(self, *exc):
                return False

            def read(self, *args):
                return b"# demo"

        reader = MinioReader("http://localhost:9000", "ak", "sk", allowed_buckets={"documents"})
        with mock.patch("urllib.request.urlopen", return_value=FakeResponse()) as mocked:
            data = reader.get_object("documents", "kb/2026/demo doc.md")
        self.assertEqual(data, b"# demo")
        req = mocked.call_args[0][0]
        self.assertEqual(req.full_url, "http://localhost:9000/documents/kb/2026/demo%20doc.md")
        self.assertTrue(req.get_header("Authorization").startswith("AWS4-HMAC-SHA256 Credential=ak/"))
        self.assertTrue(req.get_header("X-amz-date"))
        with self.assertRaises(ValueError):
            reader.get_object("chat-media", "kb/demo.md")


if __name__ == "__main__":
    unittest.main()
