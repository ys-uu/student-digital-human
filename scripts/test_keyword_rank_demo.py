import json
import unittest
from unittest.mock import patch
import urllib.error

from scripts import keyword_rank_demo_seed as seed


class KeywordRankDemoSeedTest(unittest.TestCase):
    def build_snapshot_with_fake_es(self, rows):
        snapshot = {}
        manifest = {}

        def fake_request(endpoint, path, method="GET", body=None, content_type="application/json", timeout=60):
            if path == "/source/_pit?keep_alive=5m":
                return {"id": "source-pit"}
            if path == "/_search":
                self.assertEqual(seed.DEMO_QUERY, body["query"])
                self.assertEqual([{"ordinal": {"order": "asc"}}, {"id": {"order": "asc"}}], body["sort"])
                after = body.get("search_after")
                ordered = sorted(rows, key=lambda row: (row["_source"]["ordinal"], row["_id"]))
                if after is not None:
                    ordered = [row for row in ordered
                               if (row["_source"]["ordinal"], row["_id"]) > (after[0], after[1])]
                hits = ordered[:body["size"]]
                return {
                    "pit_id": "source-pit",
                    "hits": {
                        "total": {"value": len(rows), "relation": "eq"},
                        "hits": [dict(row, sort=[row["_source"]["ordinal"], row["_id"]]) for row in hits],
                    },
                }
            if path == "/snapshot/_bulk":
                lines = body.decode().splitlines()
                for position in range(0, len(lines), 2):
                    metadata = json.loads(lines[position])["index"]
                    snapshot[metadata["_id"]] = json.loads(lines[position + 1])
                return {"errors": False, "items": []}
            if path == "/_pit" and method == "DELETE":
                return {"succeeded": True}
            if path == "/snapshot/_settings" or path == "/snapshot/_refresh":
                return {"acknowledged": True}
            if path == "/snapshot/_count":
                return {"count": len(snapshot)}
            if path == "/snapshot/_doc/manifest":
                manifest.update(body)
                return {"result": "created"}
            if path == "/snapshot/_search":
                ranks = body["query"]["range"]["rank"]
                selected = [source for source in snapshot.values()
                            if ranks["gte"] <= source["rank"] <= ranks["lte"]]
                selected.sort(key=lambda source: source["rank"])
                return {"hits": {"hits": [{"_source": source} for source in selected[:body["size"]]]}}
            self.fail(f"Unexpected Elasticsearch request: {method} {path}")

        with patch.object(seed, "request", side_effect=fake_request):
            seed.build_ranking_snapshot("http://es", "source", "snapshot", len(rows), 2, 2)
        return snapshot, manifest

    def test_builds_and_verifies_a_small_offline_snapshot(self):
        rows = []
        for ordinal in range(1, 6):
            source = seed.source_document(ordinal)
            rows.append({"_id": source["id"], "_source": source})

        snapshot, manifest = self.build_snapshot_with_fake_es(rows)

        self.assertEqual([1, 2, 3, 4, 5], [snapshot[f"rank-{rank:010d}"]["rank"]
                                           for rank in range(1, 6)])
        self.assertEqual(seed.DEMO_KEYWORD, manifest["keyword"])
        self.assertEqual(seed.DEMO_SORT, manifest["sort"])
        self.assertEqual(5, manifest["total"])

    def test_empty_snapshot_builds_zero_rank_records(self):
        snapshot, manifest = self.build_snapshot_with_fake_es([])

        self.assertEqual({}, snapshot)
        self.assertEqual(0, manifest["total"])

    def test_builds_continuous_small_rank_snapshot_documents(self):
        hits = []
        for ordinal in range(1, 6):
            source = seed.source_document(ordinal)
            hits.append({"_id": source["id"], "_source": source})

        actions = list(seed.snapshot_actions(hits, 1))
        documents = actions[1::2]

        self.assertEqual([1, 2, 3, 4, 5], [doc["rank"] for doc in documents])
        self.assertEqual([1, 2, 3, 4, 5], [doc["ordinal"] for doc in documents])
        self.assertEqual(["00000001", "00000002", "00000003", "00000004", "00000005"],
                         [doc["sourceId"] for doc in documents])
        self.assertEqual("rank-0000000001", actions[0]["index"]["_id"])

    def test_query_and_order_are_fixed_and_tie_broken_by_id(self):
        body = seed.ranking_search_body(1000, "source-pit", ["00000001", "00000001"])

        self.assertEqual(seed.DEMO_KEYWORD, body["query"]["match"]["content"]["query"])
        self.assertEqual("and", body["query"]["match"]["content"]["operator"])
        self.assertEqual([{"ordinal": {"order": "asc"}}, {"id": {"order": "asc"}}], body["sort"])
        self.assertEqual(["00000001", "00000001"], body["search_after"])
        self.assertEqual({"id": "source-pit", "keep_alive": "5m"}, body["pit"])

    def test_read_request_retries_transient_network_failure(self):
        responses = [urllib.error.URLError("temporary timeout"), {"hits": []}]
        with patch.object(seed, "request", side_effect=responses) as mocked:
            with patch.object(seed.time, "sleep"):
                result = seed.request_with_retries("http://es", "/_search", method="POST", body={})

        self.assertEqual({"hits": []}, result)
        self.assertEqual(2, mocked.call_count)

    def test_rejects_gaps_wrong_sort_or_non_matching_content(self):
        source = seed.source_document(2)
        hit = {"_id": source["id"], "_source": source}
        with self.assertRaises(RuntimeError):
            seed.snapshot_document(hit, 1)

        source["ordinal"] = 1
        source["id"] = "00000001"
        source["content"] = "other text"
        with self.assertRaises(RuntimeError):
            seed.snapshot_document({"_id": "00000001", "_source": source}, 1)


if __name__ == "__main__":
    unittest.main()
