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

import org.chorusbdd.chorus.selftest.AbstractInterpreterTest;
import org.chorusbdd.chorus.selftest.ChorusSelfTestResults;
import org.chorusbdd.chorus.selftest.DefaultTestProperties;
import org.junit.After;
import org.junit.Before;

/**
 * A step which hangs and ignores interrupts should abort the tests, but the results so far should still be written
 */
public class TestHungStep extends AbstractInterpreterTest {

    final String featurePath = "src/test/java/org/chorusbdd/chorus/selftest/hungstep";

    final int expectedExitCode = 1;  //fail

    @Before
    public void setUp() {
        HungStepHandler.reset();
    }

    @After
    public void tearDown() throws Exception {
        HungStepHandler.wakeUpAndWait();
    }

    protected int getExpectedExitCode() {
        return expectedExitCode;
    }

    protected String getFeaturePath() {
        return featurePath;
    }

    protected void doUpdateTestProperties(DefaultTestProperties sysProps) {
        sysProps.put("chorusScenarioTimeout", "1");
    }

    protected void processActualResults(ChorusSelfTestResults actualResults) {
        //the exact stack trace varies between JVMs
        assertTrue(actualResults.getStandardOutput().contains("at org.chorusbdd.chorus.selftest.hungstep.HungStepHandler.hang("));
        removeFromStdOut(actualResults, "(?m)^\\tat .*\\n", true);
    }

}
