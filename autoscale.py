#!/usr/bin/env python3
"""Minimal horizontal autoscaler for the monolith app (Docker Compose), for the thesis demo.
Same logic as autoscale.py in duty-desk-microservices (which scales execution-service there).

Every 5 s it reads the CPU each healthy app container uses (docker stats, i.e. the cgroup, not
the JVM's own estimate), relative to its limit (0.5 core, docker-compose.autoscale.yml), and:
  - scales out by one instance when the average is above SCALE_OUT (0.70) for 2 checks in a row,
  - scales in by one instance when the average is below SCALE_IN (0.20) for 12 checks in a row (1 min),
  - waits COOLDOWN (45 s) after every change, so a new instance can start and take load first,
  - keeps between MIN (1) and MAX (4) instances.
Instances that are still starting (health "starting") are left out of the average: their start-up burst
is not load. Every decision is printed and appended to autoscale.log.

Run on the machine with the stack (needs python3 and docker compose), from this directory, in bash:
  C="docker compose -f docker-compose.yml -f docker-compose.autoscale.yml"
  $C up -d --wait                                # app without host port + gateway on 8080 + CPU limit
  docker compose kill -s SIGHUP prometheus       # reload prometheus.yml (scrape every instance), keeps data
  python3 autoscale.py                           # Ctrl+C to stop
Back to one instance afterwards:  $C up -d --no-deps --scale app=1 app
Back to the normal setup (app on port 8080, no gateway):  docker compose up -d --remove-orphans
"""
import datetime
import json
import subprocess
import time

COMPOSE = ["docker", "compose", "-f", "docker-compose.yml", "-f", "docker-compose.autoscale.yml"]
SERVICE = "app"
CPU_LIMIT = 0.5
MIN, MAX = 1, 4
SCALE_OUT, SCALE_IN = 0.70, 0.20
OUT_CHECKS, IN_CHECKS = 2, 12
COOLDOWN = 45
INTERVAL = 5


def log(message):
    line = f"{datetime.datetime.now():%Y-%m-%d %H:%M:%S} {message}"
    print(line, flush=True)
    with open("autoscale.log", "a") as f:
        f.write(line + "\n")


def docker(*args):
    return subprocess.run(list(args), capture_output=True, text=True, check=True).stdout


def instances():
    """(number of running containers, CPU/limit of each healthy one)."""
    ids = docker(*COMPOSE, "ps", "-q", SERVICE).split()
    if not ids:
        return 0, []
    health = [json.loads(line) for line in
              docker("docker", "inspect", "--format", "{{json .State.Health.Status}}", *ids).split()]
    healthy = [i for i, h in zip(ids, health) if h == "healthy"]
    if not healthy:
        return len(ids), []
    stats = docker("docker", "stats", "--no-stream", "--format", "{{.CPUPerc}}", *healthy).split()
    return len(ids), [float(p.rstrip("%")) / 100 / CPU_LIMIT for p in stats]


def scale(n):
    subprocess.run(COMPOSE + ["up", "-d", "--no-deps", "--no-recreate", "--scale", f"{SERVICE}={n}", SERVICE],
                   check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


def main():
    above = below = 0
    last_change = 0.0
    log(f"autoscaler started: {SERVICE}, {MIN}-{MAX} instances, out > {SCALE_OUT}, in < {SCALE_IN}")
    while True:
        try:
            n, loads = instances()
        except Exception as e:  # Docker briefly unavailable: try again next tick
            log(f"skip: {e}")
            time.sleep(INTERVAL)
            continue
        avg = sum(loads) / len(loads) if loads else 0.0
        above = above + 1 if avg > SCALE_OUT else 0
        below = below + 1 if avg < SCALE_IN else 0
        print(f"{datetime.datetime.now():%H:%M:%S} instances={n} healthy={len(loads)} "
              f"cpu/limit avg={avg:.2f} per instance={[round(x, 2) for x in loads]}", flush=True)
        if time.time() - last_change >= COOLDOWN:
            if above >= OUT_CHECKS and n < MAX:
                log(f"scale out {n} -> {n + 1} (average CPU {avg:.2f} of the limit)")
                scale(n + 1)
                last_change, above = time.time(), 0
            elif below >= IN_CHECKS and n > MIN:
                log(f"scale in {n} -> {n - 1} (average CPU {avg:.2f} of the limit)")
                scale(n - 1)
                last_change, below = time.time(), 0
        time.sleep(INTERVAL)


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        log("autoscaler stopped")
