package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SettingsTest {
  private static final String[] PROPERTIES = {
    "frontrun.dir", "frontrun.only", "frontrun.record", "frontrun.enabled"
  };

  @AfterEach
  void clear() {
    for (String property : PROPERTIES) {
      System.clearProperty(property);
    }
  }

  @Test
  void readsSystemProperties() {
    System.setProperty("frontrun.dir", " out/frontrun ");
    System.setProperty("frontrun.only", "affected");
    System.setProperty("frontrun.record", "0");
    System.setProperty("frontrun.enabled", "0");
    Settings settings = Settings.fromEnvironment();
    assertEquals("out/frontrun", settings.dir());
    assertEquals("affected", settings.only());
    assertFalse(settings.record());
    assertFalse(settings.enabled());
  }

  @Test
  void treatsBlankPropertiesAsUnsetAndRecordsByDefault() {
    System.setProperty("frontrun.only", " ");
    Settings settings = Settings.fromEnvironment();
    assertTrue(settings.record());
    assertTrue(settings.enabled());
    if (System.getenv("FRONTRUN_ONLY") == null) {
      assertNull(settings.only());
    }
  }
}
