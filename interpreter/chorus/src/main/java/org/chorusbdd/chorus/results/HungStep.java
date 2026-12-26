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
package org.chorusbdd.chorus.results;

import java.io.Serializable;

/**
 * Describes a step which hung, causing the tests to be aborted
 *
 * This is immutable, and is separate from the StepToken since the tokens must only be changed by the interpreter thread
 */
public class HungStep implements Serializable {

    private static final long serialVersionUID = 1;

    private final String featureName;
    private final String scenarioName;
    private final String step;
    private final long timeTaken;
    private final String stackTrace;

    public HungStep(String featureName, String scenarioName, String step, long timeTaken, String stackTrace) {
        this.featureName = featureName;
        this.scenarioName = scenarioName;
        this.step = step;
        this.timeTaken = timeTaken;
        this.stackTrace = stackTrace;
    }

    /**
     * @return the name of the feature containing the hung step, including any configuration name
     */
    public String getFeatureName() {
        return featureName;
    }

    public String getScenarioName() {
        return scenarioName;
    }

    /**
     * @return the type and action of the hung step
     */
    public String getStep() {
        return step;
    }

    /**
     * @return how long the step had been running when it was abandoned, in milliseconds
     */
    public long getTimeTaken() {
        return timeTaken;
    }

    /**
     * @return the stack trace of the interpreter thread when it was abandoned, showing where the step was blocked
     */
    public String getStackTrace() {
        return stackTrace;
    }

    @Override
    public String toString() {
        return "'" + step + "' in scenario '" + scenarioName + "' of feature '" + featureName + "'";
    }
}
