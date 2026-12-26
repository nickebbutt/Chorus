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

import org.chorusbdd.chorus.annotations.*;

import java.util.concurrent.atomic.AtomicInteger;

@Handler(value = "Single Thread Scenario Scoped", scope = Scope.SCENARIO)
public class ScenarioScopedHandler {

    private final AtomicInteger attempts = new AtomicInteger();

    public ScenarioScopedHandler() {
        ThreadRecorder.record("ScenarioScoped.constructor");
    }

    @Initialize(scope = Scope.FEATURE)
    public void initializeFeature() {
        ThreadRecorder.record("ScenarioScoped.initializeFeature");
    }

    @Initialize(scope = Scope.SCENARIO)
    public void initializeScenario() {
        ThreadRecorder.record("ScenarioScoped.initializeScenario");
    }

    @Step("I call a scenario scoped step")
    public void callStep() {
        ThreadRecorder.record("ScenarioScoped.step");
    }

    @Step("I call a scenario scoped step which is retried")
    @PassesWithin(length = 5, pollFrequencyInMilliseconds = 10)
    public void callRetriedStep() {
        ThreadRecorder.record("ScenarioScoped.retriedStep");
        if ( attempts.incrementAndGet() < 3 ) {
            throw new AssertionError("Not yet");
        }
    }

    @Destroy(scope = Scope.SCENARIO)
    public void destroyScenario() {
        ThreadRecorder.record("ScenarioScoped.destroyScenario");
    }

    @Destroy(scope = Scope.FEATURE)
    public void destroyFeature() {
        ThreadRecorder.record("ScenarioScoped.destroyFeature");
    }
}
