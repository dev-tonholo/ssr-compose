package androidx.compose.ui;

import dev.tonholo.ssrcompose.producer.probe.IndexProbe;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;

/** Probe only: shadows the Compose UI class of the same name, to see and move its delayed callbacks. */
public final class Actuals_skikoKt {
    private Actuals_skikoKt() {
    }

    public static Object postDelayed(long delayMillis, Function0<Unit> block) {
        return IndexProbe.INSTANCE.postDelayed(delayMillis, block);
    }

    public static void removePost(Object token) {
        IndexProbe.INSTANCE.removePost(token);
    }
}
