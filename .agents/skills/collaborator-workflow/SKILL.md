---
name: collaborator-workflow
description: Use when a collaborator needs to make code changes in the reservation-system repo while sharing a live MySQL database. Covers branching, commits, pull requests, testing, and safe database migration rules. Triggers for requests such as How should I make changes as a collaborator; What is the workflow for a new feature; How do I submit a change; Collaborator best practices; How to add a migration without breaking the shared DB.
---

# Collaborator Workflow (Best Practices)

This project uses a **shared live MySQL database** hosted on one machine and a Git workflow with pull requests. Follow these steps for every change.

## Golden Rules
- **Never edit `sql/V1__schema.sql`** after it has been applied to the shared DB. Add a new numbered migration (`sql/V2__...sql`) instead.
- **Never commit** `src/main/resources/db.properties`, `portal/.env`, or any real credentials.
- **Never run** schema files or the demo data block on the shared DB without coordinating with the host.
- Keep one feature or fix per branch and per pull request.

## 0. Set your Git identity (once)

Before your first commit, make sure Git is configured with **your own** name and email, otherwise commits will be attributed to someone else:
```bash
git config --global user.name "Your Name"
git config --global user.email "your-github-email@example.com"
```
Use the email tied to your own GitHub account (or your `@users.noreply.github.com` address). Verify with:
```bash
git config user.name
git config user.email
```

## Standard Flow

### 1. Sync your local main
```bash
git checkout main
git pull origin main
```

### 2. Create a feature branch
Use a short, descriptive name:
```bash
git checkout -b feature/<short-description>
```

### 3. Make your changes
- Edit only the files needed for the feature.
- If a database change is required, create a new migration:
  ```sql
  -- sql/V2__describe_change.sql
  ALTER TABLE ...;
  ```
- Do not modify `V1__schema.sql`.

### 4. Test locally
```bash
./mvnw -B -ntp test
```
All tests must pass before you push.

### 5. Commit with a conventional message
```bash
git add <files>
git commit -m "feat: short imperative description"
```
Types: `feat`, `fix`, `refactor`, `docs`, `chore`, `test`.

### 6. Push the branch
```bash
git push -u origin feature/<short-description>
```

### 7. Open a Pull Request
- Base: `main`
- Compare: your branch
- Describe what changed and whether a DB migration must be run
- Request review from the repo owner

### 8. After merge, sync
```bash
git checkout main
git pull origin main
```

### 9. Apply migrations (host only)
If your PR included a migration, the **host** runs it once on the shared DB:
```bash
mysql -h <HOST_IP> -u sergis_app -p sergis_resort < sql/V2__describe_change.sql
```
Everyone else just pulls code — do not re-run migrations locally against the shared DB.

## Cleaning Up After a Pull
If old SQL files still appear after pulling (because they were untracked or modified locally):
```bash
git status
git clean -f sql/   # only if you have no local changes to keep
```

## What NOT to Do
- Do not push directly to `main` unless the team has agreed to it.
- Do not force-push or rewrite shared history.
- Do not leave uncommitted changes when switching branches.
- Do not run `sql/V1__schema.sql` or the demo data block on the shared database.
