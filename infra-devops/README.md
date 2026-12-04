# Infrastructure / DevOps Assessment

For this one I built a single Linux server and treated it like a small production box. I locked down access, hosted a website on it, set up monitoring and alerting, broke it on purpose to practise troubleshooting, wrote a health-check script, and ran Nginx in Docker alongside it.

Everything ran on an Ubuntu 26.04.1 LTS VM in VirtualBox on my laptop: 3 vCPUs, 3 GB RAM, a 25 GB disk, and a bridged network so it got its own address on my LAN (`192.168.1.6`). I used the Desktop edition because it was the image I had; on a real server I'd use the Server edition, since the desktop takes about a quarter of the memory.

| | |
|---|---|
| Hostname | `server01`, also answers to `infra.local` |
| IP | `192.168.1.6` |
| Users | `adminuser` (sudo, SSH key) and `appuser` (no sudo) |
| Open ports | 22, 80 and 443 only |

The full write-up is in [docs/infrastructure.md](docs/infrastructure.md). The troubleshooting report is in [docs/troubleshooting.md](docs/troubleshooting.md), and the Docker part is in [docs/docker.md](docs/docker.md).

## What's in this folder

```
infra-devops/
├── configs/      the config files I put on the server (SSH, password policy, Nginx,
│                 Node Exporter, Prometheus, alert rules, Grafana data source)
├── scripts/
│   ├── healthcheck.sh       Requirement 5
│   └── collect-outputs.sh   runs every check and saves the results into outputs/
├── docs/         infrastructure, troubleshooting and Docker documentation
├── outputs/      command outputs captured from the server
└── screenshots/  screenshots for each requirement
```

Each file in `configs/` is a copy of what's on the server. The path it goes to is noted at the top of each file.

## How each requirement went

**1. Server setup and hardening.** I created `adminuser` (in the sudo group) and `appuser` (no sudo). I set a password policy with `libpam-pwquality`: at least 12 characters, with a digit, an uppercase letter, a lowercase letter and a symbol, plus expiry after 90 days. I set up key-only SSH and blocked root login, then configured ufw to allow only 22, 80 and 443. I tested the SSH key before turning off password login, and allowed port 22 before enabling the firewall, so I didn't lock myself out. Trying `ssh root@192.168.1.6` from my laptop now gets `Permission denied (publickey)`.

**2. Website.** Nginx serves a small page at `/var/www/infra-demo` showing the server's hostname, IP and OS. It answers on `http://localhost`, `http://192.168.1.6` and `http://infra.local`, and writes its own access and error logs. I also turned off `server_tokens`, so responses don't advertise the Nginx version.

**3. Monitoring.** Node Exporter publishes CPU, memory, disk, network and uptime metrics. I enabled its systemd collector, which is off by default, so it also reports whether nginx, ssh and rsyslog are running. For the bonus, Prometheus scrapes it every 15 seconds and has five alert rules, and Grafana shows the "Node Exporter Full" dashboard plus a small Service Status dashboard I made. When I stopped nginx, the `ServiceDown` alert fired within about a minute. None of the monitoring ports are open in the firewall; I reach them through an SSH tunnel.

**4. Troubleshooting.** I caused two different outages and investigated each one from the outside in: a typo in the Nginx config, then a deleted firewall rule. Both looked the same to a user ("site not loading"), but one gave "connection refused" and the other "timed out", and that difference pointed straight at the cause. The full report is in [docs/troubleshooting.md](docs/troubleshooting.md).

**5. healthcheck.sh.** It prints the hostname, uptime, CPU, memory and disk usage, whether Nginx is running, and the top 5 processes by memory. It exits with code 1 if Nginx is down, so cron or another script can act on it.

**6. Documentation.** [docs/infrastructure.md](docs/infrastructure.md) has the architecture diagram, installation steps, config details, security controls, monitoring setup and troubleshooting notes.

**7. Docker.** I ran `docker run -d --name nginx -p 8080:80 nginx`, set the restart policy to `unless-stopped`, and checked that the container came back on its own after restarting Docker. One thing I noticed: port 8080 was reachable from my laptop even though ufw doesn't allow it. Docker adds its own firewall rules ahead of ufw's. I've explained this in [docs/docker.md](docs/docker.md).

## Versions I ended up with

Ubuntu 26.04.1 LTS (kernel 7.0.0-44), Nginx from the Ubuntu repo, Prometheus 2.53.5, Grafana 13.3.2, Docker 29.1.3, and the `nginx:latest` image (nginx/1.31.10).

## Screenshots

| Req | File | What it shows |
|---|---|---|
| 1 | `req1-01-ufw-and-root-ssh.png` | Firewall rules |
| 1 | `req1-02-users-sudo.png` | adminuser in the sudo group, appuser not |
| 1 | `req1-03-password-policy.png` | The policy, a weak password being rejected, password ageing |
| 1 | `req1-04-ssh-hardening.png` | Active SSH settings: no root, no passwords, keys only |
| 1 | `req1-05-root-ssh-denied-from-laptop.png` | Root login refused from my laptop |
| 2 | `req2-01-browser-ip.png` | The site at 192.168.1.6 |
| 2 | `req2-02-browser-hostname.png` | The site at infra.local |
| 3 | `req3-01-grafana-node-exporter-full.png` | CPU, memory, disk, network, uptime in Grafana |
| 3 | `req3-02-grafana-systemd.png` | systemd unit states |
| 3 | `req3-03-prometheus-alert-firing.png` | ServiceDown firing after I stopped nginx |
| 3 | `req3-04-grafana-install.png` | Grafana installed and running |
| 3 | `req3-05-grafana-service-status.png` | nginx, rsyslog and ssh all running |
| 3 | `req3-06-node-exporter-metrics.png` | The raw metrics from Node Exporter |
| 4 | `req4-a1` to `req4-a3` | Incident A: refused, investigation, fix |
| 4 | `req4-b1` to `req4-b3` | Incident B: timeout, firewall evidence, fix |
| 5 | `req5-01-healthcheck.png` | The script with Nginx stopped (exit 1) and running (exit 0) |
| 7 | `req7-01-docker-run.png` | Pulling the image and running the container |
| 7 | `req7-02-restart-policy-logs.png` | Restart policy, auto-restart and logs |
| 7 | `req7-03-browser-8080.png` | The container reached from my browser on 8080 |

`outputs/` has the full text output of every check: `req1-hardening.txt`, `req2-nginx.txt`, `req3-monitoring.txt`, `req5-healthcheck.txt` and `req7-docker.txt`, all produced by `collect-outputs.sh`. It also has `terminal-session.txt`, the session log from the troubleshooting and Docker work.

## Re-running the checks

On the server, as adminuser:

```bash
~/infra-devops/scripts/healthcheck.sh
sudo bash ~/infra-devops/scripts/collect-outputs.sh

curl http://localhost
curl http://infra.local
sudo ufw status verbose
docker ps
```

To open Prometheus and Grafana from a laptop, tunnel through SSH, since those ports aren't open:

```bash
ssh -L 9090:localhost:9090 -L 3000:localhost:3000 -L 9100:localhost:9100 adminuser@192.168.1.6
```

Then browse to `http://localhost:9090` (Prometheus), `http://localhost:3000` (Grafana) and `http://localhost:9100/metrics` (Node Exporter).
