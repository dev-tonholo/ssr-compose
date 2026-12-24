package dev.tonholo.ssrcompose.contracttests.fixture

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

public class ConstructorExposure(document: ScreenDocument) {
    init {
        check(document.hashCode() != 0)
    }
}

public open class Holder<T>

public class SupertypeExposure : Holder<ScreenDocument>()

public class BoundExposure<T : ScreenDocument>

@InternalSsrComposeApi
public class MarkedClassExposure(document: ScreenDocument) {
    init {
        check(document.hashCode() != 0)
    }
}

public class MarkedMemberExposure(document: ScreenDocument) {
    @InternalSsrComposeApi
    public val hash: Int = document.hashCode()
}

internal class InternalClassExposure(public val document: ScreenDocument)

public fun topLevelExposure(document: ScreenDocument): ScreenDocument = document
