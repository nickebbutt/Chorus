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
package org.chorusbdd.chorus.subsystem;

import org.chorusbdd.chorus.logging.ChorusLog;
import org.chorusbdd.chorus.logging.ChorusLogFactory;

/**
 * Makes sure the resources a subsystem holds (e.g. processes, connections) are released when a test run ends, however it ends.
 *
 * Several test runs may take place one after another in the same JVM, so we can't rely on the JVM exiting to do this.
 * A subsystem should call testsStarted and testsEnded from its ExecutionListener, calling testsEnded for both
 * testsCompleted and testsAborted. In case the JVM exits during a test run, a shutdown hook is also in place until testsEnded.
 *
 * Thread safety: releaseAll may be called on the interpreter thread, on the thread which started the interpreter if the tests are
 * aborted, or by the shutdown hook. In the latter two cases a step may still be running on the interpreter thread, so:
 * - releaseAll must be thread safe, and must not wait for a lock which is held while a step runs
 * - a step may acquire a resource just as we release them. So after storing a new resource where releaseAll can find it, the
 *   subsystem must check isReleased, and if so release the new resource and fail the step.
 */
public class SubsystemResources {

    private final ChorusLog log = ChorusLogFactory.getLog(SubsystemResources.class);

    private final String subsystemName;
    private final Runnable releaseAll;

    private volatile boolean released;
    private Thread shutdownHook;

    public SubsystemResources(String subsystemName, Runnable releaseAll) {
        this.subsystemName = subsystemName;
        this.releaseAll = releaseAll;
    }

    public synchronized void testsStarted() {
        released = false;
        if ( shutdownHook == null ) {
            shutdownHook = new Thread(this::release, subsystemName + "-ShutdownHook");
            Runtime.getRuntime().addShutdownHook(shutdownHook);
        }
    }

    public synchronized void testsEnded() {
        release();
        if ( shutdownHook != null ) {
            try {
                //otherwise the JVM would retain a reference to every subsystem instance ever used
                Runtime.getRuntime().removeShutdownHook(shutdownHook);
            } catch (IllegalStateException e) {
                log.trace("Not removing shutdown hook since the JVM is already shutting down");
            }
            shutdownHook = null;
        }
    }

    /**
     * @return true if the test run has ended, in which case no more resources should be acquired
     */
    public boolean isReleased() {
        return released;
    }

    //not synchronized, the shutdown hook must not have to wait if testsEnded is blocked
    private void release() {
        log.debug("Releasing any remaining resources for " + subsystemName);
        released = true;
        try {
            releaseAll.run();
        } catch (Throwable t) {
            log.error("Failed while releasing resources for " + subsystemName, t);
        }
    }
}
