"""Opt-in HTTP tests: use ONLY a disposable/local catalog with no connected clients.

Set SHOPPINGLIST_RUN_LIVE_TESTS=1 and optionally SHOPPINGLIST_TEST_URL.
Tests write catalog marks, increment versions and retain UUID history.
"""
import json
import os
import unittest
from concurrent.futures import ThreadPoolExecutor
from urllib.error import HTTPError
from urllib.request import Request, urlopen
from uuid import uuid4

BASE = os.getenv("SHOPPINGLIST_TEST_URL", "http://127.0.0.1:8000").rstrip("/")


def call(method, path, body=None):
    request = Request(BASE + path, method=method,
                      data=None if body is None else json.dumps(body).encode(),
                      headers={"Content-Type": "application/json"})
    try:
        with urlopen(request, timeout=15) as response:
            return response.status, json.load(response)
    except HTTPError as error:
        with error:
            return error.code, json.load(error)


@unittest.skipUnless(os.getenv("SHOPPINGLIST_RUN_LIVE_TESTS") == "1", "Explicit opt-in required")
class LiveSyncTest(unittest.TestCase):
    def setUp(self):
        status, self.initial = call("GET", "/api/v1/products")
        self.assertEqual(status, 200)
        self.product = self.initial["products"][0]
        self.pid = self.product["id"]
        self.original = self.product["purchased"]

    def tearDown(self):
        status, _ = call("PATCH", "/api/v1/products/" + self.pid, {"purchased": self.original})
        self.assertEqual(status, 200)

    def operation(self, purchased):
        return {"operation_id": str(uuid4()), "product_id": self.pid, "purchased": purchased}

    def sync(self, operation):
        return call("POST", "/api/v1/sync", operation)

    def test_historical_ack_and_conflict(self):
        first = self.operation(not self.original)
        second = self.operation(self.original)
        code, a = self.sync(first)
        self.assertEqual(code, 200)
        self.assertEqual(int(a["snapshot"]["version"]), int(self.initial["version"]) + 1)
        code, b = self.sync(second)
        self.assertEqual(code, 200)
        self.assertEqual(int(b["snapshot"]["version"]), int(a["snapshot"]["version"]) + 1)
        code, replay = self.sync(first)
        self.assertEqual(code, 200)
        self.assertEqual(replay["ack"], a["ack"])
        self.assertEqual(replay["snapshot"], b["snapshot"])
        code, _ = self.sync({**first, "purchased": self.original})
        self.assertEqual(code, 409)
        self.assertEqual(call("GET", "/api/v1/products"), (200, b["snapshot"]))

    def test_noop_and_concurrent_duplicate(self):
        noop = self.operation(self.original)
        code, a = self.sync(noop)
        self.assertEqual(code, 200)
        self.assertEqual(a["ack"]["applied_version"], self.initial["version"])
        op = self.operation(not self.original)
        with ThreadPoolExecutor(max_workers=2) as pool:
            results = list(pool.map(self.sync, [op, op]))
        for code, response in results:
            self.assertEqual(code, 200)
            self.assertEqual(int(response["ack"]["applied_version"]), int(self.initial["version"]) + 1)
        self.assertEqual(results[0], results[1])

    def test_errors(self):
        op = self.operation(self.original)
        for changes, expected in (
            ({"product_id": "01"}, 422), ({"product_id": 1}, 422),
            ({"purchased": "true"}, 422), ({"operation_id": "bad"}, 422),
            ({"product_id": "9223372036854775807"}, 404),
        ):
            self.assertEqual(self.sync({**op, **changes})[0], expected)
        self.assertEqual(call("GET", "/api/v1/products"), (200, self.initial))
        self.assertEqual(call("PATCH", "/api/v1/products/01", {"purchased": True})[0], 422)
        self.assertEqual(call("PATCH", "/api/v1/products/9223372036854775807", {"purchased": True})[0], 404)
        self.assertEqual(call("PATCH", "/api/v1/products/" + self.pid, {"purchased": "true"})[0], 422)
