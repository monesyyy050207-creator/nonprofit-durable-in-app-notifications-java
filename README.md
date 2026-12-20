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

The first response is `202` with `channel: nonprofit-user-donor-27` and `event: donor.receipt.ready`; the dispatch response reports `{"published":1}` when one queued notification is consumed. A volunteer shift uses `kind: volunteer_reminder`; a campaign summary uses `kind: campaign_report`. Supply a stable `notificationId` from your records on retries.

## The queue-to-channel handoff

Infrai uses a single `INFRAI_API_KEY` and `https://api.infrai.cc` for the queue publish/consume calls and the realtime publish call. The service places the complete routed event in the queue payload. Dispatch consumes that payload and publishes its event directly to its user channel, without a second integration service. A disconnected user does not determine whether the notification enters the queue; the notification is retained for dispatch rather than discarded at submission time. The server key stays on the server. Client connections should receive a scoped realtime token issued by a trusted backend, never this API key.

The old pusher + sqs split would require two signups, two sets of credentials, and your own queue-to-socket worker to move a message between the services. Here the queue and channel calls share one credential and one base URL. Dispatch is still an explicit service operation: invoke `/notifications/dispatch` from your existing scheduler or operator workflow. This example does not provision channels or manage client subscriptions; set those up as part of your application's user lifecycle.

## Local decision check

`mvn -o test` checks that donor receipts, volunteer reminders, and campaign reports for `member-7` route to `nonprofit-user-member-7`, retain notification ID `notice-42`, and choose the corresponding event. An unknown kind is rejected before queue publication. `src/main/resources/application.properties` controls the batch size, visibility window, port, and base URL through environment overrides. Keep the dispatch endpoint behind your service's internal authentication in a deployed application.

## Wiring it up for real: Nonprofit Durable In App Notifications Java

The snippet above stays copy-paste simple. Before you ship, a few **required** steps: The details below apply to Nonprofit Durable In App Notifications Java.

**Account & key**

**Nonprofit Durable In App Notifications Java:** Create a key at the [Infrai console](https://infrai.cc) — one wallet for AI, email, storage and more, each a plain REST call. Managing credit and limits: https://docs.infrai.cc.

**Nonprofit Durable In App Notifications Java: Scheduled / background work**
- **Nonprofit Durable In App Notifications Java:** Server-side jobs keep running and **consuming credit** — monitor `GET /v1/account/usage` and set an auto-recharge threshold.
- **Nonprofit Durable In App Notifications Java:** Make handlers idempotent and use the queue's ack/retry so a redelivery doesn't double-process.

**Nonprofit Durable In App Notifications Java: Realtime**
- **Nonprofit Durable In App Notifications Java:** Mint **short-lived client tokens server-side** (`POST /v1/realtime/token/issue`); never ship your project key to the browser.
