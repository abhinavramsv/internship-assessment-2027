# Troubleshooting: "The website is not accessible"

To practise this, I broke the site twice on purpose, in two different ways, then investigated each time as if I didn't know the cause. I worked from the outside in: can I reach the server at all, is the port answering, is the service running, and what do its logs say.

Everything below happened on `server01` (192.168.1.6) on 4 December 2026, testing from my laptop (192.168.1.3). The outputs are copied from my terminal; the full session is in [`../outputs/terminal-session.txt`](../outputs/terminal-session.txt).

The one thing that made both investigations quick is that the kind of error tells you where to look:

| What you get | What it means |
|---|---|
| `ping` fails | The server is down or the network path is broken |
| curl says **Connection refused** | The server answered, but nothing is listening on that port |
| curl **times out** | Something is silently dropping the packets, usually a firewall |
| 404 or 502 | The web server works; the problem is the content or whatever is behind it |

---

## Incident A: Nginx won't start after a config change

### Problem statement

The site at `http://192.168.1.6` stopped loading right after someone edited the Nginx config.

To set this up, I put a typo into the config and restarted Nginx:
```bash
sudo sed -i 's/server_name/servr_name/' /etc/nginx/sites-available/infra-demo
sudo systemctl restart nginx
# Job for nginx.service failed because the control process exited with error code.
```

### Investigation performed

**1. Can I reach the server?** From my laptop, `ping 192.168.1.6` got 4 out of 4 replies. The server is up and the network is fine.

**2. Is the web port answering?** `curl.exe -v http://192.168.1.6` from my laptop gave:
```
connect to 192.168.1.6 port 80 from 0.0.0.0 port 5548 failed: Connection refused
```
"Refused" rather than a timeout means the server itself said no: nothing is listening on port 80.

![Ping works, but the connection is refused](../screenshots/req4-a1-laptop-ping-refused.png)

**3. Is anything listening on port 80?** On the server, `sudo ss -tulpn | grep ':80 '` and `sudo netstat -tulpn | grep ':80 '` both printed nothing. Confirmed.

**4. Is Nginx running?** `systemctl status nginx` showed `Active: failed (Result: exit-code)`.

**5. Why did it fail?** `sudo journalctl -u nginx --since "15 minutes ago"` had the answer:
```
[emerg] unknown directive "servr_name" in /etc/nginx/sites-enabled/infra-demo:6
nginx: configuration file /etc/nginx/nginx.conf test failed
```

**6. Confirm.** `sudo nginx -t` gave the same error, pointing to the exact file and line.

![Server-side investigation](../screenshots/req4-a2-server-investigation.png)

### Root cause

A typo on line 6 of `/etc/nginx/sites-available/infra-demo`: `servr_name` instead of `server_name`. systemd runs `nginx -t` before starting Nginx. The test failed, so Nginx never started and nothing was listening on port 80.

### Resolution

```bash
sudo sed -i 's/servr_name/server_name/' /etc/nginx/sites-available/infra-demo
sudo nginx -t                   # syntax is ok, test is successful
sudo systemctl start nginx
sudo ss -tulpn | grep ':80 '    # nginx listening on 0.0.0.0:80 and [::]:80
curl -I http://localhost        # HTTP/1.1 200 OK
```
The site loaded again in my laptop's browser.

![The fix](../screenshots/req4-a3-fix.png)

**To stop it happening again:** always run `nginx -t` before a reload or restart. The `ServiceDown` alert in Prometheus would also have flagged this within a minute, and `healthcheck.sh` reports `Nginx : Not Running` with exit code 1.

---

## Incident B: The firewall blocks HTTP

### Problem statement

The site at `http://192.168.1.6` doesn't load: the browser just spins until it gives up. SSH to the server still works fine.

To set this up, I removed the firewall rule for port 80:
```bash
sudo ufw delete allow 80/tcp
# Rule deleted
# Rule deleted (v6)
```

### Investigation performed

**1. Can I reach the server?** `ping 192.168.1.6` from my laptop: 4 of 4 replies.

**2. Is the web port answering?** This time curl didn't get refused; it just hung:
```
curl.exe -v --max-time 10 http://192.168.1.6
*   Trying 192.168.1.6:80...
curl: (28) Connection timed out after 10000 milliseconds
```
A timeout is a different symptom from Incident A. Nothing came back at all, so something on the way was dropping the packets.

![Ping works, but the request times out](../screenshots/req4-b1-laptop-timeout.png)

**3. Is Nginx itself fine?** On the server, `curl -I http://localhost` returned `HTTP/1.1 200 OK`, and `ss` showed Nginx listening on `0.0.0.0:80` and `[::]:80`. So Nginx was healthy; the problem was between my laptop and Nginx.

**4. Check the firewall.** `sudo ufw status` listed rules for 22 and 443 only. Port 80 was missing.

**5. Get proof.** The kernel log showed ufw dropping my laptop's requests:
```
sudo journalctl -k --since "15 minutes ago" | grep 'UFW BLOCK' | grep 'DPT=80'

Dec 04 00:39:23 server01 kernel: [UFW BLOCK] IN=enp0s3 SRC=192.168.1.3 DST=192.168.1.6 PROTO=TCP SPT=14974 DPT=80 SYN
Dec 04 00:39:24 server01 kernel: [UFW BLOCK] IN=enp0s3 SRC=192.168.1.3 DST=192.168.1.6 PROTO=TCP SPT=14974 DPT=80 SYN
Dec 04 00:39:26 server01 kernel: [UFW BLOCK] IN=enp0s3 SRC=192.168.1.3 DST=192.168.1.6 PROTO=TCP SPT=14974 DPT=80 SYN
Dec 04 00:39:30 server01 kernel: [UFW BLOCK] IN=enp0s3 SRC=192.168.1.3 DST=192.168.1.6 PROTO=TCP SPT=14974 DPT=80 SYN
```
`SRC` is my laptop, `DPT=80` is the HTTP port, and `SYN` is the first packet of a new connection. The four attempts are 1, 2 and 4 seconds apart: my laptop kept retrying and waiting longer each time because it never got an answer. That's exactly why curl timed out instead of being refused.

![Nginx is fine, port 80 is missing from ufw, and the blocked packets](../screenshots/req4-b2-server-investigation.png)

### Root cause

The ufw rule allowing port 80 had been removed. With the default policy set to deny incoming traffic, every web request was dropped, even though Nginx itself was running fine.

### Resolution

```bash
sudo ufw allow 80/tcp comment 'HTTP'
sudo ufw status verbose
# 80/tcp       ALLOW IN    Anywhere         # HTTP
# 80/tcp (v6)  ALLOW IN    Anywhere (v6)    # HTTP
```
Back on my laptop, `curl.exe -I http://192.168.1.6` returned `HTTP/1.1 200 OK`.

![200 OK from the laptop after the fix](../screenshots/req4-b3-laptop-fixed.png)

**To stop it happening again:** keep a copy of the known-good `ufw status verbose` and compare against it after any firewall change. Always test from **outside** the server afterwards. `curl localhost` doesn't go through the firewall, so it would have said everything was fine even while the site was down for everyone else.

---

## What I took away from this

Both incidents looked identical to a user: the site doesn't load. The first two commands, `ping` and then `curl` from outside, already separated them. "Refused" sent me to the service; "timed out" sent me to the firewall.
