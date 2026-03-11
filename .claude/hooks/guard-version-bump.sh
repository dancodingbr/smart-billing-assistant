#!/usr/bin/env bash
# PreToolUse hook: blocks manual version field edits in pom.xml and pyproject.toml.
# Semantic Release owns all version bumps on merge to main.
# Exit 2 to block the edit; exit 0 to allow it.

set -euo pipefail

# CLAUDE_PROJECT_DIR is injected by Claude Code; fall back to git root for local testing
PROJECT_DIR="${CLAUDE_PROJECT_DIR:-$(git rev-parse --show-toplevel 2>/dev/null || pwd)}"

INPUT=$(cat)
FILE=$(echo "$INPUT" | jq -r '.tool_input.file_path // ""')

# Only act on version-managed files
case "$FILE" in
  *pom.xml|*pyproject.toml) ;;
  *) exit 0 ;;
esac

NEW_CONTENT=$(echo "$INPUT" | jq -r '.tool_input.new_string // .tool_input.content // ""')

if [[ -z "$NEW_CONTENT" ]]; then
  exit 0
fi

# Detect version field patterns being set to a version number
# pom.xml: <version>X.Y.Z</version> (project version, not dependency versions)
# pyproject.toml: version = "X.Y.Z"
VERSION_CHANGED=false

if echo "$FILE" | grep -q "pom.xml"; then
  # Match the top-level project <version> tag (not dependency versions)
  # Look for <version>digits.digits.digits</version> in the new content
  if echo "$NEW_CONTENT" | grep -Eq '<version>[0-9]+\.[0-9]+\.[0-9]+(-.+)?</version>'; then
    # Check if the current file on disk also has a version tag — if so, this is a change
    CURRENT_VERSION=$(grep -oE '<version>[0-9]+\.[0-9]+\.[0-9]+(-.+)?</version>' "$FILE" 2>/dev/null | head -1 || true)
    NEW_VERSION=$(echo "$NEW_CONTENT" | grep -oE '<version>[0-9]+\.[0-9]+\.[0-9]+(-.+)?</version>' | head -1 || true)
    if [[ -n "$CURRENT_VERSION" && -n "$NEW_VERSION" && "$CURRENT_VERSION" != "$NEW_VERSION" ]]; then
      VERSION_CHANGED=true
    fi
  fi
fi

if echo "$FILE" | grep -q "pyproject.toml"; then
  # Match: version = "X.Y.Z"
  if echo "$NEW_CONTENT" | grep -Eq '^version = "[0-9]+\.[0-9]+\.[0-9]+(-.+)?"'; then
    CURRENT_VERSION=$(grep -oE '^version = "[0-9]+\.[0-9]+\.[0-9]+(-.+)?"' "$FILE" 2>/dev/null | head -1 || true)
    NEW_VERSION=$(echo "$NEW_CONTENT" | grep -oE '^version = "[0-9]+\.[0-9]+\.[0-9]+(-.+)?"' | head -1 || true)
    if [[ -n "$CURRENT_VERSION" && -n "$NEW_VERSION" && "$CURRENT_VERSION" != "$NEW_VERSION" ]]; then
      VERSION_CHANGED=true
    fi
  fi
fi

if [[ "$VERSION_CHANGED" == "true" ]]; then
  echo "BLOCKED: Do not manually change the version field in $(basename "$FILE")." >&2
  echo "Semantic Release on merge to main owns all version bumps." >&2
  echo "Commit your changes with feat:/fix: prefix — the version will be set automatically." >&2
  exit 2
fi

exit 0
