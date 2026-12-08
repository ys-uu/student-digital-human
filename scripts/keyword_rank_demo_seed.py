#!/usr/bin/env python3
"""Prepare isolated source documents and an offline keyword-ranking snapshot in Elasticsearch."""

import argparse
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request


DEFAULT_COUNT = 10_000_000
DEFAULT_BATCH_SIZE = 10_000
DEFAULT_SEARCH_PAGE_SIZE = 1_000
MAX_BULK_ATTEMPTS = 5
MAX_READ_ATTEMPTS = 5
DEMO_KEYWORD = "fulltext search"
DEMO_SORT = "ordinal asc, id asc"
DEMO_QUERY = {
    "match": {
        "content": {
            "query": DEMO_KEYWORD,
            "operator": "and",
        }
    }
}
TARGET_FIRST_RANK = 4_100_001
TARGET_PAGE_SIZE = 10
RETRYABLE_STATUSES = {429, 502, 503, 504}


def request(endpoint, path, method="GET", body=None, content_type="application/json", timeout=60):
    payload = None if body is None else body if isinstance(body, bytes) else json.dumps(body).encode()
    headers = {"Content-Type": content_type}
    username = os.environ.get("ES_USERNAME")
    password = os.environ.get("ES_PASSWORD")
    if username or password:
        if not username or not password:
            raise RuntimeError("Set both ES_USERNAME and ES_PASSWORD, or neither.")
        import base64

        headers["Authorization"] = "Basic " + base64.b64encode(f"{username}:{password}".encode()).decode()
    req = urllib.request.Request(endpoint + path, data=payload, headers=headers, method=method)
    with urllib.request.urlopen(req, timeout=timeout) as response:
        raw = response.read()
        return json.loads(raw) if raw else {}


def request_with_retries(endpoint, path, method="GET", body=None, content_type="application/json", timeout=60):
    for attempt in range(1, MAX_READ_ATTEMPTS + 1):
        try:
            return request(endpoint, path, method, body, content_type, timeout)
        except urllib.error.URLError as error:
            if attempt == MAX_READ_ATTEMPTS or (
                    isinstance(error, urllib.error.HTTPError) and error.code not in RETRYABLE_STATUSES):
                raise
            delay = 2 ** attempt
            print(f"request_retry path={path} attempt={attempt + 1} delay_seconds={delay}", flush=True)
            time.sleep(delay)


def source_document(ordinal):
    document_id = f"{ordinal:08d}"
    return {
        "id": document_id,
        "ordinal": ordinal,
        "content": f"课程全文检索 {DEMO_KEYWORD} document {document_id}",
    }


def snapshot_document(hit, rank):
    source = hit.get("_source", {})
    ordinal = source.get("ordinal")
    document_id = hit.get("_id")
    expected_id = f"{rank:08d}"
    if ordinal != rank or document_id != expected_id or source.get("id") != expected_id:
        raise RuntimeError(f"Fixed sort is not continuous at rank={rank}: id={document_id}, ordinal={ordinal}.")
    content = source.get("content", "")
    if DEMO_KEYWORD not in content:
        raise RuntimeError(f"Fixed keyword missing from source document at rank={rank}.")
    return {
        "rank": rank,
        "sourceId": document_id,
        "ordinal": ordinal,
        "content": content,
    }


def ranking_search_body(size, pit_id=None, search_after=None):
    body = {
        "size": size,
        "track_total_hits": True,
        "query": DEMO_QUERY,
        "sort": [{"ordinal": {"order": "asc"}}, {"id": {"order": "asc"}}],
    }
    if pit_id:
        body["pit"] = {"id": pit_id, "keep_alive": "5m"}
    if search_after is not None:
        body["search_after"] = search_after
    return body


def snapshot_actions(hits, first_rank):
    for offset, hit in enumerate(hits):
        rank = first_rank + offset
        document = snapshot_document(hit, rank)
        yield {"index": {"_id": f"rank-{rank:010d}"}}
        yield document


def create_source_index(endpoint, index):
    request(endpoint, f"/{index}", method="PUT", body={
        "settings": {"number_of_shards": 1, "number_of_replicas": 0, "refresh_interval": "-1"},
        "mappings": {"properties": {
            "id": {"type": "keyword"},
            "ordinal": {"type": "long"},
            "content": {"type": "text", "analyzer": "standard"},
        }},
    })


def create_snapshot_index(endpoint, index):
    request(endpoint, f"/{index}", method="PUT", body={
        "settings": {"number_of_shards": 1, "number_of_replicas": 0, "refresh_interval": "-1"},
        "mappings": {"properties": {
            "rank": {"type": "long"},
            "sourceId": {"type": "keyword"},
            "ordinal": {"type": "long"},
            "content": {"type": "text", "analyzer": "standard"},
        }},
    })


def bulk_write(endpoint, index, actions, batch_size):
    actions = iter(actions)
    while True:
        lines = []
        for _ in range(batch_size):
            try:
                action = next(actions)
            except StopIteration:
                break
            lines.append(json.dumps(action, separators=(",", ":")))
        if not lines:
            return
        payload = ("\n".join(lines) + "\n").encode()
        for attempt in range(1, MAX_BULK_ATTEMPTS + 1):
            try:
                result = request(endpoint, f"/{index}/_bulk", method="POST", body=payload,
                                 content_type="application/x-ndjson", timeout=600)
                break
            except urllib.error.URLError as error:
                if attempt == MAX_BULK_ATTEMPTS or (
                        isinstance(error, urllib.error.HTTPError) and error.code not in RETRYABLE_STATUSES):
                    raise
                delay = 2 ** attempt
                print(f"bulk_retry index={index} attempt={attempt + 1} delay_seconds={delay}", flush=True)
                time.sleep(delay)
        if result.get("errors"):
            failed = [item for item in result.get("items", []) if "error" in item.get("index", {})]
            raise RuntimeError(f"Bulk import failed for {index}: {failed[:3]}")


def import_source(endpoint, index, count, batch_size):
    started = time.monotonic()
    actions = []
    for ordinal in range(1, count + 1):
        document = source_document(ordinal)
        actions.extend(({"index": {"_id": document["id"]}}, document))
        if len(actions) // 2 == batch_size:
            bulk_write(endpoint, index, actions, batch_size * 2)
            actions = []
            if ordinal == 1 or ordinal == count or ordinal % (batch_size * 100) == 0:
                print(f"source_imported={ordinal}/{count}", flush=True)
    if actions:
        bulk_write(endpoint, index, actions, batch_size * 2)
    request(endpoint, f"/{index}/_settings", method="PUT",
            body={"index": {"refresh_interval": "1s"}})
    request(endpoint, f"/{index}/_refresh", method="POST")
    return time.monotonic() - started


def build_ranking_snapshot(endpoint, source_index, snapshot_index, expected_count,
                           batch_size, search_page_size, resume_rank=0):
    opened = request(endpoint, f"/{source_index}/_pit?keep_alive=5m", method="POST")
    pit_id = opened.get("id")
    if not pit_id:
        raise RuntimeError("Elasticsearch did not return a source PIT id.")

    total = None
    seen = resume_rank
    after = None
    pending = []
    started = time.monotonic()
    try:
        if resume_rank:
            checkpoint = request_with_retries(endpoint, "/_search", method="POST", body={
                "size": 1,
                "track_total_hits": False,
                "pit": {"id": pit_id, "keep_alive": "5m"},
                "query": {"term": {"ordinal": resume_rank}},
                "sort": [{"ordinal": {"order": "asc"}}, {"id": {"order": "asc"}}],
                "_source": ["id", "ordinal"],
            }, timeout=600)
            pit_id = checkpoint.get("pit_id", pit_id)
            checkpoint_hits = checkpoint.get("hits", {}).get("hits", [])
            if (len(checkpoint_hits) != 1
                    or checkpoint_hits[0].get("_id") != f"{resume_rank:08d}"
                    or checkpoint_hits[0].get("_source", {}).get("ordinal") != resume_rank
                    or not checkpoint_hits[0].get("sort")):
                raise RuntimeError("Unable to find the source document at the existing snapshot checkpoint.")
            after = checkpoint_hits[0]["sort"]

        while True:
            body = ranking_search_body(search_page_size, pit_id, after)
            body["track_total_hits"] = total is None
            response = request_with_retries(endpoint, "/_search", method="POST", body=body, timeout=600)
            pit_id = response.get("pit_id", pit_id)
            if total is None:
                total_node = response.get("hits", {}).get("total", {})
                total = total_node.get("value")
                if total != expected_count or total_node.get("relation") != "eq":
                    raise RuntimeError(f"Expected {expected_count} keyword matches, Elasticsearch reports {total}.")

            hits = response.get("hits", {}).get("hits", [])
            if not hits:
                break
            expected_first = seen + 1
            pending.extend(snapshot_actions(hits, expected_first))
            seen += len(hits)
            after = hits[-1].get("sort")
            if not after:
                raise RuntimeError(f"Missing stable sort values after rank={seen}.")
            if len(pending) >= batch_size * 2:
                bulk_write(endpoint, snapshot_index, pending, batch_size * 2)
                pending = []
            if seen % 100_000 < search_page_size:
                print(f"snapshot_ranked={seen}/{expected_count}", flush=True)

            if len(hits) < search_page_size:
                break

        if pending:
            bulk_write(endpoint, snapshot_index, pending, batch_size * 2)
        if total is None or seen != expected_count:
            raise RuntimeError(f"Ranking snapshot incomplete: expected={expected_count}, ranked={seen}.")
    finally:
        try:
            request(endpoint, "/_pit", method="DELETE", body={"id": pit_id})
        except urllib.error.HTTPError as error:
            if error.code != 404:
                raise

    request(endpoint, f"/{snapshot_index}/_settings", method="PUT",
            body={"index": {"refresh_interval": "1s"}})
    request(endpoint, f"/{snapshot_index}/_refresh", method="POST")
    count_response = request(endpoint, f"/{snapshot_index}/_count")
    actual_snapshot_docs = count_response.get("count")
    if actual_snapshot_docs != expected_count:
        raise RuntimeError(f"Snapshot document count mismatch: expected={expected_count}, actual={actual_snapshot_docs}.")
    request(endpoint, f"/{snapshot_index}/_doc/manifest", method="PUT", body={
        "schemaVersion": 1,
        "keyword": DEMO_KEYWORD,
        "query": DEMO_QUERY,
        "sort": DEMO_SORT,
        "total": expected_count,
        "pageSize": TARGET_PAGE_SIZE,
    })
    request(endpoint, f"/{snapshot_index}/_refresh", method="POST")

    if expected_count:
        last_page_start = max(1, ((expected_count - 1) // TARGET_PAGE_SIZE) * TARGET_PAGE_SIZE + 1)
        target_first = TARGET_FIRST_RANK if expected_count >= TARGET_FIRST_RANK + TARGET_PAGE_SIZE - 1 else last_page_start
        target_last = min(expected_count, target_first + TARGET_PAGE_SIZE - 1)
        verification = request_with_retries(endpoint, f"/{snapshot_index}/_search", method="POST", body={
            "size": target_last - target_first + 1,
            "track_total_hits": False,
            "query": {"range": {"rank": {"gte": target_first, "lte": target_last}}},
            "sort": [{"rank": {"order": "asc"}}],
            "_source": ["rank", "sourceId", "ordinal"],
        })
        hits = verification.get("hits", {}).get("hits", [])
        actual = [(hit.get("_source", {}).get("rank"), hit.get("_source", {}).get("ordinal"),
                   hit.get("_source", {}).get("sourceId")) for hit in hits]
        expected = [(rank, rank, f"{rank:08d}") for rank in range(target_first, target_last + 1)]
        if actual != expected:
            raise RuntimeError(f"Target snapshot page has duplicate/missing/out-of-order rows: {actual[:10]}")
        print(f"verified_rank_range={target_first}-{target_last}")
    print(f"ranking_snapshot_seconds={time.monotonic() - started:.3f}")


def index_exists(endpoint, index):
    try:
        request(endpoint, f"/{index}", method="HEAD")
        return True
    except urllib.error.HTTPError as error:
        if error.code == 404:
            return False
        raise


def existing_snapshot_count(endpoint, index, expected_count):
    request(endpoint, f"/{index}/_refresh", method="POST")
    response = request(endpoint, f"/{index}/_count")
    count = response.get("count")
    if not isinstance(count, int) or count < 0 or count > expected_count:
        raise RuntimeError(f"Existing snapshot has an invalid document count: {count}.")
    if count:
        first = request(endpoint, f"/{index}/_search", method="POST", body={
            "size": 1,
            "track_total_hits": False,
            "sort": [{"rank": {"order": "asc"}}],
            "_source": ["rank", "sourceId", "ordinal"],
        })
        last = request(endpoint, f"/{index}/_search", method="POST", body={
            "size": 1,
            "track_total_hits": False,
            "sort": [{"rank": {"order": "desc"}}],
            "_source": ["rank", "sourceId", "ordinal"],
        })
        first_source = first.get("hits", {}).get("hits", [{}])[0].get("_source", {})
        last_source = last.get("hits", {}).get("hits", [{}])[0].get("_source", {})
        if (first_source.get("rank") != 1 or first_source.get("ordinal") != 1
                or first_source.get("sourceId") != "00000001"
                or last_source.get("rank") != count or last_source.get("ordinal") != count
                or last_source.get("sourceId") != f"{count:08d}"):
            raise RuntimeError("Existing snapshot is not a continuous rank prefix; refusing to resume.")
    return count


def prepare(endpoint, prefix, count, batch_size, search_page_size, resume_existing=False):
    source_index = prefix + "-source"
    snapshot_index = prefix + "-snapshot"
    existing = [index_exists(endpoint, index) for index in (source_index, snapshot_index)]
    if any(existing) and (not resume_existing or not all(existing)):
        raise RuntimeError(
            "Demo index already exists or only one index exists; use --resume-existing with both complete indices, "
            "or choose a fresh --index-prefix. Existing indices were not changed."
        )
    created = []
    if not any(existing):
        create_source_index(endpoint, source_index)
        created.append(source_index)
        create_snapshot_index(endpoint, snapshot_index)
        created.append(snapshot_index)
        import_seconds = import_source(endpoint, source_index, count, batch_size)
        resume_rank = 0
    else:
        source_count = request(endpoint, f"/{source_index}/_count").get("count")
        if source_count != count:
            raise RuntimeError(
                f"Existing source index has {source_count} docs, but --count is {count}; refusing to resume."
            )
        import_seconds = 0
        resume_rank = existing_snapshot_count(endpoint, snapshot_index, count)
        print(f"resuming_snapshot_after_rank={resume_rank}/{count}", flush=True)
    build_ranking_snapshot(endpoint, source_index, snapshot_index, count, batch_size, search_page_size, resume_rank)
    print(f"demo_source_index={source_index}")
    print(f"demo_snapshot_index={snapshot_index}")
    print(f"demo_keyword={DEMO_KEYWORD} sort={DEMO_SORT} total={count} total_pages={(count + 9) // 10}")
    print(f"source_import_seconds={import_seconds:.3f}")
    print("No MySQL data or course index was read, written, or deleted.")
    return created


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--endpoint", default="http://127.0.0.1:9200",
                        help="Elasticsearch endpoint; credentials are read from ES_USERNAME/ES_PASSWORD.")
    parser.add_argument("--count", type=int, default=DEFAULT_COUNT,
                        help="synthetic matching document count (default: 10000000)")
    parser.add_argument("--batch-size", type=int, default=DEFAULT_BATCH_SIZE)
    parser.add_argument("--search-page-size", type=int, default=DEFAULT_SEARCH_PAGE_SIZE)
    parser.add_argument("--index-prefix", default="keyword-rank-demo-v1",
                        help="new index prefix; resulting source/snapshot indices are never overwritten")
    parser.add_argument("--confirm-write-test-index", action="store_true",
                        help="required opt-in to create dedicated keyword-rank-demo-* indices")
    parser.add_argument("--resume-existing", action="store_true",
                        help="resume ranking in existing matching source/snapshot indices; never overwrites documents")
    parser.add_argument("--delete-index-after", action="store_true",
                        help="delete only indices created by this run after successful preparation")
    args = parser.parse_args(argv)
    if not args.confirm_write_test_index:
        parser.error("Pass --confirm-write-test-index to permit creation of isolated demo indices.")
    if not re.fullmatch(r"keyword-rank-demo-[a-z0-9][a-z0-9-]*", args.index_prefix):
        parser.error("--index-prefix must start with keyword-rank-demo- and contain only lowercase letters, digits, or hyphens.")
    if args.count < 0 or args.batch_size < 1 or not 1 <= args.search_page_size <= 10_000:
        parser.error("count must be non-negative, batch-size positive, and search-page-size between 1 and 10000.")

    endpoint = args.endpoint.rstrip("/")
    created = prepare(endpoint, args.index_prefix, args.count, args.batch_size, args.search_page_size,
                      args.resume_existing)
    if args.delete_index_after:
        for index in reversed(created):
            request(endpoint, f"/{index}", method="DELETE")
            print(f"deleted_test_index={index}")
    else:
        print("demo_indices_retained=true")


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, urllib.error.URLError, urllib.error.HTTPError) as error:
        print(f"demo_prepare_failed={error}", file=sys.stderr)
        sys.exit(1)
