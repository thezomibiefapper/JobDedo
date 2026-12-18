#!/usr/bin/env python3
"""Print one path per line from a group in the JSON that `refresh_data.py snapshot` prints on stdin."""
import json
import sys

group = sys.argv[1] if len(sys.argv) > 1 else ""
try:
    data = json.loads(sys.stdin.read() or "{}")
except ValueError:
    sys.exit("snapshot output was not JSON")
if data.get("error"):
    sys.exit(f"snapshot error: {data['error']}")
for path in data.get(group, []):
    if isinstance(path, str) and path and not path.startswith(("/", "..")) and "\n" not in path:
        print(path)
