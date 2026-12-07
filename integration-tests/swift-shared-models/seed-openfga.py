#!/usr/bin/env python3
"""Create an isolated OpenFGA fixture store and print its store and model IDs."""
import json
import sys
from urllib.request import Request, urlopen

endpoint = sys.argv[1].rstrip("/")

def post(path, payload):
    request = Request(endpoint + path, data=json.dumps(payload).encode(),
                      headers={"Content-Type": "application/json"}, method="POST")
    with urlopen(request, timeout=10) as response:
        return json.load(response)

store = post("/stores", {"name": "sunday-hummingbird-fixture"})["id"]
model = post(f"/stores/{store}/authorization-models", {
    "schema_version": "1.1",
    "type_definitions": [
        {"type": "user"},
        {"type": "order", "relations": {"viewer": {"this": {}}},
         "metadata": {"relations": {"viewer": {"directly_related_user_types": [{"type": "user"}]}}}},
    ],
})["authorization_model_id"]
post(f"/stores/{store}/write", {
    "authorization_model_id": model,
    "writes": {"tuple_keys": [{"user": "user:alice", "relation": "viewer", "object": "order:4"}]},
})
print(store, model)
