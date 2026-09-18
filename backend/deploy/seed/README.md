# DB-08 demo seed

The canonical schema seed (`V2__reference_seed.sql`) contains platform dictionaries, users, roles, permissions, configuration, model placeholders, prompts, and MCP tool definitions. It intentionally does not claim to be the business demo dataset.

The DB-08 demo seed still has to be created as a separate, non-production DML package. It must be idempotent and cover:

- 12 SPUs with multiple SKUs, media, three sellable SKUs, one disabled SKU, and one out-of-stock inventory row;
- cart and address examples;
- six order states, mock payment outcomes, inventory reservations, shipments, and events;
- one knowledge source with three versions, including one FAILED version and one ACTIVE version;
- AI sessions, ordered messages, citations, traces, retrieval hits, and the initial evaluation set.

Do not put this data into `V1` or `V2`, and do not enable it from the production profile. Fixed IDs and business numbers must be documented with the seed so UI evidence can be traced back to MySQL.
