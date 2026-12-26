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
package org.chorusbdd.chorus.processes.manager;

import org.chorusbdd.chorus.annotations.ExecutionPriority;
import org.chorusbdd.chorus.annotations.Scope;
import org.chorusbdd.chorus.executionlistener.ExecutionListener;
import org.chorusbdd.chorus.executionlistener.ExecutionListenerAdapter;
import org.chorusbdd.chorus.handlerconfig.ConfigurableManager;
import org.chorusbdd.chorus.logging.ChorusLog;
import org.chorusbdd.chorus.logging.ChorusLogFactory;
import org.chorusbdd.chorus.processes.manager.config.*;
import org.chorusbdd.chorus.processes.manager.process.ChorusProcess;
import org.chorusbdd.chorus.processes.manager.process.NamedProcess;
import org.chorusbdd.chorus.results.CataloguedStep;
import org.chorusbdd.chorus.results.ExecutionToken;
import org.chorusbdd.chorus.results.FeatureToken;
import org.chorusbdd.chorus.results.HungStep;
import org.chorusbdd.chorus.results.ScenarioToken;
import org.chorusbdd.chorus.subsystem.SubsystemResources;
import org.chorusbdd.chorus.util.ChorusException;
import org.chorusbdd.chorus.util.NamedExecutors;
import org.chorusbdd.chorus.util.assertion.ChorusAssert;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;


/**
 * The default implementation of Chorus' ProcessManager subsystem
 * 
 * Accessible by annotating a Handler field with 
 *   {@literal @}ChrousResource("subsystem.processManager")
 * 
 * ProcessManager processManager;
 */
public class ProcessManagerImpl extends ConfigurableManager<ProcessConfigBean> implements ProcessManager {

    private static ScheduledExecutorService processesHandlerExecutor = NamedExecutors.newSingleThreadScheduledExecutor("ProcessesHandlerScheduler");

    private ChorusLog log = ChorusLogFactory.getLog(ProcessManager.class);

    private final Map<String, NamedProcess> processes = new ConcurrentHashMap<>();

    /**
     * How long processes which are still running when the tests end are allowed to stop, before we stop them forcibly
     */
    private static final int STOP_TIMEOUT_SECONDS = 10;

    private final SubsystemResources resources = new SubsystemResources("ProcessManager", this::stopAllProcesses);
    
    private ExecutionListener processManagerExecutionListener = new ProcessManagerExecutionListener();
    private ChorusProcessFactory chorusProcessFactory = new ChorusProcessFactory();

    private volatile FeatureToken featureToken;

    public ProcessManagerImpl() {
        super(ProcessConfigBean.class);
    }


    // ----------------------------------------------------- Start/Stop Process

    /**
     * Starts a record Java process using properties defined in a properties file alongside the feature file
     *
     * @throws Exception
     */
    public synchronized void startProcess(String configName, String processName, Properties processProperties) throws Exception {

        ProcessManagerConfig runtimeConfig = getProcessManagerConfig(configName, processProperties);

        if ( runtimeConfig.isEnabled()) {  //could be disabled in some profiles
            doStart(processName, runtimeConfig);
        } else {
            log.info("Not starting process " + processName + " since enabled=false");
        }
    }

    private void doStart(String processName, ProcessManagerConfig runtimeConfig) throws Exception {
        NamedProcess namedProcess = new NamedProcess(processName, runtimeConfig);
        checkNotAlreadyStarted(namedProcess);

        ChorusProcess chorusProcess = chorusProcessFactory.startChorusProcess(namedProcess, featureToken);
        namedProcess.setProcess(chorusProcess);

        processes.put(processName, namedProcess);
        if ( resources.isReleased() ) {
            removeAndDestroy(processName);
            throw new ChorusException("Stopped process " + processName + " since the tests have ended");
        }

        chorusProcess.checkNoFailureWithin(namedProcess.getProcessCheckDelay());
    }

    private ProcessManagerConfig getProcessManagerConfig(String configName, Properties processProperties) {
        ProcessConfigBean config = getConfig(configName, processProperties, "process");
        incrementPortsIfDuplicateName(configName, config);
        return config;
    }

    /**
     *  If we already have an instance of a process with this name, auto increment ports to avoid a conflict
     */
    private void incrementPortsIfDuplicateName(String configName, ProcessConfigBean config) {
        int startedCount = getNumberOfInstancesStarted(configName);

        int debugPort = config.getDebugPort();
        if ( debugPort != -1) {
            config.setDebugPort(debugPort + startedCount);
        }

        int remotingPort = config.getRemotingPort();
        if (remotingPort != -1) {
            config.setRemotingPort(remotingPort + startedCount);
        }
    }

    private void checkNotAlreadyStarted(NamedProcess namedProcess) {
        String processName = namedProcess.getProcessName();
        ChorusAssert.assertFalse("There is already a process with the processName " + processName, processes.containsKey(processName));
    }


    public synchronized void stopProcess(String processName) {
        ChorusProcess p = processes.get(processName).getProcess();
        if (p != null) {
            try {
                p.destroy();
                log.debug("Stopped process: " + processName);
            } catch (Exception e) {
                log.warn("Failed to closeAllConnections process", e);
            } finally {
                processes.remove(processName);
            }
        } else {
            throw new ChorusException("There is no process named '" + processName + "' to stop");
        }
    }

    public synchronized void stopProcesses(Scope scope) {
        for (final NamedProcess pInfo : processes.values()) {
            if (pInfo.getProcessScope() == scope ) {
                log.debug("Stopping process named " + pInfo.getProcessName() + " scoped to " + scope);
                try {
                    stopProcess(pInfo.getProcessName());
                } catch (Exception e) {
                    log.warn("Error when stopping process named " + pInfo.getProcessName(), e);
                }
            }
        }
    }

    /**
     * This is not synchronized, since if the tests are aborted a step which hung may still hold the lock, e.g. if it is blocked
     * writing to a process. Destroying the process is likely to unblock it.
     *
     * Processes which don't stop when requested are stopped forcibly, so that they can't outlive the tests
     */
    public void stopAllProcesses() {
        for (final String name : new ArrayList<>(processes.keySet())) {
            try {
                removeAndDestroy(name);
            } catch (Exception e) {
                log.warn("Error when stopping process named " + name, e);
            }
        }
    }

    private void removeAndDestroy(String processName) {
        NamedProcess p = processes.remove(processName); //atomic, so only one thread will destroy each process
        if ( p != null ) {
            p.getProcess().destroy(STOP_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            log.debug("Stopped process: " + processName);
        }
    }

    // ----------------------------------------------------- Process Properties

    public synchronized Properties getProcessProperties(final String processName) {
        final NamedProcess namedProcess = processes.get(processName);
        return namedProcess == null ? null : namedProcess.getProperties();
    }

    // --------------------------------------------------------- Process Status

    public synchronized void checkProcessHasStopped(String processName) {
        NamedProcess p = processes.get(processName);
        if ( p == null ) {
            throw new ChorusException("There is no process named '" + processName + "' to check is stopped");
        }
        ChorusAssert.assertTrue("The process " + processName + " was not stopped", p.getProcess().isStopped());
    }

    public synchronized void checkProcessIsRunning(String processName) {
        NamedProcess p = processes.get(processName);
        if ( p == null ) {
            throw new ChorusException("There is no process named '" + processName + "' to check is running");
        }
        ChorusAssert.assertTrue("Check the process " + processName + " is running", ! p.getProcess().isStopped());
    }

    public void checkProcessIsNotRunning(String processName) {
        NamedProcess p = processes.get(processName);
        ChorusAssert.assertTrue("Check the process " + processName + " is not running",  p == null || p.getProcess().isStopped());
    }

    public synchronized void waitForProcessToTerminate(String processName) {
        NamedProcess p = processes.get(processName);
        if ( p == null ) {
            throw new ChorusException("There is no process named '" + processName + "' to wait to terminate");
        }
        int waitTime = p.getTerminateWaitTime();
        waitForProcessToTerminate(processName, waitTime);
    }

    // ---------------------------------------------------------- Process Comms

    public synchronized void readFromProcess(String pattern, String processName, boolean searchWithinLines) {
        ChorusProcess p = getAndCheckProcessByName(processName);
        p.waitForMatchInStdOut(pattern, searchWithinLines, TimeUnit.SECONDS, p.getConfiguration().getReadTimeoutSeconds());
    }

    public synchronized void readFromProcessWithinNSeconds(String pattern, String processName, boolean searchWithinLines, int seconds) {
        ChorusProcess p = getAndCheckProcessByName(processName);
        p.waitForMatchInStdOut(pattern, searchWithinLines, TimeUnit.SECONDS, seconds);
    }

    public synchronized void readFromProcessStdError(String pattern, String processName, boolean searchWithinLines) {
        ChorusProcess p = getAndCheckProcessByName(processName);
        p.waitForMatchInStdErr(pattern, true, TimeUnit.SECONDS, p.getConfiguration().getReadTimeoutSeconds());
    }

    public synchronized void readFromProcessStdErrorWithinNSeconds(String pattern, String processName, boolean searchWithinLines, int seconds) {
        ChorusProcess p = getAndCheckProcessByName(processName);
        p.waitForMatchInStdErr(pattern, true, TimeUnit.SECONDS, seconds);
    }

    public synchronized void writeToProcess(String line, String processName, boolean newLine) {
        ChorusProcess p = getAndCheckProcessByName(processName);
        p.writeToStdIn(line, newLine);
    }

    // -------------------------------------------------------- Private Methods


    private synchronized ChorusProcess getAndCheckProcessByName(String processName) {
        NamedProcess p = processes.get(processName);
        if ( p == null ) {
            ChorusAssert.fail("Could not find the process " + processName);
        }
        return p.getProcess();
    }

    public synchronized void waitForProcessToTerminate(String processName, int waitTimeSeconds) {
        NamedProcess p = processes.get(processName);
        if ( p == null ) {
            throw new ChorusException("There is no process named '" + processName + "' to wait for");
        }

        InterruptWaitTask t = new InterruptWaitTask(Thread.currentThread(), processName);
        processesHandlerExecutor.schedule(t, waitTimeSeconds, TimeUnit.SECONDS);

        try {
            p.getProcess().waitFor();
        } catch (InterruptedException e) {
            log.warn("Interrupted while waiting for process " + processName + " to terminate");
            throw new ChorusException("Process " + processName + " failed to terminate after " + waitTimeSeconds + " seconds");
        }
        t.setWaitFinished(); //prevent the interrupt, process finished naturally
    }

    @Override
    public int getNumberOfInstancesStarted(String configName) {
        int count = 0;
        for ( NamedProcess n : processes.values()) {
            if ( configName.equals(n.getConfigName())) {
                count++;
            }
        }
        return count;
    }

    class InterruptWaitTask implements Runnable {
        private Thread waitingThread;
        private String processName;
        private volatile boolean isWaitFinished;

        InterruptWaitTask(Thread waitingThread, String processName) {
            this.waitingThread = waitingThread;
            this.processName = processName;
        }

        public void setWaitFinished() {
            isWaitFinished = true;
        }

        public void run() {
            if ( ! isWaitFinished) {
                log.warn("The process named " + processName + " appears not to have terminated, will stop waiting");
                waitingThread.interrupt();
            }
        }
    }

    public ExecutionListener getExecutionListener() {
        return processManagerExecutionListener;
    }


    @ExecutionPriority(ExecutionPriority.PROCESS_MANAGER_PRIORITY)
    private class ProcessManagerExecutionListener extends ExecutionListenerAdapter {

        @Override
        public void testsStarted(ExecutionToken testExecutionToken, List<FeatureToken> features) {
            resources.testsStarted();
        }

        @Override
        public void testsCompleted(ExecutionToken testExecutionToken, List<FeatureToken> features, Set<CataloguedStep> cataloguedSteps) {
            resources.testsEnded();
        }

        @Override
        public void testsAborted(ExecutionToken testExecutionToken, List<FeatureToken> features, HungStep hungStep) {
            resources.testsEnded();
        }

        public void featureStarted(ExecutionToken testExecutionToken, FeatureToken feature) {
            ProcessManagerImpl.this.featureToken = feature;
        }

        /**
         * @param testExecutionToken a token representing the current suite of tests running
         * @param scenario a token representing the scenario which has just completed
         */
        @Override
        public void scenarioCompleted(ExecutionToken testExecutionToken, ScenarioToken scenario) {
            stopProcesses(Scope.SCENARIO);
        }

        /**
         * @param testExecutionToken a token representing the current suite of tests running
         * @param feature a token representing the feature which has just completed
         */
        @Override
        public void featureCompleted(ExecutionToken testExecutionToken, FeatureToken feature) {
            stopProcesses(Scope.FEATURE);
        }


    }}