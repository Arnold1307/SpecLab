# Performance Load Testing

This directory contains a K6 load test script for performance and scalability testing.

## Setup

### Prerequisites

1. **K6 installed** — Download from https://k6.io/docs/getting-started/installation/

2. **Backend running on port 8080** — the script logs in with an account from `LOAD_USERNAME` / `LOAD_PASSWORD` and calls the backend directly
   (in the Docker Compose stack the backend port is not published, so run the backend locally):
   ```bash
   cp .env.example .env   # DB-Zugangsdaten; compose braucht SPECLAB_DB_USER/PASSWORD
   docker compose up -d db
   cd backend && ANTHROPIC_API_KEY=sk-ant-... ./mvnw spring-boot:run
   ```
   Verify backend is available at `http://localhost:8080`

3. **Account** — create one with the bootstrap admin (`SPECLAB_BOOTSTRAP_ADMIN_*`) and pass it to k6: `k6 run -e LOAD_USERNAME=... -e LOAD_PASSWORD=... load-test.js`. The script logs in via `/api/auth/login` (cookie session + CSRF header)

## Running the Load Test

### Basic Run

```bash
k6 run backend/load-test.js
```

### With More Aggressive Load

```bash
k6 run -u 50 -d 5m backend/load-test.js
```
- `-u 50`: 50 concurrent users
- `-d 5m`: Run for 5 minutes

### With HTML Report Output

```bash
k6 run -o html=load-test-report.html backend/load-test.js
```

### With Streaming to Cloud

```bash
k6 cloud backend/load-test.js
```

## Manual CI Run

Workflow `.github/workflows/load-test.yml` (trigger: `workflow_dispatch`, not on pull requests): starts PostgreSQL as a service container, runs the backend with profile `integrated` and a placeholder AI gateway, waits for `/actuator/health/readiness` and runs the script in the `grafana/k6` container. The fresh database has no open tickets, so the AI workshop steps are not reached in this run.

## What Gets Tested

The script simulates real user workflows with concurrent load:

1. **Health Check** — Basic board/overview API calls
2. **Workshop Flow** — Create work item, start workshop, get questions, submit answers
3. **Approval Workflow** — Load board, move items between stages
4. **Read Operations** — Timeline and board queries

Each virtual user cycles through these scenarios with realistic think times (sleep).

## Load Profile

Default ramp-up strategy:
- 0-30s: Ramp up to 10 concurrent users
- 30-90s: Ramp up to 25 concurrent users
- 90-210s: Hold at 25 concurrent users
- 210-240s: Ramp down to 0

Total test duration: 4 minutes with 25 peak concurrent users (~25-50 requests/sec depending on operation complexity)

## Performance Thresholds

Script fails if:
- 95% of requests take > 500ms (p95 latency)
- 99% of requests take > 1000ms (p99 latency)
- Failure rate exceeds 10%

Adjust thresholds in `load-test.js` if needed.

## Key Metrics to Watch

| Metric | Target | Notes |
|--------|--------|-------|
| **Requests/sec** | >20 | Throughput at peak load |
| **p50 latency** | <200ms | Median response time |
| **p95 latency** | <500ms | 95th percentile (tail) |
| **p99 latency** | <1000ms | 99th percentile (tail) |
| **Error rate** | <1% | Success rate under load |
| **Concurrent users** | 25+ | Should handle 25 simultaneous users |

## Expected Findings

### With Virtual Threads Enabled ✅

- Should handle 25-50 concurrent users smoothly
- Latencies stable (not degrading under load)
- Database connection pool not saturating
- AI operation timeouts rarely triggered

### Potential Bottlenecks

1. **AI Operations** — `POST /workshops/{id}/next` may timeout at high concurrency
   - Solution: Increase question-timeout if needed, or use scripted/mock mode
   
2. **Database Connections** — Default pool (10 connections) may exhaust
   - Solution: Increase `spring.datasource.hikari.maximum-pool-size`
   
3. **Workshop State** — Many concurrent workshops may cause contention
   - Monitor: Check database query logs for locks
   
4. **SSE Streaming** — May not scale well if browser connections are slow
   - Monitor: Connection drop rate, incomplete responses

## Running Load Tests with Mock Mode

If AI API calls are rate-limited or timing out:

```bash
k6 run backend/load-test.js
```

There is no scripted provider in the application (startup with any `SPECLAB_AI_PROVIDER` other than `anthropic`
fails fast). For load runs without AI pressure, target the non-AI endpoints; if Claude calls time out, raise the
timeout settings in `application.yml` (see below) instead.

## Interpreting Results

### Good Results
```
✓ http_req_duration: avg=150ms, p(95)=320ms, p(99)=580ms
✓ http_req_failed: rate=0.5%
✓ vus: 25 concurrent users sustained
```
→ System is performing well under load, virtual threads are working effectively

### Warning Signs
```
✗ http_req_duration: avg=800ms, p(95)=2000ms, p(99)=5000ms
✗ http_req_failed: rate=5%
✗ vus: drops below target mid-test
```
→ Bottleneck detected, investigate database/AI operations

## Next Steps After Load Testing

1. **Baseline documented** — Use as reference for future changes
2. **Bottleneck identified** — Tune configuration or add caching/optimization
3. **Regression testing** — Re-run after performance improvements to verify gains
4. **CI/CD integration** — Consider adding load test to continuous integration pipeline (optional)

## Example Commands

```bash
# Quick 2-min baseline test
k6 run -d 2m backend/load-test.js

# Heavy load test (50 users, 5 min)
k6 run -u 50 -d 5m -o json=results.json backend/load-test.js

# Stress test (find breaking point)
k6 run -u 100 -d 3m backend/load-test.js

# With detailed browser debugging
k6 run --vus 5 --duration 30s --log-output=stdout backend/load-test.js
```

## Troubleshooting

**"Connection refused" errors**
- Verify backend is running: `curl http://localhost:8080/v3/api-docs`
- Check docker-compose logs: `docker-compose logs backend`

**"Timeout" errors on workshop operations**
- AI API calls may be timing out → use scripted mode
- Increase `speclab.ai.question-timeout` in application.yml

**"Too many open files" errors**
- Increase OS file descriptor limit: `ulimit -n 8192`
- Or reduce concurrent users in load test script

**High error rates**
- Check backend logs for exceptions
- Check database connection pool size

## Performance Tuning Recommendations

Based on load test results, consider:

1. **Connection Pool** — If bottleneck detected:
   ```yaml
   spring:
     datasource:
       hikari:
         maximum-pool-size: 20
         minimum-idle: 5
   ```

2. **AI Timeout** — If spec generation fails under load:
   ```yaml
   speclab:
     ai:
       spec-timeout: 180s
   ```

3. **Virtual Threads** — Already enabled, verify with:
   ```bash
   jcmd $(jps | grep SpecLab | cut -d' ' -f1) VM.log level=info
   ```

4. **Caching** — Consider adding Spring Cache for:
   - Board queries (read-heavy)
   - Ticket lookups
   - Persona data
