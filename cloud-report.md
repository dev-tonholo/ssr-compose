UNFINISHED

# Review of 52-bridge-module-option

So far: the module tests and detekt pass on the head (exit 0). Gradle probes: a change of `moduleName` recompiles, no change is up to date, a second folder takes the compile from the cache. `moduleName = "a,b"` fails with "Wrong plugin option format: null". Still running: each commit alone, the breaks, the full check.
