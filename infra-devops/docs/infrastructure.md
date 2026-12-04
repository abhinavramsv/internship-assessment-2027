# Infrastructure Documentation

This documents the server I built for the assessment: what's on it, how I installed and configured each part, how it's secured and monitored, and what to check when something breaks.

The short version: one Ubuntu 26.04.1 LTS machine (`server01`, `192.168.1.6`) running in VirtualBox. It serves a website through Nginx, only accepts SSH with a key, keeps everything except ports 22, 80 and 443 closed, is watched by Node Exporter, Prometheus and Grafana, and also runs a second Nginx inside Docker.

| | |
|---|---|
| Hostname | `server01` (also `infra.local`) |
| IP | `192.168.1.6` (bridged to my home network) |
| OS | Ubuntu 26.04.1 LTS, Desktop edition; VirtualBox VM with 3 vCPU, 3 GB RAM, 25 GB disk, no swap |
| Admin access | SSH key only, as `adminuser` |
| Open ports | 22 (SSH), 80 (HTTP), 443 (HTTPS) |

## 1. Architecture

```mermaid
flowchart TD
    U[Users / browser] --> I[Internet / LAN]
    A[Administrator laptop] -->|SSH 22, key only| I
    I --> F[ufw firewall<br/>allow 22, 80, 443]
    F -->|HTTP 80| N[Nginx<br/>/var/www/infra-demo]
    F -->|SSH 22| S[OpenSSH]
    subgraph server01 [Linux server: Ubuntu 26.04]
        N
        S
        NE[Node Exporter :9100]
        P[Prometheus :9090<br/>scrape + alert rules]
        G[Grafana :3000<br/>dashboards]
        D[Docker: nginx container<br/>8080 to 80]
        P -->|scrape every 15s| NE
        G -->|PromQL| P
    end
    S -. SSH tunnel to 9090 / 3000 / 9100 .-> P
```

The same thing in plain text, in case the diagram above doesn't render:

```
                 Users                      Administrator
                   |                              |
                   |                       SSH (22), key only
                   |                              |
                Internet / LAN -------------------+
                   |
         ufw firewall (allow 22, 80, 443 only)
                   |
   +---------------+------------------------------------------+
   |  server01 (Ubuntu 26.04)                                  |
   |                                                           |
   |   Nginx :80  ->  /var/www/infra-demo                      |
   |   OpenSSH :22                                             |
   |   Node Exporter :9100  <-- scrape --  Prometheus :9090    |
   |                                          |                |
   |                                     Grafana :3000         |
   |   Docker: nginx container :8080 -> :80                    |
   +-----------------------------------------------------------+
```

Users only ever reach the website on port 80. I reach the server over SSH with my key. Prometheus, Grafana and Node Exporter aren't exposed at all: I open them from my laptop through an SSH tunnel.

## 2. Installation steps

These are the commands I ran, in order. Paths like `configs/...` refer to the copies in this repo.

### Base system, users and hardening

```bash
sudo apt update && sudo apt upgrade -y
sudo hostnamectl set-hostname server01
echo "127.0.1.1 server01 infra.local" | sudo tee -a /etc/hosts

# password policy first, so the new users' passwords have to meet it
sudo apt install -y libpam-pwquality
sudo cp configs/security/pwquality.conf /etc/security/pwquality.conf
# password ageing for new users: PASS_MAX_DAYS 90, PASS_MIN_DAYS 1, PASS_WARN_AGE 7 in /etc/login.defs

sudo adduser adminuser
sudo adduser appuser
sudo usermod -aG sudo adminuser
sudo chage -M 90 -m 1 -W 7 adminuser
sudo chage -M 90 -m 1 -W 7 appuser
```

For SSH, I made an ed25519 key on my laptop (`ssh-keygen -t ed25519`), copied the public key into `/home/adminuser/.ssh/authorized_keys`, and confirmed I could log in with it **before** turning off passwords:

```bash
sudo cp configs/ssh/01-hardening.conf /etc/ssh/sshd_config.d/
sudo sshd -t                 # check the config before restarting
sudo systemctl restart ssh
```

Then the firewall. I allowed SSH before enabling it, so my session didn't drop:

```bash
sudo ufw default deny incoming
sudo ufw default allow outgoing
sudo ufw allow 22/tcp comment 'SSH'
sudo ufw allow 80/tcp comment 'HTTP'
sudo ufw allow 443/tcp comment 'HTTPS'
sudo ufw enable
```

### Web server

```bash
sudo apt install -y nginx
sudo bash configs/nginx/create-index.sh       # writes /var/www/infra-demo/index.html
sudo cp configs/nginx/infra-demo.conf /etc/nginx/sites-available/infra-demo
sudo ln -s /etc/nginx/sites-available/infra-demo /etc/nginx/sites-enabled/
sudo rm /etc/nginx/sites-enabled/default
sudo nginx -t && sudo systemctl reload nginx
```

### Monitoring

```bash
sudo apt install -y prometheus-node-exporter
sudo cp configs/node-exporter/prometheus-node-exporter /etc/default/
sudo systemctl restart prometheus-node-exporter

sudo apt install -y prometheus
sudo cp configs/prometheus/prometheus.yml configs/prometheus/alerts.yml /etc/prometheus/
promtool check config /etc/prometheus/prometheus.yml
sudo systemctl restart prometheus
```

Grafana isn't in Ubuntu's own repositories, so I added Grafana's:

```bash
sudo mkdir -p /etc/apt/keyrings
wget -q -O - https://apt.grafana.com/gpg.key | gpg --dearmor | sudo tee /etc/apt/keyrings/grafana.gpg > /dev/null
echo "deb [signed-by=/etc/apt/keyrings/grafana.gpg] https://apt.grafana.com stable main" | sudo tee /etc/apt/sources.list.d/grafana.list
sudo apt update && sudo apt install -y grafana
sudo cp configs/grafana/datasource-prometheus.yml /etc/grafana/provisioning/datasources/prometheus.yml
sudo systemctl enable --now grafana-server
```

Grafana took about a minute to start listening on its first run, because it loads around 50 plugins.

### Docker

```bash
sudo apt install -y docker.io
sudo systemctl enable --now docker
sudo usermod -aG docker adminuser       # then log out and back in
docker run -d --name nginx -p 8080:80 nginx
docker update --restart unless-stopped nginx
```

## 3. Configuration details

| On the server | In this repo | What it does |
|---|---|---|
| `/etc/ssh/sshd_config.d/01-hardening.conf` | `configs/ssh/01-hardening.conf` | No root login, no passwords, keys only, at most 3 attempts |
| `/etc/security/pwquality.conf` | `configs/security/pwquality.conf` | Password complexity rules |
| `/etc/login.defs` (3 lines) | `configs/security/login.defs.excerpt` | Password ageing defaults |
| `/etc/nginx/sites-available/infra-demo` | `configs/nginx/infra-demo.conf` | The website: hostnames, root folder, log files |
| `/var/www/infra-demo/index.html` | made by `configs/nginx/create-index.sh` | The page itself |
| `/etc/default/prometheus-node-exporter` | `configs/node-exporter/prometheus-node-exporter` | Turns on systemd service monitoring |
| `/etc/prometheus/prometheus.yml` | `configs/prometheus/prometheus.yml` | What Prometheus scrapes |
| `/etc/prometheus/alerts.yml` | `configs/prometheus/alerts.yml` | The alert rules |
| `/etc/grafana/provisioning/datasources/prometheus.yml` | `configs/grafana/datasource-prometheus.yml` | Adds Prometheus to Grafana automatically |

A few details worth knowing:

- I named the SSH file `01-hardening.conf` on purpose. OpenSSH uses the **first** value it reads for each setting, and files in `sshd_config.d` load in name order, so `01-` wins over anything that comes after.
- The Nginx site is the `default_server` for port 80, which is why the bare IP and `localhost` both reach it.
- The systemd collector in Node Exporter is off by default. I enabled it with `--collector.systemd` and limited it to the three services the assessment named: `--collector.systemd.unit-include=(nginx|ssh|rsyslog).service`.

Where the logs are:

| Log | Where |
|---|---|
| Website requests | `/var/log/nginx/infra-demo.access.log` |
| Website errors | `/var/log/nginx/infra-demo.error.log` |
| SSH and logins | `journalctl -u ssh`, `/var/log/auth.log` |
| Firewall blocks | `journalctl -k \| grep 'UFW BLOCK'` |
| Any service | `journalctl -u <service>` |

## 4. Security controls

| Control | How | How I checked it |
|---|---|---|
| Separate users | `adminuser` for administration, `appuser` as a service account | `id adminuser`, `id appuser` |
| Least privilege | Only `adminuser` is in `sudo` | `sudo -l -U adminuser` shows `(ALL : ALL) ALL`; appuser has no sudo |
| Password policy | At least 12 characters, with a digit, uppercase, lowercase and symbol; no more than 3 repeats; expires every 90 days | `echo hello123 \| pwscore` is rejected; `chage -l appuser` shows the ageing |
| Key-only SSH | `PasswordAuthentication no`, `PubkeyAuthentication yes` | `sshd -T` shows the active values |
| No root over SSH | `PermitRootLogin no` | `ssh root@192.168.1.6` from my laptop is refused |
| Limited attempts | `MaxAuthTries 3` | `sshd -T` |
| Firewall | ufw, deny all incoming except 22, 80, 443 | `sudo ufw status verbose` |
| Monitoring not exposed | 9090, 3000 and 9100 are only reached through an SSH tunnel | Can't connect to them directly from the laptop |
| Nginx version hidden | `server_tokens off` | Responses say `Server: nginx` with no version |

**One gap I found:** Docker adds its own iptables rules for published ports, and they're checked before ufw's. The container on 8080 was reachable from my laptop even though ufw doesn't allow 8080. To keep it private, I'd publish it on localhost only (`-p 127.0.0.1:8080:80`) or control it through the `DOCKER-USER` chain.

## 5. Monitoring setup

The three pieces fit together like this:

- **Node Exporter** (port 9100) reads the server's numbers and publishes them at `/metrics`. It doesn't store anything.
- **Prometheus** (port 9090) collects those numbers every 15 seconds, keeps them over time and checks the alert rules.
- **Grafana** (port 3000) asks Prometheus for data and draws the dashboards. I imported "Node Exporter Full" (ID 1860) and built a small "Service Status" panel for nginx, ssh and rsyslog.

The queries I used for each thing the assessment asked to monitor:

| What | PromQL |
|---|---|
| CPU usage % | `100 - (avg(rate(node_cpu_seconds_total{mode="idle"}[5m])) * 100)` |
| Memory usage % | `(1 - node_memory_MemAvailable_bytes / node_memory_MemTotal_bytes) * 100` |
| Disk usage % | `100 - node_filesystem_avail_bytes{mountpoint="/"} / node_filesystem_size_bytes{mountpoint="/"} * 100` |
| Free disk space | `node_filesystem_avail_bytes{mountpoint="/"}` |
| Network traffic | `rate(node_network_receive_bytes_total{device!="lo"}[5m])` and the `transmit` equivalent |
| Uptime | `node_time_seconds - node_boot_time_seconds` |
| nginx, ssh, rsyslog | `node_systemd_unit_state{name=~"(nginx\|ssh\|rsyslog).service", state="active"}` (1 means running) |

And the alerts:

| Alert | Fires when |
|---|---|
| NodeExporterDown | Prometheus can't reach Node Exporter for a minute |
| ServiceDown | nginx, ssh or rsyslog isn't running for a minute |
| HighCpuUsage | CPU stays above 80% for 5 minutes |
| HighMemoryUsage | Memory stays above 85% for 5 minutes |
| DiskSpaceLow | Less than 15% free on `/` for 5 minutes |

To test the alerting, I stopped nginx. `ServiceDown` showed as firing in Prometheus within about a minute, and the Grafana panel switched nginx to stopped. Starting nginx again cleared it.

To open the dashboards from a laptop:
```bash
ssh -L 9090:localhost:9090 -L 3000:localhost:3000 -L 9100:localhost:9100 adminuser@192.168.1.6
```
then go to `http://localhost:9090`, `http://localhost:3000` and `http://localhost:9100/metrics`.

For a quick look without the dashboards, `scripts/healthcheck.sh` prints the main numbers in the terminal.

## 6. Troubleshooting notes

The full write-ups of the two incidents I reproduced are in [troubleshooting.md](troubleshooting.md). This is the checklist I'd follow:

| What you see | Likely cause | Check first |
|---|---|---|
| `ping` gets no reply | Server down or network issue | Is the VM running? `ip -br a` |
| "Connection refused" | Service isn't running | `systemctl status nginx`, `journalctl -u nginx`, `nginx -t` |
| Request hangs and times out | Firewall dropping packets | `sudo ufw status`, `journalctl -k \| grep 'UFW BLOCK'` |
| 404 | Wrong `root` or missing file | Error log, `ls /var/www/infra-demo` |
| Nginx won't reload | Config syntax error | `sudo nginx -t` |
| Locked out of SSH | Key or config problem | Log in on the VirtualBox console, `sudo sshd -t`, `journalctl -u ssh` |
| Grafana shows no data | Prometheus or the exporter is down | Prometheus → Status → Targets, `systemctl status prometheus-node-exporter` |

The most useful lesson from the incidents: "connection refused" and "timed out" point to different layers. Refused means the server answered but nothing was listening on that port. Timed out means something was silently dropping the traffic, which is usually a firewall.

## 7. Docker

Covered in [docker.md](docker.md).
