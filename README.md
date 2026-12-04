# Internship Technical Assessment 2027

**Abhinav Ram** · [abhinavramsv](https://github.com/abhinavramsv)

[![CI](https://github.com/abhinavramsv/internship-assessment-2027/actions/workflows/ci.yml/badge.svg)](https://github.com/abhinavramsv/internship-assessment-2027/actions/workflows/ci.yml)

**Demo video:** [Walkthrough of all three assessments]: https://drive.google.com/file/d/1-0BvjTSyYnHuCzAklfuFG7yKxrbhOrqi/view?usp=drivesdk

My submissions for all three assessments, one folder each. Every folder has its own README with setup steps, how to run it, results and screenshots.

## At a glance

| Assessment | What it is | Stack | Proof it works |
|---|---|---|---|
| [Java Banking POC](java-banking-poc/) | Two Spring Boot services: a gateway that checks and routes transactions, and a card service that validates the PIN and updates the balance. Web UI for a Super Admin and for customers | Java 17+, Spring Boot 3.3, Spring Security, H2, Thymeleaf | 11/11 tests pass, UI screenshots |
| [Go Transaction Engine](golang-transaction-engine/) | A REST API that validates cards, PINs and amounts, updates balances safely under concurrent requests, and logs every attempt | Go 1.22+, standard library only | 15 unit tests pass with the race detector, 13 API cases scripted for Linux and Windows |
| [Infra / DevOps](infra-devops/) | An Ubuntu server set up like a small production box: hardening, Nginx, Prometheus/Grafana monitoring with alerts, two real troubleshooting incidents, a health-check script, Docker | Ubuntu 26.04, ufw, Nginx, Prometheus, Grafana, Docker | 23 screenshots and command outputs for every requirement |

## Highlights

- **Security in the Java app:** PINs stored as SHA-256 hashes, card numbers encrypted with AES-256-GCM and masked on screen, role-based login with BCrypt passwords.
- **Concurrency in the Go engine:** 50 simultaneous withdrawals always leave the correct balance. Without the lock, the race detector catches the bug immediately.
- **Troubleshooting on the server:** I broke the site twice on purpose (a config typo and a firewall rule) and documented how "connection refused" and "timed out" point to different causes.
- **CI on every push:** the Go tests with the race detector, `mvn test` for both Java services, and checks on the infra scripts and Prometheus rules.

## Run it quickly

```bash
# Go (port 8080)
cd golang-transaction-engine
go run main.go
# in another terminal: bash test.sh   (or test.ps1 on Windows)
go test -race ./...

# Java: start System 2 first, then System 1
cd java-banking-poc/system2-card-service && mvn spring-boot:run
cd java-banking-poc/system1-gateway && mvn spring-boot:run
# open http://localhost:8081 and log in as admin/admin123 or john/john123
```

The infra work ran on a VM, so that folder holds the configs, scripts, outputs and screenshots rather than something to run. Start with [infra-devops/README.md](infra-devops/README.md).

## Repository layout

```
internship-assessment-2027/
├── java-banking-poc/            system1-gateway, system2-card-service, screenshots
├── golang-transaction-engine/   main.go, main_test.go, test scripts, Postman collection
├── infra-devops/                configs, scripts, docs, outputs, screenshots
└── .github/workflows/ci.yml     tests and checks on every push
```
