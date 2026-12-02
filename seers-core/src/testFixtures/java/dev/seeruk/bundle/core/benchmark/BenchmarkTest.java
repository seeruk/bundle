package dev.seeruk.bundle.core.benchmark;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A benchmark, run by a mod's {@code benchmark} task rather than with its tests (see
 * {@link Benchmark}).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Tag("benchmark")
@Test
public @interface BenchmarkTest {}
