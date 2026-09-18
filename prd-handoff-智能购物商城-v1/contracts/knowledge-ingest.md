# Knowledge Ingest Contract

## Endpoints

- `POST /api/admin/knowledge/sources`
- `POST /api/admin/knowledge/sources/{sourceId}/versions`
- `GET /api/admin/knowledge/jobs/{jobId}`
- `POST /api/admin/knowledge/versions/{versionId}/publish`
- `POST /api/admin/knowledge/versions/{versionId}/rollback`

## Pipeline

`UPLOAD -> PARSE -> SPLIT -> EMBED -> WRITE_ES -> VERIFY -> ACTIVE|FAILED`.

Original files go to MinIO. Each chunk stores source, page, version, hash and ES document ID. Embedding API failures are retryable; a failed or draft version is excluded from retrieval. Alias switching requires count/hash verification and an audit record.
