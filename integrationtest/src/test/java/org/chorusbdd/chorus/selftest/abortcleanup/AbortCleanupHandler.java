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
package org.chorusbdd.chorus.selftest.abortcleanup;

import org.chorusbdd.chorus.annotations.ChorusResource;
import org.chorusbdd.chorus.annotations.Handler;
import org.chorusbdd.chorus.annotations.SpringContext;
import org.chorusbdd.chorus.annotations.Step;
import org.chorusbdd.chorus.processes.manager.ProcessManager;
import org.chorusbdd.chorus.sql.manager.SqlManager;

import javax.annotation.Resource;
import java.util.concurrent.CountDownLatch;

@Handler("Abort Cleanup")
@SpringContext("abortcleanup-context.xml")
public class AbortCleanupHandler {

    enum Hang { NO, IN_HANDLER, WRITING_TO_PROCESS }

    static volatile Hang hang = Hang.NO;
    static volatile CountDownLatch wakeUp = new CountDownLatch(1);
    static volatile Thread stepThread;
    static volatile SqlManager lastSqlManager;

    @Resource
    private SpringBean springBean;

    @ChorusResource("subsystem.processManager")
    private ProcessManager processManager;

    @ChorusResource("subsystem.sqlManager")
    private SqlManager sqlManager;

    @Step("I may hang")
    public void mayHang() {
        stepThread = Thread.currentThread();
        lastSqlManager = sqlManager;
        switch (hang) {
            case IN_HANDLER:
                while (wakeUp.getCount() > 0) {
                    try {
                        wakeUp.await();
                    } catch (InterruptedException e) {
                        //a badly behaved step, which can't be interrupted
                    }
                }
                break;
            case WRITING_TO_PROCESS:
                //the process never reads its std in, so this fills the buffer and blocks. It can't be interrupted, and it holds
                //the ProcessManager's lock
                processManager.writeToProcess(new String(new char[10_000_000]).replace('\0', 'x'), "sleeping", true);
                break;
            default:
        }
    }
}
