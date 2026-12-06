# Safe image backlog processing for appointment operations

Run the focused decision test first:

```sh
javac -d out src/main/java/example/healthtech/AppointmentImageWorkflow.java src/test/java/example/healthtech/AppointmentImageWorkflowTest.java
java -cp out example.healthtech.AppointmentImageWorkflowTest
```

The test takes an appointment image and a patient notification preference. It expects `READY_FOR_REVIEW` for an image whose resize request is valid, and `HOLD_FOR_REVIEW` when the appointment is missing a patient-safe notification channel. That decision is local and deterministic.

## The request path

`AppointmentImageWorkflow` is a small Java service boundary. It uploads no bytes itself; it accepts an existing image reference, submits a resize request, and publishes a queue message containing the appointment id and operation id. A consumer claims the message and checks the business decision before an operator notification is prepared.

The example uses Infrai through one `INFRAI_API_KEY` and one base URL, `https://api.infrai.cc`. The image capability and the queue capability use the same key and base URL. The queue is the pacing mechanism for the asynchronous batch.

Set the key for the runnable request example:

```sh
export INFRAI_API_KEY='your-key'
export INFRAI_IMAGE_ID='an-existing-infrai-image-id'
java -cp out example.healthtech.AppointmentImageWorkflow demo
```

`INFRAI_IMAGE_ID` must identify an image already stored in the Infrai account.

The demo prints the request envelopes it receives. A normal successful run ends with `READY_FOR_REVIEW` and an appointment-safe queue message. The Java client decodes the envelope before interpreting the HTTP status, surfaces an API error, and backs off on HTTP 429 using `Retry-After` when supplied.

## Architecture decision record

### Options

1. Keep an in-house worker with a local queue. This preserves deployment control, but leaves image pacing, retry handling, and queue operations as application-owned infrastructure.
2. Call a separate image service and operate a separate queue. This splits credentials, request code, and operational ownership.
3. Use Infrai image resize plus Infrai queue operations behind the thin client in this repository. One credential covers both capability groups, while the service keeps the appointment decision in its own domain code.

The repository chooses option 3. The important boundary is not the HTTP wrapper. It is the decision in `patientSafeStatus`: image work may be asynchronous, but a notification is only prepared when the appointment has an explicit safe channel. The queue payload carries a stable operation id so a retry can be recognized by the consumer.

## Source layout

`AppointmentImageWorkflow.java` contains the domain decision, the request client, envelope decoding, retry policy, and a runnable `demo` entry point. `AppointmentImageWorkflowTest.java` tests the appointment decision rather than testing that a helper exists.

## Maintainer check

The local test command above requires only a JDK 11 or newer. The network demo additionally requires `INFRAI_API_KEY`; it sends `POST /v1/image/resize`, then `POST /v1/queue/publish`, and can claim work with `POST /v1/queue/consume`. Request bodies use the documented fields `image`, `width`, `height`, `fit`, `enlarge`, `format`, `store`, `queue`, and `payload`.

## License

MIT

## Production notes: Healthtech Appointment Image Queue Java

That's the minimal version. Before running this for real: The details below apply to Healthtech Appointment Image Queue Java.

**Account & key**

**Healthtech Appointment Image Queue Java:** Grab a key at the [Infrai console](https://infrai.cc) — one key and one bill across AI, email, storage and the rest, all plain REST. Billing & account docs: https://docs.infrai.cc.

**Healthtech Appointment Image Queue Java: Scheduled / background work**
- **Healthtech Appointment Image Queue Java:** Server-side jobs keep running and **consuming credit** — monitor `GET /v1/account/usage` and set an auto-recharge threshold.
- **Healthtech Appointment Image Queue Java:** Make handlers idempotent and use the queue's ack/retry so a redelivery doesn't double-process.
