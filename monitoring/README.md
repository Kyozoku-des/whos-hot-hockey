# Monitoring

Production monitoring: traffic, CPU and memory, failures, and alerts when the
site is down. It runs on **Grafana Cloud** (free tier). One small agent on the server,
[Grafana Alloy](https://grafana.com/docs/alloy/latest/), ships everything there; dashboards,
alert rules and uptime checks live in Grafana Cloud and are defined as Terraform in
[`infra/monitoring`](../infra/monitoring/README.md).

```
                 ┌──────────── VPS (docker compose --profile prod) ────────────┐
  visitors ──▶   │ caddy ─▶ frontend (nginx) ─▶ backend-api ──┐                │
                 │   │ :2019 metrics      :8081 actuator ─────┤                │
                 │   │                    data-job ── OTLP ───┤                │
                 │   └── logs (stdout) ───────────────────────┼─▶ alloy ───────┼──▶ Grafana Cloud
                 │            host metrics + docker-monitor ──┘                │    (metrics, logs,
                 └─────────────────────────────────────────────────────────────┘     alerts, uptime)
```

## What is collected

| Need | Source | Where to look |
|---|---|---|
| Traffic | Caddy request metrics (`caddy_http_requests_total`, status codes, latency) and Caddy access logs (paths, referrers) | Metrics and Loki |
| CPU, memory, disk | Host: `node_*` (CPU, memory, swap, load, filesystem, disk IO, pressure). Containers: `container_*` per Compose `project` and `service` (CPU, memory, restarts, OOM) | Metrics |
| App health | API: JVM memory, GC, HTTP requests by endpoint and status, DB pool (`/actuator/prometheus` on the unpublished management port 8081). Data job: ingestion metrics pushed over OTLP (`ingestion_*`, `nhl_api_*`, freshness via `ingestion_last_success`) | Metrics |
| Failures | Every container's logs with `project`, `service` and `level` labels; Java stack traces kept as one entry. HTTP 5xx rates, NHL API errors, skipped/deferred ingestion records | Loki and metrics |
| Down / crucial failures | Grafana Cloud uptime checks from outside the server, plus alert rules on the data above | Alerting |

Uptime checks have to run outside the server: a server that is down can't report it.

Everything is labelled `environment="prod"`; container metrics and logs also carry the
Compose `project` (`whos-hot-hockey` in production), so a second stack on the same machine
stays separate. Host and container metrics are filtered in
`alloy/config.alloy` to what is used, to stay well inside the free tier (10k metric series,
50 GB logs, 14-day retention).

## Setup

### 1. Grafana Cloud stack

1. Create a free account at [grafana.com](https://grafana.com) and a stack in an **EU** region.
2. Under **My Account → stack → Prometheus → Details**, note the remote write URL and the
   username (a number). Do the same under **Loki**.
3. Under **Access Policies**, create a policy with `metrics:write` and `logs:write` for the
   stack, and a token for it.

### 2. Server `.env`

Add to the server's `.env` next to `compose.yaml` (see `.env.example`):

```
METRICS_PUSH_ENABLED=true
GRAFANA_CLOUD_PROMETHEUS_URL=https://prometheus-prod-xx-prod-eu-west-x.grafana.net/api/prom/push
GRAFANA_CLOUD_PROMETHEUS_USER=123456
GRAFANA_CLOUD_LOKI_URL=https://logs-prod-xxx.grafana.net/loki/api/v1/push
GRAFANA_CLOUD_LOKI_USER=654321
GRAFANA_CLOUD_API_TOKEN=glc_...
```

The token is a secret: keep it with the other server secrets, never in the repository.
Provisioning and deploys place the `.env`; the agent is part of the `prod`
profile, so `docker compose --profile prod up -d` starts it with everything else.

### 3. Caddy

`caddy/Caddyfile` serves metrics on the internal port 2019 (not published by
compose; the admin API is off so it doesn't take that port) and logs requests as JSON
to stdout.

## Docker access

Only `docker-monitor` mounts the host Docker socket. Treat this small service as
host-privileged. It has no network interface outside its own namespace and serves
a Unix socket on a volume shared only with Alloy. Its read-only filesystem and
dropped capabilities are additional safeguards. Docker socket access itself still
grants control of the host.

The reader constructs its own GET requests, filters containers by Compose project,
and returns selected fields for discovery and cAdvisor. It omits environment
variables, commands, mount lists and arbitrary labels. Alloy can still read this
project's stdout and stderr. Keep secrets out of logs. Alloy does not mount the
host root, process tree, Docker layers, volumes or containerd socket. cAdvisor
reads only overlay2 mount ID metadata under Docker's layerdb/mounts. Check the
Docker storage driver and data root before rollout.

After a release verify the new GHCR image can be pulled and compare the reported
root disk size and free space with the host. A host with a separate /etc filesystem
needs a different read-only directory on its root filesystem.

## Checking it works

- On the server: `docker compose --profile prod logs alloy` shows only warnings or errors;
  an empty log means it is shipping.
- In Grafana Cloud **Explore**:
  - Metrics: `up{environment="prod"}` lists the scraped jobs `whos-hot-hockey-api`, `host`, `containers`
    and `caddy` with value 1.
  - Data job: it pushes rather than being scraped, so it has no `up` series. Check
    `{job="whos-hot-hockey-data-job"}`, or `time() - ingestion_last_success` for seconds since each
    ingestion mode last succeeded.
  - Logs: `{environment="prod", service="backend-api"}`; errors only: add `level="error"`.

## Local testing

The agent is not started by a plain `docker compose up`. To try it locally without
Grafana Cloud, `compose.local-test.yaml` runs the `prod` profile with a local Prometheus
and Loki in their place, under its own project name and ports. The commands to start,
inspect and clean up are at the top of that file.

## Resource use

Alloy is capped at 300 MB (`mem_limit`) and typically uses 100–150 MB. Scrapes run every
60 s and the data job pushes every minute.
