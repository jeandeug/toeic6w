#!/usr/bin/env bash
# Regenerates index.html and plan.json from src/. Pushing them to main updates the phone app
# on its next open (plan within ~3 hours even without opening). No reinstall needed.
set -euo pipefail
cd "$(dirname "$0")/.."
python3 scripts/make_page.py src/page.html index.html
node scripts/export_plan.js index.html plan.json
