#!/usr/bin/env bash
# PostToolUse hook: validates the most recent commit message follows Conventional Commits.
# Fires after any Bash tool call that contains "git commit".
# Exit 0 always (warning only — does not block; commit already exists).

set -euo pipefail

# Only act when a git commit just happened
INPUT=$(cat)
COMMAND=$(echo "$INPUT" | jq -r '.tool_input.command // ""')

if ! echo "$COMMAND" | grep -q "git commit"; then
  exit 0
fi

# Read the actual stored subject line — avoids HEREDOC parsing complexity
# CLAUDE_PROJECT_DIR is injected by Claude Code; fall back to git root for local testing
PROJECT_DIR="${CLAUDE_PROJECT_DIR:-$(git rev-parse --show-toplevel 2>/dev/null || pwd)}"
SUBJECT=$(git -C "$PROJECT_DIR" log -1 --format="%s" 2>/dev/null || true)

if [[ -z "$SUBJECT" ]]; then
  exit 0
fi

PATTERN='^(feat|fix|docs|refactor|chore|test|ci|perf|build)(\(.+\))!?: .+'

if ! echo "$SUBJECT" | grep -Eq "$PATTERN"; then
  echo ""
  echo "⚠ CONVENTIONAL COMMITS WARNING"
  echo "Last commit subject: \"$SUBJECT\""
  echo "Does not match pattern: type(scope): description"
  echo ""
  echo "Valid types: feat, fix, docs, refactor, chore, test, ci, perf, build"
  echo "Semantic Release will IGNORE this commit — no release will be created."
  echo ""
  echo "To fix before pushing:"
  echo "  git commit --amend -m \"feat(scope): your description\""
fi

exit 0
