
# Dashboard API Contract

## Base URL

`/api/v1/dashboard`

All endpoints use `GET` requests and require an authenticated request with a valid Bearer JWT. Summary values use safe zero defaults when there is no matching data. The low-stock and recent-activity endpoints return an empty array when there are no matching records.

## Authentication, Authorization, and Errors

The endpoints are protected by the application-wide Spring Security rule. Any authenticated application role, including `ADMIN`, may read dashboard data.

The current security chain does not configure a separate REST authentication entry point. Missing, invalid, or expired JWTs are rejected as `403 Forbidden` (verified with the dashboard MVC security test).

The endpoints have no request parameters or dashboard-specific validation errors. A database or unexpected server failure is returned as `500 Internal Server Error`; its error body is not a dashboard-specific contract.

## 1. Dashboard Summary

**Endpoint:** `GET /api/v1/dashboard/summary`

**Success:** `200 OK`

### Response Example

```json
{
  "todaySales": 12500.00,
  "monthlySales": 185000.00,
  "purchaseSummary": 27500.00,
  "totalProducts": 150,
  "lowStockCount": 4
}
```

| Field | Type | Description |
|---|---|---|
| todaySales | BigDecimal | Sum of today's completed sales; zero when there are none |
| monthlySales | BigDecimal | Sum of completed sales in the current calendar month; zero when there are none |
| purchaseSummary | BigDecimal | Sum of all received purchase totals; zero when there are none |
| totalProducts | Long | Count of all product records |
| lowStockCount | Long | Count of active products with a configured reorder level and quantity at or below it |

## 2. Low Stock Alerts

**Endpoint:** `GET /api/v1/dashboard/low-stock`

**Success:** `200 OK`

Returns an array ordered by severity (out of stock, below reorder level, at reorder level), then product name. Inactive products and products without a configured reorder level are excluded. An empty result is `200 OK` with `[]`.

### Response Example

```json
[
  {
    "productId": 18,
    "productName": "Brake Shoe Set",
    "sku": "BRK-018",
    "currentQuantity": 0,
    "reorderLevel": 5,
    "alertStatus": "OUT_OF_STOCK"
  },
  {
    "productId": 27,
    "productName": "Oil Filter",
    "sku": "FLT-027",
    "currentQuantity": 5,
    "reorderLevel": 5,
    "alertStatus": "REORDER_LEVEL"
  }
]
```

| Field | Type | Description |
|---|---|---|
| productId | Long | Product identifier |
| productName | String | Product name |
| sku | String | Product code |
| currentQuantity | Integer | Current inventory quantity |
| reorderLevel | Integer | Configured reorder threshold |
| alertStatus | String | `OUT_OF_STOCK`, `LOW_STOCK`, or `REORDER_LEVEL` |

## 3. Recent Activity

**Endpoint:** `GET /api/v1/dashboard/recent-activity`

**Success:** `200 OK`

Returns up to 10 combined sales, purchase, and stock-movement records, ordered newest first by activity date, then source ID descending, then activity type ascending for deterministic ties. Each source contributes at most its own newest 10 candidates before the combined top 10 is selected. The `id` is the source record ID and is not necessarily globally unique across activity types. Stock movements have no monetary amount, so their `amount` is `null`. An empty result is `200 OK` with `[]`.

### Response Example

```json
[
  {
    "id": 25,
    "activityType": "SALE",
    "referenceNumber": "SAL-025",
    "description": "Sale status: COMPLETED",
    "amount": 12500.00,
    "activityDate": "2026-11-21T08:30:00Z"
  },
  {
    "id": 41,
    "activityType": "PURCHASE",
    "referenceNumber": "PUR-041",
    "description": "Purchase status: RECEIVED",
    "amount": 27500.00,
    "activityDate": "2026-11-21T08:15:00Z"
  },
  {
    "id": 92,
    "activityType": "STOCK_MOVEMENT",
    "referenceNumber": "PURCHASE #41",
    "description": "PURCHASE_RECEIVE: Purchase receipt",
    "amount": null,
    "activityDate": "2026-11-21T08:10:00Z"
  }
]
```

| Field | Type | Description |
|---|---|---|
| id | Long | Activity identifier |
| activityType | String | `SALE`, `PURCHASE`, or `STOCK_MOVEMENT` |
| referenceNumber | String | Sale/purchase number or stock movement reference |
| description | String | Activity status or movement reason |
| amount | BigDecimal / null | Sale or purchase total; `null` for stock movements |
| activityDate | Instant | Activity date and time |

## Current Implementation Status

| Feature | Status |
|---|---|
| Today's completed sales total | Available |
| Current month's completed sales total | Available |
| Total product count | Available |
| Received purchase total | Available |
| Low-stock count and alerts | Available |
| Recent sales, purchases, and stock movements | Available |

## Dependencies

Purchase and inventory data are read from their existing module-owned database tables. Their migrations belong to their respective modules and are not modified by Member 9.

**Module:** Member 9 - Dashboard & Alerts API
