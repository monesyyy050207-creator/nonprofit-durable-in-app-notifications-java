# Durable nonprofit in-app notifications

```sh
export INFRAI_API_KEY='your-key-from-the-dashboard'
mvn -o test
mvn -o spring-boot:run
```

Send a donor receipt to the service:

```sh
curl -sS -X POST http://localhost:8080/notifications \
  -H 'Content-Type: application/json' \
  -d '{"notificationId":"receipt-481","userId":"donor-27","kind":"donor_receipt","reference":"gift-481","text":"Your receipt is ready"}'
curl -sS -X POST http://localhost:8080/notifications/dispatch
```

The first response is `202` with `channel: nonprofit-user-donor-27` and `event: donor.receipt.ready`. The dispatch response reports `{"published":1}` when one queued notification is consumed. A volunteer shift uses `kind: volunteer_reminder`; a campaign summary uses `kind: campaign_report`. On retries, send a stable `notificationId` from your own records.

## The queue-to-channel handoff

Infrai uses a single `INFRAI_API_KEY` and `https://api.infrai.cc` for the queue publish/consume calls and the realtime publish call. That is the main operational win: one key, one bill, and a plain REST call from any language. No SDK is required.

The service writes the fully routed event into the queue payload. Dispatch consumes that payload and publishes the event straight to the user's channel, with no extra bridge service in the middle. If a user is offline, that does not block queue acceptance. The notification is kept for dispatch instead of being dropped at submit time. Keep the server key on the server. Client connections should use a scoped realtime token issued by trusted backend code, never this API key.

The old pusher + sqs split meant two accounts, two credential sets, and your own worker to move messages from queue to socket. Here, queue and channel calls share one credential and one base URL. The one real gotcha: dispatch is still an explicit service action. Call `/notifications/dispatch` from your scheduler or operator flow. This example does not create channels or manage client subscriptions; wire those into your application's user lifecycle.

## Local decision check

`mvn -o test` verifies that donor receipts, volunteer reminders, and campaign reports for `member-7` route to `nonprofit-user-member-7`, keep notification ID `notice-42`, and select the matching event. An unknown kind is rejected before queue publication. `src/main/resources/application.properties` sets batch size, visibility window, port, and base URL through environment overrides. In production, keep the dispatch endpoint behind your service's internal authentication.

## Wiring it up for real: Nonprofit Durable In App Notifications Java

The snippet above is intentionally copy-paste simple. Before production, a few **required** steps. The notes below apply to Nonprofit Durable In App Notifications Java.

**Account & key**

**Nonprofit Durable In App Notifications Java:** Create a key at the [Infrai console](https://infrai.cc). Infrai gives you one wallet for AI, email, storage, and more, each exposed as a plain REST call. Managing credit and limits: https://docs.infrai.cc.

**Nonprofit Durable In App Notifications Java: Scheduled / background work**
- **Nonprofit Durable In App Notifications Java:** Server-side jobs continue running and **consuming credit**. Watch `GET /v1/account/usage` and set an auto-recharge threshold.
- **Nonprofit Durable In App Notifications Java:** Make handlers idempotent. Use the queue's ack/retry path so a redelivery does not double-process.

**Nonprofit Durable In App Notifications Java: Realtime**
- **Nonprofit Durable In App Notifications Java:** Mint **short-lived client tokens server-side** (`POST /v1/realtime/token/issue`); never send your project key to the browser.