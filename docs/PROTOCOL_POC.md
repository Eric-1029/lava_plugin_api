# Math compute PoC contract

API artifact: `0.2.0-poc.1`; wire major/minor: `2/0`; source schema: `math-poc/1`. These are independent version numbers. This source schema is unrelated to legacy MathSnapshot v7 and future LMATH/1.

## Ownership and dependency

- The host owns formula input, IME, gestures, point placement, Canvas rendering, revision and the committed test document.
- The independent APK owns expression evaluation and batch sampling. It returns numbers, not Views, Bitmaps, or drawing commands executed in a Binder loop.
- Both APKs compile against this Apache-2.0 library. Neither application compiles against the other application.
- Production note directories and the existing math workspace are outside the PoC.

## Trust

The host defines the `signature` permission `com.lavacrafter.notes.debug.permission.BIND_MATH_PLUGIN_POC`. Both APKs request it; the plugin Service requires it and is bound through an explicit component. Both sides declare package visibility for their known peer.

The host checks the installed plugin signature before binding and before opening a session. Every Service RPC and host callback/commit checks the actual Binder caller UID against the expected peer package UID and checks that its certificate matches the receiving APK. A different package using the same certificate is not accepted by UID alone. APKs in this PoC use the same local Android debug key.

## Calls

1. `negotiate(major, minor)` returns the accepted minor, or `-1` for an incompatible version. The host does not provide a source FD before successful negotiation.
2. `openSession(sessionId, sourceFd, revision, hostBridge, events)` asynchronously validates a read-only source FD and reports the plugin PID and bounded engine version. Sessions are random IDs tied to the trusted host Binder.
3. `evaluate(sessionId, generation, sourceRevision, draftFd, minX, maxX, minY, maxY, sampleCount)` asynchronously returns one complete curve batch through `onEvaluated`. A newer generation cancels obsolete computation; the host checks the generation again before publishing the decoded result.
4. `requestSave(sessionId, requestId, draftFd)` serializes the supplied draft and submits it through the host bridge. It does not overwrite subsequent host input.
5. `beginWrite` grants a single transaction write FD. After closing it, the plugin calls `finishWrite(baseRevision, requestId, length, sha256)`. The host checks the bounds, digest and revision before AtomicFile publication, then returns the committed revision. Only then is save success reported.
6. `closeSession` and Binder death release the session. Plugin death retains the host's current UI/draft and last successful curve. Reconnection reloads the committed base revision and recomputes the current host draft.

Handshake is short and synchronous. The other Service operations/callbacks are one-way. Synchronous file bridge calls occur on a worker/Binder pool thread, never the host UI thread. Both implementations move parsing, sampling, file reads/writes and decoding off the main thread. The host coalesces formula/viewport updates for 150 ms; drawing and dragging the free point do not perform IPC.

## Document and sample formats

Source/draft FD: UTF-8 JSON, at most 4096 bytes:

```json
{"schema":"math-poc/1","expression":"x*x-2","pointX":1.0,"pointY":1.0}
```

Expression length is at most 128 characters. Point coordinates must be finite and within ±1,000,000. This optional math feature DTO contains no evaluator or renderer.

Result FD uses `CurveBatch` format 2, Java DataOutput/DataInput big-endian:

| Field | Type |
| --- | --- |
| format (`2`), source revision | int32, int64 |
| SHA-256 of UTF-8 expression, engine version | modified UTF strings; 64 hex chars, 1..80 chars |
| minX, maxX, minY, maxY | four float64 values |
| computation duration in nanoseconds, count | int64, int32 |
| each x, y, connected-to-previous flag | float64, float64, boolean |

A result is limited to 64 KiB and 2..2048 points. Viewport coordinates are finite, bounded to ±1e6 with positive spans at most 1e6. X is finite, strictly increasing and within the requested range. Y may be NaN (undefined), never infinity. The first point and points adjacent to undefined values cannot connect. Explicit false flags start new contours. The host validates identity, count, EOF and the byte budget before publication; both session/generation and source revision are checked again on the UI thread.

Formula AST evaluation is exclusively in the plugin. P3 uses Symja Core 3.2.0's parser and reusable numerical evaluator; no Core IExpr/evaluator objects cross Binder or enter the API library. Engine version includes the initialized function set and sampling policy. The host quantizes viewport/precision into the request and stores immutable geometry in an LRU limited to 8 entries and an estimated 1 MiB. Geometry can be shared by multiple placements; style is applied by the host renderer and does not require resampling.

The plugin keeps one pending sample request per session (at most four sessions), replaces/ closes superseded FDs and checks cancellation between sample points. Source JSON stays bounded to 4096 bytes. Initial pure plotting functions are restricted; unsupported formulas fail explicitly rather than falling back to exp4j. The P3 fixed sampler is not a complete adaptive/discontinuity algorithm.

Drawing and hit testing consume already-decoded geometry only. Last results remain visible with a stale marker after input changes or plugin loss. PoC export requires a current result; the PDF exporter also refuses explicitly missing/stale supplied geometry. The experimental wire major changes to 2: update both PoC APKs together; no unpublished major-1 compatibility implementation is retained.

FD ownership: the sender closes its local FD after the Binder transaction has duplicated it; the receiver closes its FD after reading or on stale-result rejection. Temporary sender files can then be unlinked without invalidating the received FD. Large arrays/documents are not included in Binder payloads.

## Scope limits

This is a single test document with one active host editor. It does not implement production leases, durable recovery drafts, full idempotent transactions, legacy import, LMATH, symbolic CAS, adaptive sampling, or an API for arbitrary third-party plugins. These remain later phases.

The host entry and API dependency are Debug-only. The plugin's small launcher Activity is an installation/connection aid; it is not a second editor or a rendering service.

Implementation references: [Android bound services](https://developer.android.com/develop/background-work/services/bound-services), [AIDL and Binder threading](https://developer.android.com/develop/background-work/services/aidl).
