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
import org.chorusbdd.chorus.ChorusSuite;
import org.chorusbdd.chorus.results.FeatureToken;
import org.chorusbdd.chorus.results.HungStep;
import org.chorusbdd.chorus.results.StepToken;
import org.chorusbdd.chorus.selftest.InProcessRunner;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.JUnitCore;
import org.junit.runner.Result;
import org.junit.runner.notification.Failure;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static java.util.Arrays.asList;
import static org.junit.Assert.*;

/**
 * Test the results when a step hangs, both when Chorus is run directly and as a JUnit suite
 */
public class TestHungStepResults {

    private static final String CHORUS_ARGS =
        "-f src/test/java/org/chorusbdd/chorus/selftest/hungstep " +
        "-h org.chorusbdd.chorus.selftest.hungstep " +
        "-o 1";

    @Before
    public void setUp() {
        InProcessRunner.clearChorusProperties();
        HungStepHandler.reset();
        RecordingListener.reset();
    }

    @After
    public void tearDown() throws Exception {
        HungStepHandler.wakeUpAndWait();
    }

    @Test
    public void aHungStepWhichLaterWakesUpDoesNotChangeTheResults() throws Exception {
        boolean passed = new Chorus((CHORUS_ARGS + " -x " + RecordingListener.class.getName()).split(" ")).run();
        assertFalse(passed);

        List<String> eventsBefore = new ArrayList<>(RecordingListener.events);
        String resultsBefore = describeResults();
        assertEquals(asList("stepStarted When I hang and ignore interrupts", "testsAborted"), eventsBefore.subList(eventsBefore.size() - 2, eventsBefore.size()));
        assertTrue(resultsBefore, resultsBefore.contains("I hang and ignore interrupts NOT_RUN"));
        assertTrue("step should still be hung", HungStepHandler.hungThread.isAlive());

        HungStepHandler.wakeUp.countDown();
        HungStepHandler.hungThread.join(10000);

        assertFalse("interpreter thread should terminate", HungStepHandler.hungThread.isAlive());
        assertEquals(eventsBefore, RecordingListener.events);
        assertEquals(resultsBefore, describeResults());
    }

    @Test
    public void theHungStepIsDescribed() throws Exception {
        new Chorus((CHORUS_ARGS + " -x " + RecordingListener.class.getName()).split(" ")).run();

        HungStep hungStep = RecordingListener.hungStep;
        assertEquals("Hung Step", hungStep.getFeatureName());
        assertEquals("A step hangs", hungStep.getScenarioName());
        assertEquals("When I hang and ignore interrupts", hungStep.getStep());
        assertTrue("" + hungStep.getTimeTaken(), hungStep.getTimeTaken() >= 2500);
        assertTrue(hungStep.getStackTrace(), hungStep.getStackTrace().contains("HungStepHandler.hang("));
    }

    @Test
    public void onlyTestsAbortedIsCalledOnTheCallingThread() throws Exception {
        new Chorus((CHORUS_ARGS + " -x " + RecordingListener.class.getName()).split(" ")).run();
        assertSame(Thread.currentThread(), RecordingListener.testsAbortedThread);
        assertEquals(Collections.singleton(HungStepHandler.hungThread), RecordingListener.otherThreads);
    }

    @Test(timeout = 60000)
    public void aHungStepFailsItsScenarioAndThoseNotRunInAJUnitSuite() throws Exception {
        Result result = new JUnitCore().run(new ChorusSuite(HungSuite.class));

        assertEquals(4, result.getRunCount());
        List<String> failed = result.getFailures().stream()
            .map(Failure::getDescription)
            .map(d -> d.getMethodName())
            .collect(Collectors.toList());
        assertEquals(asList("A step hangs", "This scenario is not run", "This feature is not run"), failed);
        result.getFailures().forEach(f ->
            assertTrue(f.getMessage(), f.getMessage().contains("a step hung: 'When I hang and ignore interrupts' in scenario 'A step hangs'"))
        );
    }

    private static String describeResults() {
        StringBuilder sb = new StringBuilder(RecordingListener.executionToken.getResultsSummary().toString());
        for ( FeatureToken f : RecordingListener.features ) {
            f.getScenarios().forEach(s -> describeSteps(s.getSteps(), sb));
        }
        return sb.toString();
    }

    private static void describeSteps(List<StepToken> steps, StringBuilder sb) {
        for ( StepToken s : steps ) {
            sb.append("\n").append(s).append(" ").append(s.getEndState()).append(" ").append(s.getMessage()).append(" ").append(s.getTimeTaken())
                .append(" ").append(s.getInterpreterOutput());
            describeSteps(s.getChildSteps(), sb);
        }
    }

    //not annotated with @RunWith, so that it only gets run by the test above
    public static class HungSuite {
        public static String getChorusArgs() {
            return CHORUS_ARGS;
        }
    }
}
