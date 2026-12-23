# Showcase recording

`delivery.recording` holds the messages the sample producer sent in one delivery session. Each line holds what made the producer send the message, a tab and the message as JSON text. The wire is CBOR, so both builds turn each line into a CBOR frame when they read it. The text is JSON so that a change to the file can be reviewed. The session opens the screen, opens the order card, and runs the ticks until the courier picks the order up. The ticks run in groups that send one frame each: the first tick changes nothing, so it shares a group with the second. After each group the recorder reads one frame. A group that sends no frame fails the run, and so does a frame that nothing has read at the end. It does not check which tick of a group sent its frame.

Two builds read this one file:

- The sample server test `DeliveryContractTest` plays the same session against the real sample producer and fails when what the app bindings read has changed. That is the screen, the component names, their value keys, types and values, the slot names, and the texts in and outside the slots. Positions and sizes are not compared.
- The sample app test `ShowcaseContractTest` replays the frames through `SsrScreen` with the real `ShowcaseBindings`.

A normal test run never writes this file. After a change to the delivery screen or its bridges that the server test rejects on purpose, write the recording again and review the diff.

The server build needs the text layout library published first. The steps are in [Run the sample](../../README.md#run-the-sample). Publish it once, then record:

```sh
./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish
./gradlew -p samples/server recordShowcaseDelivery
```

Then run the server tests and the app tests again.
