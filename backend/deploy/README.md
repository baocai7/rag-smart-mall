# Deployment Baseline

The Compose file currently starts only the two empty backend processes. MySQL,
Redis, Elasticsearch, MinIO, external Chat/Embedding API credentials, and their
adapters are intentionally deferred until the corresponding infrastructure is
implemented. This baseline does not run or depend on Ollama.

```bash
cp env.example .env
docker compose up --build
```

Do not use the local MCP network binding or unauthenticated protocol endpoints
as a production security configuration.
