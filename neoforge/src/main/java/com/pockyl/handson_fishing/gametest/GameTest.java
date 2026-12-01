package com.pockyl.handson_fishing.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 1.21.11 line: a game test as the 1.20.1 and 1.21.1 lines write it. Vanilla's annotation is gone (tests are registry entries since
 * 1.21.5); {@link FishingGameTests} reads this one and registers a function and a test instance for each method.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface GameTest {
    /** The structure, {@code handson_fishing:<template>}. */
    String template();

    int timeoutTicks() default 100;

    /** Tests of one batch run together; a batch of its own is an environment of its own. */
    String batch() default "default";

    boolean required() default true;
}
