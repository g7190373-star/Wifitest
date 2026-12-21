#!/usr/bin/env bash
set -euo pipefail
node tests/qa_canary_collector.cjs
for test in tests/test_collector.cjs tests/test_collector.js tests/collector.test.cjs tests/collector.test.js; do
  if [ -f "$test" ]; then node "$test"; fi
done
