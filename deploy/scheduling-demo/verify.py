import re
import subprocess
import sys
import time
from collections import Counter, defaultdict
from datetime import datetime
from pathlib import Path


DEMO = Path(__file__).resolve().parent
ROOT = DEMO.parents[1]
COMPOSE = ["docker", "compose", "-f", "compose.scheduling-demo.yml"]
APPS = {"app-1", "app-2"}
LOCAL_JOBS = {"instance-metrics", "request-document-links", "mailing-queue-monitor"}
LOCKED_JOBS = {"request-verification-reminder", "fundraiser-assignment-reminder", "mailing-delivery"}
ENTRY = re.compile(r"(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d)[,.]\d+ .*?job=([\w-]+) instance=(app-[12])\b")
EXPECTED_MAILING = [
    "COMPLETED|direct@example.test|SENT|0",
    "COMPLETED|retry@example.test|SENT|1",
]
EXPECTED_SMTP = Counter({
    ("accepted", "direct@example.test"): 1,
    ("temporary-rejection", "retry@example.test"): 1,
    ("accepted", "retry@example.test"): 1,
})


def compose(*args, input_text=None):
    result = subprocess.run([*COMPOSE, *args], cwd=ROOT, input=input_text,
                            capture_output=True, text=True, timeout=20)
    result.check_returncode()
    return result.stdout


def query(sql):
    return compose("exec", "-T", "db", "psql", "-X", "-v", "ON_ERROR_STOP=1",
                   "-U", "demo", "-d", "helpbridge_demo", "-At", input_text=sql)


def verified_cycles(log):
    cycles = defaultdict(list)
    for line in log.splitlines():
        match = ENTRY.search(line)
        if match:
            stamp = datetime.fromisoformat(match[1])
            cycles[stamp.replace(second=stamp.second // 15 * 15)].append((match[2], match[3], line))

    verified = {}
    for stamp, entries in cycles.items():
        by_job = defaultdict(list)
        for job, instance, line in entries:
            by_job[job].append((instance, line))
        if not all(Counter(instance for instance, _ in by_job[job]) == Counter(APPS) for job in LOCAL_JOBS):
            continue
        if not all(len(by_job[job]) == 1 for job in LOCKED_JOBS):
            continue
        if not all("checkedCount=2 invalidCount=1" in line for _, line in by_job["request-document-links"]):
            continue
        if not all("overdueCount=1 " in by_job[job][0][1] for job in LOCKED_JOBS - {"mailing-delivery"}):
            continue
        verified[stamp] = entries
    return verified


def main():
    query((DEMO / "seed.sql").read_text(encoding="utf-8"))
    deadline = time.monotonic() + 90
    while time.monotonic() < deadline:
        smtp = compose("logs", "--no-color", "smtp")
        smtp_events = Counter(re.findall(r"smtp=([\w-]+) recipient=([\w.@-]+)", smtp))
        mailing = query("""
            SELECT t.status, r.email, r.status, r.retry_count
            FROM mailing_task t JOIN mailing_recipient r ON r.task_id = t.id
            WHERE t.subject = 'Scheduling demo' ORDER BY r.email;
            """).splitlines()
        cycles = verified_cycles(compose("logs", "--no-color", "app-1", "app-2"))
        if len(cycles) >= 2 and mailing == EXPECTED_MAILING and smtp_events == EXPECTED_SMTP:
            for stamp in sorted(cycles)[-2:]:
                print(f"Cycle {stamp.isoformat()} UTC")
                for _, _, line in sorted(cycles[stamp]):
                    print(line)
            print(smtp.strip())
            print("\n".join(mailing))
            print("PASS: all six jobs and the SMTP retry were verified.")
            return
        time.sleep(2)

    raise SystemExit(f"Verification timed out. Matched cycles={len(cycles)}, mailing={mailing}, SMTP={dict(smtp_events)}")


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError as error:
        print(error.stderr or error.stdout or str(error), file=sys.stderr)
        raise SystemExit(error.returncode)
    except (OSError, subprocess.TimeoutExpired) as error:
        raise SystemExit(str(error))
