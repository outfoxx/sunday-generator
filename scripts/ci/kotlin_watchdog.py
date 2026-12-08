"""Collect live diagnostics from a GitHub-hosted Linux Gradle test partition."""
import shutil
import subprocess
import sys
import time
from pathlib import Path
from threading import Event, Lock, Thread

OUTPUT = Path("build/diagnostics")


class Progress:
    """Track concurrent Gradle tests independently of unrelated console output."""

    def __init__(self):
        self.last = time.monotonic()
        self.active = set()
        self.last_result = None
        self.lock = Lock()

    def observe(self, line):
        name, _, event = line.rstrip().rpartition(" ")
        if " > " in name and event in {"STARTED", "PASSED", "FAILED", "SKIPPED"}:
            with self.lock:
                self.last = time.monotonic()
                if event == "STARTED":
                    self.active.add(name)
                else:
                    self.active.discard(name)
                    self.last_result = line.rstrip()

    def status(self):
        with self.lock:
            return self.last, self.last_result, sorted(self.active)


def gradle_jvms():
    """Identify Gradle JVMs without logging their command lines."""
    roles = {"org.gradle.launcher.daemon.bootstrap.GradleDaemon": "daemon",
             "worker.org.gradle.process.internal.worker.GradleWorkerMain": "worker",
             "org.gradle.wrapper.GradleWrapperMain": "wrapper"}
    for cmdline in Path("/proc").glob("[0-9]*/cmdline"):
        try:
            args = cmdline.read_bytes().split(b"\0")
            role = next((role for main, role in roles.items() if main.encode() in args), None)
            if role:
                yield int(cmdline.parent.name), role
        except (FileNotFoundError, ProcessLookupError, PermissionError):
            continue


def memory(jvms):
    """Read resident and swapped memory before trying to attach to a busy JVM."""
    lines = [line for line in Path("/proc/meminfo").read_text().splitlines()
             if line.split(":")[0] in {"MemAvailable", "MemTotal", "SwapFree", "SwapTotal"}]
    for pid, role in jvms:
        try:
            fields = Path(f"/proc/{pid}/status").read_text().splitlines()
            lines.append(f"{role} {pid} " + " ".join(line.strip() for line in fields
                                                    if line.startswith(("VmRSS:", "VmSwap:", "Threads:"))))
        except (FileNotFoundError, ProcessLookupError):
            continue
    lines.append(f"disk free: {shutil.disk_usage(OUTPUT).free // (1024 * 1024)} MiB")
    pressure = Path("/proc/pressure/memory")
    if pressure.exists():
        lines.extend(pressure.read_text().splitlines())
    return " | ".join(lines)


def dump(jvms, report):
    """Bound each attach so one unresponsive JVM cannot hide the other workers."""
    for pid, role in sorted(jvms, key=lambda jvm: jvm[1] != "worker"):
        for command in (["Thread.print", "-l"], ["GC.heap_info"]):
            print(f"\n{role} {pid}: {' '.join(command)}", file=report, flush=True)
            try:
                subprocess.run(["jcmd", str(pid), *command], stdout=report, stderr=subprocess.STDOUT,
                               timeout=10, check=False)
            except (OSError, subprocess.TimeoutExpired) as error:
                print(str(error), file=report, flush=True)


def monitor(progress, done):
    """Sample memory throughout the run and capture repeated stacks during a quiet interval."""
    start = time.monotonic()
    last_dump = float("-inf")
    next_summary = 60
    with (OUTPUT / "kotlin-memory.log").open("w", buffering=1) as samples:
        while not done.wait(15):
            now = time.monotonic()
            last, result, active = progress.status()
            quiet = int(now - last)
            elapsed = int(now - start)
            jvms = list(gradle_jvms())
            sample = f"{elapsed}s, {quiet}s since test progress | {memory(jvms)}"
            print(sample, file=samples)
            if elapsed >= next_summary:
                next_summary = elapsed + 60
                print(sample, flush=True)
            if quiet >= 90 and now - last_dump >= 60:
                last_dump = now
                path = OUTPUT / f"kotlin-stall-{elapsed}.txt"
                message = f"{sample}\nLast result: {result}\nActive tests: {active}"
                print(f"{message}\nCollecting JVM stacks in {path}", flush=True)
                with path.open("w", buffering=1) as report:
                    print(message, file=report)
                    dump(jvms, report)
                # Include worker stacks in the live log if the runner is lost before artifact upload.
                print(f"::group::{path.name}", flush=True)
                print(path.read_text(errors="replace"), flush=True)
                print("::endgroup::", flush=True)


def main(command):
    OUTPUT.mkdir(parents=True, exist_ok=True)
    progress = Progress()
    done = Event()
    with subprocess.Popen(command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                          text=True, errors="replace") as process:
        watcher = Thread(target=monitor, args=(progress, done), daemon=True)
        watcher.start()
        try:
            for line in process.stdout:
                progress.observe(line)
                print(line, end="", flush=True)
            return process.wait()
        finally:
            done.set()
            watcher.join()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
