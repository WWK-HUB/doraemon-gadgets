"""Exercise handoffs against disposable Git remotes, never the project remote."""

import argparse
import importlib.util
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch


SCRIPTS = Path(__file__).resolve().parent
GIT_BASH = Path(shutil.which("git") or "git").parent.parent / "bin" / "bash.exe"
BASH = str(GIT_BASH) if os.name == "nt" and GIT_BASH.exists() else shutil.which("bash")
SPEC = importlib.util.spec_from_file_location("sync_project", SCRIPTS / "sync_project.py")
SYNC = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(SYNC)


class HandoffTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix="codex-sync-")
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.remote = self.root / "remote.git"
        self.local = self.root / "local"
        self.cloud = self.root / "cloud"
        self.run_git(self.root, "init", "--bare", "--initial-branch=main", str(self.remote))
        self.run_git(self.root, "clone", "-c", "core.autocrlf=false", str(self.remote), str(self.local))
        self.configure(self.local)
        (self.local / "scripts").mkdir()
        for name in ("sync_project.py", "sync-project.ps1", "sync-project.sh"):
            shutil.copy2(SCRIPTS / name, self.local / "scripts" / name)
        (self.local / "sample.txt").write_text("baseline\n", encoding="utf-8")
        self.run_git(self.local, "add", "scripts", "sample.txt")
        self.run_git(self.local, "commit", "-m", "Baseline")
        self.run_git(self.local, "push", "-u", "origin", "main")
        self.run_git(self.local, "switch", "-c", "codex/task")
        self.run_git(self.local, "push", "-u", "origin", "codex/task")
        self.run_git(self.root, "clone", "-c", "core.autocrlf=false", "--branch", "codex/task",
                     str(self.remote), str(self.cloud))
        self.configure(self.cloud)
        self.baseline = self.sha(self.local)

    def run_git(self, repo, *args, check=True):
        result = subprocess.run(["git", "-C", str(repo), *args], capture_output=True,
                                env=dict(os.environ, GIT_TERMINAL_PROMPT="0"), timeout=30)
        if check:
            self.assertEqual(result.returncode, 0, result.stderr.decode("utf-8", "replace"))
        return result

    def configure(self, repo):
        self.run_git(repo, "config", "user.name", "Sync test")
        self.run_git(repo, "config", "user.email", "sync-test@example.invalid")
        self.run_git(repo, "config", "commit.gpgsign", "false")
        self.run_git(repo, "config", "core.autocrlf", "false")

    def sha(self, repo):
        return self.run_git(repo, "rev-parse", "HEAD").stdout.decode().strip()

    def call(self, repo, action="status", *options, success=True):
        result = subprocess.run([sys.executable, str(SCRIPTS / "sync_project.py"),
                                 action, "--repo", str(repo), *options], capture_output=True, timeout=30)
        self.assertEqual(result.returncode, 0 if success else 1,
                         (result.stdout + result.stderr).decode("utf-8", "replace"))
        return json.loads(result.stdout if success else result.stderr)

    def handoff(self, repo, *options, success=True):
        return self.call(repo, "handoff", "--branch", "codex/task", "--to", "cloud",
                         "--context", "Checks: test passed. Next: receive and review.",
                         *options, success=success)

    def receive(self, repo, *options, success=True):
        return self.call(repo, "receive", "--branch", "codex/task", *options, success=success)

    def change(self, repo, name="sample.txt", body="updated\n"):
        (repo / name).write_text(body, encoding="utf-8")

    def commit(self, repo, name="sample.txt"):
        self.run_git(repo, "add", "--", name)
        self.run_git(repo, "commit", "-m", "Test change")

    def test_status_does_not_change_worktree_or_head(self):
        self.change(self.local)
        before = self.run_git(self.local, "status", "--porcelain").stdout
        result = self.call(self.local)
        self.assertEqual(result["relation"], "equal")
        self.assertEqual(result["changes"][0]["path"], "sample.txt")
        self.assertEqual(self.sha(self.local), self.baseline)
        self.assertEqual(before, self.run_git(self.local, "status", "--porcelain").stdout)

    def test_roundtrip_and_repeated_receive(self):
        self.change(self.local)
        sent = self.handoff(self.local, "--path", "sample.txt", "--message", "Local change")
        received = self.receive(self.cloud, "--expected-sha", sent["sha"])
        self.assertEqual(received["sha"], sent["sha"])
        self.assertIn("Next: receive", received["last_commit_message"])
        self.assertEqual(self.receive(self.cloud)["sha"], sent["sha"])
        self.change(self.cloud, body="cloud return\n")
        returned = self.handoff(self.cloud, "--path", "sample.txt", "--message", "Cloud change")
        self.assertEqual(self.receive(self.local)["sha"], returned["sha"])
        self.assertEqual((self.local / "sample.txt").read_text(), "cloud return\n")

    def test_clean_handoff_does_not_create_commit(self):
        self.assertEqual(self.handoff(self.local)["sha"], self.baseline)
        self.assertEqual(self.handoff(self.local)["sha"], self.baseline)

    def test_receive_blocks_uncommitted_changes(self):
        self.change(self.local)
        self.receive(self.local, success=False)
        self.assertEqual((self.local / "sample.txt").read_text(), "updated\n")
        self.assertEqual(self.sha(self.local), self.baseline)

    def test_receive_blocks_untracked_file(self):
        self.change(self.local, "untracked.txt")
        self.receive(self.local, success=False)
        self.assertTrue((self.local / "untracked.txt").exists())

    def test_receive_blocks_ahead_history(self):
        self.change(self.local)
        self.commit(self.local)
        head = self.sha(self.local)
        self.receive(self.local, success=False)
        self.assertEqual(self.sha(self.local), head)

    def test_receive_blocks_diverged_history(self):
        for repo, text in ((self.local, "local\n"), (self.cloud, "cloud\n")):
            self.change(repo, body=text)
            self.commit(repo)
        self.run_git(self.cloud, "push")
        head = self.sha(self.local)
        self.receive(self.local, success=False)
        self.assertEqual(self.sha(self.local), head)

    def test_receive_blocks_wrong_expected_sha(self):
        self.receive(self.local, "--expected-sha", "1" * 40, success=False)
        self.assertEqual(self.sha(self.local), self.baseline)

    def test_receive_creates_missing_local_task_branch(self):
        self.run_git(self.local, "switch", "-c", "codex/new")
        self.run_git(self.local, "push", "-u", "origin", "codex/new")
        received = self.call(self.cloud, "receive", "--branch", "codex/new")
        self.assertEqual(received["sha"], self.baseline)
        self.assertEqual(self.run_git(self.cloud, "branch", "--show-current").stdout.strip(), b"codex/new")

    def test_missing_remote_branch_stops_receive(self):
        self.call(self.local, "receive", "--branch", "codex/missing", success=False)
        self.assertEqual(self.sha(self.local), self.baseline)

    def single_branch_receiver(self):
        receiver = self.root / "single-branch"
        self.run_git(self.root, "clone", "-c", "core.autocrlf=false", "--single-branch", "--branch", "main",
                     str(self.remote), str(receiver))
        self.configure(receiver)
        self.assertFalse(self.run_git(receiver, "status", "--porcelain=v1", "--untracked-files=all").stdout)
        self.assertEqual(self.run_git(receiver, "config", "--get-all", "remote.origin.fetch").stdout.strip(),
                         b"+refs/heads/main:refs/remotes/origin/main")
        self.change(self.local, body="task content\n")
        self.commit(self.local)
        self.run_git(self.local, "push")
        return receiver, self.sha(self.local)

    def receiver_snapshot(self, repo):
        return (self.run_git(repo, "branch", "--show-current").stdout, self.sha(repo),
                self.run_git(repo, "status", "--porcelain=v1", "-z", "--untracked-files=all").stdout,
                self.run_git(repo, "diff", "--binary").stdout,
                self.run_git(repo, "diff", "--cached", "--binary").stdout,
                (repo / "sample.txt").read_bytes())

    def assert_task_upstream(self, repo, sha):
        self.assertEqual(self.run_git(repo, "rev-parse", "--symbolic-full-name", "@{upstream}").stdout.strip(),
                         b"refs/remotes/origin/codex/task")
        self.assertEqual(self.run_git(repo, "rev-parse", "@{upstream}").stdout.decode().strip(), sha)
        self.assertEqual(self.run_git(repo, "config", "branch.codex/task.remote").stdout.strip(), b"origin")
        self.assertEqual(self.run_git(repo, "config", "branch.codex/task.merge").stdout.strip(), b"refs/heads/codex/task")

    def test_single_branch_first_and_repeated_receive_sets_upstream(self):
        receiver, sha = self.single_branch_receiver()
        received = self.receive(receiver, "--expected-sha", sha)
        self.assertEqual(received["sha"], sha)
        self.assertEqual(received["result"], "received")
        self.assertEqual((receiver / "sample.txt").read_text(), "task content\n")
        self.assert_task_upstream(receiver, sha)
        mappings = self.run_git(receiver, "config", "--get-all", "remote.origin.fetch").stdout
        self.assertIn(b"+refs/heads/main:refs/remotes/origin/main", mappings)
        self.assertEqual(self.receive(receiver, "--expected-sha", sha)["sha"], sha)
        self.assertEqual(self.run_git(receiver, "config", "--get-all", "remote.origin.fetch").stdout, mappings)
        # A later ordinary fetch must continue updating the new tracking branch.
        self.change(self.local, body="second update\n")
        self.commit(self.local)
        self.run_git(self.local, "push")
        self.run_git(receiver, "fetch", "origin")
        self.assert_task_upstream(receiver, self.sha(self.local))
        self.assertEqual(self.receive(receiver)["sha"], self.sha(self.local))

    def test_main_only_fetch_repairs_existing_task_upstream(self):
        receiver, sha = self.single_branch_receiver()
        self.run_git(receiver, "switch", "-c", "codex/task")
        self.run_git(receiver, "config", "branch.codex/task.remote", "origin")
        self.run_git(receiver, "config", "branch.codex/task.merge", "refs/heads/main")
        self.assertEqual(self.receive(receiver, "--expected-sha", sha)["sha"], sha)
        self.assert_task_upstream(receiver, sha)

    def test_single_branch_receive_with_global_autocrlf_enabled(self):
        config = self.root / "global.gitconfig"
        self.run_git(self.root, "config", "--file", str(config), "core.autocrlf", "true")
        with patch.dict(os.environ, {"GIT_CONFIG_GLOBAL": str(config)}):
            receiver, sha = self.single_branch_receiver()
            self.assertEqual(self.receive(receiver, "--expected-sha", sha)["sha"], sha)
            self.assert_task_upstream(receiver, sha)
        self.assertEqual(self.run_git(self.root, "config", "--file", str(config),
                                      "--get", "core.autocrlf").stdout.strip(), b"true")

    def test_single_branch_receive_with_global_autocrlf_disabled(self):
        config = self.root / "global.gitconfig"
        self.run_git(self.root, "config", "--file", str(config), "core.autocrlf", "false")
        with patch.dict(os.environ, {"GIT_CONFIG_GLOBAL": str(config)}):
            receiver, sha = self.single_branch_receiver()
            self.assertEqual(self.receive(receiver, "--expected-sha", sha)["sha"], sha)
            self.assert_task_upstream(receiver, sha)
        self.assertEqual(self.run_git(self.root, "config", "--file", str(config),
                                      "--get", "core.autocrlf").stdout.strip(), b"false")

    def test_single_branch_bad_sha_preserves_receiver(self):
        receiver, _ = self.single_branch_receiver()
        before = self.receiver_snapshot(receiver)
        self.receive(receiver, "--expected-sha", "1" * 40, success=False)
        self.assertEqual(self.receiver_snapshot(receiver), before)
        self.assertIsNone(SYNC.local_head(receiver, "codex/task"))

    def test_single_branch_dirty_receiver_preserves_index_and_files(self):
        receiver, sha = self.single_branch_receiver()
        self.change(receiver, body="local staged work\n")
        self.run_git(receiver, "add", "sample.txt")
        self.change(receiver, body="local unstaged work\n")
        self.change(receiver, "untracked.txt", "keep me\n")
        before = self.receiver_snapshot(receiver)
        self.receive(receiver, "--expected-sha", sha, success=False)
        self.assertEqual(self.receiver_snapshot(receiver), before)
        self.assertEqual((receiver / "untracked.txt").read_text(), "keep me\n")
        self.assertIsNone(SYNC.local_head(receiver, "codex/task"))

    def test_single_branch_config_lock_stops_before_checkout(self):
        receiver, sha = self.single_branch_receiver()
        before = self.receiver_snapshot(receiver)
        (receiver / ".git" / "config.lock").write_text("another Git process\n")
        self.receive(receiver, "--expected-sha", sha, success=False)
        self.assertEqual(self.receiver_snapshot(receiver), before)
        self.assertIsNone(SYNC.local_head(receiver, "codex/task"))

    def test_single_branch_preparation_failures_preserve_receiver(self):
        receiver, sha = self.single_branch_receiver()
        original = SYNC.git
        for failure in ("fetch", "upstream-config", "upstream-check", "switch"):
            with self.subTest(failure=failure):
                before = self.receiver_snapshot(receiver)

                def fail(repo, *args, **kwargs):
                    matches = (args[0] == failure or
                               failure == "upstream-config" and args[:3] ==
                               ("config", "--local", "branch.codex/task.merge") or
                               failure == "upstream-check" and args ==
                               ("rev-parse", "--symbolic-full-name", "codex/task@{upstream}"))
                    if matches:
                        raise SYNC.SyncError("Injected " + failure + " failure")
                    return original(repo, *args, **kwargs)

                with patch.object(SYNC, "git", side_effect=fail), self.assertRaises(SYNC.SyncError):
                    SYNC.receive(receiver, "codex/task", sha)
                self.assertEqual(self.receiver_snapshot(receiver), before)
                self.assertIsNone(SYNC.local_head(receiver, "codex/task"))

    def test_failed_fast_forward_restores_original_branch(self):
        receiver, sha = self.single_branch_receiver()
        self.run_git(receiver, "branch", "--no-track", "codex/task", self.baseline)
        before = self.receiver_snapshot(receiver)
        original = SYNC.git

        def fail_merge(repo, *args, **kwargs):
            if args[0] == "merge":
                raise SYNC.SyncError("Injected fast-forward failure")
            return original(repo, *args, **kwargs)

        with patch.object(SYNC, "git", side_effect=fail_merge), self.assertRaises(SYNC.SyncError):
            SYNC.receive(receiver, "codex/task", sha)
        self.assertEqual(self.receiver_snapshot(receiver), before)
        self.assertEqual(SYNC.local_head(receiver, "codex/task"), self.baseline)

    def test_completed_fast_forward_still_returns_verified_receipt(self):
        receiver, sha = self.single_branch_receiver()
        self.run_git(receiver, "switch", "--create", "codex/task", "--no-track", self.baseline)
        original = SYNC.git

        def completed_then_timeout(repo, *args, **kwargs):
            result = original(repo, *args, **kwargs)
            if args[0] == "merge":
                raise subprocess.TimeoutExpired("git merge", 60)
            return result

        with patch.object(SYNC, "git", side_effect=completed_then_timeout):
            result = SYNC.receive(receiver, "codex/task", sha)
        self.assertEqual(result["result"], "received")
        self.assertEqual(result["sha"], sha)
        self.assertEqual(self.sha(receiver), sha)
        self.assertFalse(self.run_git(receiver, "status", "--porcelain").stdout)
        self.assert_task_upstream(receiver, sha)

    def test_handoff_requires_exact_approved_files(self):
        self.change(self.local)
        self.change(self.local, "other.txt")
        self.handoff(self.local, "--path", "sample.txt", "--message", "Change", success=False)
        self.assertEqual(self.sha(self.local), self.baseline)
        self.assertEqual(self.run_git(self.local, "diff", "--cached", "--name-only").stdout, b"")

    def test_handoff_blocks_existing_index(self):
        self.change(self.local)
        self.run_git(self.local, "add", "sample.txt")
        before = self.run_git(self.local, "diff", "--cached").stdout
        self.handoff(self.local, "--path", "sample.txt", "--message", "Change", success=False)
        self.assertEqual(self.run_git(self.local, "diff", "--cached").stdout, before)

    def test_handoff_blocks_credential_filename_and_contents(self):
        for name, body in ((".env", "token=value\n"), ("sample.txt", "sk-" + "a" * 32)):
            with self.subTest(name=name):
                if (self.local / ".env").exists():
                    (self.local / ".env").unlink()
                self.change(self.local, name, body)
                self.handoff(self.local, "--path", name, "--message", "Change", success=False)
                self.assertEqual(self.sha(self.local), self.baseline)

    def test_generated_and_outside_paths_are_rejected(self):
        for name in ("build/output.jar", "../outside.txt", "scripts", "C:/outside.txt"):
            with self.subTest(path=name):
                self.handoff(self.local, "--path", name, "--message", "Change", success=False)

    def test_handoff_blocks_main_and_wrong_branch(self):
        self.call(self.local, "handoff", "--branch", "main", "--to", "cloud", "--context", "next", success=False)
        self.run_git(self.local, "switch", "main")
        self.call(self.local, "handoff", "--branch", "main", "--to", "cloud", "--context", "next", success=False)

    def test_handoff_blocks_remote_ahead_before_commit(self):
        self.change(self.cloud)
        self.handoff(self.cloud, "--path", "sample.txt", "--message", "Cloud change")
        self.change(self.local, body="local pending\n")
        self.handoff(self.local, "--path", "sample.txt", "--message", "Local", success=False)
        self.assertEqual(self.sha(self.local), self.baseline)
        self.assertEqual((self.local / "sample.txt").read_text(), "local pending\n")

    def test_handoff_pushes_previously_committed_work(self):
        self.change(self.local)
        self.commit(self.local)
        self.assertEqual(self.handoff(self.local)["sha"], self.sha(self.local))

    def test_handoff_rejects_secret_in_unpublished_history_even_if_removed(self):
        self.change(self.local, body="sk-" + "b" * 32)
        self.commit(self.local)
        self.change(self.local, body="credential removed\n")
        self.commit(self.local)
        head = self.sha(self.local)
        self.handoff(self.local, success=False)
        self.assertEqual(self.sha(self.local), head)
        self.assertEqual(SYNC.remote_head(self.local, "codex/task"), self.baseline)

    def test_handoff_rejects_previously_committed_generated_file(self):
        (self.local / "build").mkdir()
        self.change(self.local, "build/output.jar")
        self.commit(self.local, "build/output.jar")
        self.handoff(self.local, success=False)
        self.assertEqual(SYNC.remote_head(self.local, "codex/task"), self.baseline)

    def test_handoff_creates_new_remote_task_branch(self):
        self.run_git(self.local, "switch", "-c", "codex/new")
        result = self.call(self.local, "handoff", "--branch", "codex/new", "--to", "cloud", "--context", "new task")
        self.assertEqual(result["sha"], self.baseline)

    def test_deleted_and_space_unicode_paths(self):
        name = "asset name \u6751.txt"
        self.change(self.local, name)
        self.handoff(self.local, "--path", name, "--message", "New asset")
        (self.local / name).unlink()
        sent = self.handoff(self.local, "--path", name, "--message", "Delete asset")
        self.assertEqual(self.receive(self.cloud)["sha"], sent["sha"])
        self.assertFalse((self.cloud / name).exists())

    def test_rename_preserves_content(self):
        (self.local / "sample.txt").rename(self.local / "renamed.txt")
        sent = self.handoff(self.local, "--path", "sample.txt", "--path", "renamed.txt",
                            "--message", "Rename")
        self.assertEqual(self.receive(self.cloud)["sha"], sent["sha"])
        self.assertFalse((self.cloud / "sample.txt").exists())
        self.assertEqual((self.cloud / "renamed.txt").read_text(), "baseline\n")

    def test_brackets_in_filename_are_literal(self):
        name = "asset[1].txt"
        self.change(self.local, name)
        sent = self.handoff(self.local, "--path", name, "--message", "Literal path")
        self.assertEqual(self.receive(self.cloud)["sha"], sent["sha"])
        self.assertTrue((self.cloud / name).is_file())

    def test_in_progress_git_operation_stops_receive(self):
        merge_head = self.local / ".git" / "MERGE_HEAD"
        merge_head.write_text(self.baseline + "\n", encoding="ascii")
        self.receive(self.local, success=False)
        self.assertTrue(merge_head.exists())

    def test_detached_head_stops(self):
        self.run_git(self.local, "switch", "--detach")
        self.call(self.local, success=False)
        self.assertEqual(self.sha(self.local), self.baseline)

    def test_concurrent_remote_push_is_not_overwritten(self):
        self.change(self.local, body="local commit\n")
        self.commit(self.local)
        self.change(self.cloud, body="remote race\n")
        self.commit(self.cloud)
        cloud_sha = self.sha(self.cloud)
        original = SYNC.git

        def race(repo, *args, **kwargs):
            if args[0] == "push":
                self.run_git(self.cloud, "push")
            return original(repo, *args, **kwargs)

        options = argparse.Namespace(branch="codex/task", to="cloud", context="race test",
                                     path=[], message=None, expected_sha=None)
        with patch.object(SYNC, "git", side_effect=race), self.assertRaises(SYNC.SyncError):
            SYNC.handoff(self.local, options)
        self.assertEqual(SYNC.remote_head(self.local, "codex/task"), cloud_sha)
        self.assertNotEqual(self.sha(self.local), cloud_sha)

    @unittest.skipUnless(shutil.which("pwsh"), "PowerShell is not installed")
    def test_powershell_entry_point(self):
        result = subprocess.run(["pwsh", "-NoProfile", "-File", str(self.local / "scripts/sync-project.ps1"),
                                 "status", "-Branch", "codex/task"], capture_output=True, timeout=30)
        self.assertEqual(result.returncode, 0, result.stderr.decode("utf-8", "replace"))
        self.assertEqual(json.loads(result.stdout)["local_sha"], self.baseline)

    @unittest.skipUnless(shutil.which("pwsh"), "PowerShell is not installed")
    def test_powershell_handoff_multiple_paths_and_receive(self):
        self.change(self.local)
        self.change(self.local, "other space.txt")
        script = str(self.local / "scripts/sync-project.ps1").replace("'", "''")
        command = (f"& '{script}' handoff -Branch codex/task "
                   "-Paths 'sample.txt','other space.txt' -Message 'PS change' "
                   "-To cloud -Context 'Checks passed; next: receive'")
        result = subprocess.run(["pwsh", "-NoProfile", "-Command", command],
                                capture_output=True, timeout=30)
        self.assertEqual(result.returncode, 0, result.stderr.decode("utf-8", "replace"))
        sha = json.loads(result.stdout)["sha"]
        result = subprocess.run(["pwsh", "-NoProfile", "-File", str(self.cloud / "scripts/sync-project.ps1"),
                                 "receive", "-Branch", "codex/task", "-ExpectedSha", sha],
                                capture_output=True, timeout=30)
        self.assertEqual(result.returncode, 0, result.stderr.decode("utf-8", "replace"))
        self.assertEqual(json.loads(result.stdout)["sha"], sha)

    @unittest.skipUnless(BASH and (os.name != "nt" or GIT_BASH.exists()), "Bash is not installed")
    def test_bash_entry_point(self):
        result = subprocess.run([BASH, str(self.local / "scripts/sync-project.sh"), "status"],
                                capture_output=True, timeout=30)
        self.assertEqual(result.returncode, 0, result.stderr.decode("utf-8", "replace"))
        self.assertEqual(json.loads(result.stdout)["local_sha"], self.baseline)

    @unittest.skipUnless(BASH and (os.name != "nt" or GIT_BASH.exists()), "Bash is not installed")
    def test_bash_handoff_and_receive(self):
        self.change(self.local)
        result = subprocess.run([BASH, str(self.local / "scripts/sync-project.sh"), "handoff",
                                 "--branch", "codex/task", "--path", "sample.txt", "--message", "Bash change",
                                 "--to", "cloud", "--context", "Checks passed; next: receive"],
                                capture_output=True, timeout=30)
        self.assertEqual(result.returncode, 0, result.stderr.decode("utf-8", "replace"))
        sha = json.loads(result.stdout)["sha"]
        result = subprocess.run([BASH, str(self.cloud / "scripts/sync-project.sh"), "receive",
                                 "--branch", "codex/task", "--expected-sha", sha],
                                capture_output=True, timeout=30)
        self.assertEqual(result.returncode, 0, result.stderr.decode("utf-8", "replace"))
        self.assertEqual(json.loads(result.stdout)["sha"], sha)


if __name__ == "__main__":
    unittest.main(verbosity=2)
