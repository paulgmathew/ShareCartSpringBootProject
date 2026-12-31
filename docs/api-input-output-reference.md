# ShareCart API Input/Output Reference

## Purpose

This document lists all current API calls with:

1. Auth requirement
2. Request input
3. Response output
4. Common errors

Base URL:

- Android emulator: http://10.0.2.2:8080/api/v1
- iOS simulator: http://127.0.0.1:8080/api/v1
- Flutter web (same machine): http://localhost:8080/api/v1
- Physical device: http://<your-local-ip>:8080/api/v1

---

## Authentication Rules

Public endpoints:

1. POST /api/v1/auth/register
2. POST /api/v1/auth/register/complete
3. GET /api/v1/auth/verify-email?token=<token>
4. POST /api/v1/auth/verify-email
5. POST /api/v1/auth/resend-verification
6. POST /api/v1/auth/login
7. GET /api/v1/invites/{token}

Protected endpoints:

All other HTTP endpoints require header:

Authorization: Bearer <token>

Owner-only destructive endpoint:

- `DELETE /api/v1/lists/{id}` removes the list, its items, memberships, and invite tokens.

Password reset endpoints are public and use generic request responses:

- `POST /api/v1/auth/forgot-password`
- `POST /api/v1/auth/verify-reset-code`
- `GET /api/v1/auth/reset-password?token={token}`
- `POST /api/v1/auth/reset-password`

WebSocket auth note:

1. HTTP handshake endpoint /ws is public
2. STOMP CONNECT must include Authorization: Bearer <token>

---

## Realtime Channel (WebSocket + STOMP)

WebSocket endpoint:

- ws://<host>/ws

STOMP CONNECT header (required):

- Authorization: Bearer <token>

Topic pattern:

- /topic/lists/{listId}

Subscription rule:

- user must be owner/member of {listId}; otherwise subscription is rejected

Event payload model:

```json
{
  "eventType": "ITEM_ADDED | ITEM_UPDATED | ITEM_DELETED",
  "listId": "uuid",
  "item": {
    "id": "uuid",
    "listId": "uuid",
    "name": "string",
    "quantity": "string or null",
    "isCompleted": "boolean",
    "category": "string or null",
    "createdBy": "uuid or null",
    "createdAt": "ISO local datetime",
    "updatedAt": "ISO local datetime"
  },
  "occurredAt": "ISO instant"
}
```

Realtime scope note:

1. only item events are published in realtime (ITEM_ADDED, ITEM_UPDATED, ITEM_DELETED)
2. invite actions do not produce notification events

---

## 1) Register

Endpoint:

POST /api/v1/auth/register

Auth:

No

Request body:

```json
{
  "email": "paul@example.com",
  "name": "Paul"
}
```

Validation:

1. email: required, valid email
2. name: optional

Success:

1. Status: 201 Created
2. Body:

```json
{
  "message": "Check your email to verify your account.",
  "email": "paul@example.com",
  "emailVerified": false,
  "completionToken": null
}
```

Common errors:

1. 400 Bad Request (validation)
2. 409 Conflict (verified email already registered, or resend cooldown active)

---

## 2) Verify Email

Endpoint:

GET /api/v1/auth/verify-email?token={token}

Auth:

No

Query params:

1. token: required verification token from email link

Request body:

None

Success:

1. Status: 200 OK
2. Body:

```json
{
  "message": "Email verified. Set your password to finish creating the account.",
  "email": "paul@example.com",
  "emailVerified": true,
  "completionToken": "short-lived-token"
}
```

Common errors:

1. 400 Bad Request (missing/invalid token)
2. 409 Conflict (token expired)

---

## 3) Verify Email With Code

`POST /api/v1/auth/verify-email`

```json
{
  "email": "paul@example.com",
  "code": "483921"
}
```

Success returns the same shape as token verification, including `completionToken`.

Codes expire after 10 minutes and permit at most 5 incorrect attempts.

---

## 4) Complete Registration

`POST /api/v1/auth/register/complete`

```json
{
  "completionToken": "short-lived-token",
  "password": "SecurePassword123"
}
```

Success returns the standard authenticated response and the pending registration is deleted:

```json
{
  "token": "jwt",
  "tokenType": "Bearer",
  "userId": "uuid",
  "email": "paul@example.com",
  "name": "Paul"
}
```

---

## 5) Resend Verification Email

Endpoint:

POST /api/v1/auth/resend-verification

Auth:

No

Request body:

```json
{
  "email": "paul@example.com"
}
```

Success:

1. Status: 200 OK
2. Body:

```json
{
  "message": "Verification email sent. Please check your inbox.",
  "email": "paul@example.com",
  "emailVerified": false
}
```

Common errors:

1. 400 Bad Request (validation/email not found)

---

## 6) Login

Endpoint:

POST /api/v1/auth/login

Auth:

No

Request body:

```json
{
  "email": "paul@example.com",
  "password": "password123"
}
```

Validation:

1. email: required, valid email
2. password: required

Success:

1. Status: 200 OK
2. Body:

```json
{
  "token": "eyJ...",
  "tokenType": "Bearer",
  "userId": "11111111-1111-1111-1111-111111111111",
  "email": "paul@example.com",
  "name": "Paul"
}
```

Common errors:

1. 400 Bad Request (validation)
2. 401 Unauthorized (invalid email or password)
3. 409 Conflict (email not verified)

---

## 5) Get My Lists

Endpoint:

GET /api/v1/lists/me

Auth:

Yes

Request body:

None

Success:

1. Status: 200 OK
2. Body: array of MyListResponse

```json
[
  {
    "id": "22222222-2222-2222-2222-222222222222",
    "name": "Weekend Groceries",
    "ownerId": "11111111-1111-1111-1111-111111111111",
    "ownerName": "Paul",
    "memberRole": "OWNER",
    "createdAt": "2026-03-22T22:00:00",
    "updatedAt": "2026-03-22T22:10:00"
  }
]
```

Field notes:

1. memberRole is the current user role in that list (OWNER or MEMBER)
2. includes lists user owns and lists user joined

Common errors:

1. 403 Forbidden (missing/invalid/expired token)

---

## 6) Create List

Endpoint:

POST /api/v1/lists

Auth:

Yes

Request body:

```json
{
  "name": "Weekend Groceries"
}
```

Validation:

1. name: required, not blank

Important behavior:

1. ownerId is not accepted from client
2. backend derives owner from JWT user
3. backend auto-adds owner as OWNER member

Success:

1. Status: 201 Created
2. Body: ShoppingListResponse
3. Header: Location: /api/v1/lists/{id}

```json
{
  "id": "22222222-2222-2222-2222-222222222222",
  "name": "Weekend Groceries",
  "ownerId": "11111111-1111-1111-1111-111111111111",
  "ownerName": "Paul",
  "items": [],
  "members": [
    {
      "userId": "11111111-1111-1111-1111-111111111111",
      "name": "Paul",
      "email": "paul@example.com",
      "role": "OWNER",
      "joinedAt": "2026-03-22T22:00:00"
    }
  ],
  "createdAt": "2026-03-22T22:00:00",
  "updatedAt": "2026-03-22T22:00:00"
}
```

Common errors:

1. 400 Bad Request (validation)
2. 403 Forbidden (missing/invalid/expired token)

---

## 5) Get List By ID

Endpoint:

GET /api/v1/lists/{id}

Auth:

Yes

Path params:

1. id: UUID (list id)

Request body:

None

Success:

1. Status: 200 OK
2. Body: ShoppingListResponse

```json
{
  "id": "22222222-2222-2222-2222-222222222222",
  "name": "Weekend Groceries",
  "ownerId": "11111111-1111-1111-1111-111111111111",
  "ownerName": "Paul",
  "items": [
    {
      "id": "44444444-4444-4444-4444-444444444444",
      "listId": "22222222-2222-2222-2222-222222222222",
      "name": "Milk",
      "quantity": "2",
      "isCompleted": false,
      "category": "Dairy",
      "createdBy": "11111111-1111-1111-1111-111111111111",
      "createdAt": "2026-03-22T22:05:00",
      "updatedAt": "2026-03-22T22:05:00"
    }
  ],
  "members": [
    {
      "userId": "11111111-1111-1111-1111-111111111111",
      "name": "Paul",
      "email": "paul@example.com",
      "role": "OWNER",
      "joinedAt": "2026-03-22T22:00:00"
    }
  ],
  "createdAt": "2026-03-22T22:00:00",
  "updatedAt": "2026-03-22T22:10:00"
}
```

Common errors:

1. 403 Forbidden (missing/invalid/expired token)
2. 404 Not Found (list id not found)

---

## 6) Invite User To List

Endpoint:

POST /api/v1/lists/{id}/invite

Auth:

Yes

Path params:

1. id: UUID (list id)

Request body:

```json
{
  "userId": "33333333-3333-3333-3333-333333333333",
  "role": "MEMBER"
}
```

Validation:

1. userId: required
2. role: optional (defaults to MEMBER if null/blank)

Important behavior:

1. this endpoint directly adds the target user to the list_members table (no pending invite request state)
2. no notification (push/email/realtime) is emitted by this endpoint

Success:

1. Status: 200 OK
2. Body: empty

Common errors:

1. 403 Forbidden (missing/invalid/expired token)
2. 404 Not Found (list/user not found)
3. 409 Conflict (user already member)

---

## 7) Add Item To List

Endpoint:

POST /api/v1/lists/{listId}/items

Auth:

Yes

Path params:

1. listId: UUID

Request body:

```json
{
  "name": "Milk",
  "quantity": "2",
  "category": "Dairy",
  "createdBy": "11111111-1111-1111-1111-111111111111"
}
```

Validation:

1. name: required, not blank
2. quantity: optional
3. category: optional
4. createdBy: optional UUID

Success:

1. Status: 201 Created
2. Body: ItemResponse
3. Header: Location: /api/v1/items/{id}

```json
{
  "id": "44444444-4444-4444-4444-444444444444",
  "listId": "22222222-2222-2222-2222-222222222222",
  "name": "Milk",
  "quantity": "2",
  "isCompleted": false,
  "category": "Dairy",
  "createdBy": "11111111-1111-1111-1111-111111111111",
  "createdAt": "2026-03-22T22:05:00",
  "updatedAt": "2026-03-22T22:05:00"
}
```

Common errors:

1. 400 Bad Request (validation)
2. 403 Forbidden (missing/invalid/expired token)
3. 404 Not Found (list/user not found)

---

## 8) Update Item

Endpoint:

PUT /api/v1/items/{id}

Auth:

Yes

Path params:

1. id: UUID (item id)

Request body:

```json
{
  "name": "Milk",
  "quantity": "3",
  "isCompleted": true,
  "category": "Dairy"
}
```

Field behavior:

1. all request fields are optional
2. backend updates only provided fields

Success:

1. Status: 200 OK
2. Body: ItemResponse

```json
{
  "id": "44444444-4444-4444-4444-444444444444",
  "listId": "22222222-2222-2222-2222-222222222222",
  "name": "Milk",
  "quantity": "3",
  "isCompleted": true,
  "category": "Dairy",
  "createdBy": "11111111-1111-1111-1111-111111111111",
  "createdAt": "2026-03-22T22:05:00",
  "updatedAt": "2026-03-22T22:06:00"
}
```

Common errors:

1. 403 Forbidden (missing/invalid/expired token)
2. 404 Not Found (item id not found)

---

## 9) Delete Item

Endpoint:

DELETE /api/v1/items/{id}

Auth:

Yes

Path params:

1. id: UUID (item id)

Request body:

None

Success:

1. Status: 204 No Content
2. Body: empty

Common errors:

1. 403 Forbidden (missing/invalid/expired token)
2. 404 Not Found (item id not found)

---

## 10) Generate Invite Link

Endpoint:

POST /api/v1/lists/{listId}/invite-link

Auth:

Yes

Path params:

1. listId: UUID

Request body:

None

Important behavior:

1. Only the list OWNER can generate an invite link
2. Link expires after 24 hours
3. Base URL configured via APP_INVITE_BASE_URL env var (default: https://sharecart.app/invite)

Success:

1. Status: 200 OK
2. Body:

```json
{
  "inviteUrl": "https://sharecart.app/invite/abc123def456..."
}
```

Common errors:

1. 403 Forbidden (caller is not the list owner, or missing/invalid token)
2. 404 Not Found (list not found)

---

## 11) Accept Invite Link

Endpoint:

POST /api/v1/invites/{token}/accept

Auth:

Yes

Path params:

1. token: String (invite token from the link)

Request body:

None

Important behavior:

1. link can be accepted by multiple different users until expiry (token is marked used internally but not blocked for future accepts)

Success:

1. Status: 200 OK
2. Body:

```json
{
  "listId": "22222222-2222-2222-2222-222222222222",
  "message": "Joined successfully"
}
```

Common errors:

1. 400 Bad Request (invite link has expired)
2. 403 Forbidden (missing/invalid/expired JWT token)
3. 404 Not Found (invite token not found or invalid)
4. 409 Conflict (user is already a member of this list)

---

## 12) Preview Invite Link

Endpoint:

GET /api/v1/invites/{token}

Auth:

No

Path params:

1. token: String (invite token from the link)

Request body:

None

Important behavior:

1. Public endpoint — no JWT required
2. Use this to show the list name and owner before the user decides to accept

Success:

1. Status: 200 OK
2. Body:

```json
{
  "listName": "Weekend Groceries",
  "ownerName": "Paul"
}
```

Common errors:

1. 404 Not Found (invite token not found or invalid)

---

## 13) Find Nearby Stores

Endpoint:

GET /api/v1/stores/nearby?lat={latitude}&lon={longitude}

Auth:

Yes

Query params:

1. lat: Double (required)
2. lon: Double (required)

Request body:

None

Important behavior:

1. backend first applies a bounding-box search
2. backend then computes exact distance using Haversine in Java
3. results are sorted by distance and limited to top 10

Success:

1. Status: 200 OK
2. Body: array of NearbyStoreResponse

```json
[
  {
    "store": {
      "id": "77777777-7777-7777-7777-777777777777",
      "name": "Walmart",
      "address": "123 Main St",
      "latitude": 32.99,
      "longitude": -96.70,
      "createdAt": "2026-04-21T10:00:00"
    },
    "distanceMeters": 85.24
  }
]
```

Common errors:

1. 400 Bad Request (missing lat/lon)
2. 403 Forbidden (missing/invalid/expired token)

---

## 14) Create Store

Endpoint:

POST /api/v1/stores

Auth:

Yes

Request body:

```json
{
  "name": "Walmart",
  "address": "123 Main St",
  "latitude": 32.99,
  "longitude": -96.70
}
```

Validation:

1. name: required
2. latitude: required
3. longitude: required

Important behavior:

1. if an existing store has the same name and is within 200m, backend returns that store
2. otherwise backend creates a new store row

Success:

1. Status: 201 Created
2. Body: StoreResponse

Common errors:

1. 400 Bad Request (validation)
2. 403 Forbidden (missing/invalid/expired token)

---

## 15) Create Price Capture

Endpoint:

POST /api/v1/prices/capture

Auth:

Yes

Request body:

```json
{
  "rawText": "Milk 1L $3.49",
  "imageUrl": "https://example.com/receipt-1.jpg",
  "latitude": 32.99,
  "longitude": -96.70
}
```

Validation:

1. latitude: required
2. longitude: required

Important behavior:

1. created_by/user_id is derived from JWT principal
2. capture is stored in price_captures

Success:

1. Status: 201 Created
2. Body: CreatePriceCaptureResponse

```json
{
  "captureId": "88888888-8888-8888-8888-888888888888"
}
```

Common errors:

1. 400 Bad Request (validation)
2. 403 Forbidden (missing/invalid/expired token)

---

## 15.1) Canonical Item Catalog

### Create Canonical Item

Endpoint:

POST /api/v1/catalog/items

Auth:

Yes

Request body:

```json
{
  "name": "Milk",
  "description": "Any 1L milk product"
}
```

Validation:

1. name: required, not blank
2. description: optional

Success:

1. Status: 201 Created
2. Body: CanonicalItemResponse

Common errors:

1. 400 Bad Request (validation)
2. 403 Forbidden (missing/invalid/expired token)

### List Canonical Items

Endpoint:

GET /api/v1/catalog/items?query={optionalSearch}

Auth:

Yes

Query params:

1. query: optional string used to filter canonical items by normalized name

Success:

1. Status: 200 OK
2. Body: array of CanonicalItemResponse

Behavior:

1. if query is omitted/blank, all canonical items are returned
2. if provided, backend normalizes the query and filters by normalized name

### Get Canonical Item By ID

Endpoint:

GET /api/v1/catalog/items/{id}

Auth:

Yes

Path params:

1. id: UUID (canonical item id)

Success:

1. Status: 200 OK
2. Body: CanonicalItemResponse

### CanonicalItemResponse

```json
{
  "id": "uuid",
  "name": "string",
  "normalizedName": "string",
  "description": "string or null"
}
```

---

## 15.2) User Home Location

Endpoint:

GET /api/v1/users/me/location

PATCH /api/v1/users/me/location

Auth:

Yes

PATCH request body:

```json
{
  "latitude": 32.99,
  "longitude": -96.70
}
```

Validation:

1. latitude: required
2. longitude: required

Success:

1. Status: 200 OK
2. Body: UserLocationResponse

### UserLocationResponse

```json
{
  "latitude": 32.99,
  "longitude": -96.70
}
```

---

## 16) Confirm Price

Endpoint:

POST /api/v1/prices/confirm

Auth:

Yes

Request body, single-item mode:

```json
{
  "captureId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
  "scanType": "RECEIPT",
  "source": "API",
  "capturedAt": "2026-04-21T10:05:00Z",
  "store": {
    "name": "Fresh Mart",
    "address": "MG Road",
    "latitude": 9.9312,
    "longitude": 76.2673
  },
  "items": [
    {
      "itemName": "Milk (1L)",
      "price": 3.49,
      "unit": "1L",
      "canonicalItemId": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
    }
  ]
}
```

Request body, bulk mode:

```json
{
  "captureId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
  "scanType": "RECEIPT",
  "source": "API",
  "capturedAt": "2026-04-21T10:05:00Z",
  "store": {
    "name": "Fresh Mart",
    "address": "MG Road",
    "latitude": 9.9312,
    "longitude": 76.2673
  },
  "items": [
    {
      "itemName": "Milk (1L)",
      "price": 3.49,
      "unit": "1L",
      "canonicalItemId": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
    },
    {
      "itemName": "Eggs",
      "price": 4.29,
      "unit": "12 pack",
      "canonicalItemId": null
    }
  ]
}
```

Validation:

1. captureId: required
2. scanType: required
3. source: required, one of MANUAL, OCR, API
4. capturedAt: required
5. store.name, store.latitude, and store.longitude: required
6. items array required and must contain at least one item
7. each item requires itemName and price
8. price must be > 0
9. canonicalItemId is optional on each item

Important behavior:

1. store details are resolved directly on the backend
2. backend normalizes item names before saving
3. createdBy is derived from JWT
4. canonicalItemId is linked when provided
5. single requests return one saved id
6. bulk requests return a count plus all saved ids

Success:

1. Status: 201 Created
2. Body: ConfirmPriceResponse

Single response example:

```json
{
  "id": "99999999-9999-9999-9999-999999999999",
  "savedCount": 1,
  "ids": ["99999999-9999-9999-9999-999999999999"],
  "message": "Price saved successfully"
}
```

Bulk response example:

```json
{
  "savedCount": 2,
  "ids": [
    "99999999-9999-9999-9999-999999999999",
    "aaaaaaa1-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
  ],
  "message": "Confirmed prices saved"
}
```

Common errors:

1. 400 Bad Request (validation or invalid price/item)
2. 403 Forbidden (missing/invalid/expired token)
3. 404 Not Found (captureId not found, or canonicalItemId not found when provided)
4. 401 Unauthorized (missing or invalid auth)

---

### ConfirmPriceResponse

```json
{
  "id": "uuid or null",
  "savedCount": "number",
  "ids": ["uuid"],
  "message": "string"
}
```

### ConfirmPriceRequest

```json
{
  "captureId": "uuid",
  "scanType": "RECEIPT|PRICE_TAG",
  "source": "MANUAL|OCR|API",
  "capturedAt": "ISO offset datetime",
  "store": {
    "name": "string",
    "address": "string or null",
    "latitude": "double",
    "longitude": "double"
  },
  "items": [
    {
      "itemName": "string",
      "price": "decimal",
      "unit": "string or null",
      "canonicalItemId": "uuid or null"
    }
  ]
}
```

### BestPriceSummaryResponse

```json
{
  "canonicalItemId": "uuid",
  "itemName": "string",
  "lowestPrice": "decimal",
  "storeId": "uuid",
  "storeName": "string"
}
```

### Best prices endpoint

```text
GET /api/v1/prices/best-prices
Authorization: Bearer <token>
```

Behavior:

1. returns one row per canonical item captured by the authenticated user
2. rows are sorted alphabetically by item name
3. rows without canonical items are excluded

### Best store prices endpoint

```text
GET /api/v1/prices/best-store/{canonicalItemId}
Authorization: Bearer <token>
```

Response:

1. Status: 200 OK
2. Body: array of StorePriceResponse

```json
[
  {
    "storeId": "77777777-7777-7777-7777-777777777777",
    "storeName": "Walmart",
    "price": 3.49
  }
]
```

Behavior:

1. returns the lowest price per store for the specified canonical item
2. requires the authenticated user to have captured price data for that item

### Price history endpoint

```text
GET /api/v1/prices/history?itemName={optionalFilter}
Authorization: Bearer <token>
```

Behavior:

1. returns the authenticated user's price history entries
2. itemName is optional and filters by normalized item name

### Delete price history entry

```text
DELETE /api/v1/prices/history/{id}
Authorization: Bearer <token>
```

Behavior:

1. deletes a single price history entry owned by the authenticated user
2. returns 204 No Content on success

## 17) Compare Price

Endpoint:

POST /api/v1/prices/compare

Auth:

Yes

Request body:

```json
{
  "itemName": "Milk"
}
```

Validation:

1. itemName: required, not blank

Important behavior:

1. backend normalizes itemName and matches using normalized_name only

Success:

1. Status: 200 OK
2. Body: ComparePriceResponse

```json
{
  "lowestPrice": 3.49,
  "lowestStoreId": "77777777-7777-7777-7777-777777777777",
  "lowestStoreName": "Walmart",
  "averagePrice": 3.89,
  "totalEntries": 12
}
```

Common errors:

1. 400 Bad Request (validation)
2. 403 Forbidden (missing/invalid/expired token)
3. 404 Not Found (no prices found for item)

---

## Shared Response Models

### RegisterResponse

```json
{
  "message": "Check your email to verify your account.",
  "email": "string",
  "emailVerified": false,
  "completionToken": null
}
```

### VerifyEmailResponse

```json
{
  "message": "Email verified. Set your password to finish creating the account.",
  "email": "string",
  "emailVerified": true,
  "completionToken": "short-lived-token"
}
```

### AuthResponse

```json
{
  "token": "string",
  "tokenType": "Bearer",
  "userId": "uuid",
  "email": "string",
  "name": "string or null"
}
```

### MyListResponse

```json
{
  "id": "uuid",
  "name": "string",
  "ownerId": "uuid or null",
  "ownerName": "string or null",
  "memberRole": "string",
  "createdAt": "ISO local datetime",
  "updatedAt": "ISO local datetime"
}
```

### ShoppingListResponse

```json
{
  "id": "uuid",
  "name": "string",
  "ownerId": "uuid or null",
  "ownerName": "string or null",
  "items": ["ItemResponse"],
  "members": ["MemberResponse"],
  "createdAt": "ISO local datetime",
  "updatedAt": "ISO local datetime"
}
```

### ItemResponse

```json
{
  "id": "uuid",
  "listId": "uuid",
  "name": "string",
  "quantity": "string or null",
  "isCompleted": "boolean",
  "category": "string or null",
  "createdBy": "uuid or null",
  "createdAt": "ISO local datetime",
  "updatedAt": "ISO local datetime"
}
```

### MemberResponse

```json
{
  "userId": "uuid",
  "name": "string or null",
  "email": "string",
  "role": "string",
  "joinedAt": "ISO local datetime"
}
```

### GenerateInviteLinkResponse

```json
{
  "inviteUrl": "string"
}
```

### AcceptInviteResponse

```json
{
  "listId": "uuid",
  "message": "string"
}
```

### InvitePreviewResponse

```json
{
  "listName": "string",
  "ownerName": "string or null"
}
```

### StoreResponse

```json
{
  "id": "uuid",
  "name": "string",
  "address": "string or null",
  "latitude": "double",
  "longitude": "double",
  "createdAt": "ISO local datetime"
}
```

### NearbyStoreResponse

```json
{
  "store": "StoreResponse",
  "distanceMeters": "double"
}
```

### CreatePriceCaptureResponse

```json
{
  "captureId": "uuid"
}
```

### ItemPriceResponse

```json
{
  "id": "uuid",
  "itemName": "string",
  "normalizedName": "string",
  "storeId": "uuid",
  "storeName": "string",
  "price": "decimal",
  "unit": "string or null",
  "capturedAt": "ISO local datetime",
  "source": "string",
  "createdBy": "uuid",
  "createdAt": "ISO local datetime"
}
```

### StorePriceResponse

```json
{
  "storeId": "uuid",
  "storeName": "string",
  "price": "decimal"
}
```

### ComparePriceResponse

```json
{
  "lowestPrice": "decimal",
  "lowestStoreId": "uuid",
  "lowestStoreName": "string",
  "averagePrice": "decimal",
  "totalEntries": "number"
}
```

---

## Standard Error Body (when handled by GlobalExceptionHandler)

```json
{
  "timestamp": "2026-03-22T22:10:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "details": {
    "field": "error message"
  }
}
```

Notes:

1. 400: validation failures include details map; also returned for expired invite links and illegal argument validation failures
2. 401: invalid credentials on login
3. 404: resource not found
4. 409: business conflict (duplicate invite, duplicate email, already list member, and other IllegalState business rule failures)
5. 403 on protected routes can come directly from Spring Security when token is missing/invalid; also returned when caller lacks permission (e.g. non-owner generating invite link)
