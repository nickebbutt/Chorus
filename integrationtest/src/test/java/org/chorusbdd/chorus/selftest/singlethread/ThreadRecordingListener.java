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

import org.chorusbdd.chorus.executionlistener.ExecutionListener;
import org.chorusbdd.chorus.results.*;

import java.util.List;
import java.util.Set;

public class ThreadRecordingListener implements ExecutionListener {

    @Override
    public void testsStarted(ExecutionToken t, List<FeatureToken> features) {
        ThreadRecorder.record("Listener.testsStarted");
    }

    @Override
    public void testsCompleted(ExecutionToken t, List<FeatureToken> features, Set<CataloguedStep> cataloguedSteps) {
        ThreadRecorder.record("Listener.testsCompleted");
    }

    @Override
    public void featureStarted(ExecutionToken t, FeatureToken token) {
        ThreadRecorder.record("Listener.featureStarted");
    }

    @Override
    public void featureCompleted(ExecutionToken t, FeatureToken token) {
        ThreadRecorder.record("Listener.featureCompleted");
    }

    @Override
    public void scenarioStarted(ExecutionToken t, ScenarioToken token) {
        ThreadRecorder.record("Listener.scenarioStarted");
    }

    @Override
    public void scenarioCompleted(ExecutionToken t, ScenarioToken token) {
        ThreadRecorder.record("Listener.scenarioCompleted");
    }

    @Override
    public void stepStarted(ExecutionToken t, StepToken token) {
        ThreadRecorder.record("Listener.stepStarted");
    }

    @Override
    public void stepCompleted(ExecutionToken t, StepToken token) {
        ThreadRecorder.record("Listener.stepCompleted");
    }
}
