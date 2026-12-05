#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
chmod +x "$SCRIPT_DIR/audiobridge_linux.sh"
exec "$SCRIPT_DIR/audiobridge_linux.sh" --install
