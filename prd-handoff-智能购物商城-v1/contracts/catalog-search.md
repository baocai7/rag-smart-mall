# Catalog and Search Contract

## Endpoints

- `GET /api/catalog/categories`
- `GET /api/catalog/products?page=1&pageSize=20&categoryId=&brandId=&minPrice=&maxPrice=`
- `GET /api/catalog/products/{productId}`
- `GET /api/search/products?q=&filters=&sort=&page=&pageSize=`

## Response shape

```json
{"items":[{"productId":1,"title":"...","priceDisplay":"...","status":"ON_SALE","version":3}],"page":1,"pageSize":20,"total":0,"traceId":"..."}
```

Search reads ES product alias and returns product IDs; details and checkout read MySQL through catalog services. Public APIs never expose unpublished content or internal inventory fields.
