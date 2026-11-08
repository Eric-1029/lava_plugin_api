# Implemented PoC capability and document contract

**Architecture review (2026-11-08): this describes the implemented P4 checkpoint, not the compute-only target.** The plugin currently owns document serialization and participates in saving; these responsibilities are scheduled for removal in P5-A. Persistent formats, ID allocation, v7 import and all file storage belong to lava_note. API owns transport only; the plugin owns Core computation only. Exact results are not implemented by the current Double curve contract. See the [target architecture](../../lava_note/docs/ARCHITECTURE_AND_MIGRATION_PLAN.md) and [alignment review](../../lava_math_plugin/plan/reviews/2026-11-08-goal-alignment.md).

Experimental artifacts `api` and `math`: **0.3.0-poc.1**. Install both development APKs from the same API checkout. No adapter for unpublished 0.1/0.2 artifacts is retained.

## Modules and versions

`:api` contains `ILavaPlugin`, `PluginProtocol`, `PeerIdentity`, and optional `document` contracts. It has no dependency on math, applications, Core, LMATH or rendering. Non-document plugins need not use the document bridge.

`negotiate(baseMajor, baseMinor)` returns a supported minor or -1. Current base wire is **3/0**, rejecting old wires 1/2. This is a short, side-effect-free query: failed negotiation cannot invalidate another pane. The host stops before granting source FDs if negotiation fails.

`getCapability(capabilityId, major, minor)` returns a Binder, or null for unknown/incompatible capabilities. Capability minor is the minimum required feature level: return null if the provider supports a lower minor. Math ID is `com.lavacrafter.math`, version **1/0**. The host negotiates base, obtains a compatible capability, then opens a session. Other plugins implement their own interface using base alone; a non-math Echo test exercises this on a base-only classpath.

Within a major, preserve transaction codes and field meanings. Incompatible changes raise that interface's major; optional capability additions do not raise base major. Check the returned minor before calling added methods. Schema and engine versions do not substitute for wire compatibility. Public AIDL is packaged in each AAR; math depends transitively on base. This is capability routing, not a general plugin registry.

## Ownership and trust

The host owns UI, IME, gestures, rendering, revisions, publication, leases, drafts, placements and backups. Plugins interpret/serialize their own payloads and compute results. They receive no host note/database paths.

Peer package names and trust policy live in each application. The development host defines signature permission `com.lavacrafter.notes.debug.permission.BIND_LAVA_PLUGIN`; both APKs request it and the Service requires it. The host checks peer certificates before binding/source access. Each sensitive RPC/callback/commit checks actual Binder UID against the expected installed package and verifies matching certificates. Both Debug APKs use the same local key. Third-party signing/discovery is not implemented.

## Optional document bridge

The host first acquires a single-writer lease for `(note, plugin, document UUID)`, mapping a session to a host-private token. A second pane receives `LEASE_BUSY`, retains its draft and can reconnect after the writer closes. There is no silent last-writer-wins path. The current store supports one host OS process, coordinating instances with per-directory locks and SQLite transactions; auxiliary processes are not supported writers.

`beginWrite(sessionId, baseRevision, transactionId)` grants a write-only staging FD. Transaction ID is a canonical UUID, stable for retries of that commit. After writing/closing the FD, the plugin calls `finishWrite(sessionId, baseRevision, transactionId, length, sha256)` on a worker. The host checks lease/session, bounded complete envelope, identity/schema, digest and current revision. Staging is never a published source.

One SQLite transaction replaces source bytes, advances revision and records an idempotent receipt. `finishWrite` returns the committed revision. Repeating the same tuple returns its original revision even after later commits. Changed base/length/hash for the same UUID is `IDEMPOTENCY_MISMATCH`; new saves use new UUIDs. Stale bases are `CONFLICT`, closed leases are `LEASE_EXPIRED`, overlapping writes are `WRITE_BUSY`. Exceptions/error callbacks preserve the last successful source. A callback alone cannot establish success: the host UI verifies its durable receipt. Reopening resolves a lost acknowledgement using the draft's transaction ID.

The store uses **PERSIST rollback journal + synchronous FULL**, verifies the actual setting and delegates atomic synchronization/recovery to SQLite. The initial EXTRA setting failed on API 24; the final design needs no SDK increase. Staging is disposable and is not synced as authority. Reopen removes abandoned process leases/stages. Actual process termination before/after commit and SQLITE_FULL are tested. Physical power-cut behavior is not tested and retains SQLite's filesystem/fsync assumptions. References: [atomic commit](https://www.sqlite.org/atomiccommit.html), [synchronous settings](https://www.sqlite.org/pragma.html#pragma_synchronous), [EXTRA introduced in SQLite 3.11](https://www.sqlite.org/releaselog/3_11_0.html).

Drafts are separate bounded durable projections with monotonic edit sequence and optional transaction ID. Older writes/completions cannot replace newer input or close an editor containing newer input. Offline close waits for durable draft storage and does not claim formal publication. Plugin death revokes pending writes while retaining the editor draft/lease; closing/reconnecting revokes the old lease before acquiring a new one.

Production path convention is `noteDir/plugins/<plugin-id>/documents.db`, with a 64 MiB database budget. P4 exercises isolated synthetic roots through the same main-source store. P5 must integrate note lifecycle and close/snapshot the SQLite store before copying/backup. New placement callbacks require a published source revision; failure may leave an unreferenced source, never an unsaved placement target.

## Generic envelope

`DocumentEnvelope` uses DataOutput/DataInput primitives (big-endian), not Java object serialization:

| Field | Encoding |
| --- | --- |
| magic | ASCII `LAVA-DOC/1` followed by LF |
| schema, document ID | modified UTF (`writeUTF`); schema ≤100 chars, canonical UUID |
| payload length | int32, 0..1 MiB |
| payload digest | 32 SHA-256 bytes |
| payload | opaque bytes, exact length, no trailing bytes |

Total budget is 1 MiB + 512 bytes. Schema is `<namespace>/<positive-major>`, e.g. `example.text/1` or `lava.math/1`. The host validates metadata/integrity and treats the payload as opaque. A digest detects corruption, not authenticity.

## Math capability

`openSession(sessionId, documentId, sourceFd, revision, IDocumentHost, IMathEvents)` asynchronously decodes plugin-owned source. A new document has revision 0/null source; existing sources use read-only envelope FDs. `onOpened` returns PID, engine version and a read-only editor projection FD.

LMATH/1 payload has `format: LMATH`, `version: 1`, and two stable-UUID objects: expression (`input` retained verbatim, `domain: real`) and free point (`x`, `y`, `approximate: true`). Unsupported versions, fields, domains, types or exact-coordinate claims are rejected, never silently dropped. Unsupported raw formulas can still be saved while computation reports failure. Full pages, arbitrary domains, geometry, v7 import and exact AST remain later schema work. No Core IExpr/Java objects cross this boundary.

`MathEditorDraft` is a derived projection, not authority: UTF-8 JSON with schema `math-editor/1`, expression, pointX/pointY. Maximum 4096 bytes, expression 128 chars, finite coordinates ±1e6.

`evaluate(sessionId, generation, sourceRevision, draftFd, minX, maxX, minY, maxY, sampleCount)` returns `onEvaluated` with CurveBatch FD or explicit error. New generations replace pending work and close superseded FDs. `requestSave(sessionId, transactionId, draftFd)` preserves IDs, serializes LMATH and uses the document bridge. `closeSession`/Binder death release plugin resources; the host retains current input and last geometry.

CurveBatch format 2:

| Field | Type |
| --- | --- |
| format 2, source revision | int32, int64 |
| expression SHA-256, engine version | modified UTF; 64 hex chars, 1..80 chars |
| minX, maxX, minY, maxY | float64 |
| computation nanoseconds, count | int64, int32 |
| each x, y, connected-to-previous | float64, float64, boolean |

Maximum 64 KiB and 2..2048 points. Viewports are finite, bounded ±1e6, positive spans ≤1e6. X is finite/strictly increasing/in range; Y may be NaN, never infinity. Undefined points break contours. The host verifies identity, budget, EOF, revision, generation and engine before publication. Cache is bounded to eight entries and estimated 1 MiB. Draw/hit testing use local geometry; dragging free points performs no IPC. Export rejects missing/stale geometry.

The plugin uses restricted Symja Core 3.2.0 initialization/pure plotting functions; unsupported syntax fails explicitly with no exp4j fallback. Full CAS/adaptive sampling/solvers remain P6/P7.

## Threads and FDs

Base queries are short synchronous calls; math operations/events are one-way. Synchronous bridge calls, parsing, serialization, file IO and decoding run off the UI thread. Input/viewport updates coalesce for 150 ms. No per-sample or per-frame Binder calls occur.

The sender closes its FD after Binder duplication; the receiver closes after consumption/rejection. Temporary sender files can then be unlinked. Closed/stale requests close their FDs. Large payloads never use Binder arrays. See [AIDL threading](https://developer.android.com/develop/background-work/services/aidl).

The generic API/store are production-source dependencies. Math capability consumers/Activity remain Debug-only. Release/Profile contain no math capability, PoC Activity or Core. Real note conversion/production entry switching remain P5/P8.

## Next contract requirements (planned, not implemented)

- Keep base discovery/identity and independently versioned math capability. Remove math save requests/callbacks, editor projections and document-host write bridges. The persistent DocumentEnvelope belongs in host storage, not the transport API.
- Computation requests contain only mathematical input, variable bindings, domain/assumptions, budget and correlation identifiers. Host revision/generation are echoed for freshness, never published by the plugin.
- Add a bounded engine-neutral exact result representation with integer/rational strings and the supported symbolic nodes, exactness/conditions/status and separate optional numerical approximation. No Double round trip, Core IExpr or Java serialization; LaTeX is presentation only. Validate fractions, radicals, Pi and integers beyond 2^53 through actual Binder and host workspace/embed display/save/export in P5-B.
- Computation output uses host-provided transport FDs or non-file IPC; no plugin cacheDir document/result files. Output transfer never grants source publication rights.
- Host-local document models/codecs, drafts, transactions, migrations and backups evolve independently of compute DTOs. Offline host saving must work without the plugin.
- Removing old math interfaces requires a new math capability major. Do not change the base wire if base methods remain unchanged; update both experimental consumers together, without a long-lived save compatibility layer.

The current AIDL/classes remain unchanged by this review. P5-A must change implementation, tests and artifact-boundary checks together before the target contract can be claimed complete.
