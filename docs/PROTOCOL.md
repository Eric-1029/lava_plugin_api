# Plugin protocol 1.0.0-alpha.1

The released contract between lava_note (host) and the math plugin, frozen for P8, and the sync
capability between lava_note and Lava Connect ([below](#sync-capability-comlavacraftersync-10)). The
detailed format of every math blob and the history of each addition are in
[PROTOCOL_POC.md](PROTOCOL_POC.md); this page is the summary a host or plugin author checks first.
`MathContractFreezeTest` and `SyncContractFreezeTest` fail when any transaction number, method signature,
protocol version, format number or status code below changes.

## Artifacts and versions

| Artifact | Version | Wire |
| --- | --- | --- |
| `com.lavacrafter.plugins:api` | 1.0.0-alpha.1 | base protocol 3/0 (`ILavaPlugin`: `negotiate`, `getCapability`) |
| `com.lavacrafter.plugins:math` | 1.0.0-alpha.1 | capability `com.lavacrafter.math` 2/9 (`IMathPlugin`, `IMathEvents`) |
| `com.lavacrafter.plugins:sync` | 1.0.0-alpha.1 | capability `com.lavacrafter.sync` 1/0 (`ISyncTransport`, `ISyncEvents`, `ISyncReceiver`, `SyncPeer`) |

Artifact versions and wire versions are independent: a new artifact may carry the same wire. The wire
only grows by appending methods under a new capability minor; existing transaction numbers, parameter
lists, blob formats and status codes never change within a capability major (2 for math, 1 for sync). A change that cannot be appended is a
new major and a new capability negotiation.

## Ownership

The host owns every document, object ID, persistence format, draft, cache, backup and file. The plugin
receives raw mathematical input and returns computation results; it never stores, imports or saves
anything and has no file path of its own. Output travels through a host-created empty regular file
(one per request); results are not a persistence format.

## Trust

Host and plugin bind explicitly by package, hold matching signing certificates, and the plugin's
service requires the host's signature-level permission `${hostApplicationId}.permission.BIND_LAVA_PLUGIN`.
Debug, Profile and Release builds pair with the same build type of the other app (`.debug`,
`.profile`, no suffix). A release plugin must be signed with the host's release key.

## Methods (IMathPlugin, all one-way)

| # | Method | Since | Lane | Request / result |
| --- | --- | --- | --- | --- |
| 1 | `openSession` | 2/0 | — | reports `onOpened(sessionId, pid, engine)` |
| 2 | `evaluate` | 2/0 | plot | expression → CurveBatch2 |
| 3 | `cancel` | 2/0 | plot | cancels up to a generation |
| 4 | `closeSession` | 2/0 | — | releases the session |
| 5 | `evaluateExact` | 2/1 | exact | expression → MathResult1 |
| 6 | `cancelExact` | 2/1 | exact | cancels up to a generation |
| 7 | `evaluateInputs` | 2/2 | exact | up to 16 raw inputs → ScalarBatch1 |
| 8 | `evaluateGraph` | 2/3 | plot | raw function → GraphResult1 |
| 9 | `solveGraphs` | 2/4 | plot | GraphSolve1 request → numerical zeros/extrema/crossings |
| 10 | `evaluateGeometry` | 2/5 | exact | GeometryEval1 → exact constructions and measurements |
| 11 | `analyzeGraph` | 2/6 | exact | raw function → GraphAnalysis1 (conditions, holes) |
| 12 | `evaluateCurve` | 2/7 | plot | raw curve → CurveResult1 (parametric, polar, implicit) |
| 13 | `differentiate` | 2/8 | exact | DerivativeEval request → derivative text, values, slopes |
| 14 | `solveExact` | 2/9 | exact | SolveEval request → exact solution sets |

Callbacks (`IMathEvents`, one-way): `onOpened`, `onEvaluated` (plot lane), `onError`, `onExactEvaluated`
(exact lane).

**Optional capabilities.** A host negotiates the highest minor it understands and calls only methods
at or below the minor the plugin granted; a plugin answers every method of its minor. A host must keep
working when a method is unavailable: 2/4 and later features (constructions solved by the plugin,
exact geometry, analysis, curves, derivatives, exact solution sets) degrade to "unsupported" or a
numerical answer, never to data loss. An older plugin is a supported configuration.

**Lanes.** The plot and exact lanes have independent, strictly increasing generations; each holds at
most one active and one pending request, and a newer generation replaces the pending one. One worker
serves both lanes in turn.

## Inputs

Raw input is the plugin's bounded dialect (LaTeX-like text the host stores as typed: fractions, roots,
powers, functions with parentheses, `\abs`, `\log_{b}`, finite sums, `\begin{cases}`, full-width ASCII).
Limits: 2048 UTF-16 characters per input, 16 inputs and 8192 characters per batch; per-format size and
count limits are in PROTOCOL_POC.md. Input hashes are SHA-256 over the raw text as typed.

## Error semantics

- **Results.** Function, curve, analysis, geometry, derivative and solve results carry a status:
  `READY` 0, `UNSUPPORTED` 1 (the input is outside what the plugin can compute), `TIMEOUT` 2 (the
  request's budget, at most 2000 ms, ran out). A `MathResult1` value is `EXACT`, `APPROXIMATE`
  (decimal value given), `UNDEFINED` (no real value), `UNSUPPORTED`, `UNEVALUATED` or `TIMEOUT`; an
  exact value never carries a decimal, and an approximation is never reported as exact.
- **Transport.** A malformed or oversized request, a bad output file or a decode failure is reported
  through the lane's callback with an error string, or `onError(sessionId, code, message)`; nothing
  is written as a result. Cancelled or replaced requests close their output without a result.
- **Host checks.** The host accepts a result only when session, generation, input hash, revision,
  engine key and request parameters match; anything else is discarded. The host enforces a 15 s
  deadline per request and treats an unreachable or frozen plugin as unavailable.
- **Engine key.** Each result names the engine (`symja-core-3.2.0/scalar-6/graph-5/analysis-2/curve-2/derivative-1/solve-1`
  in this release). A host must treat results from a different engine key as stale and recompute; the
  key changes when the same input may give a different result, without a wire change.

## Sync capability (`com.lavacrafter.sync` 1/0)

A transport app (Lava Connect) opens byte channels to devices it trusts; a sync client app (lava_note)
runs its own sync protocol over them. The transport owns device discovery, pairing, trust, the per-device
"allow sync" setting and the network; it never reads what travels on a channel. The client owns
everything about the synced data. The artifact depends on `api` only.

### Services and roles

| Direction | Service action | Bound by | `getCapability(CAPABILITY, 1, minor)` returns |
| --- | --- | --- | --- |
| client → transport | `com.lavacrafter.sync.TRANSPORT` | the client, with the transport's package set | `ISyncTransport` |
| transport → client | `com.lavacrafter.sync.RECEIVER` | the transport, when a peer opens a channel | `ISyncReceiver` |

Both services return an `ILavaPlugin` (base 3/0); each side negotiates the other's sync minor the same way
a host negotiates the math minor. The capability names the protocol; the service bound decides the role.

### Trust

Same rules as above: explicit binding by package, matching signing certificates, a signature-level
permission on both services, and `PeerIdentity.requireCaller` on every call in both directions. The
permission is named after the client: `${clientApplicationId}.permission.SYNC`
(`SyncProtocol.permission(...)`). **Both apps declare it** and both request it, so it is granted whichever
app is installed first; since builds of different types are signed with different keys, the name carries
the build type through the client's application ID. Builds pair with the same build type
(`.debug` with `.debug`, release with release). The transport has no profile build, so a profile client has
no transport and no sync. Package names live in each app's build configuration, not in this artifact.

### Methods

`ISyncTransport` (synchronous, every call returns at once):

| # | Method | Since | Behaviour |
| --- | --- | --- | --- |
| 1 | `String localDeviceId()` | 1/0 | this device's ID, in the same namespace as `SyncPeer.deviceId` |
| 2 | `SyncPeer[] peers()` | 1/0 | every trusted device, offline ones included |
| 3 | `ParcelFileDescriptor openChannel(String peerId)` | 1/0 | one end of a new channel to a ready peer, or null |
| 4 | `void setListener(ISyncEvents listener)` | 1/0 | replaces the caller's listener; null removes it |

`ISyncEvents` (one-way, delivered in order): 1 `onPeerChanged(SyncPeer peer)`: a peer appeared or any of
its fields changed, with its complete new state; 2 `onPeerRemoved(String deviceId)`: the peer is no longer
trusted. Events arrive on Binder threads and can overtake the reply to `peers()`, so an event may be newer
than the list. A client sets its listener first, holds back the events that arrive until it has applied the
result of `peers()`, and then applies them in order; that way it misses no change and never lets the older
list overwrite a newer event.

`ISyncReceiver` (synchronous): 1 `boolean onIncomingChannel(String peerId, ParcelFileDescriptor channel)`:
a peer opened a channel to this device. The receiver owns its copy of the descriptor either way. Only true
keeps the channel; the receiver then closes its copy when done. Anything else refuses it: false, an
exception (such as the `SecurityException` from `requireCaller`), or the receiver dying during the call. On
every path that does not return true the receiver closes its copy at once, and the transport closes the
stream. The call returns at once and does no sync work on the Binder thread.

The transport binds `RECEIVER` with `BIND_AUTO_CREATE` and keeps it bound until it has closed its own end of
every channel it handed over, so the client process stays as important as the transport while it works on
an incoming channel and is not cached or frozen in the middle of it. For a channel the client opened with
`openChannel`, keeping its own process running is the client's job.

### SyncPeer1

A structured parcelable: an int size (of the whole parcelable, itself included), then `deviceId`
(string), `name` (string, for display only), `online` (connected now), `allowed` (the user allows sync with
this device on this device), `ready` (a channel can be opened now: online, allowed on both devices, and the
peer accepts sync channels); booleans are int 0/1. Readers skip trailing fields they do not know and
keep defaults for fields an older writer did not send, so fields are only ever appended.

Device IDs are 1 to 128 lowercase ASCII letters, digits, `-`, `_` or `.`, starting with a letter or digit
and not ending with `.` (`SyncProtocol.isValidDeviceId`), so a valid ID is also a single file name: never `.`
or `..`, no separator, and two different IDs stay different on storage that ignores case or drops a trailing
dot. They stay the same while the device stays trusted. A device ID a side
cannot validate is ignored.

### Channels

- A channel is one end of a `SOCK_STREAM` Unix socket pair; the other end belongs to the transport, which
  carries the bytes to the same channel on the peer, in order and unchanged.
- `shutdown(SHUT_WR)` on a channel ends that direction: the peer reads end of stream and can still write
  back. Closing the descriptor ends the channel.
- When a direction ends any other way (a side closes without `shutdown(SHUT_WR)` first or dies, or the
  network fails), the transport closes its end, and the peer may read only an end of stream: on a socket
  pair that looks the same as a clean `shutdown(SHUT_WR)`. The transport therefore cannot promise that
  truncation shows as an error. The client's protocol on the channel must detect it itself, for example
  with length-prefixed messages or an explicit end message, and treat a stream that stops early as failed.
- `openChannel` returns null when the peer is unknown, not ready, or the transport has no free channel; it
  does not wait for the network. If the stream then fails to open, the transport closes its end.
- The transport limits how many channels are open and how fast each one goes; a channel's content is
  opaque to it.

### Errors

Calls from an untrusted caller throw `SecurityException`. A transport or client that cannot be bound,
negotiates no compatible minor or dies is unavailable: the other side treats sync as off, never as data
loss. Binder death of the listener removes it.
