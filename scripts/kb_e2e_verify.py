#!/usr/bin/env python3
"""知识库与资料入库端到端验收脚本（一期：txt/md）。

覆盖开发文档 7.1~7.4 的最低验收闭环与关键用例：
1. 登录与知识库可见范围（私有 / 公共 / 课程库）
2. 预签名上传 → MinIO 直传 → 确认 → 挂载文档
3. 触发入库 → 轮询任务成功 → 切片落库 → Qdrant 同库可召回、他库被过滤
4. 未登录 / 越权 / 参数异常
5. 重复触发幂等、重复回调幂等
6. 入库失败回调与重试成功
7. 移除文档后 Qdrant 向量失效、回调被忽略

依赖：后端已启动（dev,demo-db 演示库）、Python 入库服务已启动、MinIO / Qdrant / Embedding 可用。
用法示例：
    python scripts/kb_e2e_verify.py --base-url http://localhost:8089
"""

import argparse
import hashlib
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

USER_AGENT = "aitutor-kb-e2e/1.0"
DEFAULT_SAMPLE = os.path.join(
    os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
    "docs", "sql", "demo", "kb-demo-sample.md",
)


class Checker:
    def __init__(self):
        self.passed = 0
        self.failed = 0
        self.rows = []

    def check(self, name, condition, detail=""):
        ok = bool(condition)
        self.rows.append((name, ok, detail))
        if ok:
            self.passed += 1
            print(f"[PASS] {name} {detail}")
        else:
            self.failed += 1
            print(f"[FAIL] {name} {detail}")
        return ok

    def summary(self):
        print("-" * 60)
        print(f"合计 {self.passed + self.failed} 项：通过 {self.passed}，失败 {self.failed}")
        return self.failed == 0


def http_json(method, url, body=None, token=None, headers=None, timeout=30):
    data = None
    hdrs = {"User-Agent": USER_AGENT}
    if token:
        hdrs["Authorization"] = f"Bearer {token}"
    if headers:
        hdrs.update(headers)
    if body is not None:
        if isinstance(body, (bytes, bytearray)):
            data = bytes(body)
        else:
            data = json.dumps(body, ensure_ascii=False).encode("utf-8")
            hdrs.setdefault("Content-Type", "application/json")
    req = urllib.request.Request(url, data=data, method=method, headers=hdrs)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8", errors="replace")
            try:
                return resp.status, json.loads(raw)
            except ValueError:
                return resp.status, raw
    except urllib.error.HTTPError as exc:
        raw = exc.read().decode("utf-8", errors="replace")
        try:
            return exc.code, json.loads(raw)
        except ValueError:
            return exc.code, raw


def api(args, method, path, token=None, body=None, timeout=30):
    return http_json(method, args.base_url.rstrip("/") + path, body=body, token=token, timeout=timeout)


def login(args, username, password):
    status, payload = api(args, "POST", "/api/v1/auth/login",
                          body={"username": username, "password": password, "loginType": 1})
    if status == 200 and isinstance(payload, dict) and payload.get("code") == 200:
        return payload["data"]["accessToken"]
    raise RuntimeError(f"登录失败 {username}: status={status} payload={payload}")


def put_file(upload_url, data, content_type):
    req = urllib.request.Request(upload_url, data=data, method="PUT")
    req.add_header("User-Agent", USER_AGENT)
    if content_type:
        req.add_header("Content-Type", content_type)
    with urllib.request.urlopen(req, timeout=60) as resp:
        resp.read()
        return resp.status


def upload_and_mount(args, token, kb_id, file_name, content, doc_name, doc_type=1):
    sha = hashlib.sha256(content).hexdigest()
    status, presign = api(args, "POST", "/api/v1/files/presign", token=token, body={
        "fileName": file_name, "fileType": "md", "bizType": 1, "fileSize": len(content),
    })
    if not (status == 200 and presign.get("code") == 200):
        raise RuntimeError(f"预签名失败: {presign}")
    p = presign["data"]
    put_status = put_file(p["uploadUrl"], content, "text/markdown; charset=utf-8")
    if put_status not in (200, 204):
        raise RuntimeError(f"MinIO 直传失败 HTTP {put_status}")
    confirm_path = f"/api/v1/files/{p['fileId']}/confirm?fileHash={urllib.parse.quote(sha)}"
    status, confirm = api(args, "POST", confirm_path, token=token)
    if not (status == 200 and confirm.get("code") == 200):
        raise RuntimeError(f"确认上传失败: {confirm}")
    status, mount = api(args, "POST", f"/api/v1/kb/{kb_id}/documents", token=token, body={
        "fileId": p["fileId"], "docName": doc_name, "docType": doc_type,
    })
    if not (status == 200 and mount.get("code") == 200):
        raise RuntimeError(f"挂载文档失败: {mount}")
    return p, mount["data"]


def trigger_ingest(args, token, document_id):
    status, payload = api(args, "POST", f"/api/v1/kb/documents/{document_id}/ingest", token=token)
    if not (status == 200 and payload.get("code") == 200):
        raise RuntimeError(f"触发入库失败: status={status} payload={payload}")
    return payload["data"]


def poll_task(args, token, task_id, timeout_seconds=120):
    deadline = time.time() + timeout_seconds
    last = None
    while time.time() < deadline:
        status, payload = api(args, "GET", f"/api/v1/tasks/{task_id}", token=token)
        if status == 200 and payload.get("code") == 200:
            last = payload["data"]
            if last.get("status") in (2, 3):
                return last
        time.sleep(1.0)
    raise RuntimeError(f"轮询任务超时 taskId={task_id} last={last}")


def embed(args, text):
    status, payload = http_json("POST", args.embedding_url.rstrip("/") + "/embeddings", body={
        "model": args.embedding_model, "input": [text],
    })
    if status != 200:
        raise RuntimeError(f"Embedding 失败 HTTP {status}: {payload}")
    return payload["data"][0]["embedding"]


def qdrant_query(args, vector, kb_id, limit=5):
    status, payload = http_json("POST", f"{args.qdrant_url.rstrip('/')}/collections/{args.collection}/points/query", body={
        "query": vector, "limit": limit, "with_payload": True,
        "filter": {"must": [{"key": "kb_id", "match": {"value": int(kb_id)}}]},
    })
    if status != 200:
        raise RuntimeError(f"Qdrant 检索失败 HTTP {status}: {payload}")
    result = payload.get("result") if isinstance(payload, dict) else None
    if isinstance(result, dict):
        return result.get("points", [])
    return result or []


def qdrant_count(args, document_id):
    status, payload = http_json("POST", f"{args.qdrant_url.rstrip('/')}/collections/{args.collection}/points/count", body={
        "filter": {"must": [{"key": "document_id", "match": {"value": int(document_id)}}]},
        "exact": True,
    })
    if status != 200:
        raise RuntimeError(f"Qdrant 计数失败 HTTP {status}: {payload}")
    return int((payload.get("result") or {}).get("count", 0))


def main():
    parser = argparse.ArgumentParser(description="知识库与资料入库端到端验收")
    parser.add_argument("--base-url", default=os.environ.get("KB_E2E_BASE_URL", "http://localhost:8089"))
    parser.add_argument("--internal-token", default=os.environ.get("AITUTOR_INTERNAL_TOKEN", "local-dev-internal-token-2026"))
    parser.add_argument("--qdrant-url", default=os.environ.get("AITUTOR_QDRANT_ENDPOINT", "http://localhost:6333"))
    parser.add_argument("--embedding-url", default=os.environ.get("AITUTOR_KNOWLEDGE_EMBEDDING_ENDPOINT", "http://127.0.0.1:8081"))
    parser.add_argument("--embedding-model", default=os.environ.get("AITUTOR_KNOWLEDGE_EMBEDDING_MODEL", "BAAI/bge-small-zh-v1.5"))
    # 集合名必须与入库侧（ingest/config.py）和答疑侧（app/config.py）一致，
    # 统一为 knowledge_chunks；旧名 chunks_bge_small_zh 会导致脚本查不到已入库的向量。
    parser.add_argument("--collection", default=os.environ.get("AITUTOR_KNOWLEDGE_QDRANT_COLLECTION", "knowledge_chunks"))
    parser.add_argument("--teacher", default="T20001")
    parser.add_argument("--in-course-student", default="S2024001")
    parser.add_argument("--out-course-student", default="S2024005")
    parser.add_argument("--admin", default="DEMO_ADMIN")
    parser.add_argument("--password", default="12345678")
    parser.add_argument("--course-id", type=int, default=1)
    parser.add_argument("--sample", default=DEFAULT_SAMPLE)
    parser.add_argument("--skip-cleanup", action="store_true")
    args = parser.parse_args()

    ck = Checker()
    teacher_token = login(args, args.teacher, args.password)
    in_student_token = login(args, args.in_course_student, args.password)
    out_student_token = login(args, args.out_course_student, args.password)
    admin_token = login(args, args.admin, args.password)
    ck.check("账号登录成功", all([teacher_token, in_student_token, out_student_token, admin_token]))

    with open(args.sample, "r", encoding="utf-8") as fh:
        sample_text = fh.read()
    sample_bytes = sample_text.encode("utf-8")

    created_kb_id = None
    mounted_docs = []
    try:
        # ---------- 1. 知识库可见范围 ----------
        status, payload = api(args, "GET", "/api/v1/kb?page=1&page_size=50", token=teacher_token)
        kb_ids_teacher = [item["id"] for item in payload.get("data", {}).get("list", [])] if payload.get("code") == 200 else []
        ck.check("教师可见演示知识库（公共/课程/私有）", {"1", "2", "3"}.issubset({str(x) for x in kb_ids_teacher}),
                 f"ids={kb_ids_teacher}")

        status, payload = api(args, "GET", "/api/v1/kb?page=1&page_size=50", token=in_student_token)
        in_ids = {str(item["id"]) for item in payload.get("data", {}).get("list", [])} if payload.get("code") == 200 else set()
        ck.check("课程内学生可见公共库与课程库", {"1", "2"}.issubset(in_ids) and "3" not in in_ids, f"ids={sorted(in_ids)}")

        status, payload = api(args, "GET", "/api/v1/kb?page=1&page_size=50", token=out_student_token)
        out_ids = {str(item["id"]) for item in payload.get("data", {}).get("list", [])} if payload.get("code") == 200 else set()
        ck.check("课程外学生仅可见公共库", out_ids == {"1"}, f"ids={sorted(out_ids)}")

        status, payload = api(args, "GET", "/api/v1/kb/3", token=in_student_token)
        ck.check("学生访问私有库被拒绝（1004）", payload.get("code") == 1004, f"code={payload.get('code')}")

        status, payload = api(args, "GET", "/api/v1/kb/2/documents?page=1&page_size=10", token=out_student_token)
        ck.check("课程外学生访问课程库文档被拒绝（1004）", payload.get("code") == 1004, f"code={payload.get('code')}")

        status, payload = api(args, "GET", "/api/v1/kb?page=1&page_size=10")
        ck.check("未登录访问知识库返回 401", status == 401 and payload.get("code") == 1002,
                 f"http={status} code={payload.get('code') if isinstance(payload, dict) else '?'}")

        # ---------- 2. 越权创建与参数异常 ----------
        status, payload = api(args, "POST", "/api/v1/kb", token=in_student_token, body={
            "kbName": "学生越权公共库", "visibility": 2,
        })
        ck.check("学生创建公共库被拒绝（1004）", payload.get("code") == 1004, f"code={payload.get('code')}")

        status, payload = api(args, "POST", "/api/v1/kb", token=teacher_token, body={
            "kbName": "   ", "visibility": 1,
        })
        ck.check("创建知识库名称为空被拒绝（1001）", payload.get("code") == 1001, f"code={payload.get('code')} {payload.get('msg')}")

        status, payload = api(args, "POST", "/api/v1/kb", token=teacher_token, body={
            "kbName": "缺课程 ID 的课程库", "visibility": 3,
        })
        ck.check("课程库缺少 courseId 被拒绝（1001）", payload.get("code") == 1001, f"code={payload.get('code')}")

        status, payload = api(args, "GET", "/api/v1/kb?page=0&page_size=10", token=teacher_token)
        ck.check("分页参数非法被拒绝（1001）", payload.get("code") == 1001, f"code={payload.get('code')}")

        status, payload = api(args, "POST", "/api/v1/kb", token=in_student_token, body={
            "kbName": "学生自建私有库", "visibility": 1,
        })
        ck.check("学生可创建私有库", payload.get("code") == 200, f"msg={payload.get('msg')}")
        if payload.get("code") == 200:
            created_kb_id = payload["data"]["id"]

        # ---------- 3. 端到端上传挂载与入库 ----------
        presign, doc = upload_and_mount(args, teacher_token, 2, "kb-demo-sample.md", sample_bytes,
                                        "数据结构导学样例.md", doc_type=1)
        doc_id = doc["id"]
        mounted_docs.append(doc_id)
        ck.check("上传挂载文档成功", doc.get("ingestStatus") == 0 and doc.get("kbId") == "2",
                 f"docId={doc_id} status={doc.get('ingestStatus')}")

        trigger = trigger_ingest(args, teacher_token, doc_id)
        task_id = trigger["taskId"]
        ck.check("触发入库返回任务编号", bool(task_id) and trigger.get("estimatedSeconds", 0) > 0,
                 f"taskId={task_id} estimatedSeconds={trigger.get('estimatedSeconds')}")
        task = poll_task(args, teacher_token, task_id)
        ck.check("入库任务完成且状态为成功", task.get("status") == 2 and task.get("progress") == 100,
                 f"status={task.get('status')} progress={task.get('progress')} msg={task.get('msg')}")

        status, payload = api(args, "GET", f"/api/v1/kb/documents/{doc_id}", token=teacher_token)
        detail = payload.get("data") or {}
        chunk_count = detail.get("chunkCount", 0)
        ck.check("文档详情切片数大于 0 且状态成功",
                 payload.get("code") == 200 and detail.get("ingestStatus") == 2 and chunk_count > 0,
                 f"ingestStatus={detail.get('ingestStatus')} chunkCount={chunk_count}")

        vector = embed(args, "二叉树的遍历与二叉搜索树特点")
        hits = qdrant_query(args, vector, kb_id=2, limit=5)
        ck.check("Qdrant 同库检索可召回该文档切片",
                 any(str(h.get("payload", {}).get("document_id")) == str(doc_id) for h in hits),
                 f"hits={len(hits)} topDoc={hits[0].get('payload', {}).get('document_id') if hits else None}")
        other_hits = qdrant_query(args, vector, kb_id=1, limit=5)
        ck.check("Qdrant 他库过滤不返回本库切片",
                 all(str(h.get("payload", {}).get("document_id")) != str(doc_id) for h in other_hits),
                 f"otherHits={len(other_hits)}")

        # ---------- 4. 重复回调整合 ----------
        status, payload = api(args, "PUT", f"/internal/documents/{doc_id}/ingest-callback",
                              body={"ingestStatus": 2, "chunks": [{
                                  "chunkIndex": 0, "content": "重复回调测试内容", "vectorId": "dup-vector-0001",
                              }]})
        ck.check("内部接口缺少令牌返回 401/1002", status == 401 and isinstance(payload, dict) and payload.get("code") == 1002,
                 f"http={status} code={payload.get('code') if isinstance(payload, dict) else '?'}")

        status, payload = http_json("PUT", args.base_url.rstrip("/") + f"/internal/documents/{doc_id}/ingest-callback",
                                    body={"ingestStatus": 2, "chunks": [{
                                        "chunkIndex": 0, "content": "重复回调测试内容", "vectorId": "dup-vector-0001",
                                    }]}, headers={"X-Internal-Token": args.internal_token})
        ck.check("重复回调幂等返回 duplicate=true 且不新增切片",
                 status == 200 and payload.get("code") == 200 and payload["data"].get("duplicate") is True
                 and payload["data"].get("chunkCount") == chunk_count,
                 f"data={payload.get('data')}")

        status, payload = http_json("GET", args.base_url.rstrip("/") + "/internal/kb/2/access?userId=5",
                                    headers={"X-Internal-Token": args.internal_token})
        ck.check("内部接口访问校验（课程内学生 allowed=true）",
                 payload.get("code") == 200 and payload["data"].get("allowed") is True,
                 f"data={payload.get('data')}")

        # ---------- 5. 重复触发与重新入库不产生重复切片 ----------
        re_trigger = trigger_ingest(args, teacher_token, doc_id)
        re_task = poll_task(args, teacher_token, re_trigger["taskId"])
        status, payload = api(args, "GET", f"/api/v1/kb/documents/{doc_id}", token=teacher_token)
        chunk_after = (payload.get("data") or {}).get("chunkCount", 0)
        q_count = qdrant_count(args, doc_id)
        ck.check("重新入库成功后切片数与向量数不重复",
                 re_task.get("status") == 2 and chunk_after == chunk_count and q_count == chunk_count,
                 f"chunkCount={chunk_after} qdrantCount={q_count} 期望={chunk_count}")

        # ---------- 6. 入库失败与重试成功 ----------
        empty_presign, empty_doc = upload_and_mount(args, teacher_token, 2, "empty-doc.md", b"",
                                                    "空文档失败重试.md", doc_type=1)
        empty_id = empty_doc["id"]
        mounted_docs.append(empty_id)
        fail_trigger = trigger_ingest(args, teacher_token, empty_id)
        fail_task = poll_task(args, teacher_token, fail_trigger["taskId"])
        status, payload = api(args, "GET", f"/api/v1/kb/documents/{empty_id}", token=teacher_token)
        fail_detail = payload.get("data") or {}
        ck.check("空文档入库失败并回调任务失败",
                 fail_task.get("status") == 3 and fail_detail.get("ingestStatus") == 3,
                 f"taskStatus={fail_task.get('status')} msg={fail_task.get('msg')} "
                 f"docStatus={fail_detail.get('ingestStatus')}")

        # 原预签名 URL 仍在有效期内：向同一对象覆盖有效内容后重新触发同一文档，验证失败可重试
        put_file(empty_presign["uploadUrl"], sample_bytes, "text/markdown; charset=utf-8")
        retry_trigger = trigger_ingest(args, teacher_token, empty_id)
        retry_task = poll_task(args, teacher_token, retry_trigger["taskId"])
        status, payload = api(args, "GET", f"/api/v1/kb/documents/{empty_id}", token=teacher_token)
        retry_detail = payload.get("data") or {}
        ck.check("失败文档重新触发入库成功",
                 retry_task.get("status") == 2 and retry_detail.get("ingestStatus") == 2
                 and retry_detail.get("chunkCount", 0) > 0,
                 f"taskStatus={retry_task.get('status')} docStatus={retry_detail.get('ingestStatus')} "
                 f"chunkCount={retry_detail.get('chunkCount')}")

        # ---------- 7. 移除文档后向量失效与回调忽略 ----------
        status, payload = api(args, "DELETE", f"/api/v1/kb/documents/{doc_id}", token=teacher_token)
        ck.check("移除文档成功", payload.get("code") == 200, f"msg={payload.get('msg')}")
        mounted_docs.remove(doc_id)
        deadline = time.time() + 10
        remaining = qdrant_count(args, doc_id)
        while remaining > 0 and time.time() < deadline:
            time.sleep(0.5)
            remaining = qdrant_count(args, doc_id)
        ck.check("移除文档后 Qdrant 向量被清理", remaining == 0, f"remaining={remaining}")

        status, payload = http_json("PUT", args.base_url.rstrip("/") + f"/internal/documents/{doc_id}/ingest-callback",
                                    body={"ingestStatus": 2, "chunks": [{
                                        "chunkIndex": 0, "content": "移除后的迟到回调", "vectorId": "late-vector-0001",
                                    }]}, headers={"X-Internal-Token": args.internal_token})
        ck.check("移除文档后的迟到回调被忽略（duplicate=true）",
                 payload.get("code") == 200 and payload["data"].get("duplicate") is True,
                 f"data={payload.get('data')}")

        status, payload = api(args, "GET", f"/api/v1/kb/documents/{doc_id}", token=teacher_token)
        ck.check("已移除文档详情不可见（1005）", payload.get("code") == 1005, f"code={payload.get('code')}")

        # ---------- 8. 管理员可写全部 ----------
        status, payload = api(args, "GET", "/api/v1/kb/3", token=admin_token)
        ck.check("管理员可查看他人私有库", payload.get("code") == 200, f"code={payload.get('code')}")

    finally:
        if not args.skip_cleanup:
            for did in list(mounted_docs):
                try:
                    api(args, "DELETE", f"/api/v1/kb/documents/{did}", token=teacher_token)
                except Exception:  # noqa: BLE001
                    pass
            if created_kb_id:
                try:
                    api(args, "DELETE", f"/api/v1/kb/{created_kb_id}", token=in_student_token)
                except Exception:  # noqa: BLE001
                    pass

    return 0 if ck.summary() else 1


if __name__ == "__main__":
    sys.exit(main())
