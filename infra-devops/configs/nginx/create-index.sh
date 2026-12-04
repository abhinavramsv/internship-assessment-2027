#!/usr/bin/env bash
# Creates /var/www/infra-demo/index.html with this server's details.
# Run with: sudo bash create-index.sh
set -e
mkdir -p /var/www/infra-demo
cat > /var/www/infra-demo/index.html <<HTML
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <title>Infra Demo - $(hostname)</title>
  <style>
    body { font-family: Arial, sans-serif; background: #f4f6f9; color: #1f2933; margin: 0; }
    .box { max-width: 640px; margin: 80px auto; background: #fff; border: 1px solid #e1e5eb; border-radius: 8px; padding: 32px; }
    h1 { margin-top: 0; color: #1e3a5f; }
    td { padding: 6px 16px 6px 0; }
  </style>
</head>
<body>
  <div class="box">
    <h1>Infrastructure Demo</h1>
    <p>This website is served by Nginx on a hardened Ubuntu server.</p>
    <table>
      <tr><td><b>Hostname</b></td><td>$(hostname)</td></tr>
      <tr><td><b>Server IP</b></td><td>$(hostname -I | awk '{print $1}')</td></tr>
      <tr><td><b>Operating system</b></td><td>$(. /etc/os-release && echo "$PRETTY_NAME")</td></tr>
      <tr><td><b>Web server</b></td><td>Nginx</td></tr>
      <tr><td><b>Page created</b></td><td>$(date '+%d %b %Y %H:%M')</td></tr>
    </table>
  </div>
</body>
</html>
HTML
chown -R www-data:www-data /var/www/infra-demo
echo "Created /var/www/infra-demo/index.html"
