"""The git helper scripts are exercised against REAL repositories (a bare 'remote' plus clones)."""
import os
import pathlib
import subprocess

import pytest

SCRIPTS = pathlib.Path(__file__).resolve().parents[1] / "ci"
ENV_BASE = {
    "PATH": os.environ["PATH"], "HOME": "/tmp", "GIT_CONFIG_GLOBAL": "/dev/null", "GIT_CONFIG_SYSTEM": "/dev/null",
    "PUSH_RETRY_SLEEP": "0", "GIT_AUTHOR_NAME": "t", "GIT_AUTHOR_EMAIL": "t@t", "GIT_COMMITTER_NAME": "t", "GIT_COMMITTER_EMAIL": "t@t",
}


def sh(cwd, *args, env=None, check=True):
    return subprocess.run(args, cwd=cwd, env={**ENV_BASE, **(env or {})}, capture_output=True, text=True, check=check)


def git(cwd, *args, **kw):
    return sh(cwd, "git", *args, **kw)


@pytest.fixture()
def repos(tmp_path):
    remote = tmp_path / "remote.git"
    git(tmp_path, "init", "-q", "--bare", "-b", "main", str(remote))
    work = tmp_path / "work"
    git(tmp_path, "clone", "-q", str(remote), str(work))
    (work / "README.md").write_text("hello\n")
    (work / "gen.txt").write_text("v1\n")
    git(work, "checkout", "-q", "-b", "main") if git(work, "branch", "--show-current").stdout.strip() != "main" else None
    git(work, "add", "-A")
    git(work, "commit", "-q", "-m", "init")
    git(work, "push", "-q", "origin", "HEAD:main")
    return remote, work


def other_clone(tmp_path, remote, name="other"):
    path = tmp_path / name
    git(tmp_path, "clone", "-q", str(remote), str(path))
    return path


def remote_count(remote, branch):
    return int(git(remote, "rev-list", "--count", branch).stdout.strip())


def remote_file(remote, branch, name):
    return git(remote, "show", f"{branch}:{name}").stdout


def run_script(work, name, *args, env=None, check=True):
    return sh(work, "bash", str(SCRIPTS / name), *args, env=env, check=check)


def test_first_run_creates_an_empty_orphan_branch_and_pushes(repos, tmp_path):
    remote, work = repos
    out = run_script(work, "data_branch.sh", "prepare", "_data")
    assert "does not exist yet" in out.stdout
    data = work / "_data"
    assert sorted(p.name for p in data.iterdir() if p.name != ".git") == []  # none of main's files leaked in
    (data / "live.json").write_text('{"a":1}\n')
    run_script(work, "data_branch.sh", "commit", "_data")
    assert remote_count(remote, "data") == 1 and remote_file(remote, "data", "live.json") == '{"a":1}\n'
    assert "README.md" not in git(remote, "ls-tree", "--name-only", "data").stdout


def test_later_runs_extend_history_and_skip_empty_commits(repos):
    remote, work = repos
    for n in range(3):
        run_script(work, "data_branch.sh", "prepare", "_data")
        (work / "_data" / "live.json").write_text(f'{{"n":{n}}}\n')
        run_script(work, "data_branch.sh", "commit", "_data")
    assert remote_count(remote, "data") == 3 and remote_file(remote, "data", "live.json") == '{"n":2}\n'
    run_script(work, "data_branch.sh", "prepare", "_data")
    out = run_script(work, "data_branch.sh", "commit", "_data")
    assert "nothing to commit" in out.stdout and remote_count(remote, "data") == 3


def test_rejected_push_is_recovered_without_losing_our_data(repos, tmp_path):
    remote, work = repos
    run_script(work, "data_branch.sh", "prepare", "_data")
    (work / "_data" / "live.json").write_text("first\n")
    run_script(work, "data_branch.sh", "commit", "_data")
    run_script(work, "data_branch.sh", "prepare", "_data")
    (work / "_data" / "live.json").write_text("ours\n")
    # someone else pushes to the data branch while our run is in progress
    intruder = other_clone(tmp_path, remote)
    git(intruder, "checkout", "-q", "data")
    (intruder / "extra.txt").write_text("manual edit\n")
    git(intruder, "add", "-A")
    git(intruder, "commit", "-q", "-m", "manual")
    git(intruder, "push", "-q", "origin", "data")
    out = run_script(work, "data_branch.sh", "commit", "_data")
    assert "push rejected" in out.stdout and "pushed" in out.stdout
    assert remote_file(remote, "data", "live.json") == "ours\n"
    assert remote_file(remote, "data", "extra.txt") == "manual edit\n"  # their commit survives
    assert remote_count(remote, "data") >= 3


def test_history_is_squashed_past_the_limit_but_data_survives(repos):
    remote, work = repos
    for n in range(6):
        run_script(work, "data_branch.sh", "prepare", "_data", env={"DATA_MAX_COMMITS": "3"})
        (work / "_data" / "live.json").write_text(f"{n}\n")
        (work / "_data" / "feed.xml").write_text("<feed/>\n")
        out = run_script(work, "data_branch.sh", "commit", "_data", env={"DATA_MAX_COMMITS": "3"})
    assert remote_count(remote, "data") <= 3
    assert remote_file(remote, "data", "live.json") == "5\n" and remote_file(remote, "data", "feed.xml") == "<feed/>\n"
    # and the next normal run still works on top of the squashed history
    run_script(work, "data_branch.sh", "prepare", "_data")
    (work / "_data" / "live.json").write_text("after\n")
    run_script(work, "data_branch.sh", "commit", "_data")
    assert remote_file(remote, "data", "live.json") == "after\n"


def test_unknown_command_is_rejected(repos):
    remote, work = repos
    res = run_script(work, "data_branch.sh", "explode", check=False)
    assert res.returncode == 64


# -------------------------------------------------------------------------------- commit_main.sh
def test_main_commit_pushes_only_the_listed_paths(repos):
    remote, work = repos
    (work / "gen.txt").write_text("v2\n")
    (work / "unrelated.txt").write_text("do not commit me\n")
    out = run_script(work, "commit_main.sh", "chore: snapshot", "gen.txt")
    assert "pushed" in out.stdout
    assert remote_file(remote, "main", "gen.txt") == "v2\n"
    assert "unrelated.txt" not in git(remote, "ls-tree", "--name-only", "main").stdout
    assert git(work, "log", "-1", "--format=%s").stdout.strip() == "chore: snapshot"


def test_main_commit_with_no_change_is_a_clean_noop(repos):
    remote, work = repos
    before = remote_count(remote, "main")
    out = run_script(work, "commit_main.sh", "msg", "gen.txt")
    assert "nothing to commit" in out.stdout and remote_count(remote, "main") == before


def test_main_commit_rebases_over_a_concurrent_human_push(repos, tmp_path):
    remote, work = repos
    human = other_clone(tmp_path, remote)
    (human / "feature.txt").write_text("human work\n")
    git(human, "add", "-A")
    git(human, "commit", "-q", "-m", "human")
    git(human, "push", "-q", "origin", "HEAD:main")
    (work / "gen.txt").write_text("v2\n")
    out = run_script(work, "commit_main.sh", "chore: snapshot", "gen.txt")
    assert "rebasing" in out.stdout and "pushed" in out.stdout
    assert remote_file(remote, "main", "gen.txt") == "v2\n" and remote_file(remote, "main", "feature.txt") == "human work\n"


def test_main_commit_gives_up_cleanly_on_a_real_conflict(repos, tmp_path):
    remote, work = repos
    human = other_clone(tmp_path, remote)
    (human / "gen.txt").write_text("human edit\n")
    git(human, "add", "-A")
    git(human, "commit", "-q", "-m", "human edits the same file")
    git(human, "push", "-q", "origin", "HEAD:main")
    (work / "gen.txt").write_text("bot edit\n")
    res = run_script(work, "commit_main.sh", "chore: snapshot", "gen.txt", check=False)
    assert res.returncode == 1 and "dropped this snapshot" in res.stderr
    assert remote_file(remote, "main", "gen.txt") == "human edit\n"  # the human's work is never overwritten
    assert git(work, "status", "--porcelain").stdout.strip() == ""  # and our tree is clean, not stuck mid-rebase
