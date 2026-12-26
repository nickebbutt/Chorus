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
package org.chorusbdd.chorus.sql.manager;

import org.chorusbdd.chorus.executionlistener.ExecutionListener;
import org.chorusbdd.chorus.results.ExecutionToken;
import org.chorusbdd.chorus.results.HungStep;
import org.chorusbdd.chorus.util.ChorusException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.sql.*;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.logging.Logger;

import static java.util.Arrays.asList;
import static org.junit.Assert.*;

public class DefaultSqlManagerCleanupTest {

    private static final HungStep HUNG_STEP = new HungStep("feature", "scenario", "step", 1, "");

    private final MockDriver driver = new MockDriver();
    private final DefaultSqlManager sqlManager = new DefaultSqlManager();
    private final ExecutionListener listener = sqlManager.getExecutionListener();
    private final ExecutionToken token = new ExecutionToken("test");

    @Before
    public void setUp() throws SQLException {
        DriverManager.registerDriver(driver);
        listener.testsStarted(token, Collections.emptyList());
    }

    @After
    public void tearDown() throws SQLException {
        DriverManager.deregisterDriver(driver);
    }

    @Test
    public void allConnectionsAreClosedWhenTestsCompleteEvenIfOneFails() {
        connect("a");
        connect("failsToClose");
        connect("z");
        listener.testsCompleted(token, Collections.emptyList(), Collections.emptySet());
        assertEvents("close a", "close failsToClose", "close z");
    }

    @Test(timeout = 10000)
    public void connectionsAreAbortedWhenTestsAreAbortedSinceCloseCouldBlock() throws Exception {
        connect("blocksOnClose");
        connect("b");
        listener.testsAborted(token, Collections.emptyList(), HUNG_STEP);
        driver.aborted.await();
        assertEvents("abort b", "abort blocksOnClose");
    }

    @Test
    public void connectionsAreClosedWhenTestsAreAbortedIfTheDriverDoesNotSupportAbort() {
        connect("abortUnsupported");
        listener.testsAborted(token, Collections.emptyList(), HUNG_STEP);
        assertEvents("close abortUnsupported");
    }

    @Test
    public void aConnectionOpenedByAHungStepAfterTestsAreAbortedIsClosed() {
        listener.testsAborted(token, Collections.emptyList(), HUNG_STEP);
        try {
            connect("late");
            fail("should not be able to connect");
        } catch (ChorusException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("the tests have ended"));
        }
        assertEvents("close late");
    }

    private void assertEvents(String... events) {
        Collections.sort(driver.events);
        assertEquals(asList(events), driver.events);
    }

    private void connect(String name) {
        Properties p = new Properties();
        p.setProperty("driverClassName", MockDriver.class.getName());
        p.setProperty("url", "mock:" + name);
        sqlManager.connectToDatabase(name, p);
    }

    public static class MockDriver implements Driver {

        final List<String> events = new CopyOnWriteArrayList<>();
        final CountDownLatch aborted = new CountDownLatch(2);

        public Connection connect(String url, Properties info) {
            if ( ! acceptsURL(url) ) {
                return null;
            }
            String name = url.substring("mock:".length());
            return (Connection)Proxy.newProxyInstance(getClass().getClassLoader(), new Class[] {Connection.class}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "close":
                        events.add("close " + name);
                        if ( name.equals("failsToClose")) {
                            throw new SQLException("Failed to close");
                        } else if ( name.equals("blocksOnClose")) {
                            new CountDownLatch(1).await();
                        }
                        return null;
                    case "abort":
                        if ( name.equals("abortUnsupported")) {
                            throw new SQLFeatureNotSupportedException();
                        }
                        ((java.util.concurrent.Executor)args[0]).execute(() -> {
                            events.add("abort " + name);
                            aborted.countDown();
                        });
                        return null;
                    default:
                        throw new UnsupportedOperationException(method.getName());
                }
            });
        }

        public boolean acceptsURL(String url) {
            return url.startsWith("mock:");
        }

        public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
            return new DriverPropertyInfo[0];
        }

        public int getMajorVersion() {
            return 1;
        }

        public int getMinorVersion() {
            return 0;
        }

        public boolean jdbcCompliant() {
            return false;
        }

        public Logger getParentLogger() {
            return null;
        }
    }
}
