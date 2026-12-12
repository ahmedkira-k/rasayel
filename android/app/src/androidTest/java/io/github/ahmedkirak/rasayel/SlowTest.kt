package io.github.ahmedkirak.rasayel

/** Waits for the real clock (a minute or more). Run on the CI emulator, skipped on Firebase Test Lab. */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class SlowTest
