UNFINISHED

# Why a server scene can fail with "not found in RectList"

Compose posts a delayed callback of its spatial index to the AWT thread, and it changes the index while the scene thread uses it. A producer can meet this in production (to be proven with a producer test). The first way out to take is to run that callback on the scene thread.

## First result

`PROBE_SECONDS=300 PROBE_GATE=place PROBE_CONTENT=keyed PROBE_SCENES=1 PROBE_STATIC=30000 PROBE_SYNC=1` with `./gradlew :producer:test --tests "*ChurnProbeTest" --rerun`:

| Callback runs on | Runs | Failures |
|---|---|---|
| AWT thread (`PROBE_MODE=edt`, as Compose does) | 89 | 4 |
| scene thread (`PROBE_MODE=scene`) | 83 | 0 |
