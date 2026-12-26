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
package org.chorusbdd.chorus.selftest.abortcleanup;

import org.chorusbdd.chorus.Chorus;
import org.chorusbdd.chorus.selftest.InProcessRunner;
import org.chorusbdd.chorus.selftest.abortcleanup.AbortCleanupHandler.Hang;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.net.ServerSocket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Collectors;

import static org.junit.Assert.*;

/**
 * An interpreter embedded in a long running process may be used for many test runs, so each one must release its resources,
 * even if the tests are aborted because a step hung
 */
public class TestAbortCleanup {

    private static final String FEATURE_DIR = "src/test/java/org/chorusbdd/chorus/selftest/abortcleanup/";
    private static final String CHORUS_ARGS =
        "-h org.chorusbdd.chorus.selftest.abortcleanup " +
        "-o ";

    @Before
    public void setUp() {
        InProcessRunner.clearChorusProperties();
        AbortCleanupHandler.wakeUp = new CountDownLatch(1);
        AbortCleanupHandler.stepThread = null;
        SpringBean.closed = false;
    }

    @After
    public void tearDown() throws InterruptedException {
        AbortCleanupHandler.hang = Hang.NO;
        AbortCleanupHandler.wakeUp.countDown();
        if ( AbortCleanupHandler.stepThread != null ) {
            AbortCleanupHandler.stepThread.join(10000);
        }
    }

    @Test(timeout = 120000)
    public void resourcesAreReleasedWhenTestsComplete() throws Exception {
        assertTrue(run(Hang.NO));
        checkResourcesReleased();
    }

    @Test(timeout = 120000)
    public void resourcesAreReleasedWhenAStepHangsAndTheTestsCanBeRunAgain() throws Exception {
        for ( int i = 0; i < 2; i++ ) {
            assertFalse(run(Hang.IN_HANDLER));
            assertTrue("the step should still be hung", AbortCleanupHandler.stepThread.isAlive());
            checkResourcesReleased();

            assertTrue("a later test run is not affected", run(Hang.NO));
            checkResourcesReleased();
        }
    }

    @Test(timeout = 120000)
    public void resourcesAreReleasedWhenAStepHangsWithinTheProcessManager() throws Exception {
        long start = System.currentTimeMillis();
        assertFalse(run(Hang.WRITING_TO_PROCESS));
        checkResourcesReleased();
        assertTrue("should not wait for the hung step", System.currentTimeMillis() - start < 30000);

        AbortCleanupHandler.stepThread.join(10000);
        assertFalse("stopping the process unblocks the step", AbortCleanupHandler.stepThread.isAlive());

        assertTrue("a later test run is not affected", run(Hang.NO));
        checkResourcesReleased();
    }

    @Test(timeout = 120000)
    public void resourcesAreReleasedWhenARemoteStepHangsAndTheProcessIgnoresARequestToStop() throws Exception {
        assertFalse(run(Hang.NO, "remotehang.feature", 3));
        checkResourcesReleased();

        AbortCleanupHandler.stepThread.join(10000);
        assertFalse("stopping the process unblocks the step", AbortCleanupHandler.stepThread.isAlive());

        assertTrue("a later test run is not affected", run(Hang.NO));
        checkResourcesReleased();
    }

    private boolean run(Hang hang) throws Exception {
        return run(hang, "abortcleanup.feature", hang == Hang.NO ? 30 : 3);
    }

    private boolean run(Hang hang, String feature, int timeoutSeconds) throws Exception {
        AbortCleanupHandler.hang = hang;
        SpringBean.closed = false;
        return new Chorus((CHORUS_ARGS + timeoutSeconds + " -f " + FEATURE_DIR + feature).split(" ")).run();
    }

    private void checkResourcesReleased() throws Exception {
        assertNotNull("the step was called", AbortCleanupHandler.stepThread);
        assertTrue("spring context closed", SpringBean.closed);
        List<String> processes = ProcessHandle.current().descendants()
            .filter(ProcessHandle::isAlive)
            .map(p -> p.info().commandLine().orElse(""))
            .filter(c -> c.contains(SleepingProcess.class.getName()))
            .collect(Collectors.toList());
        assertTrue("processes stopped " + processes, processes.isEmpty());

        //web socket server stopped
        ServerSocket s = new ServerSocket(9080);
        s.close();

        Field connections = AbortCleanupHandler.lastSqlManager.getClass().getDeclaredField("configNameToConnectionDetails");
        connections.setAccessible(true);
        assertTrue("sql connections closed", ((Map)connections.get(AbortCleanupHandler.lastSqlManager)).isEmpty());

        //requires --add-opens java.base/java.lang=ALL-UNNAMED, which is set in the gradle build
        Field hooks = Class.forName("java.lang.ApplicationShutdownHooks").getDeclaredField("hooks");
        hooks.setAccessible(true);
        List<String> chorusHooks = ((Map<Thread, Thread>)hooks.get(null)).keySet().stream()
            .map(Thread::getName)
            .filter(n -> n.endsWith("-ShutdownHook"))
            .collect(Collectors.toList());
        assertTrue("shutdown hooks removed " + chorusHooks, chorusHooks.isEmpty());
    }
}
