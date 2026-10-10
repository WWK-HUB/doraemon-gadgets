"""Checked Git handoffs, shared by the Windows and cloud entry points."""

import argparse
import json
import os
from pathlib import Path, PurePosixPath
import re
import subprocess
import sys


class SyncError(Exception):
    pass


SECRET = re.compile(
    rb"-----BEGIN (?:RSA |EC |OPENSSH |DSA )?PRIVATE KEY-----"
    rb"|\b(?:sk-[A-Za-z0-9_-]{20,}|gh[pousr]_[A-Za-z0-9]{30,}"
    rb"|github_pat_[A-Za-z0-9_]{30,}|AKIA[A-Z0-9]{16})\b"
)
BLOCKED_DIRS = {".git", ".gradle", "build", "run", "run-gametest", ".tools",
                ".idea", ".mimosa", ".video_agent", "__pycache__", "crash-reports"}


def git(repo, *args, check=True):
    env = dict(os.environ, GIT_TERMINAL_PROMPT="0", GCM_INTERACTIVE="Never")
    result = subprocess.run(["git", "--literal-pathspecs", "-C", str(repo), *args], capture_output=True,
                            env=env, timeout=60)
    if check and result.returncode:
        detail = result.stderr.decode("utf-8", "replace").strip()
        detail = re.sub(r"https?://[^\s/@]+@", "https://[redacted]@", detail)
        detail = SECRET.sub(b"[redacted]", detail.encode()).decode()
        raise SyncError(f"git {args[0]} failed: {detail[-1600:]}")
    return result


def value(repo, *args):
    return git(repo, *args).stdout.decode("utf-8", "surrogateescape").strip()


def changes(repo):
    records = git(repo, "status", "--porcelain=v1", "-z", "--untracked-files=all").stdout.split(b"\0")
    result = []
    i = 0
    while i < len(records) and records[i]:
        record = records[i].decode("utf-8", "surrogateescape")
        change = {"status": record[:2], "path": record[3:]}
        if "R" in record[:2] or "C" in record[:2]:
            i += 1
            change["source"] = records[i].decode("utf-8", "surrogateescape")
        result.append(change)
        i += 1
    return result


def operation_check(repo):
    for name in ("MERGE_HEAD", "CHERRY_PICK_HEAD", "REVERT_HEAD", "rebase-merge",
                 "rebase-apply", "BISECT_LOG"):
        path = Path(value(repo, "rev-parse", "--git-path", name))
        if not path.is_absolute():
            path = repo / path
        if path.exists():
            raise SyncError(f"Finish the existing Git operation first: {name}")


def branch_check(repo, branch):
    if not branch or branch.startswith("-"):
        raise SyncError("A named branch is required; detached HEAD is not supported.")
    git(repo, "check-ref-format", f"refs/heads/{branch}")


def remote_head(repo, branch):
    rows = value(repo, "ls-remote", "--heads", "origin", f"refs/heads/{branch}").splitlines()
    return rows[0].split()[0] if rows else None


def local_head(repo, branch):
    result = git(repo, "rev-parse", "--verify", f"refs/heads/{branch}", check=False)
    return result.stdout.decode().strip() if result.returncode == 0 else None


def relation(repo, local, remote):
    if local is None:
        return "missing-local"
    if remote is None:
        return "missing-remote"
    if local == remote:
        return "equal"
    if git(repo, "cat-file", "-e", f"{remote}^{{commit}}", check=False).returncode:
        return "remote-not-cached"
    if git(repo, "merge-base", "--is-ancestor", local, remote, check=False).returncode == 0:
        return "behind"
    if git(repo, "merge-base", "--is-ancestor", remote, local, check=False).returncode == 0:
        return "ahead"
    return "diverged"


def fetch_head(repo, branch, expected):
    remote = remote_head(repo, branch)
    if expected and remote != expected:
        raise SyncError(f"Remote SHA does not match expected SHA: expected={expected}, actual={remote}")
    if remote:
        git(repo, "fetch", "--no-tags", "origin", f"refs/heads/{branch}")
        fetched = value(repo, "rev-parse", "FETCH_HEAD")
        if fetched != remote:
            raise SyncError("Remote changed during fetch. Check status and retry the handoff.")
    return remote


def checked_path(repo, path, worktree=True):
    normalized = path.replace("\\", "/")
    parts = PurePosixPath(normalized).parts
    if not parts or normalized.startswith("/") or ":" in normalized or ".." in parts:
        raise SyncError(f"Use an exact repository-relative file path: {path}")
    relative = PurePosixPath(*parts).as_posix()
    lowered = [part.lower() for part in parts]
    filename = lowered[-1]
    if (any(part in BLOCKED_DIRS for part in lowered)
            or filename.startswith(".env")
            or filename in {"auth.json", "credentials.json", "credentials", "id_rsa", "id_ed25519",
                            "model-settings.json", "local.properties"}
            or filename.endswith((".log", ".pem", ".key", ".p12", ".pfx", ".jks", ".pyc"))):
        raise SyncError(f"Local/generated/credential file cannot be handed off: {relative}")
    if not worktree:
        return relative
    absolute = repo / relative
    if not absolute.resolve().is_relative_to(repo.resolve()) or absolute.is_symlink():
        raise SyncError(f"Path must stay inside the repository and cannot be a symlink: {relative}")
    if absolute.is_dir():
        raise SyncError(f"List individual files, not a directory: {relative}")
    if absolute.is_file() and SECRET.search(absolute.read_bytes()):
        raise SyncError(f"Possible credential in file; review before committing: {relative}")
    return relative


def check_outgoing(repo, head, base):
    # Check every unpublished version, including credentials removed by a later commit.
    commits = value(repo, "rev-list", head, f"^{base}").splitlines()
    for commit in commits:
        paths = git(repo, "diff-tree", "--root", "-m", "--no-commit-id", "--name-only",
                    "--no-renames", "--diff-filter=ACMT", "-r", "-z", commit).stdout
        for raw_path in set(paths.split(b"\0")) - {b""}:
            path = raw_path.decode("utf-8", "surrogateescape")
            checked_path(repo, path, worktree=False)
            mode = git(repo, "ls-tree", "-z", commit, "--", path).stdout.split(b" ", 1)[0]
            if mode not in {b"100644", b"100755"}:
                raise SyncError(f"Unsupported outgoing file mode: {path}")
            if SECRET.search(git(repo, "show", f"{commit}:{path}").stdout):
                raise SyncError(f"Possible credential in unpublished commit {commit}: {path}")


def receive(repo, branch, expected):
    if changes(repo):
        raise SyncError("Receive requires a clean worktree, including untracked files.")
    remote = fetch_head(repo, branch, expected)
    if remote is None:
        raise SyncError(f"Remote branch does not exist: {branch}")
    local = local_head(repo, branch)
    state = relation(repo, local, remote)
    if state in {"ahead", "diverged"}:
        raise SyncError(f"Receive stopped: local branch is {state}. Reconcile explicitly.")
    current = value(repo, "symbolic-ref", "--quiet", "--short", "HEAD")
    if current != branch:
        if local:
            git(repo, "switch", branch)
        else:
            git(repo, "switch", "--create", branch, "--no-track", remote)
    if local and local != remote:
        git(repo, "merge", "--ff-only", "--no-edit", remote)
    git(repo, "branch", "--set-upstream-to", f"origin/{branch}", branch)
    actual = value(repo, "rev-parse", "HEAD")
    if actual != remote or changes(repo):
        raise SyncError("Receive verification failed; inspect the worktree before continuing.")
    return {"action": "receive", "branch": branch, "sha": actual, "clean": True,
            "result": "received", "last_commit_message": value(repo, "log", "-1", "--format=%B"),
            "next": "Read the handoff context and report this SHA before editing."}


def handoff(repo, args):
    branch = args.branch
    current = value(repo, "symbolic-ref", "--quiet", "--short", "HEAD")
    if current != branch or not branch.startswith("codex/"):
        raise SyncError("Handoff requires the current codex/ task branch; main cannot be pushed here.")
    if not args.to or not args.context or not args.context.strip():
        raise SyncError("Handoff requires --to local|cloud and --context (progress, checks, next step).")
    pending = changes(repo)
    if any(change["status"][0] not in {" ", "?"} for change in pending):
        raise SyncError("Existing staged changes found. Review and commit or unstage them explicitly first.")
    approved = {checked_path(repo, path) for path in args.path}
    dirty = {change["path"] for change in pending}
    dirty.update(change["source"] for change in pending if "source" in change)
    if dirty != approved:
        raise SyncError(f"Exact file approval required: missing={sorted(dirty - approved)}, "
                        f"not_changed={sorted(approved - dirty)}")
    if pending and (not args.message or not args.message.strip()):
        raise SyncError("--message is required when committing changes.")
    remote = fetch_head(repo, branch, args.expected_sha)
    head = value(repo, "rev-parse", "HEAD")
    if relation(repo, head, remote) in {"behind", "diverged"}:
        raise SyncError("Remote has new commits. Receive/reconcile before committing or handing off.")
    base = remote or fetch_head(repo, "main", None)
    if base is None:
        raise SyncError("New task branches require a remote main baseline for outgoing history checks.")
    check_outgoing(repo, head, base)
    if pending:
        git(repo, "add", "--", *sorted(approved))
        try:
            staged_paths = git(repo, "diff", "--cached", "--name-only", "--no-renames", "-z").stdout
            staged_paths = {path.decode("utf-8", "surrogateescape")
                            for path in staged_paths.split(b"\0") if path}
            if staged_paths != approved:
                raise SyncError("Staged paths changed during handoff. Review the index before committing.")
            # Scan the index as well, so a changed file cannot bypass the preflight scan.
            for path in approved:
                staged = git(repo, "show", f":{path}", check=False)
                if staged.returncode == 0 and SECRET.search(staged.stdout):
                    raise SyncError(f"Possible credential in staged file: {path}")
        except SyncError:
            git(repo, "restore", "--staged", "--", *sorted(approved))
            raise
        git(repo, "commit", "-m", args.message, "-m", args.context)
    if changes(repo):
        raise SyncError("Worktree changed during handoff; nothing was pushed. Inspect and retry.")
    sha = value(repo, "rev-parse", "HEAD")
    check_outgoing(repo, sha, base)
    git(repo, "push", "--set-upstream", "origin", f"HEAD:refs/heads/{branch}")
    actual = remote_head(repo, branch)
    if actual != sha:
        raise SyncError(f"Remote moved after push: local={sha}, remote={actual}. No handoff acknowledged.")
    if changes(repo):
        raise SyncError("Push completed but the worktree changed. No handoff acknowledged; inspect local changes.")
    return {"action": "handoff", "branch": branch, "sha": sha, "to": args.to,
            "context": args.context, "clean": True, "result": "handed-off",
            "next": "Pause edits here. Receiver must receive this branch and verify this full SHA."}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("status", "receive", "handoff"), nargs="?", default="status")
    parser.add_argument("--branch")
    parser.add_argument("--expected-sha")
    parser.add_argument("--path", action="append", default=[])
    parser.add_argument("--message")
    parser.add_argument("--to", choices=("local", "cloud"))
    parser.add_argument("--context")
    parser.add_argument("--repo", type=Path, default=Path(__file__).resolve().parent.parent,
                        help="Repository root (also used for isolated behavior tests).")
    args = parser.parse_args()
    try:
        if sys.version_info < (3, 9):
            raise SyncError("Python 3.9+ is required.")
        repo = args.repo.resolve()
        if Path(value(repo, "rev-parse", "--show-toplevel")).resolve() != repo:
            raise SyncError("--repo must be the repository root.")
        if args.expected_sha and not re.fullmatch(r"[0-9a-fA-F]{40}", args.expected_sha):
            raise SyncError("Expected SHA must be a full 40-character commit ID.")
        if args.expected_sha:
            args.expected_sha = args.expected_sha.lower()
        current = value(repo, "symbolic-ref", "--quiet", "--short", "HEAD")
        branch = args.branch or current
        branch_check(repo, branch)
        if args.action != "status":
            if not args.branch:
                raise SyncError("Specify --branch for receive or handoff.")
            operation_check(repo)
        if args.action == "status":
            remote = remote_head(repo, branch)
            local = local_head(repo, branch)
            result = {"action": "status", "current_branch": current, "branch": branch,
                      "local_sha": local, "remote_sha": remote,
                      "relation": relation(repo, local, remote), "changes": changes(repo)}
        elif args.action == "receive":
            result = receive(repo, branch, args.expected_sha)
        else:
            result = handoff(repo, args)
        print(json.dumps(result, ensure_ascii=True, indent=2))
        return 0
    except (SyncError, OSError, subprocess.TimeoutExpired) as error:
        print(json.dumps({"result": "stopped", "error": str(error)}, ensure_ascii=True), file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
