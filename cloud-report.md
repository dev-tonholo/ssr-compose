UNFINISHED

# Review: text-rewriter-local-function (#35)

First results, on head `cbb2830` against base `51f0fcb`: no fault found so far. Local declaration shapes crash on the base and compile on the head. The bytecode of the rewritten `BasicText` calls is identical on base and head. Tests, breaks and the full check are still to run.
