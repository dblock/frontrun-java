package org.dblock.frontrun.junit.fixture;

import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

public class Theta {
  @TestFactory
  Stream<DynamicTest> dynamic() {
    return Stream.of(dynamicTest("d1", () -> Events.ran("Theta#d1", 9)));
  }
}
