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
package org.chorusbdd.chorus.tools.webagent;

import org.chorusbdd.chorus.executionlistener.RemoteExecutionListenerMBean;
import org.chorusbdd.chorus.interpreter.startup.DynamicProxyMBeanCreator;
import org.chorusbdd.chorus.results.EndState;
import org.chorusbdd.chorus.results.ExecutionToken;
import org.chorusbdd.chorus.results.HungStep;
import org.junit.Test;

import java.util.ArrayList;

import static org.junit.Assert.*;

/**
 * If tests are aborted because a step hung, a remote web agent should still receive the suite and show it as failed
 */
public class WebAgentTestsAbortedTest {

    private static final int PORT = 10181;

    @Test(timeout = 30000)
    public void anAbortedSuiteIsStoredAsFailed() throws Exception {
        WebAgentSuiteListener suiteListener = new WebAgentSuiteListener(PORT, false);
        WebAgentFeatureCache cache = new WebAgentFeatureCache("test", 10);
        suiteListener.addExecutionListener(cache);
        suiteListener.start();
        try {
            DynamicProxyMBeanCreator connection = new DynamicProxyMBeanCreator("localhost", PORT);
            connection.connect();
            RemoteExecutionListenerMBean remoteListener = connection.createMBeanProxy(
                RemoteExecutionListenerMBean.JMX_EXECUTION_LISTENER_NAME, RemoteExecutionListenerMBean.class
            );
            ExecutionToken token = new ExecutionToken("aborted suite");
            remoteListener.testsAborted(token, new ArrayList<>(), new HungStep("feature", "scenario", "step", 1, "stack"));
            connection.dispose();

            while ( cache.getNumberOfTestSuites() == 0 ) { //received on another thread
                Thread.sleep(10);
            }
            assertEquals(EndState.FAILED, cache.getSuites().get(0).getEndState());
            assertEquals("only the web agent's copy is changed", EndState.PASSED, token.getEndState());
        } finally {
            suiteListener.stop();
        }
    }
}
