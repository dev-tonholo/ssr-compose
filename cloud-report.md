UNFINISHED

# Why a server scene can fail with "not found in RectList"

Compose posts a delayed callback of its spatial index to the AWT thread, and it changes the index while the scene thread uses it. A producer can meet this in production (to be proven with a producer test). The first way out to take is to run that callback on the scene thread.

## First result

`PROBE_SECONDS=300 PROBE_GATE=place PROBE_CONTENT=keyed PROBE_SCENES=1 PROBE_STATIC=30000 PROBE_SYNC=1` with `./gradlew :producer:test --tests "*ChurnProbeTest" --rerun`:

| Callback runs on | Runs | Failures |
|---|---|---|
| AWT thread (`PROBE_MODE=edt`, as Compose does) | 89 | 4 |
| scene thread (`PROBE_MODE=scene`) | 83 | 0 |

## Second result: no injected timing

Same command, a screen of 30,000 boxes that replaces 200 rows, 450 s each, no gate and no held callback.

| Compose | Runs | Failures |
|---|---|---|
| unmodified | 289 | 22 |
| through the probe class, callback on the AWT thread | 364 | 10 |
| callback on the scene thread | 312 | 0 |
| callback never runs | 300 | 0 |

A real producer session fails the same way: the screen ends with `ScreenUnavailable`, the session and the scene thread go on.
