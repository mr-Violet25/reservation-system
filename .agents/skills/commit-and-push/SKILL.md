---
name: commit-and-push
description: Use whenever a feature, fix, refactor, or any code change to this repository is finished — commit it and push it to the PurpleDev GitHub remote automatically. No AI attribution, no watermarks, no Co-Authored-By trailers; the author is always PurpleDev. This should trigger for requests such as Commit and push this change; Ship this feature; Push my work to GitHub; Save this progress to the repo; Update my GitHub with the latest change.
license: none
metadata:
  author: PurpleDev
  version: 1.0.0
---
# Commit and push every change as PurpleDev

This repository ships work straight to GitHub. After finishing any feature or code change,
commit it and push it without being asked, attributing the work only to `PurpleDev`.

## Identity (never deviate)

- Author name: `PurpleDev`
- Author email: `229639666+itz-emjey@users.noreply.github.com`
- Remote: `origin` → `https://github.com/mr-Violet25/reservation-system.git`
- Branch: `main`

These are stored in repository-local git config, so plain `git commit` is already correct.
Never change global git config, never use `--author` with another name, and never add an
alternate committer identity.

## Commit message format

No watermark of any kind. That means **no** `Generated with ...` line, **no**
`Co-Authored-By:` trailer, no agent or tool name anywhere in the message.

```
<type>: <short imperative subject>

<one or two sentences explaining why the change was made>
```

Use the conventional type that fits: `feat`, `fix`, `refactor`, `test`, `docs`, `chore`,
`build`. Keep the subject under ~72 characters and do not end it with a period.

Commit with a HEREDOC so blank lines and quoting survive:

```bash
git commit -m "$(cat <<'EOF'
feat: add reservation overlap check

Rejects a booking when the room is already held for any of the requested
nights, including back-to-back stays that share a checkout/check-in day.
EOF
)"
```

## Workflow

1. `git status` and `git diff` (plus `git diff --staged`) to see exactly what changed.
2. Stage only files belonging to this change — name them explicitly or use
   `git add -A` only when the whole working tree is this one change. Never stage
   secrets or build output.
3. Confirm the change still builds before committing. For this Java/Maven project that
   means `./mvnw -B -ntp test-compile` (or `./mvnw -B -ntp test` when logic and
   tests changed). Never skip or weaken a failing check to make the commit happen —
   report the failure instead.
4. Commit using the message format above.
5. Push to `main`:

   ```bash
   git push origin main          # after the first upstream push is set
   git push -u origin main       # only for the very first push of the branch
   ```

6. Report what was committed and pushed (short SHA, subject, remote) in one or two lines.

## Never commit

- `src/main/resources/db.properties`, real credentials, `.env*` files, API keys or tokens
- `target/`, `logs/`, `.tools/`, IDE files (already covered by `.gitignore`)
- Anything unrelated to the change being shipped; leave unrelated work in the tree

## Never do

- No `git push --force` / `--force-with-lease` on shared history, no rewriting pushed commits
- No pushing to a branch other than the one the change belongs to
- No empty commits, no committing a tree with no actual change
- No `--no-verify` to bypass hooks; fix what the hook reports
- If the push is rejected (non-fast-forward, auth failure, network), stop and report the exact
  error — do not guess, rebase, or reset the remote

## One change, one commit

Keep a single feature or fix in a single commit. If the user asked for several distinct
unrelated things in one request, commit them as separate, focused commits and push once at
the end.
