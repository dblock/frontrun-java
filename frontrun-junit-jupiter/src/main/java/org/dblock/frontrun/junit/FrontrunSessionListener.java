package org.dblock.frontrun.junit;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import org.dblock.frontrun.Session;
import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.LauncherSessionListener;

/**
 * Starts Frontrun before JUnit discovers tests, so that it can instrument classes and order them,
 * and saves what the run learned when the session closes.
 */
public final class FrontrunSessionListener implements LauncherSessionListener {
  static final String CLASS_ORDER = "junit.jupiter.testclass.order.default";
  static final String METHOD_ORDER = "junit.jupiter.testmethod.order.default";

  // The orderers are named, not referenced, because they implement Jupiter interfaces. A project
  // that runs JUnit 4 tests through the Vintage engine has no Jupiter, and loading an orderer
  // there would fail the whole run.
  static final String CLASS_ORDERER = "org.dblock.frontrun.junit.FrontrunClassOrderer";
  static final String METHOD_ORDERER = "org.dblock.frontrun.junit.FrontrunMethodOrderer";

  @Override
  public void launcherSessionOpened(LauncherSession session) {
    if (!Frontrun.session().isEnabled()) {
      return;
    }
    useByDefault(CLASS_ORDER, CLASS_ORDERER);
    useByDefault(METHOD_ORDER, METHOD_ORDERER);
  }

  @Override
  public void launcherSessionClosed(LauncherSession session) {
    Session frontrun = Frontrun.session();
    boolean complete = !frontrun.isSelecting() && System.getProperty("test") == null;
    frontrun.finish(complete);
  }

  /** Orders with Frontrun unless the project already chose an order. */
  private static void useByDefault(String parameter, String orderer) {
    if (System.getProperty(parameter) == null && !inPropertiesFile(parameter)) {
      System.setProperty(parameter, orderer);
    }
  }

  private static boolean inPropertiesFile(String parameter) {
    ClassLoader loader = Thread.currentThread().getContextClassLoader();
    try (InputStream in = loader.getResourceAsStream("junit-platform.properties")) {
      if (in == null) {
        return false;
      }
      Properties properties = new Properties();
      properties.load(in);
      return properties.containsKey(parameter);
    } catch (IOException e) {
      return false;
    }
  }
}
