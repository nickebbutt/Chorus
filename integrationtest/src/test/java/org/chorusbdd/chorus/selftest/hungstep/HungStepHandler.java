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

import org.chorusbdd.chorus.annotations.Handler;
import org.chorusbdd.chorus.annotations.Step;
import org.chorusbdd.chorus.logging.ChorusLog;
import org.chorusbdd.chorus.logging.ChorusLogFactory;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@Handler("Hung Step")
public class HungStepHandler {

    private static final long MAX_HANG_NANOS = TimeUnit.SECONDS.toNanos(20);

    private ChorusLog log = ChorusLogFactory.getLog(HungStepHandler.class);

    static volatile CountDownLatch wakeUp = new CountDownLatch(1);
    static volatile Thread hungThread;

    static void reset() {
        wakeUp = new CountDownLatch(1);
        hungThread = null;
    }

    /**
     * Wait for the hung step to end, so that nothing it logs appears in the output of a later test
     */
    static void wakeUpAndWait() throws InterruptedException {
        wakeUp.countDown();
        if ( hungThread != null ) {
            hungThread.join(10000);
        }
    }

    @Step("Chorus is working properly")
    public void isWorkingProperly() {
    }

    @Step("I hang and ignore interrupts")
    public String hang() {
        hungThread = Thread.currentThread();
        CountDownLatch latch = wakeUp;
        long deadline = System.nanoTime() + MAX_HANG_NANOS;
        while ( latch.getCount() > 0 && System.nanoTime() < deadline ) {
            try {
                latch.await(1, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                //a badly behaved step, which can't be interrupted
            }
        }
        log.warn("Woke up"); //logged on the interpreter thread, but should not be captured into the tokens
        return "woke up";
    }
}
