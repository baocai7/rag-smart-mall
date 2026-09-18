# Recommendation Contract

## Endpoints

- `POST /api/recommend/guide/chat` (SSE; slots, follow-up or Top-3 recommendations)
- `POST /api/recommend/guide/reset`
- `GET /api/recommend/home`
- `POST /api/recommend/track`

## Guide behavior

Extract `category`, `budgetMin`, `budgetMax`, `scenario`, `specs` and `excludeBrands`. Persist recent context in Redis. Ask at most 1-2 discriminating questions per round and stop after 5 rounds. Final recommendations include product IDs, reasons, evidence citations and source type.

## ItemCF behavior

Use weighted VIEW/CART/BUY behavior from a 90-day window to create item co-occurrence similarities. Online results filter purchased and unavailable items; cold-start users are filled with ES vector candidates. The recommendation response identifies `AI_GUIDE`, `ITEM_CF` or `VECTOR_FALLBACK` as source.
