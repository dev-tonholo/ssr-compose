Crew role: worker · Dispatched by: engineering-manager · Item: #35, pull request #503, one point of a review bot

# Goal and why

A test draws a box with rounded corners, and all four corners have the same radius. A mistake that mixes up two corners in the consumer would still pass. The test must fail then.

# Size

Small: one test, under 40 changed lines.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `test/35/drawn-screen`, commit `f5af05a9fcd2b8c50247b6551729b00bd8afce7f`. Your branch: `crew/503-corner-radii`.

One commit with the message `fixup! test(consumer): check the background, border and corners of a drawn box` (`git commit --fixup=8227f28c`). This is the one exception to the Conventional Commit rule. Do not fold it.

# Facts

- The test: `consumer/src/jvmTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/DrawnBoxDecorationTest.kt`, "given a box with rounded corners, when drawn, then only the outside of each corner is empty". The box is 100 px wide and high at (20, 20), and the density is 1, so 1 dp is 1 px.
- The code it protects: `Decoration.Shape.toShape()` in `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/Decorated.kt`, lines 25 to 33.
- A corner with radius r meets its own diagonal at an inset of `r * (1 - 1 / sqrt(2))`, about 0.293 r, on both axes.

# What to do

Give the four corners four different radii, for example 10, 20, 30 and 40, with 10 at `topStart`, 20 at `topEnd`, 30 at `bottomEnd` and 40 at `bottomStart`. Two neighbours never add up to more than the 100 px side, so Compose does not shrink them. On the diagonal of each corner, check one pixel that is empty and one that is painted, close enough to the curve that no other of the four radii gives the same two answers. With the example, the curve is at about 2.9, 5.9, 8.8 and 11.7 px, so the empty and painted insets can be 1 and 4, 4 and 7, 7 and 10, and 10 and 13. Check the numbers against a real picture first, since the edge of the curve is blended.

Keep the checks of the painted border and of the center. Use named constants, and at most one short comment, for the formula. Rename the test if its name no longer says what it checks.

# Proof

Break `toShape()` in these ways, one at a time, and show the assertion that fails for each: swap `topStart` and `topEnd`; swap `bottomStart` and `bottomEnd`; use `topStart` for all four corners. Undo each break by editing.

# Commands

- `./gradlew :consumer:jvmTest --tests '*DrawnBoxDecorationTest*' :consumer:detekt --configuration-cache`
- In a throwaway worktree, `GIT_SEQUENCE_EDITOR=true git rebase -i --autosquash 1c0d55b2`: it must apply, and its last tree must equal your head. On the folded box commit run `./gradlew :consumer:jvmTest :consumer:detekt --configuration-cache`.

The full check of the common rules is not needed, since only one test changes. If Maven Central answers 429, wait two minutes and run the same command again.

# Done

The three breaks fail the test, the test is green without them, and the folded commit builds.

# What could go stale

Nothing outside the test file.

# Out of scope

The other drawing tests, `Decorated.kt` itself, right-to-left layouts, a run on a phone.

# When stuck

If the picture of the curve is not stable enough for one of the insets, move that inset by one pixel and say so in the report.
