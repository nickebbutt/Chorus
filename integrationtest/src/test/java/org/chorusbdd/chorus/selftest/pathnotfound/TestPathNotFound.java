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
package org.chorusbdd.chorus.selftest.pathnotfound;

import org.chorusbdd.chorus.Chorus;
import org.chorusbdd.chorus.ChorusSuite;
import org.chorusbdd.chorus.pathscanner.PathNotFoundException;
import org.chorusbdd.chorus.selftest.ChorusSelfTestResults;
import org.chorusbdd.chorus.selftest.DefaultTestProperties;
import org.chorusbdd.chorus.selftest.ForkedRunner;
import org.chorusbdd.chorus.selftest.InProcessRunner;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.JUnitCore;

import static org.junit.Assert.*;

/**
 * A path which doesn't exist should be reported as an error, without exiting the JVM if the interpreter is embedded
 */
public class TestPathNotFound {

    private static final String EXISTING_PATH = "src/test/java/org/chorusbdd/chorus/selftest/hungstep";
    private static final String MESSAGE = "Cannot find file or directory named: does/not/exist";

    @Before
    public void setUp() {
        InProcessRunner.clearChorusProperties();
    }

    @Test
    public void anEmbeddedInterpreterThrowsAnExceptionForAFeaturePath() throws Exception {
        checkThrows("-f does/not/exist -h org.chorusbdd.chorus.selftest.pathnotfound");
    }

    @Test
    public void anEmbeddedInterpreterThrowsAnExceptionForAStepMacroPath() throws Exception {
        checkThrows("-f " + EXISTING_PATH + " -m does/not/exist -h org.chorusbdd.chorus.selftest.pathnotfound");
    }

    @Test
    public void aCommandLineRunExitsWithAFailureCode() throws Exception {
        DefaultTestProperties p = new DefaultTestProperties();
        p.put("chorusFeaturePaths", "does/not/exist");
        ChorusSelfTestResults results = new ForkedRunner().runChorusInterpreter(p);
        assertEquals(1, results.getInterpreterExitCode());
        assertTrue(results.getStandardError(), results.getStandardError().contains(MESSAGE));
        assertFalse(results.getStandardError(), results.getStandardError().contains("Exception"));
    }

    @Test
    public void aJUnitSuiteReportsThePath() throws Exception {
        try {
            new JUnitCore().run(new ChorusSuite(MissingPathSuite.class));
            fail("should throw an exception");
        } catch (PathNotFoundException e) {
            assertEquals(MESSAGE, e.getMessage());
        }
    }

    private void checkThrows(String args) throws Exception {
        try {
            new Chorus(args.split(" ")).run();
            fail("should throw an exception");
        } catch (PathNotFoundException e) {
            assertEquals(MESSAGE, e.getMessage());
        }
    }

    //not annotated with @RunWith, so that it isn't run as a test itself
    public static class MissingPathSuite {
        public static String getChorusArgs() {
            return "-f does/not/exist -h org.chorusbdd.chorus.selftest.pathnotfound";
        }
    }
}
