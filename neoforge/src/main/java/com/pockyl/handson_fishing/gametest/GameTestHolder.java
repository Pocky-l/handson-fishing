package com.pockyl.handson_fishing.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 1.21.11 line: marks a class of {@link GameTest}s, as NeoForge's annotation did; the classes are listed in {@link FishingGameTests}. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface GameTestHolder {
    String value();
}
