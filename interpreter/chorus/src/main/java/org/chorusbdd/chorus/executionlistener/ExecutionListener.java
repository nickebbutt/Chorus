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
package org.chorusbdd.chorus.executionlistener;

import org.chorusbdd.chorus.results.*;

import java.util.List;
import java.util.Set;

/**
 * ExecutionListener can be registered with a ChorusInterpreter to receive callbacks during test execution.
 *
 * Each test run ends with a call to either testsCompleted or testsAborted, but never both. A listener which holds resources for
 * the duration of a test run should release them in the same way in either case.
 *
 * Threading: all callbacks for a test run take place on a single thread, the interpreter thread, with the exception of testsAborted
 *
 * Created by: Steve Neal
 * Date: 11/01/12
 */
public interface ExecutionListener {

    /**
     * @param testExecutionToken a token representing the current suite of tests starting execution
     * @param features
     */
    void testsStarted(ExecutionToken testExecutionToken, List<FeatureToken> features);

    /**
     * @param testExecutionToken a token representing the current suite of tests
     * @param features a List of features executed
     */
    void testsCompleted(ExecutionToken testExecutionToken, List<FeatureToken> features, Set<CataloguedStep> cataloguedSteps);

    /**
     * Called instead of testsCompleted if the tests had to be aborted, because a step hung and did not respond to being
     * interrupted after a scenario timeout
     *
     * No further callbacks take place for this test run. The step, scenario and feature which were running do not receive
     * their 'completed' callbacks, and any which had not started are never run. All of these steps have the end state NOT_RUN,
     * and are not included in the ResultsSummary. This means the end state of the ExecutionToken may still be PASSED, but
     * an aborted test run must always be treated as a failure.
     *
     * Threading: unlike all the other callbacks, this is called on the thread which started the interpreter, not on the
     * interpreter thread:
     * - no other callback is in progress, and any changes the listener made during earlier callbacks are visible, but
     *   ThreadLocal values set during earlier callbacks are not available
     * - Java provides no way to stop a thread, so the step which hung may still be running on the interpreter thread. If the
     *   listener has state or resources which steps can also access, then access to these must be thread safe. The step may
     *   hold locks, so avoid waiting for a lock which could be held while a step is running.
     * - the tokens must not be modified
     *
     * @param testExecutionToken a token representing the current suite of tests
     * @param features a List of all the features in the suite, including those which were not run
     * @param hungStep describes the step which hung
     */
    default void testsAborted(ExecutionToken testExecutionToken, List<FeatureToken> features, HungStep hungStep) {
    }

    /**
     * @param testExecutionToken a token representing the current suite of tests running
     * @param feature a token representing the feature which is starting
     */
    void featureStarted(ExecutionToken testExecutionToken, FeatureToken feature);

    /**
     * @param testExecutionToken a token representing the current suite of tests running
     * @param feature a token representing the feature which has just completed
     */
    void featureCompleted(ExecutionToken testExecutionToken, FeatureToken feature);

    /**
     * @param testExecutionToken a token representing the current suite of tests running
     * @param scenario a token representing the scenario which is starting
     */
    void scenarioStarted(ExecutionToken testExecutionToken, ScenarioToken scenario);

    /**
     * @param testExecutionToken a token representing the current suite of tests running
     * @param scenario a token representing the scenario which has just completed
     */
    void scenarioCompleted(ExecutionToken testExecutionToken, ScenarioToken scenario);

    /**
     * @param testExecutionToken a token representing the current suite of tests running
     * @param step a token representing the test stop which has just started execution
     */
    void stepStarted(ExecutionToken testExecutionToken, StepToken step);

    /**
     * @param testExecutionToken a token representing the current suite of tests running
     * @param step a token representing the test stop which has just completed execution
     */
    void stepCompleted(ExecutionToken testExecutionToken, StepToken step);

}
