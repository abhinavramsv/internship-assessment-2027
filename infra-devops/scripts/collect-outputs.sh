#!/usr/bin/env bash
#
# collect-outputs.sh - runs every validation command and saves the output
# into ../outputs/, one file per requirement, for the submission.
# Usage: sudo bash collect-outputs.sh
# It only reads and checks things; it changes nothing on the server.

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
OUT="$SCRIPT_DIR/../outputs"
mkdir -p "$OUT"
IP=$(hostname -I | awk '{print $1}')

run() {
    echo "\$ $1"
    bash -c "$1" 2>&1
    echo
}

promql() {
    curl -s --get http://localhost:9090/api/v1/query --data-urlencode "query=$1" |
        python3 -c 'import json, sys
for r in json.load(sys.stdin)["data"]["result"]:
    print(r["metric"].get("name", r["metric"].get("device", "value")), "=", round(float(r["value"][1]), 2))'
}

echo "Saving outputs to $OUT"

{
    echo "# Requirement 1 - Linux Server Setup & Hardening ($(date))"
    echo
    run "hostnamectl"
    run "id adminuser"
    run "id appuser"
    run "sudo -l -U adminuser"
    run "chage -l adminuser"
    run "chage -l appuser"
    run "grep -Ev '^#|^$' /etc/security/pwquality.conf"
    run "grep pam_pwquality /etc/pam.d/common-password"
    run "grep -E '^PASS_(MAX|MIN|WARN)' /etc/login.defs"
    run "cat /etc/ssh/sshd_config.d/01-hardening.conf"
    run "sshd -T | grep -Ei '^(permitrootlogin|passwordauthentication|pubkeyauthentication|kbdinteractiveauthentication|maxauthtries) '"
    run "ls -la /home/adminuser/.ssh"
    run "ufw status verbose"
} > "$OUT/req1-hardening.txt"

{
    echo "# Requirement 2 - Web Application Hosting ($(date))"
    echo
    run "systemctl status nginx --no-pager | head -n 5"
    run "nginx -t"
    run "cat /etc/nginx/sites-available/infra-demo"
    run "grep -E 'infra.local' /etc/hosts"
    run "curl -s -o /dev/null -w 'HTTP %{http_code}\n' http://localhost"
    run "curl -s http://localhost | grep -E '<h1>|Hostname|Server IP'"
    run "curl -s -o /dev/null -w 'HTTP %{http_code}\n' http://$IP"
    run "curl -s http://$IP | grep -E '<h1>|Hostname|Server IP'"
    run "curl -s -o /dev/null -w 'HTTP %{http_code}\n' http://infra.local"
    run "tail -n 5 /var/log/nginx/infra-demo.access.log"
    run "tail -n 5 /var/log/nginx/infra-demo.error.log"
} > "$OUT/req2-nginx.txt"

{
    echo "# Requirement 3 - Monitoring & Alerting ($(date))"
    echo
    run "systemctl status prometheus-node-exporter --no-pager | head -n 5"
    run "cat /etc/default/prometheus-node-exporter"
    run "ss -tlnp | grep -E ':9100|:9090|:3000'"
    echo "## Raw metrics exported by Node Exporter"
    run "curl -s localhost:9100/metrics | grep -E '^node_cpu_seconds_total\{cpu=\"0\"'"
    run "curl -s localhost:9100/metrics | grep -E '^node_memory_Mem(Total|Available)_bytes'"
    run "curl -s localhost:9100/metrics | grep -E '^node_filesystem_(avail|size)_bytes.*mountpoint=\"/\"'"
    run "curl -s localhost:9100/metrics | grep -E '^node_network_(receive|transmit)_bytes_total' | grep -v 'device=\"lo\"'"
    run "curl -s localhost:9100/metrics | grep -E '^node_(boot_time|time)_seconds'"
    run "curl -s localhost:9100/metrics | grep -E '^node_systemd_unit_state.*state=\"active\"'"
    if systemctl list-unit-files prometheus.service >/dev/null 2>&1; then
        echo "## Prometheus (bonus)"
        run "systemctl status prometheus --no-pager | head -n 5"
        run "promtool check config /etc/prometheus/prometheus.yml"
        echo "## Live values from Prometheus"
        echo "CPU usage %:";        promql '100 - (avg(rate(node_cpu_seconds_total{mode="idle"}[5m])) * 100)'
        echo "Memory usage %:";     promql '(1 - node_memory_MemAvailable_bytes / node_memory_MemTotal_bytes) * 100'
        echo "Disk usage % (/):";   promql '100 - node_filesystem_avail_bytes{mountpoint="/"} / node_filesystem_size_bytes{mountpoint="/"} * 100'
        echo "Disk free GB (/):";   promql 'node_filesystem_avail_bytes{mountpoint="/"} / 1e9'
        echo "Network in bytes/s:"; promql 'rate(node_network_receive_bytes_total{device!="lo"}[5m])'
        echo "Uptime hours:";       promql '(node_time_seconds - node_boot_time_seconds) / 3600'
        echo "Services (1 = running):"; promql 'node_systemd_unit_state{name=~"(nginx|ssh|rsyslog).service", state="active"}'
        echo
    fi
    if systemctl list-unit-files grafana-server.service >/dev/null 2>&1; then
        echo "## Grafana (bonus)"
        run "systemctl status grafana-server --no-pager | head -n 5"
    fi
} > "$OUT/req3-monitoring.txt"

{
    echo "# Requirement 5 - healthcheck.sh ($(date))"
    echo
    run "bash $SCRIPT_DIR/healthcheck.sh"
} > "$OUT/req5-healthcheck.txt"

if command -v docker >/dev/null 2>&1; then
    {
        echo "# Requirement 7 - Docker Deployment ($(date))"
        echo
        run "docker --version"
        run "docker images nginx"
        run "docker ps --filter name=nginx"
        run "docker port nginx"
        run "curl -s -o /dev/null -w 'HTTP %{http_code}\n' http://localhost:8080"
        run "curl -s http://localhost:8080 | grep -i '<title>'"
        run "docker logs --tail 5 nginx"
        run "docker inspect --format 'Restart policy: {{.HostConfig.RestartPolicy.Name}}' nginx"
    } > "$OUT/req7-docker.txt"
fi

if [ -n "$SUDO_USER" ]; then
    chown -R "$SUDO_USER":"$SUDO_USER" "$OUT"
fi

echo "Done:"
ls -1 "$OUT"
