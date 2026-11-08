# lava_plugin_api

Apache-2.0 contracts for independently installed Android plugins. Android API 24 minimum, compile SDK 37, JDK 17.

| Artifact | Responsibility | Runtime dependencies |
| --- | --- | --- |
| `com.lavacrafter.plugins:api:0.3.0-poc.1` | Base Binder discovery, peer identity, optional opaque document envelope/commit bridge | Android/Java only |
| `com.lavacrafter.plugins:math:0.3.0-poc.1` | Math capability, editor projection, bounded curve batches | `api` only |

The base has no math types, evaluator, renderer, application package names or plugin implementation. Other plugins can depend on `api` alone and provide their own capability Binder. A base-only Echo capability test verifies this boundary.

The current artifacts are experimental and unpublished. Base wire **3/0**, math capability **1/0**, envelope **1**, math source **lava.math/1**, editor projection **math-editor/1** and engine version evolve independently. Wire 3 rejects historical PoC wires 1/2; update both development APKs together.

Keep this checkout beside `lava_note` and `lava_math_plugin`; composite builds substitute both coordinates. Only the plugin APK depends on Symja Core. Both AARs package their public AIDL source.

```powershell
.\gradlew.bat :api:testDebugUnitTest :api:assembleRelease :math:assembleRelease
```

See [the protocol](docs/PROTOCOL_POC.md). Artifact publication, third-party discovery and production trust configuration remain later migration phases.

Runtime acceptance is maintained on API24 only. Compile SDK 37 is a separate build setting and does not add an API37 acceptance matrix.
