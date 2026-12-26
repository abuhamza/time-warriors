#!/usr/bin/env bash
# Fails unless $PR_TITLE is a Conventional Commit. The squash merge turns the title into the
# commit on main, which is what release-please reads to choose the version and the changelog.
set -euo pipefail

pattern='^(build|chore|ci|deps|docs|feat|fix|perf|refactor|revert|style|test)(\([^()]+\))?!?: [^ ].*$'

# The title is untrusted: it is only matched, never expanded as code or printed back.
if [[ ! ${PR_TITLE-} =~ $pattern ]]; then
  echo '::error::The PR title must be a Conventional Commit, such as "feat: add x" or "fix(cli)!: y".'
  echo "Expected to match: $pattern"
  exit 1
fi
