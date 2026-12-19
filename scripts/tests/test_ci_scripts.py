import json
import os
import pathlib
import stat
import subprocess

import pytest

CI = pathlib.Path(__file__).resolve().parents[1] / "ci"
BASE_ENV = {"PATH": os.environ["PATH"], "HOME": "/tmp", "GIT_CONFIG_GLOBAL": "/dev/null", "GIT_CONFIG_SYSTEM": "/dev/null"}


def run(cmd, cwd, env=None, stdin=None):
    return subprocess.run(cmd, cwd=cwd, env={**BASE_ENV, **(env or {})}, capture_output=True, text=True, input=stdin)


def make_repo(tmp_path, files):
    repo = tmp_path / "r"
    repo.mkdir()
    run(["git", "init", "-q", "-b", "main"], repo)
    for name, content in files.items():
        path = repo / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content)
    run(["git", "add", "-A"], repo)
    return repo


# ---------------------------------------------------------------------------------- secret scan
FAKE_SECRETS = {
    "github pat": "token = ghp_" + "a1B2c3D4e5F6g7H8i9J0k1L2m3N4o5P6q7R8",
    "google key": "key: AIza" + "SyA1B2c3D4e5F6g7H8i9J0k1L2m3N4o5P6q",
    "private key": "-----BEGIN RSA PRIVATE KEY-----\nMIIE\n-----END RSA PRIVATE KEY-----",
    "aws": "AKIA" + "ABCDEFGHIJKLMNOP",
    "telegram": "bot = 123456789:AA" + "H1b2C3d4E5f6G7h8I9j0K1l2M3n4O5p6Q7r",
    "assigned literal": 'api_key = "abcdefghijklmnopqrstuvwxyz123456"',
    "service account": '"private_key_id": "' + "0123456789abcdef" * 2 + "01234567" + '"',
}


@pytest.mark.parametrize("label", sorted(FAKE_SECRETS))
def test_secret_scan_catches_each_pattern_without_printing_the_value(tmp_path, label):
    repo = make_repo(tmp_path, {"src/config.txt": FAKE_SECRETS[label] + "\n", "ok.txt": "nothing here\n"})
    res = run(["bash", str(CI / "secret_scan.sh"), "."], repo)
    assert res.returncode == 1, res.stdout
    assert "src/config.txt" in res.stdout
    secret_value = FAKE_SECRETS[label].split("=")[-1].strip(' "')
    assert secret_value not in res.stdout + res.stderr  # never echo the secret itself


def test_secret_scan_passes_clean_repo_and_honours_the_allowlist(tmp_path):
    clean = make_repo(tmp_path, {"a.py": "print('hi')\n", "docs.md": "token is passed in via env\n"})
    assert run(["bash", str(CI / "secret_scan.sh"), "."], clean).returncode == 0
    allowed = tmp_path / "r2"
    allowed.mkdir()
    run(["git", "init", "-q", "-b", "main"], allowed)
    (allowed / "public.xml").write_text("key: AIza" + "SyA1B2c3D4e5F6g7H8i9J0k1L2m3N4o5P6q\n")
    (allowed / ".secretscan-allow").write_text("# public by design\n^public\\.xml$\n")
    run(["git", "add", "-A"], allowed)
    assert run(["bash", str(CI / "secret_scan.sh"), "."], allowed).returncode == 0


def test_secret_scan_ignores_binary_assets_and_untracked_files(tmp_path):
    repo = make_repo(tmp_path, {"readme.md": "x\n"})
    (repo / "untracked.txt").write_text(FAKE_SECRETS["github pat"])  # never committed => not scanned
    assert run(["bash", str(CI / "secret_scan.sh"), "."], repo).returncode == 0


# -------------------------------------------------------------------------------------- json_paths
def test_json_paths_filters_unsafe_values():
    payload = json.dumps({"android": ["a/b.json", "/etc/passwd", "../x", "ok.json", "bad\nname"], "web": []})
    res = run(["python3", str(CI / "json_paths.py"), "android"], ".", stdin=payload)
    assert res.stdout.split() == ["a/b.json", "ok.json"]
    assert run(["python3", str(CI / "json_paths.py"), "web"], ".", stdin=payload).stdout == ""
    assert run(["python3", str(CI / "json_paths.py"), "android"], ".", stdin='{"error":"boom"}').returncode != 0
    assert run(["python3", str(CI / "json_paths.py"), "android"], ".", stdin="not json").returncode != 0


# ---------------------------------------------------------------------------------- notify_issue
@pytest.fixture()
def gh(tmp_path):
    """A fake `gh` that logs every call and pretends an issue is (or is not) already open."""
    bindir = tmp_path / "bin"
    bindir.mkdir()
    log = tmp_path / "gh.log"
    shim = bindir / "gh"
    shim.write_text(
        "#!/usr/bin/env bash\n"
        'echo "$*" >> "$GH_LOG"\n'
        'if [ "$1 $2" = "issue list" ]; then echo "${GH_EXISTING:-}"; fi\n'
    )
    shim.chmod(shim.stat().st_mode | stat.S_IEXEC)
    return bindir, log


def notify(tmp_path, gh, code, existing="", hour="03", report=True):
    bindir, log = gh
    rep = tmp_path / "report.md"
    if report:
        rep.write_text("## report body\n")
    env = {"PATH": f"{bindir}:{os.environ['PATH']}", "GH_LOG": str(log), "GH_EXISTING": existing, "CODE": code,
           "NOW_HOUR": hour, "REPORT_FILE": str(rep), "GITHUB_REPOSITORY": "o/r", "GITHUB_RUN_ID": "42"}
    res = run(["bash", str(CI / "notify_issue.sh")], tmp_path, env)
    calls = log.read_text().splitlines() if log.exists() else []
    return res, [c for c in calls if not c.startswith("issue list")]


@pytest.mark.parametrize("code", ["1", "2", "3", "", "unknown"])
def test_problem_with_no_open_issue_opens_one(tmp_path, gh, code):
    res, calls = notify(tmp_path, gh, code)
    assert res.returncode == 0
    assert any(c.startswith("issue create") and "--label data-refresh" in c for c in calls)


def test_healthy_run_with_no_issue_does_nothing(tmp_path, gh):
    res, calls = notify(tmp_path, gh, "0")
    assert res.returncode == 0 and calls == []


def test_recovery_comments_and_closes_the_open_issue(tmp_path, gh):
    res, calls = notify(tmp_path, gh, "0", existing="17")
    assert [c.split()[1] for c in calls] == ["comment", "close"] and all("17" in c for c in calls)


def test_ongoing_problem_comments_only_every_sixth_hour(tmp_path, gh):
    _, quiet = notify(tmp_path, gh, "2", existing="17", hour="04")
    assert quiet == []
    (tmp_path / "gh.log").unlink()
    _, loud = notify(tmp_path, gh, "2", existing="17", hour="06")
    assert len(loud) == 1 and loud[0].startswith("issue comment 17")


def test_missing_report_file_does_not_break_the_notifier(tmp_path, gh):
    res, calls = notify(tmp_path, gh, "1", report=False)
    assert res.returncode == 0 and any(c.startswith("issue create") for c in calls)


def test_hour_arithmetic_handles_leading_zero_08_and_09(tmp_path, gh):
    for hour in ("08", "09"):
        res, _ = notify(tmp_path, gh, "2", existing="9", hour=hour)
        assert res.returncode == 0  # bash would treat 08/09 as invalid octal without the 10# prefix


def test_notify_issue_supports_custom_label_title_and_watchdog_code_4(tmp_path, gh):
    bindir, log = gh
    rep = tmp_path / "watchdog.md"
    rep.write_text("## watchdog report\n")
    env = {
        "PATH": f"{bindir}:{os.environ['PATH']}",
        "GH_LOG": str(log),
        "GH_EXISTING": "",
        "CODE": "4",
        "NOW_HOUR": "03",
        "REPORT_FILE": str(rep),
        "ISSUE_LABEL": "delivery-watchdog",
        "ISSUE_TITLE": "Delivery snapshots need attention",
        "ISSUE_MESSAGE": "Watchdog flagged stale snapshot.",
        "GITHUB_REPOSITORY": "o/r",
        "GITHUB_RUN_ID": "99",
    }
    res = run(["bash", str(CI / "notify_issue.sh")], tmp_path, env)
    assert res.returncode == 0
    calls = log.read_text().splitlines()
    assert any("--label delivery-watchdog" in c and "Delivery snapshots need attention" in c for c in calls)
