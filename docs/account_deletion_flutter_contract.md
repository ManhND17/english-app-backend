# Account deletion contract for Flutter

## Authenticated deletion

`POST /api/v1/users/me/deletion-request`

Headers:

```http
Authorization: Bearer <access-token>
Content-Type: application/json
```

Request:

```json
{
  "confirmation": "DELETE",
  "refreshToken": "<current-refresh-token>"
}
```

Successful response: `202 Accepted`

```json
{
  "success": true,
  "message": "Quyền truy cập đã được thu hồi; dữ liệu tài khoản đang được xóa",
  "data": {
    "requestId": 123,
    "status": "PENDING",
    "identityReleased": true,
    "requestedAt": "2026-10-09T21:00:00",
    "scheduledAt": "2026-10-09T21:00:00",
    "completedAt": null
  },
  "timestamp": "2026-10-09T21:00:00"
}
```

## Semantics

- `202` means the irreversible request was committed successfully.
- `identityReleased=true` means the old account is disabled and its original email/login identity is no longer attached to that account. The same email can be registered again after this response.
- `status=PENDING` or `PROCESSING` describes background data erasure only. It does not mean that the user can continue using the old account.
- `status=COMPLETED` means background data erasure is complete. The current authenticated endpoint normally returns before this state.
- Teacher and admin accounts cannot use this self-service flow.

## Flutter behavior

After receiving `202` with `identityReleased=true`:

1. Delete access and refresh tokens from secure local storage.
2. Clear user/profile/onboarding caches.
3. Reset the authenticated navigation stack and show the login screen.
4. Show a message that account access has been removed and background erasure is in progress.
5. Do not retry the request merely because `status` is `PENDING`.

If the request times out before a response, Flutter may retry with the same authenticated session. The backend treats an existing request idempotently and wakes the durable worker again.

## Compatibility endpoint

`DELETE /api/v1/users/me?refreshToken=<token>` remains available for old mobile builds but is deprecated. New Flutter builds should use the authenticated `POST` endpoint above.
