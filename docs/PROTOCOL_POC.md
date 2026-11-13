# Compute-only PoC contract

Current P5-C C2-R2 exact geometry: base artifact **0.5.0-poc.1** / wire **3/0**, math artifact **0.9.0-poc.1** / capability **2/5** (`com.lavacrafter.math`). GeometryEval1 adds exact constructions and measurements; GraphSolve1 (2/4) adds numerical zeros/extrema/crossings. GraphResult1, ScalarBatch1, MathResult1, CurveBatch2 and existing AIDL transaction IDs remain unchanged. The older unpublished math-major1 document/save protocol is rejected.

## Ownership

lava_note owns all mathematical document/UI/edit state, object IDs, persistence formats, drafts, revisions, transactions, imports, backups and files. The plugin receives mathematical input, computes with Core and returns results; it never creates a document/ID, opens a source file, requests a save or supplies editor state. The API only defines computation data and transport.

The base artifact has no math or persistence types. Its Echo test runs with no math classes and verifies the former DocumentEnvelope class is absent. The math extension has no editor DTO or document-host bridge. Host production storage no longer needs an API dependency; P5-C C2-1 now provides a main-source scalar client in all host variants; numeric creation and point/radius settings now use it; existing function/geometry/sampling consumers have not yet switched.

## Base and trust

`negotiate(major, minor)` returns the supported base minor or -1. Historical base wires1/2 are rejected. This is side-effect-free; a failed query cannot invalidate other sessions.

`getCapability(id, major, requiredMinor)` returns a compatible Binder or null. Math major1, unknown IDs or a required minor above supported are rejected. Capability changes do not change base wire if base methods stay the same.

The applications retain explicit Service binding, package visibility, matching certificates, the signature permission `${hostApplicationId}.permission.BIND_LAVA_PLUGIN`, and actual Binder caller UID checks on RPCs/host callbacks. Known peer packages live in app configuration, never the API. Debug/Profile/Release use matching .debug/.profile/no-suffix peers. Debug and Profile APKs use the same local key; Release APKs must be signed with matching trusted certificates before installation. Publishing/discovery remains P8; arbitrary third-party discovery/signing is outside this phase.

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


## Raw scalar batches (math minor2)

Math artifact **0.6.0-poc.1** adds only `evaluateInputs(sessionId, generation, sourceRevision, String[] inputs, budgetMillis, outputFd)` after all six existing methods. Base artifact **0.5.0-poc.1** and wire3/0 are unchanged. Request this method only after math2/2 negotiation succeeds. A2/1 caller continues to request the existing methods and closed MathResult1 node set.

The batch occupies the existing exact lane and completes through `onExactEvaluated`; `cancelExact` cancels it. It does not create another callback/lifecycle protocol. Generations are shared with `evaluateExact`, so a consumer must not independently dispatch both methods using the same session lane. At most16 scalar fields,2048 UTF-16 characters per field and8192 total characters are accepted. Field order, including duplicate and malformed fields, is preserved. They are raw scalar expressions, not equations or free-variable graphs; blanks/variables/unsupported syntax return per-field Unsupported. Field errors do not discard valid neighbours. A malformed batch header/FD instead reports a transport error and cannot publish partial output.

Core interprets supported arithmetic/LaTeX fractions, roots, constants, log bases, elementary functions, and bounded finite sums in the plugin. The normalizer retains Pi/E and integer strings, never routes them through Double; scientific literals explicitly remain approximate. Sum bounds are also validated/evaluated by Core, with power/term/expansion limits. Before Core parsing, normalized input is limited to32 delimiter levels,1024 tokens and128 arithmetic operators; expansion≤16384 characters. C2-2 now evaluates bounded exponent subexpressions through Core after recursively checking their children. Rational exponent numerator/denominator limits still apply; finite non-rational exponents have magnitude≤511 and retain the original exact tree. Oversized exponent towers remain Unsupported. The engine key is scalar-input-2. The complete existing function/graph dialect still needs C2-2 alignment. The scalar interpreter temporarily coexists with the legacy host parser until C2-2/C2-3 replace all consumers; it is not a second evaluator added to the host. This is bounded input support, not full TeX/CAS. When a finite closed constant uses a supported Core head whose exact output cannot fit the closed MathResult1 operator set, the result is explicitly Approximate with a Decimal value/message, rather than inventing a new wire node or claiming exactness. The six required basic exact results remain Exact.

Budget0..2000ms is shared by the whole batch, not multiplied by field count. Remaining fields receive Timeout when it expires. Process Core initialization is performed on the worker before the scalar computation budget begins, and remains inside the host15s transport deadline; zero-budget batches do not themselves initialize Core. The service prewarms Core off the main thread. Cooperative cancellation and Core's absolute deadline still apply to computation. Integer/Boolean evaluator groups and inverse-trigonometric rule tables supplement the restricted initialization; other Core functions remain blocked by AST validation.

`ScalarBatch` format1: big-endian int32 format, int32 count, then for each result int32 byte length and an entire MathResult1 blob. Maximum1,100,000bytes; each entry≤64KiB, count1..16, exact EOF. Entries have the same revision/engine and never Unevaluated. Unknown formats/counts/lengths/truncation/trailing bytes fail decoding. Each entry's hash is SHA256 of its exact raw input, including whitespace/LaTeX, not the normalized Core text. The host checks session, generation, raw hash, field count/order, revision and announced engine before adapting results to its own models. Neither batch nor MathResult is a host persistence format.

The application-scoped host client serializes batches with a cancellable mutex. Each call owns one short-lived binding/session/output file and closes them on success, failure, cancellation or timeout. Main-thread callers suspend; negotiation, identity lookup, parsing, result IO/decoding run in the background. It has no source/write callback and does not mutate edit state; C2-2 now checks current raw inputs before preview/explicit submission; further function/geometry lifecycle integration remains pending. Source-format9 and its scalar input/cache models belong only to the host. Draw/hit/export must continue to consume prepared state rather than call this client synchronously.

## Raw functions and approximate contours (math minor3)

Math artifact **0.7.0-poc.1** appends `evaluateGraph` as transaction8 after the seven existing methods. Call it only after math2/3 negotiation. It uses the plot lane, `onEvaluated` and `cancel`; the exact/scalar lane stays independent. It never returns GraphResult1 from old `evaluate`, `evaluateExact` or `evaluateInputs` calls. No callback/base-wire change or new MathResult1 symbol/operator is introduced.

Inputs are a raw function (≤2048 UTF-16 characters), default variable (`x` or `y`), independent-axis and dependent-value ranges, optional inclusive domain endpoints (NaN means absent),2..16384 samples, a0..2000ms budget, host correlation revision/generation and a host-owned regular output FD. Finite ranges/endpoints are bounded to±1e8; ranges must increase, and two supplied domain endpoints must be ordered. Equations `y=`, `f(x)=`, `y(x)=` select Y_OF_X/x; `x=`, `f(y)=`, `x(y)=` select X_OF_Y/y. Bare expressions retain the default variable and Y_OF_X convention. The returned expression is the original equation body, not a simplified expression. LaTeX and finite sums share the plugin's bounded scalar interpreter. Unrecognized variables/heads and malformed input produce Unsupported; a valid real function with no finite values in the requested viewport is still Ready with NaN values. This is not general implicit-equation solving or a full TeX dialect.

GraphResult1 is big-endian and at most300KiB, with strict EOF. Fields in order: format int32; revision int64; hash/engine modified UTF; status int32 (Ready0, Unsupported1, Timeout2); original expression body/independent variable modified UTF; orientation int32 (Y_OF_X1, X_OF_Y2); minAxis/maxAxis/minValue/maxValue/domainMin/domainMax float64; computeNanos int64; count int32; then each independent-axis/dependent-value/connected-to-previous float64/float64/boolean. `CurveBatch.Point.x/y` carry these axis/value pairs; they are not screen coordinates. Samples are approximate, strictly increasing in axis, uniformly include both requested range endpoints, and may contain NaN dependent values, never infinity. Out-of-domain values are NaN. A connection may not cross a NaN; midpoint/jump checks break discontinuities. The original unevaluated Core tree is sampled so removable holes are not erased. Failure statuses have an empty body and no samples; no partial geometry is published. Cancellation discards output instead of returning a status for a superseded request.

The input hash is SHA256 of `input.length() + ":" + input + ":" + defaultVariable` encoded UTF-8 (length is UTF-16 units). Host additionally checks revision, announced engine, every range/domain endpoint and requested count before adapting to host-owned transient models. Stable source/object IDs, viewport/layout, storage, rendering and publication remain host concerns. The host prepares viewport-dependent geometry in the background for function editing, drawing, picking, labels, thumbnails and cold preview/PDF; these consumers perform no algebra or IPC while drawing/picking. Geometry constructions and dependency rebuilding use `solveGraphs` (math minor4). GraphResult1 must never become the authoritative source format.

The producer engine key is now `symja-core-3.2.0/scalar-input-2/graph-input-2`. It also checks at most16 variable-dependent denominator factors from the unevaluated Core tree, breaking a connection when an endpoint is zero/nonfinite or its sign changes across the interval. This catches removable rational holes between samples, including factored repeated denominators. It is a bounded numerical continuity guard, not complete symbolic domain solving: multiple roots inside one interval or nonfactored even-multiplicity roots may require later domain/adaptive work. The engine change invalidates old derived geometry; capability2/3, GraphResult1, artifact0.7.0-poc.1 and base wire3/0 are unchanged. C4 (2026-11-13) changes the key to `symja-core-3.2.0/scalar-input-3/graph-input-3`: before parsing, the plugin reads full-width ASCII (U+FF01–U+FF5E) and the ideographic space as their ASCII forms in scalar, geometry and graph inputs. Input hashes are still taken over the raw input as typed; no method, format, capability or artifact version changes. P6-1 (2026-11-13) changes it to `symja-core-3.2.0/scalar-input-4/graph-input-3`: in the real domain a scalar or typed geometry input is Undefined when any root, logarithm or inverse sine/cosine inside it has no real value, or when its result is a symbolic complex value (for example `(-8)^(1/3)` or `log(-1)`), matching the sampled graph path; no contract change. P6-2 changes it to `symja-core-3.2.0/scalar-input-5/graph-input-3`: exact values built from rationals and square roots are returned in a normal form (rationalized denominators, combined radicals, simple denesting, common rational content outside a sum) within the same MathResult1 node set; values are unchanged.

## Function solving for constructions (math minor4)

Math artifact **0.8.0-poc.1** appends `solveGraphs(sessionId, generation, sourceRevision, byte[] request, budgetMillis, outputFd)` as transaction9 after the eight existing methods. Call it only after math2/4 negotiation. It uses the plot lane, `onEvaluated` and `cancel`, exactly like `evaluateGraph`; no callback, base-wire or MathResult1 change. It replaces the host's former exp4j evaluation inside geometry constructions: the host keeps range selection, line representations, tolerance-free coordinate geometry and the choice of the candidate nearest to a user's guess, while every evaluation of a raw function happens in the plugin.

The request is a GraphSolve1 blob (≤40KiB, big-endian, strict EOF), decoded on the worker so a malformed batch reports a transport error. Format int32, problem count int32 (1..16), then per problem: kind int32, input/variable/second input/second variable modified UTF, minAxis/maxAxis float64, parameter count int32 and float64 parameters. Inputs share the raw function dialect, ≤2048 UTF-16 characters and the existing parsing of `evaluateGraph`; the batch is limited to 8192 characters. Ranges are finite, ±1e8 and ordered; equal endpoints request a single axis value (closed domain endpoints). Kinds:

| Kind | Meaning | Parameters |
| --- | --- | --- |
| ZEROS1 | roots of f on [min,max] | none |
| MINIMA2 / MAXIMA3 | local extrema of f | none |
| LINE4 | crossings with the infinite line through (x0,y0) with direction (dx,dy) | x0,y0,dx,dy (not both zero) |
| CIRCLE5 | crossings with a circle | cx,cy,r (r>0) |
| FUNCTION6 | crossings with g; equal orientations share the axis, otherwise f is y(x) and g is x(y) answering only inside its own axis gate | gateMin,gateMax |
| VALUES7 | f at listed axis values; min/max are NaN | 1..64 axis values |

The result is GraphSolve1 (≤80KiB, strict EOF): format int32, revision int64, engine modified UTF, computeNanos int64, solution count int32, then per solution status int32 (Ready0, Unsupported1, Timeout2), the SHA-256 of the problem's canonical encoding, orientation int32 (Y_OF_X1/X_OF_Y2 when Ready, else0), point count int32 and float64 pairs. Points are math (x,y) candidates; for VALUES they are (axis,value) pairs whose value may be NaN for undefined points. At most1024 points per problem and4096 per result; a problem with more candidates is Unsupported rather than silently truncated. Solutions keep request order; the host checks revision, engine, order/hashes, VALUES axes and coordinate bounds before use.

Root finding keeps the former host rules: uniform sampling (512..16384 by span), sign-change bisection to1e-6, residual minimisation for tangent roots, merging within8e-6; extrema use240 samples with local refinement; circles accept the former residual/radius tolerances. All values are approximate numerical candidates, not exact answers. The0..2000ms budget is shared by the batch; problems after it expires report Timeout, and cancellation discards the whole output. Failing problems do not discard valid neighbours.

The host computes these off the main thread and caches only Ready/Unsupported outcomes by problem content, so an answer is reused only for an identical problem. Constructions stay synchronous lookups: a preview waits for its own answers before it can be committed; a dependent widget keeps its previous geometry while an answer is pending, timed out or unreachable, and is removed only when a Ready answer shows the construction no longer exists. Exact construction results are not part of this format.

## Exact geometry (math minor5)

Math artifact **0.9.0-poc.1** appends `evaluateGeometry(sessionId, generation, sourceRevision, byte[] request, budgetMillis, outputFd)` as transaction10. Call it only after math2/5 negotiation. It uses the **exact lane**, `onExactEvaluated` and `cancelExact`, sharing generations with `evaluateExact`/`evaluateInputs`. No callback, base-wire, MathResult1 node or operator change.

The request is GeometryEval1 (≤128KiB, strict EOF, decoded on the worker): format int32, item count int32 (1..16), then per item kind int32, operand count int32 and operands. An operand is tagged int32: RAW1 + modified UTF (a user's raw input, scalar dialect of `evaluateInputs`, ≤2048 characters, 8192 per batch), VALUE2 + a MathResult1 value node (an exact value from an earlier result, so constructions chain; Decimal nodes and the variable x are rejected), or APPROXIMATE3 + float64 (a host double, finite and ≤1e12; never guessed into an exact number). Kinds, with operand count → outputs:

| Kind | Operands | Outputs (max candidates) |
| --- | --- | --- |
| MIDPOINT1 | x1 y1 x2 y2 | x y |
| DIVISION2 | x1 y1 x2 y2 k n | point k/n along the segment |
| LINE_LINE3 | two lines as point pairs | crossing (0..1; none when parallel) |
| CIRCLE_3P4 | three points | cx cy r (none when collinear) |
| LINE_CIRCLE5 | line point pair, cx cy r | crossings of the infinite line (0..2) |
| CIRCLE_CIRCLE6 | c1x c1y r1 c2x c2y r2 | crossings (0..2) |
| ROTATE7 | x y px py degrees | rotated point |
| MIRROR_LINE8 / PROJECT9 | x y, axis point pair | reflection / foot of the perpendicular |
| PARALLEL10 / PERPENDICULAR11 | reference pair, through point, length | line endpoints |
| PERPENDICULAR_BISECTOR12 / EXTEND13 | segment pair, length | line endpoints |
| TANGENT14 | cx cy r px py length | tangent at the circle point towards p |
| ANGLE_BISECTOR15 | a, vertex, b, length | line endpoints |
| LENGTH16 / ANGLE17 | x1 y1 x2 y2 | distance / direction in degrees (atan2 convention, atan2(0,0)=0) |
| CIRCLE_MEASURES18 | r | diameter circumference area |

Each kind follows the host's own definition, including its degenerate fallbacks (for example a zero-length reference uses the x direction), so an exact answer always describes the object the host draws. Multi-solution kinds return every real candidate; the host chooses the one matching its own drawn point by approximation.

The result is GeometryEval1 (≤1,100,000 bytes, strict EOF): format int32, revision int64, engine modified UTF, solution count int32, then per solution the SHA-256 of the item's canonical encoding, status int32 (Ready0, Unsupported1, Timeout2), candidate count int32 (≤2) and per candidate an arity int32 followed by length-prefixed MathResult1 blobs. Every output carries the item hash, revision and engine; the host checks order, hashes, candidate limits and arities. Outputs are Exact only when every operand is exact; any approximate operand makes every output of the item Approximate. An exact value outside the closed node set (for example ArcTan of a non-special value) is Approximate with a decimal, never a new node. Square roots stay exact only for rational radicands of at most 24 digits per part; larger ones are Approximate instead of spending the budget on factoring. Two-argument ArcTan is avoided because restricted Core does not evaluate its conditional expansion. The 0..2000ms budget is shared by the batch.

The host keeps its double geometry as the drawing and interaction projection and only asks for items with at least one exact operand, so dragging free (approximate) points causes no IPC. Answers are stored by the host as derived values bound to the exact double bits they describe; they are caches, not a document format.

## Host-local storage and migration

Host storage is outside this protocol. lava_note locally commits its own encoded document, revision and idempotent receipt in oneSQLite transaction using PERSIST/FULL, separately retaining ordered drafts and a single-writer lease. Saving is allowed when compute is missing, dead or incompatible; stale results do not prevent source/layout publication. Late local save completion cannot replace newer input or close an editor with newer edits.

The host reads old P4 LMATH payload1 and math-editor/1 drafts, retains object IDs and upgrades to host payload3 with local editor width/visibility and an optional host-owned exact cache (payload2 is also readable). Generic host SQLite schema2 discards old unpublished staging/pending writes without promoting them. These versions are host persistence versions, independent of math capability2/1, MathResult1 or CurveBatch2. P5-C C1 now upgrades real host source7 to8 while retaining original bytes; production consumer migration remains C2/C3. It is not a plugin importer.

References: [Android AIDL threading](https://developer.android.com/develop/background-work/services/aidl), [SQLite atomic commit](https://www.sqlite.org/atomiccommit.html). API24 is the maintained runtime acceptance target; physical power-cut guarantees are not claimed.

## math2/6: function domain analysis (P6-3)

Capability minor 6 and artifact `0.10.0-poc.1` append the ninth method `analyzeGraph(sessionId, generation, sourceRevision, input, defaultVariable, budgetMillis, output)` on the exact lane (shares generations and `cancelExact`, reports through `onExactEvaluated`). The plugin writes one `GraphAnalysis1`: status (READY/UNSUPPORTED/TIMEOUT), the input hash (`GraphResult.hashInput`), engine, the function's variable and orientation, up to 16 conditions (`≠`, `>`, `≥`, `<`, `≤` with an exact MathResult1 bound and a double) and up to 16 removable holes (exact axis and value trees with doubles). `complete` is false when some real-domain restriction could not be expressed (for example a trigonometric denominator or a nonlinear radicand); listed items are still correct. The analysis depends on the raw input only, never on a viewport, and is not a document format. Earlier methods, formats and transaction order are unchanged; a host that negotiated 2/5 or lower never calls it. Engine key: `symja-core-3.2.0/scalar-input-5/graph-input-3/analysis-1`.

