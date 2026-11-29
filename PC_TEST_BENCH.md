# Test Bench: Running DutyDesk on the Windows PC

The PC (i5-9400F, 6 cores, 32 GB, NVMe) runs the system under test: the application, its databases and the
monitoring. The Mac runs only the load generator (see README.md in the duty-desk-load-generator project) and reaches the PC over wired Ethernet.

```
Mac (load generator)  --- wired LAN --->  Windows PC
                                           WSL2 Linux distribution (e.g. Ubuntu)
                                             Docker Engine
                                               monolith or microservices + PostgreSQL
                                               Prometheus + Grafana
```

Design rule: nothing starts on its own. Docker is not enabled at boot and no container has a restart policy,
so the PC uses no CPU or memory for DutyDesk until you start it, and `wsl --shutdown` frees everything.

Commands marked **PowerShell (admin)** run in Windows PowerShell opened with "Run as administrator".
Commands marked **Linux** run in the terminal of your WSL distribution.

---

## 0. Check what is already installed

Do this first and fill in the checklist. Every setup step below says which line lets you skip it, and the
cleanup removes only what this guide added.

**PowerShell (admin):**
```powershell
(Get-CimInstance Win32_Processor).VirtualizationFirmwareEnabled   # A: True = virtualization is on
wsl --version                                                     # B: prints versions = WSL installed (needs 2.0+)
wsl -l -v                                                         # C: your distributions and their WSL version
Test-Path "$env:USERPROFILE\.wslconfig"                           # D: True = you already have a .wslconfig
Test-Path "C:\Program Files\Docker\Docker\Docker Desktop.exe"     # E: True = Docker Desktop installed
Get-NetFirewallHyperVRule -Name DutyDeskTestBench -ErrorAction SilentlyContinue   # F: output = rule exists
```

If C lists a distribution with VERSION 2 you can reuse it. Open it (`wsl -d <name>`) and run:

**Linux:**
```bash
ps -p 1 -o comm=                                   # G: "systemd" = systemd is on
git --version                                      # H: prints a version = git installed
command -v docker && readlink -f "$(command -v docker)"   # I: a path = some docker CLI exists
docker compose version                             # J: prints a version = Compose plugin works
systemctl is-enabled docker.service 2>/dev/null    # K: enabled/disabled = Docker Engine installed in Linux
```

Checklist (write down the answers, the cleanup needs them):

| Check | Result | Already had it before DutyDesk? |
|---|---|---|
| A virtualization on | | |
| B WSL 2.0+ | | |
| C distribution to use (name) | | |
| D existing .wslconfig | | |
| E Docker Desktop | | |
| H git | | |
| K Docker Engine inside Linux | | |

About I: if the path contains `docker-desktop`, the `docker` command in your distribution talks to Docker
Desktop, not to an engine inside Linux. See 1.5.

---

## 1. One-time setup

### 1.1 Prepare the code (on the Mac)

The PC clones the code from GitHub, so the branches must be pushed first (monolith:
`contract-tests-and-api-fixes`, microservices: `ddd-microservices`).

### 1.2 Virtualization (skip if A = True)

If A = False, first check `(Get-CimInstance Win32_ComputerSystem).HypervisorPresent`: when WSL2 or Docker
Desktop already runs a hypervisor, Windows reports A as False even though VT-x is on. True there = skip this
step. Otherwise enable Intel VT-x in the BIOS, then check A again.

### 1.3 WSL and a Linux distribution

- **B missing:** **PowerShell (admin)** `wsl --install -d Ubuntu-24.04`, reboot, open "Ubuntu 24.04" from the
  Start menu and create a Linux user. Write `Ubuntu-24.04` as C.
- **B older than 2.0:** **PowerShell (admin)** `wsl --update`.
- **C lists a distribution with VERSION 1:** **PowerShell (admin)** `wsl --set-version <name> 2`.
- **C has a usable distribution:** use it; replace `<distro>` below with its name. No install needed.

### 1.4 Configure the WSL virtual machine

The settings needed (all 6 cores and 24 GB for Linux, mirrored networking so the PC's own IP reaches WSL
directly, stable memory during runs):

```ini
[wsl2]
processors=6
memory=24GB
swap=0
networkingMode=mirrored

[experimental]
autoMemoryReclaim=disabled
```

- **D = False:** create `C:\Users\<you>\.wslconfig` with exactly the text above.
- **D = True:** first make a backup, **PowerShell (admin)**
  `Copy-Item "$env:USERPROFILE\.wslconfig" "$env:USERPROFILE\.wslconfig.before-dutydesk"`,
  then add or change only these keys in your file, keeping your other settings.

Firewall rule (skip if F printed a rule), **PowerShell (admin)**: allows inbound test traffic into WSL on
8080 (monolith), 80 (microservices gateway), 3000 (Grafana) and 9090 (Prometheus):
```powershell
wsl --shutdown
New-NetFirewallHyperVRule -Name DutyDeskTestBench -DisplayName "DutyDesk test bench" -Direction Inbound `
  -VMCreatorId '{40E0AC32-46A5-438A-A0B2-2B479E8F2E90}' -Protocol TCP -LocalPorts 80,3000,8080,9090
```

### 1.5 Docker inside Linux

Use Docker Engine installed inside the distribution. Docker Desktop adds another virtual machine and its own
networking layer between the test and the PC.

- **E = True (Docker Desktop installed):** in Docker Desktop: Settings > Resources > WSL integration, turn it
  off for `<distro>`; Settings > General, untick "Start Docker Desktop when you sign in". Quit Docker Desktop
  before every test session. Open a new Linux terminal and check I again: it must no longer point to
  `docker-desktop`.
- **G is not "systemd":** add this to `/etc/wsl.conf` in Linux, then **PowerShell** `wsl --shutdown` and open
  the distribution again:
  ```ini
  [boot]
  systemd=true
  ```
- **H missing:** **Linux** `sudo apt-get update && sudo apt-get install -y git`
- **K missing (no Docker Engine in Linux):** **Linux**
  ```bash
  sudo apt-get update
  sudo apt-get install -y ca-certificates curl
  sudo install -m 0755 -d /etc/apt/keyrings
  sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
  sudo chmod a+r /etc/apt/keyrings/docker.asc
  echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "$VERSION_CODENAME") stable" \
    | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
  sudo apt-get update
  sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
  sudo usermod -aG docker $USER
  ```
  Close the Linux terminal and open it again (so the `docker` group applies). These commands are for Ubuntu;
  for another distribution follow docs.docker.com/engine/install.
- **Always (also when K was already installed):** do not start Docker at boot:
  ```bash
  sudo systemctl disable --now docker.service docker.socket containerd.service
  ```
  If you used Docker in Linux before and want it to start at boot again after the thesis, see 5.3.

### 1.6 Get the code into the Linux file system

Keep everything under your Linux home directory. Never use `/mnt/c/...`: the Windows disk seen from Linux is
very slow and would distort every database measurement.

**Linux** (skip a clone if the directory already exists; then `git pull` in it instead):
```bash
mkdir -p ~/dutydesk && cd ~/dutydesk
git clone -b contract-tests-and-api-fixes https://github.com/Lucky1Man/duty-manager-backend.git monolith
git clone -b ddd-microservices https://github.com/Lucky1Man/duty-desk-microservices.git microservices
```

---

## 2. Before a test session (Windows)

Make Windows as quiet as possible: it shares the same 6 cores with the test.

1. Close everything you do not need (browser, Steam, Discord, IDE, Docker Desktop).
2. Settings > Windows Update > "Pause updates" for 1 week.
3. **PowerShell (admin):** note your current power plan, then switch to high performance and disable sleep:
   ```powershell
   powercfg /getactivescheme                     # write down the GUID to restore it later
   powercfg /query SCHEME_CURRENT SUB_SLEEP STANDBYIDLE   # "Current AC Power Setting Index" = sleep seconds
   powercfg /setactive SCHEME_MIN                # High performance
   powercfg /change standby-timeout-ac 0         # never sleep while plugged in
   ```
4. Plug in the Ethernet cable (on the PC and the Mac) and find the PC's address: **PowerShell** `ipconfig`,
   "Ethernet adapter" > "IPv4 Address". Below it is called `<pc-ip>`.

---

## 3. Run the monolith

**Linux:**
```bash
sudo systemctl start docker
cd ~/dutydesk/monolith
docker compose up -d --build                  # app on 8080, Prometheus on 9090, Grafana on 3000

# Add the accounts the load generator and contract tests log in with
# (admin@dutydesk.com / Admin1-, guest@dutydesk.com / Guest1-):
docker compose exec -T db psql -U backend_1 -d duty_manager < contract-tests/env/monolith-test-seed.sql
```

Check from the **Mac**:
```bash
ping -c 20 <pc-ip>                                   # wired LAN: average under 1 ms, 0% loss
curl http://<pc-ip>:8080/actuator/health             # {"status":"UP"}
open http://<pc-ip>:3000                             # Grafana, admin / admin
open http://<pc-ip>:9090/targets                     # Prometheus: the app target is UP
```

Then seed and load from the Mac as described in the load generator's README.md, with `-DbaseUrl=http://<pc-ip>:8080`
and `-Ddata=seed/monolith-pc`.

Fresh database for the next run (deletes all data, including the test accounts: run the `psql` line again):
```bash
docker compose down -v && docker compose up -d --build
```

## 4. Run the microservices

Only one architecture runs at a time. Stop the monolith first (`docker compose down` in `~/dutydesk/monolith`).

**Linux:** the test overlay creates the same test accounts as the monolith seed:
```bash
sudo systemctl start docker                   # needed if this is the first stack of the session
cd ~/dutydesk/microservices
docker compose -f docker-compose.yml -f docker-compose.test.yml up -d --build --wait
```
The gateway listens on port 80 (`-DbaseUrl=http://<pc-ip>:80` on the Mac), Prometheus on 9090 and Grafana on
3000 (`http://<pc-ip>:3000`, admin / admin, dashboard "DutyDesk Microservices"). See its HOW_TO_RUN.md for
details.

Fresh databases for the next run:
```bash
docker compose -f docker-compose.yml -f docker-compose.test.yml down -v
docker compose -f docker-compose.yml -f docker-compose.test.yml up -d --build --wait
```

---

## 5. Cleanup

### 5.1 After every session: free all CPU and memory (keeps everything installed)

**Linux:**
```bash
cd ~/dutydesk/monolith && docker compose down
# or: cd ~/dutydesk/microservices && docker compose -f docker-compose.yml -f docker-compose.test.yml down
sudo systemctl stop docker.service docker.socket containerd.service
```

**PowerShell (admin):**
```powershell
wsl --shutdown                                       # stops the whole Linux VM
powercfg /setactive <GUID you wrote down>
powercfg /change standby-timeout-ac <minutes>        # your old value (seconds from the query / 60)
```
Resume Windows Update in Settings.

Check that nothing is left running:
- **PowerShell:** `wsl -l -v` shows every distribution as `Stopped`.
- Task Manager: no `VmmemWSL` (or `vmmem`) process.

### 5.2 Check that nothing starts on its own

Nothing in this guide starts at Windows boot. To confirm after a reboot:

- **PowerShell:** `wsl -l -v` shows `Stopped` (WSL only starts when you open a distribution or run `wsl`).
- **Linux** (this starts WSL; run `wsl --shutdown` afterwards):
  ```bash
  systemctl is-enabled docker.service docker.socket containerd.service   # all "disabled"
  ```
- If E = True: Docker Desktop's "Start Docker Desktop when you sign in" is unticked.

### 5.3 Remove what DutyDesk added (when the thesis measurements are done)

Use your checklist from section 0. Remove a thing only if you did NOT have it before.

**Always: DutyDesk containers, images, volumes and code. Linux:**
```bash
sudo systemctl start docker
[ -d ~/dutydesk/monolith ] && (cd ~/dutydesk/monolith && docker compose down -v --rmi all)
[ -d ~/dutydesk/microservices ] && (cd ~/dutydesk/microservices && \
  docker compose -f docker-compose.yml -f docker-compose.test.yml down -v --rmi all)
docker builder prune -f                              # build cache
rm -rf ~/dutydesk
sudo systemctl stop docker.service docker.socket containerd.service
```
Do not run `docker system prune -a` if you use Docker for other things: it deletes all your images.

**Always. PowerShell (admin):**
```powershell
wsl --shutdown
Remove-NetFirewallHyperVRule -Name DutyDeskTestBench
```
.wslconfig: if D was False, delete it: `Remove-Item "$env:USERPROFILE\.wslconfig"`. If D was True, restore
your backup: `Move-Item -Force "$env:USERPROFILE\.wslconfig.before-dutydesk" "$env:USERPROFILE\.wslconfig"`.

**Only if K was missing before (Docker Engine installed for DutyDesk). Linux:**
```bash
sudo apt-get purge -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo rm -rf /var/lib/docker /var/lib/containerd /etc/apt/sources.list.d/docker.list /etc/apt/keyrings/docker.asc
```
If K was there before and Docker used to start at boot, turn that back on instead:
`sudo systemctl enable docker.service containerd.service`.

**Only if the distribution was installed for DutyDesk (C was empty before). PowerShell (admin):**
```powershell
wsl --unregister Ubuntu-24.04          # deletes that whole Linux disk; never do this to a distribution you had before
```

**Only if WSL itself was installed for DutyDesk (B was missing before).** While these features are on,
Windows runs on top of a hypervisor at all times, which costs a little performance (mostly noticeable in
games) even when WSL is stopped. **PowerShell (admin):**
```powershell
wsl --uninstall
dism.exe /online /disable-feature /featurename:VirtualMachinePlatform /norestart
dism.exe /online /disable-feature /featurename:Microsoft-Windows-Subsystem-Linux /norestart
```
Then reboot.
