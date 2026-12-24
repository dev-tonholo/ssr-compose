UNFINISHED

CHANGES REQUESTED

One medium finding so far: confirming a whole screen with many asked components is slower than before (`AppliedDocument.asConfirmed`). 10,000 rows, all asked: 9.4 ms before, 19.1 ms now on the desktop JVM, and 320,000 objects before, 848,000 now. The gates are still running.
