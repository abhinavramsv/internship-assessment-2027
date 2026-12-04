#!/usr/bin/env bash
#
# healthcheck.sh - prints a quick health report for this server.
# Usage: ./healthcheck.sh
# Exit code: 0 if Nginx is running, 1 if it is not (useful for cron or alerts).

# CPU usage: read the CPU counters twice, one second apart, and compare.
cpu_usage() {
    read -r _ user nice system idle iowait irq softirq steal _ < /proc/stat
    local idle1=$((idle + iowait))
    local total1=$((user + nice + system + idle + iowait + irq + softirq + steal))
    sleep 1
    read -r _ user nice system idle iowait irq softirq steal _ < /proc/stat
    local idle2=$((idle + iowait))
    local total2=$((user + nice + system + idle + iowait + irq + softirq + steal))
    local total_diff=$((total2 - total1))
    local idle_diff=$((idle2 - idle1))
    if [ "$total_diff" -eq 0 ]; then
        echo 0
    else
        echo $(( (100 * (total_diff - idle_diff)) / total_diff ))
    fi
}

# Memory usage: used = total - available (available counts reclaimable cache as free).
memory_usage() {
    free | awk '/^Mem:/ { printf "%d", ($2 - $7) / $2 * 100 }'
}

# Disk usage of the root filesystem.
disk_usage() {
    df -P / | awk 'NR == 2 { print $5 }'
}

# Uptime in words, for example "12 days, 3 hours, 5 minutes".
uptime_text() {
    uptime -p | sed 's/^up //'
}

# Nginx status from systemd.
nginx_status() {
    if systemctl is-active --quiet nginx 2>/dev/null; then
        echo "Running"
    else
        echo "Not Running"
    fi
}

NGINX=$(nginx_status)

echo "Server Health Report"
echo "----------------------"
printf "%-13s: %s\n" "Hostname" "$(hostname)"
printf "%-13s: %s\n" "Uptime" "$(uptime_text)"
printf "%-13s: %s%%\n" "CPU Usage" "$(cpu_usage)"
printf "%-13s: %s%%\n" "Memory Usage" "$(memory_usage)"
printf "%-13s: %s\n" "Disk Usage" "$(disk_usage)"
echo
echo "Services"
printf "%-13s: %s\n" "Nginx" "$NGINX"
echo
echo "Top 5 Memory Consuming Processes"
printf "%-20s %s\n" "PROCESS" "%MEM"
ps -eo comm=,%mem= --sort=-%mem | head -n 5 | awk '{ printf "%-20s %s\n", $1, $2 }'

if [ "$NGINX" = "Running" ]; then
    exit 0
else
    exit 1
fi
