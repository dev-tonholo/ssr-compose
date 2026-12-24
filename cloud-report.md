UNFINISHED

CHANGES REQUESTED

## Findings so far

Major: commit ec42ad5 is red on its own, and 5052904 is too. `:producer:test --tests '*DeviceChangeTest' --rerun` exits 1 on both (`expected [Light, Dark]`). ec42ad5 adds a test of behaviour that only 32d54e6 delivers. Fix: fold the test into 32d54e6.
