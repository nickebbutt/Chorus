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
package org.chorusbdd.chorus.selftest.hungstep;

import org.chorusbdd.chorus.Chorus;
import org.chorusbdd.chorus.logging.ChorusOut;
import org.chorusbdd.chorus.selftest.ChorusSelfTestResults;
import org.chorusbdd.chorus.selftest.DefaultTestProperties;
import org.chorusbdd.chorus.selftest.ForkedRunner;
import org.chorusbdd.chorus.selftest.InProcessRunner;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

/**
 * If a listener gets stuck while the tests are being aborted, Chorus should exit if it was run from the command line. But if
 * it is embedded in another process it must not exit, since that would stop the host process
 *
 * Chorus waits 30 seconds before giving up, so this tests both cases at the same time
 */
public class TestCannotAbort {

    private static final String PACKAGE = "org.chorusbdd.chorus.selftest.hungstep";
    private static final String FEATURE_DIR = "src/test/java/org/chorusbdd/chorus/selftest/hungstep";
    private static final String LISTENER = StuckListener.class.getName();

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    @Before
    public void setUp() {
        InProcessRunner.clearChorusProperties();
        HungStepHandler.reset();
        ChorusOut.setStdOutStream(new PrintStream(out, true));
    }

    @After
    public void tearDown() throws Exception {
        StuckListener.release.countDown();
        HungStepHandler.wakeUpAndWait();
        ChorusOut.setStdOutStream(System.out);
    }

    @Test(timeout = 90000)
    public void onlyACommandLineRunExitsTheJvm() throws Exception {
        CompletableFuture<ChorusSelfTestResults> commandLine = CompletableFuture.supplyAsync(this::runFromCommandLine);
        CompletableFuture<Boolean> embedded = CompletableFuture.supplyAsync(this::runEmbedded);

        ChorusSelfTestResults results = commandLine.get();
        assertEquals(1, results.getInterpreterExitCode());
        String commandLineOut = results.getStandardOutput();
        assertTrue(commandLineOut, commandLineOut.contains("Could not abort the tests after scenario timeout, will now exit"));
        assertTrue(commandLineOut, commandLineOut.contains("StuckListener.testsAborted("));

        while ( ! out.toString().contains("the thread which started the tests will remain blocked") ) {
            Thread.sleep(100);
        }
        assertTrue(out.toString(), out.toString().contains("StuckListener.testsAborted("));
        assertFalse(embedded.isDone());

        StuckListener.release.countDown();
        assertFalse("the tests fail", embedded.get(10, TimeUnit.SECONDS));
    }

    private ChorusSelfTestResults runFromCommandLine() {
        DefaultTestProperties p = new DefaultTestProperties();
        p.put("chorusFeaturePaths", FEATURE_DIR);
        p.put("chorusHandlerPackages", PACKAGE);
        p.put("chorusScenarioTimeout", "1");
        p.put("chorusExecutionListener", LISTENER);
        try {
            return new ForkedRunner().runChorusInterpreter(p);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private boolean runEmbedded() {
        try {
            return new Chorus(("-f " + FEATURE_DIR + " -h " + PACKAGE + " -o 1 -x " + LISTENER).split(" ")).run();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
