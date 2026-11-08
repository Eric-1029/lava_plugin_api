# Math compute PoC contract

API artifact: `0.1.0-poc.1`; wire major/minor: `1/0`; source schema: `math-poc/1`. These are independent version numbers. This source schema is unrelated to legacy MathSnapshot v7 and future LMATH/1.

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
2. `openSession(sessionId, sourceFd, revision, hostBridge, events)` asynchronously validates a read-only source FD and reports the plugin PID. Sessions are random IDs tied to the trusted host Binder.
3. `evaluate(sessionId, generation, draftFd, minX, maxX, sampleCount)` asynchronously returns one complete curve batch through `onEvaluated`. A newer generation cancels obsolete computation; the host checks the generation again before publishing the decoded result.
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

Result FD: Java DataOutput/DataInput big-endian binary:

| Field | Type |
| --- | --- |
| format version (`1`) | int32 |
| sample count (`2..2048`) | int32 |
| each x, y pair | two IEEE-754 float64 values |

The maximum payload is 32,776 bytes. X coordinates must be finite. Non-finite Y means an undefined point and breaks the path. The host rejects unsupported versions/counts and trailing bytes. `onEvaluated` carries a null FD and an error string on failure.

FD ownership: the sender closes its local FD after the Binder transaction has duplicated it; the receiver closes its FD after reading or on stale-result rejection. Temporary sender files can then be unlinked without invalidating the received FD. Large arrays/documents are not included in Binder payloads.

## Scope limits

This is a single test document with one active host editor. It does not implement production leases, durable recovery drafts, full idempotent transactions, legacy import, LMATH, symbolic CAS, adaptive sampling, or an API for arbitrary third-party plugins. These remain later phases.

The host entry and API dependency are Debug-only. The plugin's small launcher Activity is an installation/connection aid; it is not a second editor or a rendering service.

Implementation references: [Android bound services](https://developer.android.com/develop/background-work/services/bound-services), [AIDL and Binder threading](https://developer.android.com/develop/background-work/services/aidl).
