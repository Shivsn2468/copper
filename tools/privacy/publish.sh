#!/usr/bin/env bash
# Publishes the committed files to the PUBLIC repository as one new commit, after the privacy check.
#
# Daily work and its history stay on this laptop and in the private repository (remote "origin"). The
# public one (remote "public") only ever gets commits made here: the files as they are now, GitHub's
# no-reply address instead of a real one, and none of the older versions. Never push to it directly.
#
# Run from the repo root in Git Bash:  bash tools/privacy/publish.sh "What changed"
set -euo pipefail
message="${1:?Give a message saying what changed}"
NAME="Shivsn2468"
EMAIL="369564706+Shivsn2468@users.noreply.github.com"

git fetch -q public
parent=()
if git rev-parse -q --verify refs/remotes/public/main > /dev/null; then parent=(-p refs/remotes/public/main); fi

commit=$(GIT_AUTHOR_NAME="$NAME" GIT_AUTHOR_EMAIL="$EMAIL" GIT_COMMITTER_NAME="$NAME" GIT_COMMITTER_EMAIL="$EMAIL" \
  git commit-tree "HEAD^{tree}" ${parent[@]+"${parent[@]}"} -m "$message" -m "Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>")

range="$commit"
if [ ${#parent[@]} -gt 0 ]; then range="refs/remotes/public/main..$commit"; fi
python tools/privacy/check.py "$range"      # stops here (set -e) if it finds anything

if [ "${DRY_RUN:-}" = 1 ]; then echo "Checked, not pushed: $commit"; exit 0; fi
git push public "$commit:refs/heads/main"
