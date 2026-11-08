# lava_plugin_api

Apache-2.0 transport contracts for independent Android compute plugins. Android API24 minimum, compile SDK37, JDK17.

| Artifact | Owns | Runtime dependencies |
| --- | --- | --- |
| `com.lavacrafter.plugins:api:0.4.0-poc.1` | Base negotiation, capability Binder, peer identity | Android/Java only |
| `com.lavacrafter.plugins:math:0.4.0-poc.1` | Compute session, bounded expression/curve transport, cancellation | `api` only |

Base wire **3/0** is unchanged; math capability is **2/0** and rejects the old save-oriented major1. Both experimental APKs must update together. Public AIDL is packaged in the AARs. Sibling composite builds substitute these unpublished coordinates; build API → plugin → host sequentially.

The API has no evaluator, renderer, editor projection, document codec, save callback or database. lava_note owns all source/draft/layout/ID/storage/migration; the plugin only computes with Symja Core. `DocumentEnvelope` moved into host storage; math-editor/LMATH are not compute transport formats.

Current results are numerical CurveBatch only. Exact symbolic results are required but remain **P5-B**, not a capability claimed by this artifact. See [protocol](docs/PROTOCOL_POC.md), [architecture](../lava_note/docs/ARCHITECTURE_AND_MIGRATION_PLAN.md) and [plan](../lava_math_plugin/plan/phase-05-feature-migration.md).

```powershell
.\gradlew.bat :api:testDebugUnitTest :api:assembleRelease :math:assembleRelease :api:lintDebug :math:lintDebug
```

Only API24 runtime acceptance is maintained. Compile/target SDK settings are separate from that maintenance scope. Publication, discovery and production entry migration remain later phases.
