# Docker Deployment

For this part I ran Nginx inside a container using the command from the assessment, checked that it worked, and set a restart policy. Below I've explained the five concepts the assessment asks about, using what I actually saw on the server.

## What I ran

```bash
sudo apt install -y docker.io
sudo systemctl enable --now docker
sudo usermod -aG docker adminuser       # log out and back in so the group applies

docker run -d --name nginx -p 8080:80 nginx
docker images
docker ps
curl -I http://localhost:8080
```

- `-d` runs the container in the background.
- `--name nginx` gives it a fixed name instead of a random one.
- `-p 8080:80` connects port 8080 on the server to port 80 inside the container.
- `nginx` is the image: the official one from Docker Hub, `latest` tag.

I used 8080 because the server's own Nginx is already on port 80.

What came back:
- `docker --version` reported Docker 29.1.3.
- `docker images` showed `nginx:latest` (66.8 MB of content, 243 MB on disk).
- `docker ps` showed the container `Up` with `0.0.0.0:8080->80/tcp, [::]:8080->80/tcp`.
- `curl -I http://localhost:8080` returned `HTTP/1.1 200 OK` with `Server: nginx/1.31.10`. Unlike my host Nginx, the stock image doesn't hide its version.
- Opening `http://192.168.1.6:8080` in my laptop's browser showed the "Welcome to nginx!" page.

## Images

An image is a read-only template with everything an app needs to run: a minimal filesystem, the Nginx binary, its libraries and a default config. When I ran `docker run` the first time, Docker didn't have the image locally, so it downloaded it from Docker Hub. The download came in several pieces, each marked "Pull complete". Those are **layers**: images are built in layers, and images that share a layer only store it once. `docker images` lists what's stored locally.

## Containers

A container is a running instance of an image. It gets its own isolated filesystem, processes and network, but shares the server's Linux kernel. That's why it starts in about a second and uses much less memory than a virtual machine. You can start many containers from the same image. Anything written inside a container is lost when the container is removed, unless it's stored in a volume. `docker ps` shows running containers; `docker ps -a` includes stopped ones.

## Port mapping

Each container sits on its own private network, so nothing outside can reach it by default. `-p 8080:80` tells Docker to forward the server's port 8080 to port 80 inside the container, in the form `HOST:CONTAINER`. `docker port nginx` shows the mapping.

You can see the private network in the logs: requests arrive from `172.17.0.1`, which is the host side of Docker's `docker0` bridge, not from my real IP.

**Something I noticed:** port 8080 was reachable from my laptop even though my ufw firewall only allows 22, 80 and 443. Docker inserts its own iptables rules for published ports, and those are checked before ufw's rules. For a container that shouldn't be public, I'd publish it on localhost only (`-p 127.0.0.1:8080:80`) or filter it through the `DOCKER-USER` chain.

## Logs

The official Nginx image sends its access and error logs to the container's output, and Docker keeps that output:

```bash
docker logs nginx              # everything
docker logs --tail 5 nginx     # last 5 lines
docker logs -f nginx           # follow live, Ctrl+C to stop
```

After a `curl`, the request showed up straight away as an access-log line, e.g. `172.17.0.1 - - [...] "GET / HTTP/1.1" 200 896 "-" "curl/8.18.0"`. The startup messages (`start worker process ...`) are in there too.

## Restart policies

The restart policy tells Docker what to do when a container stops, or when Docker itself restarts, for example after a reboot.

| Policy | What it does |
|---|---|
| `no` | Never restart it (the default) |
| `on-failure[:N]` | Restart only if it crashes (exits with an error), optionally at most N times |
| `always` | Always restart it, even one you stopped by hand, once Docker restarts |
| `unless-stopped` | Like `always`, but respects it if you stopped it yourself |

I went with `unless-stopped`. Nginx comes back after a crash or a reboot, but if I deliberately stop it, it stays stopped.

```bash
docker update --restart unless-stopped nginx
docker inspect --format '{{.HostConfig.RestartPolicy.Name}}' nginx     # unless-stopped
sudo systemctl restart docker
docker ps
```

After restarting Docker, `docker ps` showed the container created "About a minute ago" but up for "1 second". Docker had brought it back on its own. The container logs also showed a fresh set of `start worker process` lines at that moment.
