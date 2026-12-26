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
package org.chorusbdd.chorus.selftest.singlethread;

import org.chorusbdd.chorus.Chorus;
import org.chorusbdd.chorus.ChorusSuite;
import org.chorusbdd.chorus.selftest.InProcessRunner;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.JUnitCore;
import org.junit.runner.Result;

import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

import static java.util.Arrays.asList;
import static org.junit.Assert.*;

/**
 * Handler and execution listener methods are guaranteed to be called on the same thread for the whole of a test suite
 *
 * The only exception is testsAborted, which is called if a step hangs, see the hungstep tests
 */
public class TestSingleThread {

    private static final String CHORUS_ARGS =
        "-f src/test/java/org/chorusbdd/chorus/selftest/singlethread " +
        "-h org.chorusbdd.chorus.selftest.singlethread " +
        "-x org.chorusbdd.chorus.selftest.singlethread.ThreadRecordingListener";

    private static final Set<String> EXPECTED_CALLS = new TreeSet<>(asList(
        "FeatureScoped.constructor",
        "FeatureScoped.initializeScenario",
        "FeatureScoped.step",
        "FeatureScoped.retriedStep",
        "FeatureScoped.destroyScenario",
        "ScenarioScoped.constructor",
        "ScenarioScoped.initializeScenario",
        "ScenarioScoped.step",
        "ScenarioScoped.retriedStep",
        "ScenarioScoped.destroyScenario",
        "FeatureScoped.initializeFeature",
        "FeatureScoped.destroyFeature",
        "Listener.testsStarted",
        "Listener.testsCompleted",
        "Listener.featureStarted",
        "Listener.featureCompleted",
        "Listener.scenarioStarted",
        "Listener.scenarioCompleted",
        "Listener.stepStarted",
        "Listener.stepCompleted"
    ));

    @Before
    public void setUp() {
        InProcessRunner.clearChorusProperties();
        ThreadRecorder.calls.clear();
        ThreadRecorder.threads.clear();
    }

    @Test
    public void allCallsAreOnOneThread() throws Exception {
        assertTrue(new Chorus(CHORUS_ARGS.split(" ")).run());
        checkCalls();
    }

    @Test(timeout = 60000)
    public void allCallsAreOnOneThreadInAJUnitSuite() throws Exception {
        Result result = new JUnitCore().run(new ChorusSuite(SingleThreadSuite.class));
        assertEquals(4, result.getRunCount());
        assertTrue(result.getFailures().toString(), result.wasSuccessful());
        checkCalls();
    }

    private void checkCalls() {
        assertEquals("every type of call was made", EXPECTED_CALLS, new TreeSet<>(ThreadRecorder.calls));
        assertEquals("all calls were on one thread", 1, new HashSet<>(ThreadRecorder.threads).size());
    }

    //not annotated with @RunWith, so that it only gets run by the test above
    public static class SingleThreadSuite {
        public static String getChorusArgs() {
            return CHORUS_ARGS;
        }
    }
}
