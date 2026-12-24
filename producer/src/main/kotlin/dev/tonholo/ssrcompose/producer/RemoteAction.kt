package dev.tonholo.ssrcompose.producer

/**
 * A callback of no argument that runs on the server when the app triggers it.
 */
public fun interface RemoteAction0 {
    public operator fun invoke()
}

/**
 * A callback of one argument that runs on the server when the app triggers it.
 *
 * @param A the type of the argument the app sends.
 */
public fun interface RemoteAction1<A> {
    public operator fun invoke(argument: A)
}

/**
 * A callback of two arguments that runs on the server when the app triggers it.
 *
 * @param A the type of the first argument the app sends.
 * @param B the type of the second argument the app sends.
 */
public fun interface RemoteAction2<A, B> {
    public operator fun invoke(first: A, second: B)
}

/**
 * A callback of three arguments that runs on the server when the app triggers it.
 *
 * @param A the type of the first argument the app sends.
 * @param B the type of the second argument the app sends.
 * @param C the type of the third argument the app sends.
 */
public fun interface RemoteAction3<A, B, C> {
    public operator fun invoke(first: A, second: B, third: C)
}

/**
 * A callback of four arguments that runs on the server when the app triggers it.
 *
 * @param A the type of the first argument the app sends.
 * @param B the type of the second argument the app sends.
 * @param C the type of the third argument the app sends.
 * @param D the type of the fourth argument the app sends.
 */
public fun interface RemoteAction4<A, B, C, D> {
    public operator fun invoke(first: A, second: B, third: C, fourth: D)
}
