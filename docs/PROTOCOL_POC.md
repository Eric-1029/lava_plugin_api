# Compute-only PoC contract

P5-B implementation: artifacts **0.5.0-poc.1**, base wire **3/0**, math capability **2/1** (`com.lavacrafter.math`), CurveBatch format2. This replaces the unpublished math-major1 document/save protocol, without a compatibility bridge. MathResult format1 adds exact results without changing CurveBatch2 or existing AIDL transaction IDs.

## Ownership

lava_note owns all mathematical document/UI/edit state, object IDs, persistence formats, drafts, revisions, transactions, imports, backups and files. The plugin receives mathematical input, computes with Core and returns results; it never creates a document/ID, opens a source file, requests a save or supplies editor state. The API only defines computation data and transport.

The base artifact has no math or persistence types. Its Echo test runs with no math classes and verifies the former DocumentEnvelope class is absent. The math extension has no editor DTO or document-host bridge. Host production storage no longer needs an API dependency; the current compute integration remains Debug-only until P5-C.

## Base and trust

`negotiate(major, minor)` returns the supported base minor or -1. Historical base wires1/2 are rejected. This is side-effect-free; a failed query cannot invalidate other sessions.

`getCapability(id, major, requiredMinor)` returns a compatible Binder or null. Math major1, unknown IDs or a required minor above supported are rejected. Capability changes do not change base wire if base methods stay the same.

The applications retain explicit Service binding, package visibility, matching certificates, the signature permission `com.lavacrafter.notes.debug.permission.BIND_LAVA_PLUGIN`, and actual Binder caller UID checks on RPCs/host callbacks. Known peer packages live in app configuration, never the API. Debug APKs use the same local key; arbitrary third-party discovery/signing is outside this phase.

## Calls

All math operations/events are one-way; base queries are short synchronous calls. Parsing, sampling and host file/decode IO run off the UI thread.

1. `openSession(sessionId, IMathEvents)` opens a computation lifetime, reporting `onOpened(sessionId, pluginPid, engineVersion)`. It accepts no source, revision publication, document ID or save bridge. Duplicate/excessive sessions are rejected; at most4 are active. Callback Binder death closes the session.
2. `evaluate(sessionId, generation, sourceRevision, expression, minX, maxX, minY, maxY, sampleCount, outputFd)` requests a batch. Expression is raw mathematical input, max128 characters; no free-point/layout/editor snapshot travels unless future geometry computation actually needs those mathematical parameters. Current variables are x and the implemented basic real plotting subset.
3. `sourceRevision` is a nonnegative opaque host correlation value copied into the result. It cannot publish source changes. Generations strictly increase independently in the plot and exact lanes; each lane holds at most one active and one replaceable pending request. One shared worker processes one request per turn so either lane can progress. Replaced/rejected FDs close immediately; cancellation is checked during sampling.
4. `onEvaluated(sessionId, generation, error)` indicates output completion/error. There is no result/source FD in this callback: the host already owns the output file. The writer closes before callback. The host rechecks session/generation/inputHash/revision/engine/viewport before accepting decoded geometry; callbacks cannot edit/save the document.
5. `cancel(sessionId, generation)` cancels active/pending work up to that generation and closes pending output FDs; a later generation can compute. `closeSession`/Binder death releases computation state. Host disconnect/timeout unlinks its pending output, marks results stale, and never revokes an editor's local storage lease.

Output FD is a **host-created empty writable regular file** used only for this bounded computation output, never a document source or database. The Service rejects pipes/non-regular FDs so a blocked output stream cannot pin its worker indefinitely. Host closes the sent FD after Binder duplication; plugin closes its receiver FD on completion, replacement, cancellation, closure or rejection. All temporary files reside in the host; plugin app code has no file creation/cacheDir path. Host readers close and delete outputs after decode or stale/error rejection. Inputs/outputs are not large Binder arrays.

The host keeps one pending output per lane per editor and a15-second computation deadline. Superseded/abandoned files are removed; obsolete callbacks cannot overwrite current results. Host input/viewport changes coalesce for150ms. Free-point dragging and draw/hit testing do not perform computation RPCs per frame.

## Numerical result format

CurveBatch uses big-endian DataOutput/DataInput primitives, not Java object serialization:

| Field | Type |
| --- | --- |
| format2, source revision | int32, int64 |
| expression SHA-256, engine version | modified UTF;64hex chars,1..80chars |
| minX,maxX,minY,maxY | float64 |
| computation nanoseconds,count | int64,int32 |
| each x,y,connected-to-previous | float64,float64,boolean |

Maximum64KiB and2..2048 points. Viewports are finite/bounded±1e6, positive spans≤1e6. X is finite/strictly increasing/in range. Y may beNaN, never infinity. Undefined points break contours. Host validates identity, count, EOF and byte budget; numerical samples are approximate display geometry, not exact mathematical answers.

Core3.2.0 restricted initialization is shared with exact evaluation. Unsupported syntax fails explicitly, with no plugin exp4j fallback. Broader CAS and conditional algebra are P6 work. Core IExpr/evaluators never cross Binder or enter the API.

## Exact computation (math minor1)

`evaluateExact(sessionId, generation, sourceRevision, expression, budgetMillis, outputFd)` and `cancelExact(sessionId, generation)` are appended to IMathPlugin. `onExactEvaluated(sessionId, generation, error)` is appended to IMathEvents. Existing methods retain their transaction IDs. Request only this extension after `getCapability(..., requiredMinor=1)` succeeds; a minor0 client can still use the plotting methods. Base wire3/0 is unchanged.

The regular-file FD and close-before-callback rules above apply. Exact and plot generations/cancellation are independent; moving the viewport cannot cancel an exact calculation. Budget is0..2000ms;0 returns typed Timeout without computation. Host transport deadline remains15s. Cancellation is cooperative at calculation boundaries and Core has an absolute time limit; generation/session checks prevent publication even if work completed concurrently with cancellation.

`MathResult` uses big-endian DataOutput primitives, a maximum64KiB, format1 and exact EOF. In order: format int32, revision int64, hash/engine/status/domain/message modified UTF strings, condition count int32 and strings, value-present boolean and optional node, approximation-present boolean and optional decimal string, precisionBits int32. Status names are `EXACT`, `APPROXIMATE`, `UNDEFINED`, `UNSUPPORTED`, `UNEVALUATED`, `TIMEOUT`. Metadata is bounded: SHA25664hex, engine1..80chars, domain currently `real`, message256chars, at most8 conditions of128chars. It is computation transport, not a document/file format.

Each value node contains kind/text/denominator/operator modified UTF strings, argument count int32 and recursive nodes. Kinds: `INTEGER`, `RATIONAL`, `SYMBOL`, `APPLY`, `DECIMAL`. Integers are canonical decimal strings (4096 digits maximum); rational denominators are positive strings. Symbols currently Pi/E/x. Operators are Plus, Times, Power, Sqrt, Sin, Cos, Tan, Exp, Log, Abs (uppercase enum names on the wire), with shape-checked arities. Maximum depth32, total256 nodes,64 children per operator. Unknown format/status/node/operator, malformed shape and trailing/oversized data fail decoding. No Java object serialization or engine objects. Format1 node/operator/status sets are a closed contract: future providers must not silently return new names to a2/1 consumer. New result forms require explicit capability/format negotiation (or Unsupported for the old shape set); app persistence versions do not force API changes.

Exact cannot contain Decimal nodes. Approximate requires a separate finite decimal approximation with53-bit precision; absent approximation has precisionBits0. Success/Unevaluated contains a value; Undefined/Unsupported/Timeout contains none. Exact results may carry a separate approximate display value. Exactness is not inferred from a numerical tolerance.

Current plugin policy: integer/fraction literals and closed supported constants use Core exact evaluation. Decimal literals are approximate; they are never guessed into rational values. Variables are returned as `UNEVALUATED` with the original parsed structure and raw input retained by the host, without conditional simplification. In particular the original quotient `(x^2-1)/(x-1)` is not replaced by x+1. Conditions are currently empty; richer assumptions/domains remain P6. Unsupported functions, non-real results and budget exhaustion use distinct statuses.

Only arithmetic/predicates/attributes/constants/elementary functions and upstream Abs/Power/Log/Sin/Cos/Tan rule tables are initialized. Core input leaves512, AST allocation4096, integer bit length16384, recursion128 and iterations10000 are bounded. The exact adapter further restricts power exponents (rational numerator/denominator at most9 bits) and root integer arguments (12 decimal digits) to avoid expensive factorization. These limits may return Unsupported even for valid mathematics; full CAS is not promised by this minimal capability. Optional53-bit approximations and numerical curves are explicitly approximate.

The host adapts transport values into its own rendering/storage model. It rechecks session/generation/hash/engine and request revision before accepting, then associates an unchanged mathematical input with the current local source revision. Results do not change edit sequence, raw input, object IDs or dirty state. Formal save rebases the derived cache revision; changed input excludes an old cache from the saved source. Cached results on disconnect/reopen remain marked stale until recomputed. Draw/hit-test/export paths perform no IPC or algebra.

## Host-local storage and migration

Host storage is outside this protocol. lava_note locally commits its own encoded document, revision and idempotent receipt in oneSQLite transaction using PERSIST/FULL, separately retaining ordered drafts and a single-writer lease. Saving is allowed when compute is missing, dead or incompatible; stale results do not prevent source/layout publication. Late local save completion cannot replace newer input or close an editor with newer edits.

The host reads old P4 LMATH payload1 and math-editor/1 drafts, retains object IDs and upgrades to host payload3 with local editor width/visibility and an optional host-owned exact cache (payload2 is also readable). Generic host SQLite schema2 discards old unpublished staging/pending writes without promoting them. These versions are host persistence versions, independent of math capability2/1, MathResult1 or CurveBatch2. Real v7 source reading remains existing host code; full v7 conversion/real workspace migration is P5-C, not a plugin importer.

References: [Android AIDL threading](https://developer.android.com/develop/background-work/services/aidl), [SQLite atomic commit](https://www.sqlite.org/atomiccommit.html). API24 is the maintained runtime acceptance target; physical power-cut guarantees are not claimed.
