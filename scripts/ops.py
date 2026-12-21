"""Local and training stand operations. Requires Python 3.10+ and Docker Compose v2."""
import argparse
import datetime as dt
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
COMPOSE = ["docker", "compose"]
WAIT = ["up", "-d", "--no-build", "--wait", "--wait-timeout", "150"]
STATE = Path(os.environ.get("DEPLOY_STATE_DIR", ROOT / ".deployment")) / "previous.json"


def run(*command, **kwargs):
    subprocess.run(command, cwd=ROOT, check=True, **kwargs)


def output(*command):
    return subprocess.check_output(command, cwd=ROOT, encoding="utf-8").strip()


def db(*command, **kwargs):
    run(*COMPOSE, "exec", "-T", "db", *command, **kwargs)


def request(path, data=None, method="GET"):
    port = output(*COMPOSE, "port", "app", "8080").rsplit(":", 1)[1]
    url = f"http://127.0.0.1:{int(port)}{path}"
    body = json.dumps(data).encode() if data is not None else None
    req = urllib.request.Request(url, body, {"Content-Type": "application/json"}, method=method)
    with urllib.request.urlopen(req, timeout=15) as result:
        return json.load(result)


def smoke():
    health = request("/actuator/health/readiness")
    categories = request("/api/categories")
    summary = request("/api/reports/summary?from=2020-01-01T00:00:00Z&to=2100-01-01T00:00:00Z")
    if health.get("status") != "UP" or not categories or "averageResolutionSeconds" not in summary:
        raise RuntimeError("Readiness, categories or Kotlin summary check failed")
    if sum(summary["byStatus"].values()) != summary["total"]:
        raise RuntimeError("Status counts do not match the total")
    print(f"OK readiness=UP categories={len(categories)} summary.total={summary['total']}", flush=True)


def demo():
    with (ROOT / "requests/demo.sql").open("rb") as sql:
        db("sh", "-ec", 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"', stdin=sql)


def backup():
    directory = ROOT / "backups"
    directory.mkdir(exist_ok=True)
    file = directory / (dt.datetime.now(dt.timezone.utc).strftime("support_%Y%m%d_%H%M%S_%f") + ".dump")
    partial = file.with_suffix(".partial")
    with partial.open("xb") as target:
        db("sh", "-ec", 'pg_dump -Fc -U "$POSTGRES_USER" -d "$POSTGRES_DB"', stdout=target)
    partial.rename(file)
    print(f"Backup: {file.relative_to(ROOT)} ({file.stat().st_size} bytes)", flush=True)
    return file


def restore(file, name):
    if not re.fullmatch(r"restore_[a-z0-9_]{1,48}", name):
        raise ValueError("Use a new database name matching restore_[a-z0-9_]{1,48}")
    # createdb refuses existing targets. Never use --clean on the live database.
    with Path(file).open("rb") as source:
        db("sh", "-ec", 'createdb -U "$POSTGRES_USER" "$1"', "restore", name)
        db("sh", "-ec", 'pg_restore --exit-on-error --single-transaction --no-owner '
           '-U "$POSTGRES_USER" -d "$1"', "restore", name, stdin=source)
    print(f"Restored: {name}", flush=True)


def snapshot(database=""):
    sql = """SELECT json_build_array(
                 (SELECT json_agg(c ORDER BY id) FROM categories c),
                 (SELECT json_agg(t ORDER BY id) FROM tickets t),
                 (SELECT json_agg(h ORDER BY id) FROM status_history h))"""
    return output(*COMPOSE, "exec", "-T", "db", "sh", "-ec",
                  'psql -At -U "$POSTGRES_USER" -d "${1:-$POSTGRES_DB}" -c "$2"', "snapshot", database, sql)


def verify_data():
    # Run only on an isolated local stack without concurrent writers.
    ticket = request("/api/tickets", {"title": "Проверка сохранности", "categoryId": 1}, "POST")
    path = "/api/tickets/" + str(ticket["id"])
    active = request(path + "/status", {"status": "IN_PROGRESS"}, "PATCH")
    history = request(path + "/history")
    if len(history) != 1:
        raise RuntimeError("Expected one transition")
    before = snapshot()
    current = current_image()
    os.environ["APP_IMAGE"] = current["ref"]
    run(*COMPOSE, *WAIT, "--force-recreate")
    smoke()
    if request(path) != active or request(path + "/history") != history or snapshot() != before:
        raise RuntimeError("Data changed after container recreation")
    print(f"OK recreated containers, preserved {path} and its history", flush=True)
    file = backup()
    name = "restore_" + file.stem
    restore(file, name)
    if snapshot(name) != before:
        raise RuntimeError("Restored categories, tickets or history differ")
    print("OK restored categories, tickets and history match the original", flush=True)


def current_image():
    container = output(*COMPOSE, "ps", "-aq", "app")
    if not container:
        return None
    ref, image_id = output("docker", "inspect", "-f", "{{.Config.Image}} {{.Image}}", container).split()
    return {"ref": ref, "id": image_id}


def activate(reference):
    os.environ["APP_IMAGE"] = reference
    run(*COMPOSE, *WAIT)
    smoke()
    active = current_image()
    expected = output("docker", "image", "inspect", "-f", "{{.Id}}", reference)
    if active["id"] != expected:
        raise RuntimeError("Running container has unexpected image ID")
    print(f"Active: {active['ref']} {active['id']}", flush=True)


def previous_ref(previous):
    # A local tag can be overwritten by a rebuild. Restore by immutable ID if needed.
    tag = subprocess.run(["docker", "image", "inspect", "-f", "{{.Id}}", previous["ref"]],
                         capture_output=True, text=True, cwd=ROOT)
    if tag.returncode == 0 and tag.stdout.strip() == previous["id"]:
        return previous["ref"]
    reference = "support-desk:rollback-" + previous["id"].split(":")[-1][:16]
    run("docker", "image", "tag", previous["id"], reference)
    return reference


def deploy(reference):
    old = current_image()
    try:
        activate(reference)
    except Exception:
        if old:
            print("Deployment failed. Restoring last running image.", file=sys.stderr)
            activate(previous_ref(old))
        raise
    if old and old["id"] != current_image()["id"]:
        STATE.parent.mkdir(parents=True, exist_ok=True)
        temp = STATE.with_suffix(".tmp")
        temp.write_text(json.dumps(old), encoding="utf-8")
        temp.replace(STATE)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="action", required=True)
    for action in ("demo", "smoke", "backup", "verify-data", "rollback"):
        commands.add_parser(action)
    restore_cmd = commands.add_parser("restore")
    restore_cmd.add_argument("file", type=Path)
    restore_cmd.add_argument("database")
    commands.add_parser("deploy").add_argument("image")
    args = parser.parse_args()
    if args.action == "restore":
        restore(args.file, args.database)
    elif args.action == "deploy":
        deploy(args.image)
    elif args.action == "rollback":
        if not STATE.is_file():
            raise SystemExit("Previous image unavailable. Deploy two distinct releases first.")
        deploy(previous_ref(json.loads(STATE.read_text(encoding="utf-8"))))
    else:
        {"smoke": smoke, "demo": demo, "backup": backup, "verify-data": verify_data}[args.action]()


if __name__ == "__main__":
    main()
