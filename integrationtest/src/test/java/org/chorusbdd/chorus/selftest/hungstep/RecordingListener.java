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

import org.chorusbdd.chorus.executionlistener.ExecutionListener;
import org.chorusbdd.chorus.results.*;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Records the callbacks received, so we can check there are no more of them after the tests are aborted
 */
public class RecordingListener implements ExecutionListener {

    static final List<String> events = new CopyOnWriteArrayList<>();
    static final Set<Thread> otherThreads = new CopyOnWriteArraySet<>();
    static volatile Thread testsAbortedThread;
    static volatile HungStep hungStep;
    static volatile ExecutionToken executionToken;
    static volatile List<FeatureToken> features;

    static void reset() {
        events.clear();
        otherThreads.clear();
        testsAbortedThread = null;
        hungStep = null;
    }

    private void record(String event) {
        events.add(event);
        otherThreads.add(Thread.currentThread());
    }

    @Override
    public void testsStarted(ExecutionToken t, List<FeatureToken> f) {
        executionToken = t;
        features = f;
        record("testsStarted");
    }

    @Override
    public void testsCompleted(ExecutionToken t, List<FeatureToken> f, Set<CataloguedStep> cataloguedSteps) {
        record("testsCompleted");
    }

    @Override
    public void testsAborted(ExecutionToken t, List<FeatureToken> f, HungStep h) {
        events.add("testsAborted");
        testsAbortedThread = Thread.currentThread();
        hungStep = h;
    }

    @Override
    public void featureStarted(ExecutionToken t, FeatureToken feature) {
        record("featureStarted " + feature.getName());
    }

    @Override
    public void featureCompleted(ExecutionToken t, FeatureToken feature) {
        record("featureCompleted " + feature.getName());
    }

    @Override
    public void scenarioStarted(ExecutionToken t, ScenarioToken scenario) {
        record("scenarioStarted " + scenario.getName());
    }

    @Override
    public void scenarioCompleted(ExecutionToken t, ScenarioToken scenario) {
        record("scenarioCompleted " + scenario.getName());
    }

    @Override
    public void stepStarted(ExecutionToken t, StepToken step) {
        record("stepStarted " + step);
    }

    @Override
    public void stepCompleted(ExecutionToken t, StepToken step) {
        record("stepCompleted " + step + " " + step.getEndState());
    }
}
