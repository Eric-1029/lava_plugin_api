# lava_plugin_api

Apache-2.0 transport contracts for independent Android compute plugins. Android API24 minimum, compile SDK37, JDK17.

| Artifact | Owns | Runtime dependencies |
| --- | --- | --- |
| `com.lavacrafter.plugins:api:1.0.0-alpha.1` | Base negotiation, capability Binder, peer identity | Android/Java only |
| `com.lavacrafter.plugins:math:1.0.0-alpha.1` | Compute session, bounded scalar/function/curve/exact-value transport, function solving, exact geometry for constructions, function domain analysis (conditions and holes), parametric/polar/implicit curves, exact derivatives and slopes, exact solution sets of zeros/extrema/crossings, cancellation | `api` only |
| `com.lavacrafter.plugins:sync:1.0.0-alpha.1` | Sync capability between a transport app (Lava Connect) and a sync client (lava_note): trusted peers and their state, byte channels to a peer as file descriptors, incoming channels | `api` only |

The released contract (versions, methods by capability minor, optional-capability and error rules) is [docs/PROTOCOL.md](docs/PROTOCOL.md); format details and history are in [docs/PROTOCOL_POC.md](docs/PROTOCOL_POC.md).

Base wire **3/0** is unchanged; sync capability is **1/0**; math capability is **2/9** (2/5 exact geometry, 2/6 domain analysis, 2/7 curves, 2/8 derivatives, 2/9 exact solution sets) and rejects the old save-oriented major1. Use the matching math artifact in both APKs for the geometry extension; older2/0–2/4 computation clients retain their existing methods/formats. Public AIDL is packaged in the AARs. Sibling composite builds substitute these unpublished coordinates; build API → plugin → host sequentially.

The API has no evaluator, renderer, editor projection, document codec, save callback or database. lava_note owns all source/draft/layout/ID/storage/migration; the plugin only computes with Symja Core. `DocumentEnvelope` moved into host storage; math-editor/LMATH are not compute transport formats.

P5-C C2-1 adds ordered raw scalar batches for real input forms, using the existing exact lane/cancellation and closed result format. Main host transport is available in all variants; since P5-C every host math consumer (forms, functions, sampling, solving, geometry) computes through this contract.

Results are separate numerical `CurveBatch` and structured `MathResult` transports. Exact integers/rationals use decimal integer strings; optional approximations never replace them. The base wire stays unchanged when the math capability evolves. See [protocol](docs/PROTOCOL_POC.md), [architecture](../lava_note/docs/ARCHITECTURE_AND_MIGRATION_PLAN.md) and [plan](../lava_math_plugin/plan/phase-05-feature-migration.md).

```powershell
.\gradlew.bat :api:testDebugUnitTest :math:testDebugUnitTest :sync:testDebugUnitTest :api:assembleRelease :math:assembleRelease :sync:assembleRelease :api:lintDebug :math:lintDebug :sync:lintDebug
```

Only API24 runtime acceptance is maintained. Compile/target SDK settings are separate from that maintenance scope. Publication, discovery and production consumer migration remain C2-2/C2-3 work.
