/**
 * MIT License
 *
 * Copyright (c) 2026 Chorus BDD Organisation.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package org.chorusbdd.chorus.selenium.manager;

import org.chorusbdd.chorus.executionlistener.ExecutionListener;
import org.chorusbdd.chorus.results.ExecutionToken;
import org.chorusbdd.chorus.results.HungStep;
import org.chorusbdd.chorus.selenium.config.SeleniumConfig;
import org.chorusbdd.chorus.util.ChorusException;
import org.junit.Before;
import org.junit.Test;
import org.openqa.selenium.WebDriver;

import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;

import static java.util.Arrays.asList;
import static org.junit.Assert.*;

public class SeleniumManagerCleanupTest {

    private static final HungStep HUNG_STEP = new HungStep("feature", "scenario", "step", 1, "");
    private static final List<String> quit = new CopyOnWriteArrayList<>();

    private final SeleniumManagerImpl seleniumManager = new SeleniumManagerImpl();
    private final ExecutionListener listener = seleniumManager.getExecutionListener();
    private final ExecutionToken token = new ExecutionToken("test");

    @Before
    public void setUp() {
        quit.clear();
        listener.testsStarted(token, Collections.emptyList());
    }

    @Test
    public void allBrowsersAreClosedWhenTestsCompleteEvenIfOneFails() {
        openBrowsers("a", "failsToQuit", "b");
        listener.testsCompleted(token, Collections.emptyList(), Collections.emptySet());
        assertEquals(asList("a", "failsToQuit", "b"), quit);
    }

    @Test
    public void allBrowsersAreClosedWhenTestsAreAbortedEvenIfOneFails() {
        openBrowsers("a", "failsToQuit", "b");
        listener.testsAborted(token, Collections.emptyList(), HUNG_STEP);
        assertEquals(asList("a", "failsToQuit", "b"), quit);
    }

    @Test
    public void aBrowserOpenedByAHungStepAfterTestsAreAbortedIsClosed() {
        listener.testsAborted(token, Collections.emptyList(), HUNG_STEP);
        try {
            openBrowsers("late");
            fail("should not be able to open a browser");
        } catch (ChorusException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("the tests have ended"));
        }
        assertEquals(asList("late"), quit);
    }

    private void openBrowsers(String... names) {
        for ( String name : names ) {
            Properties p = new Properties();
            p.setProperty("webDriverFactoryClass", MockWebDriverFactory.class.getName());
            seleniumManager.openABrowser(p, name);
        }
    }

    public static class MockWebDriverFactory implements WebDriverFactory {

        public WebDriver createWebDriver(SeleniumConfig seleniumConfig) {
            String name = seleniumConfig.getConfigName();
            return (WebDriver)Proxy.newProxyInstance(getClass().getClassLoader(), new Class[] {WebDriver.class}, (proxy, method, args) -> {
                if ( method.getName().equals("quit")) {
                    quit.add(name);
                    if ( name.equals("failsToQuit")) {
                        throw new RuntimeException("Failed to quit");
                    }
                    return null;
                }
                return method.getName().equals("toString") ? name : null;
            });
        }
    }
}
