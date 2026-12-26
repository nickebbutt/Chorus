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
package org.chorusbdd.chorus.interpreter.interpreter;

import org.chorusbdd.chorus.results.FeatureToken;
import org.chorusbdd.chorus.results.HungStep;
import org.chorusbdd.chorus.results.ScenarioToken;
import org.chorusbdd.chorus.results.StepToken;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Allows us to abandon the interpreter thread if a step method hangs
 *
 * Java provides no way to kill a thread, so if a step method ignores being interrupted when its scenario times out, all
 * we can do is abandon the interpreter thread which is running it, and abort the tests from another thread.
 *
 * The interpreter thread can only be abandoned while it is inside a step method. This guarantees that it is not part way
 * through updating the results or calling an ExecutionListener. If the step method does eventually return, the interpreter
 * thread is sent an InterpreterAbandonedError, so that it terminates without doing either of those things.
 *
 * Memory visibility: the interpreter thread calls stepMethodStarted after it last changed the tokens (or any state belonging
 * to an ExecutionListener) and the thread calling abandon then takes the same lock. So everything the interpreter thread did
 * before calling the step method is visible to the thread which aborts the tests, with no need for volatile fields.
 */
class HungStepGuard {

    private Thread interpreterThread;
    private FeatureToken feature;
    private ScenarioToken scenario;
    private StepToken executingStep;
    private long stepStartTime;
    private boolean abandoned;

    /**
     * Called by the interpreter thread when a scenario starts
     */
    synchronized void scenarioStarted(FeatureToken feature, ScenarioToken scenario) {
        this.interpreterThread = Thread.currentThread();
        this.feature = feature;
        this.scenario = scenario;
    }

    synchronized void scenarioFinished() {
        this.scenario = null;
    }

    /**
     * The interpreter thread is about to call a step method
     */
    synchronized void stepMethodStarted(StepToken step) {
        executingStep = step;
        stepStartTime = System.currentTimeMillis();
    }

    /**
     * The interpreter thread has returned from a step method
     *
     * @throws InterpreterAbandonedError if the interpreter thread was abandoned in the meantime
     */
    synchronized void stepMethodFinished() {
        if ( abandoned ) {
            throw new InterpreterAbandonedError();
        }
        executingStep = null;
    }

    /**
     * Abandon the interpreter thread, if it is currently inside a step method of the scenario supplied
     *
     * The scenario is checked because a timeout may fire just as its scenario ends and the next one starts
     *
     * @return the step which hung, or null if the interpreter thread could not be abandoned, or already had been
     */
    synchronized HungStep abandon(ScenarioToken timedOutScenario) {
        if ( abandoned || executingStep == null || scenario != timedOutScenario ) {
            return null;
        }
        abandoned = true;
        return new HungStep(
            feature.getNameWithConfiguration(),
            scenario.getName(),
            executingStep.toString(),
            System.currentTimeMillis() - stepStartTime,
            describeStackTrace(interpreterThread)
        );
    }

    static String describeStackTrace(Thread thread) {
        return Arrays.stream(thread.getStackTrace()).map(e -> "\tat " + e).collect(Collectors.joining(System.lineSeparator()));
    }

    /**
     * Unwinds an abandoned interpreter thread. This is an Error so that it isn't handled as a failure of the step or feature
     */
    static class InterpreterAbandonedError extends Error {

        private static final long serialVersionUID = 1;

        private InterpreterAbandonedError() {
            super("The interpreter thread was abandoned because a step did not respond to being interrupted");
        }
    }
}
