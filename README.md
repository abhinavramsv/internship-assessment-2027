# Internship Technical Assessment 2027

**Abhinav Ram**

[![CI](https://github.com/abhinavramsv/internship-assessment-2027/actions/workflows/ci.yml/badge.svg)](https://github.com/abhinavramsv/internship-assessment-2027/actions/workflows/ci.yml)

This repository has my submissions for all three technical assessments, one per folder. Each folder has its own README with setup steps, how to run it, and example requests.

**Demo video:** [Walkthrough of all three assessments] https://drive.google.com/file/d/1-0BvjTSyYnHuCzAklfuFG7yKxrbhOrqi/view?usp=sharing

## [java-banking-poc](java-banking-poc/)

A small banking system made of two Spring Boot services. The first accepts transactions, checks them and routes Visa cards (starting with 4) to the second. The second validates the card and PIN and updates the balance. PINs are stored as SHA-256 hashes and card numbers are stored encrypted. There's a web UI where a Super Admin sees every transaction and a customer sees their own balance and history and can top up. All 11 tests pass.

Java 17+, Spring Boot 3.3, Spring Security, H2, Thymeleaf.

## [golang-transaction-engine](golang-transaction-engine/)

A card transaction engine written with only Go's standard library. It validates the card, status, PIN, type and amount, updates balances held in memory, logs every attempt (including failed ones), and has endpoints for balance and history. A mutex keeps balances correct when requests arrive at the same time.

Go 1.22+.

## [infra-devops](infra-devops/)

An Ubuntu server I set up in a VM and treated like a small production box. I hardened SSH and the firewall, hosted a site with Nginx, set up monitoring and alerting with Node Exporter, Prometheus and Grafana, worked through two outages I caused on purpose, wrote a health-check script, and ran Nginx in Docker. Screenshots and command outputs for every requirement are included.

## Continuous integration

Every push runs a GitHub Actions workflow (`.github/workflows/ci.yml`) that:

- runs `go vet` and the Go unit tests with the race detector on,
- runs `mvn test` for both Java services,
- checks the infra shell scripts for syntax errors and validates the Prometheus config and alert rules with `promtool`.

The badge at the top shows whether the latest run passed.

## Running things quickly

```bash
# Go (port 8080)
cd golang-transaction-engine
go run main.go
# then, in another terminal: bash test.sh   (or test.ps1 on Windows)

# Java: start System 2 first, then System 1
cd java-banking-poc/system2-card-service && mvn spring-boot:run
cd java-banking-poc/system1-gateway && mvn spring-boot:run
# open http://localhost:8081 and log in as admin/admin123 or john/john123
```

The infra work ran on a VM, so that folder is documentation, configs, scripts, outputs and screenshots rather than something you run directly. Start with [infra-devops/README.md](infra-devops/README.md).
