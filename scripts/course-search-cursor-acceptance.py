#!/usr/bin/env python3
"""Create an isolated 10-million-document ES index and verify PIT/search_after traversal."""

import argparse
import ctypes
import json
import os
import platform
import sys
import time
import urllib.error
import urllib.request
import uuid


DOCUMENT_COUNT = 10_000_000
TARGET_ORDINAL = 4_100_000
RESULT_COUNT = 10
DEFAULT_BATCH_SIZE = 10_000
SEARCH_TEXT = "course fulltext search benchmark"
MAX_BULK_ATTEMPTS = 5


def memory_status():
    if os.name == "nt":
        class MemoryStatus(ctypes.Structure):
            _fields_ = [
                ("length", ctypes.c_ulong),
                ("memory_load", ctypes.c_ulong),
                ("total_phys", ctypes.c_ulonglong),
                ("avail_phys", ctypes.c_ulonglong),
                ("total_page_file", ctypes.c_ulonglong),
                ("avail_page_file", ctypes.c_ulonglong),
                ("total_virtual", ctypes.c_ulonglong),
                ("avail_virtual", ctypes.c_ulonglong),
                ("avail_extended_virtual", ctypes.c_ulonglong),
            ]

        status = MemoryStatus()
        status.length = ctypes.sizeof(status)
        if ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(status)):
            return status.total_phys, status.avail_phys
    return None, None


def request(endpoint, path, method="GET", body=None, content_type="application/json", timeout=60):
    payload = None if body is None else body if isinstance(body, bytes) else json.dumps(body).encode()
    headers = {"Content-Type": content_type}
    username = os.environ.get("ES_USERNAME")
    password = os.environ.get("ES_PASSWORD")
    if username or password:
        if not username or not password:
            raise RuntimeError("Set both ES_USERNAME and ES_PASSWORD, or neither.")
        import base64

        credentials = base64.b64encode(f"{username}:{password}".encode()).decode()
        headers["Authorization"] = f"Basic {credentials}"
    req = urllib.request.Request(endpoint + path, data=payload, headers=headers, method=method)
    with urllib.request.urlopen(req, timeout=timeout) as response:
        raw = response.read()
        return json.loads(raw) if raw else {}


def node_resources(endpoint):
    try:
        data = request(endpoint, "/_nodes/stats/jvm,fs")
        nodes = list(data.get("nodes", {}).values())
        heap_used = sum(node["jvm"]["mem"]["heap_used_in_bytes"] for node in nodes)
        heap_max = sum(node["jvm"]["mem"]["heap_max_in_bytes"] for node in nodes)
        disk_available = sum(node["fs"]["total"]["available_in_bytes"] for node in nodes)
        return f"nodes={len(nodes)} heap_used/max={heap_used}/{heap_max} disk_available={disk_available}"
    except Exception as error:
        return f"unavailable ({error})"


def bulk_import(endpoint, index, batch_size):
    started = time.monotonic()
    for first in range(1, DOCUMENT_COUNT + 1, batch_size):
        last = min(first + batch_size, DOCUMENT_COUNT + 1)
        lines = []
        for ordinal in range(first, last):
            document_id = f"{ordinal:08d}"
            lines.append(json.dumps({"index": {"_id": document_id}}, separators=(",", ":")))
            lines.append(json.dumps({
                "id": document_id,
                "ordinal": ordinal,
                "content": f"课程全文检索 {SEARCH_TEXT} document {document_id}",
            }, separators=(",", ":")))
        payload = ("\n".join(lines) + "\n").encode()
        for attempt in range(1, MAX_BULK_ATTEMPTS + 1):
            try:
                result = request(endpoint, f"/{index}/_bulk", method="POST", body=payload,
                                 content_type="application/x-ndjson", timeout=600)
                break
            except urllib.error.URLError as error:
                retryable_status = {429, 502, 503, 504}
                if attempt == MAX_BULK_ATTEMPTS or (
                        isinstance(error, urllib.error.HTTPError) and error.code not in retryable_status):
                    raise
                delay = 2 ** attempt
                print(f"bulk_retry batch_start={first} attempt={attempt + 1} delay_seconds={delay}", flush=True)
                time.sleep(delay)
        if result.get("errors"):
            failed = [item for item in result.get("items", []) if "error" in item.get("index", {})]
            raise RuntimeError(f"Bulk import failed: {failed[:3]}")
        if first == 1 or last == DOCUMENT_COUNT + 1 or first % (batch_size * 100) == 1:
            print(f"imported={last - 1}/{DOCUMENT_COUNT}", flush=True)
    request(endpoint, f"/{index}/_settings", method="PUT",
            body={"index": {"refresh_interval": "1s"}})
    request(endpoint, f"/{index}/_refresh", method="POST")
    return time.monotonic() - started


def traverse(endpoint, index, page_size):
    opened = request(endpoint, f"/{index}/_pit?keep_alive=5m", method="POST")
    pit_id = opened.get("id")
    if not pit_id:
        raise RuntimeError("Elasticsearch did not return a PIT id.")
    seen = 0
    previous_ordinal = 0
    after = None
    selected = []
    total = None
    started = time.monotonic()
    try:
        while seen < TARGET_ORDINAL + RESULT_COUNT:
            body = {
                "size": min(page_size, TARGET_ORDINAL + RESULT_COUNT - seen),
                "track_total_hits": True if total is None else False,
                "pit": {"id": pit_id, "keep_alive": "5m"},
                "query": {"match": {"content": {"query": "fulltext search", "operator": "and"}}},
                "sort": [{"ordinal": "asc"}, {"id": "asc"}],
            }
            if after is not None:
                body["search_after"] = after
            response = request(endpoint, "/_search", method="POST", body=body, timeout=120)
            pit_id = response.get("pit_id", pit_id)
            if total is None:
                total = response["hits"]["total"]["value"]
                if total != DOCUMENT_COUNT:
                    raise RuntimeError(f"Expected {DOCUMENT_COUNT} documents, ES reports {total}.")
            hits = response["hits"]["hits"]
            if not hits:
                break
            for hit in hits:
                ordinal = hit["_source"]["ordinal"]
                if ordinal != previous_ordinal + 1:
                    raise RuntimeError(f"Traversal gap/repeat at ordinal={ordinal}, previous={previous_ordinal}.")
                previous_ordinal = ordinal
                seen += 1
                if TARGET_ORDINAL < ordinal <= TARGET_ORDINAL + RESULT_COUNT:
                    selected.append({"id": hit["_id"], "sort": hit["sort"], "ordinal": ordinal})
            after = hits[-1]["sort"]
            if len(hits) < page_size:
                break
            if seen % 100_000 < page_size:
                print(f"traversed={seen}/{TARGET_ORDINAL + RESULT_COUNT}", flush=True)

        expected = list(range(TARGET_ORDINAL + 1, TARGET_ORDINAL + RESULT_COUNT + 1))
        actual = [item["ordinal"] for item in selected]
        if actual != expected or len({item["id"] for item in selected}) != RESULT_COUNT:
            raise RuntimeError(f"Target range mismatch: expected={expected}, actual={actual}")
        return selected, seen, time.monotonic() - started, total
    finally:
        try:
            request(endpoint, "/_pit", method="DELETE", body={"id": pit_id})
        except urllib.error.HTTPError as error:
            if error.code != 404:
                raise


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--endpoint", required=True, help="ES endpoint, for example http://localhost:9200")
    parser.add_argument("--batch-size", type=int, default=DEFAULT_BATCH_SIZE)
    parser.add_argument("--page-size", type=int, default=1_000)
    parser.add_argument("--confirm-write-test-index", action="store_true",
                        help="required explicit opt-in; creates only a random course-cursor-acceptance-* index")
    parser.add_argument("--delete-index-after", action="store_true",
                        help="delete the generated test index after the run")
    args = parser.parse_args()
    if not args.confirm_write_test_index:
        parser.error("Pass --confirm-write-test-index to permit creating an isolated test index.")
    if args.batch_size < 1 or args.page_size < 1 or args.page_size > 10_000:
        parser.error("batch-size must be positive and page-size must be between 1 and 10000.")

    endpoint = args.endpoint.rstrip("/")
    index = f"course-cursor-acceptance-{uuid.uuid4().hex[:12]}"
    total_memory, available_memory = memory_status()
    print(f"host={platform.platform()} cpu_count={os.cpu_count()} "
          f"ram_total_bytes={total_memory} ram_available_before_bytes={available_memory}")
    info = request(endpoint, "/")
    version = info.get("version", {}).get("number", "unknown")
    print(f"elasticsearch_version={version} node_resources_before={node_resources(endpoint)}")
    if version != "8.17.3":
        raise RuntimeError(f"Expected Elasticsearch 8.17.3, found {version}; refusing acceptance run.")

    created = False
    try:
        request(endpoint, f"/{index}", method="PUT", body={
            "settings": {"number_of_shards": 1, "number_of_replicas": 0, "refresh_interval": "-1"},
            "mappings": {"properties": {
                "id": {"type": "keyword"},
                "ordinal": {"type": "long"},
                "content": {"type": "text", "analyzer": "standard"},
            }},
        })
        created = True
        print(f"test_index={index} count={DOCUMENT_COUNT} batch_size={args.batch_size} page_size={args.page_size}")
        import_seconds = bulk_import(endpoint, index, args.batch_size)
        selected, seen, traversal_seconds, total = traverse(endpoint, index, args.page_size)
        _, available_after = memory_status()
        print(f"bulk_import_seconds={import_seconds:.3f} traversal_seconds={traversal_seconds:.3f} "
              f"traversed_count={seen} total_hits={total}")
        print(f"ram_available_after_bytes={available_after} node_resources_after={node_resources(endpoint)}")
        print("target_records=" + json.dumps(selected, separators=(",", ":")))
        selected_ordinals = [item["ordinal"] for item in selected]
        unique_ids = len({item["id"] for item in selected}) == RESULT_COUNT
        expected_ordinals = list(range(TARGET_ORDINAL + 1, TARGET_ORDINAL + RESULT_COUNT + 1))
        verified = selected_ordinals == expected_ordinals and unique_ids
        print(f"duplicate_or_missing={'no' if verified else 'yes'}")
        print(f"test_index_retained={not args.delete_index_after}")
    finally:
        if created and args.delete_index_after:
            request(endpoint, f"/{index}", method="DELETE")


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, urllib.error.URLError, urllib.error.HTTPError) as error:
        print(f"acceptance_failed={error}", file=sys.stderr)
        sys.exit(1)
