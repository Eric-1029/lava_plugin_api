# lava_plugin_api

Apache-2.0 Android AIDL contract for an independently installed math compute service.

The current `0.1.0-poc.1` API is experimental. The host owns editing UI, drawing, and committed documents; the plugin evaluates expressions and returns a bounded batch of numerical samples through a file descriptor. It does not embed a remote View or provide per-frame drawing RPCs.

## Build

JDK 17, Android SDK 37, and `local.properties` with `sdk.dir` are required. The library minSdk is 24.

```powershell
.\gradlew.bat :api:assembleDebug
```

Both application repositories use a sibling composite build, substituting `com.lavacrafter.plugins:api:0.1.0-poc.1` with this `:api` module. Keep all three repositories side by side. No artifact has been published to a remote Maven repository.

See [PROTOCOL_POC.md](docs/PROTOCOL_POC.md) for the wire format, trust checks, threading, and ownership rules. This is not a stable v1 or a general plugin framework.
