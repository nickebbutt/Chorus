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
package org.chorusbdd.chorus.interpreter.interpreter;

import org.chorusbdd.chorus.annotations.Scope;
import org.chorusbdd.chorus.context.ChorusContext;
import org.chorusbdd.chorus.executionlistener.ExecutionListenerSupport;
import org.chorusbdd.chorus.interpreter.interpreter.HungStepGuard.InterpreterAbandonedError;
import org.chorusbdd.chorus.interpreter.subsystem.SubsystemManager;
import org.chorusbdd.chorus.logging.ChorusLog;
import org.chorusbdd.chorus.logging.ChorusLogFactory;
import org.chorusbdd.chorus.parser.KeyWord;
import org.chorusbdd.chorus.pathscanner.HandlerClassDiscovery;
import org.chorusbdd.chorus.results.*;
import org.chorusbdd.chorus.stepinvoker.CompositeStepInvokerProvider;
import org.chorusbdd.chorus.stepinvoker.HandlerClassInvokerFactory;
import org.chorusbdd.chorus.stepinvoker.StepInvokerProvider;
import org.chorusbdd.chorus.stepinvoker.catalogue.StepCatalogue;
import org.chorusbdd.chorus.util.ChorusException;
import org.chorusbdd.chorus.util.NamedExecutors;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Created by: Steve Neal
 * Date: 29/09/11
 */
@SuppressWarnings("unchecked")
public class ChorusInterpreter {

    private ChorusLog log = ChorusLogFactory.getLog(ChorusInterpreter.class);

    private static final ScheduledExecutorService timeoutExcecutor = NamedExecutors.newSingleThreadScheduledExecutor("TimeoutExecutor");

    private static final long HUNG_STEP_POLL_MILLIS = 100;

    /**
     * The minimum time to allow for the tests to be aborted after a step hangs, before we give up
     */
    private static final long MIN_KILL_DELAY_MILLIS = 30000;

    private long scenarioTimeoutMillis = 360000;
    private List<String> handlerClassBasePackages = Collections.emptyList();

    private ExecutionListenerSupport executionListenerSupport;

    private HandlerClassDiscovery handlerClassDiscovery = new HandlerClassDiscovery();
    private SpringContextSupport springContextSupport = new SpringContextSupport();

    private ScheduledFuture scenarioTimeoutInterrupt;
    private ScheduledFuture scenarioTimeoutSecondInterrupt;
    private ScheduledFuture scenarioTimeoutAbandon;
    private ScheduledFuture scenarioTimeoutKill;

    private final HungStepGuard hungStepGuard = new HungStepGuard();
    private StepProcessor stepProcessor;

    //completed with the step which hung, or with null once the test run completes
    private CompletableFuture<HungStep> runResult;

    //the thread which is aborting the tests, or null. Volatile since it is read by the timeout thread
    private volatile Thread abortingThread;

    private volatile boolean exitJvmIfCannotAbort;

    private SubsystemManager subsystemManager;
    private HashMap<String, Class> allHandlerClasses;
    
    private StepCatalogue stepCatalogue = StepCatalogue.NULL_CATALOGUE;

    public ChorusInterpreter(ExecutionListenerSupport executionListenerSupport) {
        this.executionListenerSupport = executionListenerSupport;
        stepProcessor = new StepProcessor(executionListenerSupport, hungStepGuard);
    }

    public void initialize() {
        //load all available handler classes
        allHandlerClasses = handlerClassDiscovery.discoverHandlerClasses(handlerClassBasePackages);

        //make sure we catalogue all the local classpath handler steps, whether or not they are ever used
        stepCatalogue.addStepsForHandlerClasses(new ArrayList<>(allHandlerClasses.values()));
    }

    /**
     * Run the tests on a dedicated interpreter thread, returning once they complete or are aborted
     *
     * Everything testRun does takes place on that one thread, including all calls to handlers and execution listeners.
     *
     * If a step hangs, and does not respond to being interrupted when its scenario times out, then we abandon the interpreter
     * thread and call testsAborted on the calling thread. The interpreter thread has stopped changing the tokens and calling
     * listeners by then, although the hung step may still be running. The tokens must not be changed on the calling thread.
     *
     * @param testRun runs the tests, by calling runFeatures
     * @param testsAborted called if a step hangs
     * @return true if testRun completed, or false if the tests were aborted
     */
    public boolean runOnInterpreterThread(Runnable testRun, Consumer<HungStep> testsAborted) {
        runResult = new CompletableFuture<>();
        Thread interpreterThread = new Thread(() -> {
            try {
                testRun.run();
                runResult.complete(null);
            } catch (InterpreterAbandonedError e) {
                log.debug("A step which was abandoned has now returned, its result will be ignored");
                runResult.completeExceptionally(e); //no effect, unless this interpreter was reused after a step hung
            } catch (Throwable t) {
                runResult.completeExceptionally(t);
            }
        }, "ChorusInterpreter");
        interpreterThread.setDaemon(true); //a hung step must not prevent the JVM from exiting
        interpreterThread.start();

        HungStep hungStep = waitForResult(interpreterThread);
        if ( hungStep != null ) {
            log.error("Step " + hungStep + " did not respond to interrupt after scenario timeout, will abort the tests");
            abortingThread = Thread.currentThread();
            try {
                testsAborted.accept(hungStep);
            } finally {
                springContextSupport.disposeAll();
                stopTimeoutTasks();
                abortingThread = null;
            }
        }
        return hungStep == null;
    }

    /**
     * @return the step which hung, or null if the test run completed
     */
    private HungStep waitForResult(Thread interpreterThread) {
        while (true) {
            try {
                return runResult.get();
            } catch (InterruptedException e) {
                interpreterThread.interrupt(); //an interrupt is intended for the step which is running
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                if ( cause instanceof RuntimeException ) {
                    throw (RuntimeException)cause;
                } else if ( cause instanceof Error ) {
                    throw (Error)cause;
                }
                throw new ChorusException(cause);
            }
        }
    }

    public void runFeatures(ExecutionToken executionToken, List<FeatureToken> features) {
        //RUN EACH FEATURE
        for (FeatureToken feature : features) {
            try {
                runFeature(
                    executionToken,
                    feature
                );
            } catch (InterpreterAbandonedError e) {
                throw e;
            } catch (Throwable t) {
                log.error("Exception while running feature " + feature, t);
                executionToken.incrementFeaturesFailed();
            }
        } 
    }

    private void runFeature(ExecutionToken executionToken, FeatureToken feature) {

        executionListenerSupport.notifyFeatureStarted(executionToken, feature);
        //notify we started, even if there are missing handlers
        //(but nothing will be done)
        //this is still important so execution listeners at least see the feature (but will show as 'unimplemented')
        log.info("Running feature from file: " + feature.getFeatureFile() + (feature.isConfiguration() ? " in config " + feature.getConfigurationName() : ""));

        //check that the required handler classes are all available and list them in order of precedence
        List<Class> orderedHandlerClasses = new ArrayList<>();
        StringBuilder unavailableHandlersMessage = handlerClassDiscovery.findHandlerClassesForFeature(allHandlerClasses, feature, orderedHandlerClasses);
        boolean foundAllHandlerClasses = unavailableHandlersMessage.length() == 0;
        
        if ( ! foundAllHandlerClasses ) {
            log.warn("The following handlers were not available, failing feature " + feature.getName() + " " + unavailableHandlersMessage);
            feature.setUnavailableHandlersMessage(unavailableHandlersMessage.toString());
            executionToken.incrementUnavailableHandlers();
        } else {
            log.debug("The following handlers will be used " + orderedHandlerClasses);
        }

        boolean skipAllScenarios = ! foundAllHandlerClasses;
            

        try {
            HandlerManager handlerManager = new HandlerManager(feature, orderedHandlerClasses, springContextSupport, subsystemManager, executionToken.getProfile());
            if ( ! skipAllScenarios) {
                handlerManager.createFeatureScopedHandlers();
            }
            handlerManager.processStartOfFeature();

            runScenarios(executionToken, feature, feature.getScenarios(), handlerManager, skipAllScenarios);

            handlerManager.processEndOfFeature();
        } catch (Exception e) {
            log.error("Exception while running feature " + feature.getName(), e);
        }

        String description = feature.getEndState() == EndState.PASSED ? " passed! " : feature.getEndState() == EndState.PENDING ? " pending! " : " failed! ";
        log.trace("The feature " + description);

        if ( feature.getEndState() == EndState.PASSED) {
            executionToken.incrementFeaturesPassed();
        } else if ( feature.getEndState() == EndState.PENDING ) {
            executionToken.incrementFeaturesPending();
        } else {
            executionToken.incrementFeaturesFailed();
        }
        
        executionListenerSupport.notifyFeatureCompleted(executionToken, feature);
    }

    private void runScenarios(ExecutionToken executionToken, FeatureToken feature, List<ScenarioToken> scenarios, HandlerManager handlerManager, boolean skipAllScenarios) throws Exception {
        log.debug("Now running scenarios " + scenarios + " for feature " + feature);
        for (Iterator<ScenarioToken> iterator = scenarios.iterator(); iterator.hasNext(); ) {
            ScenarioToken scenario = iterator.next();

            boolean skip = false;
            if ( skipAllScenarios ) {
                log.warn("Skipping scenario " + scenario);
                skip = true;
            } else if ( feature.isFeatureStartScenarioFailed() && ! scenario.isFeatureStartScenario() && ! scenario.isFeatureEndScenario()) {
                log.warn("Skipping scenario " + scenario + " since " + KeyWord.FEATURE_START_SCENARIO_NAME + " failed");
                skip = true;
            }

            runScenario(
                executionToken,
                handlerManager,
                feature,
                scenario,
                skip
            );
        }
    }

    private void runScenario(ExecutionToken executionToken, HandlerManager handlerManager, FeatureToken feature, ScenarioToken scenario, boolean skipScenario) throws Exception {
        executionListenerSupport.notifyScenarioStarted(executionToken, scenario);
        log.info(String.format("Processing scenario: %s", scenario.getName()));

        //reset the ChorusContext for the scenario
        ChorusContext.destroy();

        handlerManager.setCurrentScenario(scenario);
        
        List<Object> handlerInstances = Collections.emptyList();
        if ( ! skipScenario) {
            handlerInstances = handlerManager.getOrCreateHandlersForScenario();
        }

        handlerManager.processStartOfScope(Scope.SCENARIO, handlerInstances);
        StepInvokerProvider p = getStepInvokers(handlerInstances);
        
        createTimeoutTasks(Thread.currentThread(), feature, scenario); //will interrupt or eventually abandon the thread if blocked

        log.debug((skipScenario ? "Skipping" : "Running") +  " scenario steps for Scenario " + scenario);
        stepProcessor.runSteps(executionToken, p, scenario.getSteps(), stepCatalogue, skipScenario);

        hungStepGuard.scenarioFinished();
        stopTimeoutTasks();
        clearTimeoutInterrupt();

        //the special start or end scenarios don't count in the execution stats
        if ( ! scenario.isStartOrEndScenario() ) {
            updateExecutionStats(executionToken, scenario);
        }
        
        handlerManager.processEndOfScope(Scope.SCENARIO, handlerInstances);
        executionListenerSupport.notifyScenarioCompleted(executionToken, scenario);
    }

    private StepInvokerProvider getStepInvokers(List<Object> handlerInstances) {
        CompositeStepInvokerProvider compositeStepProvider = new CompositeStepInvokerProvider();

        //Add a step provider for any local handler classes
        addLocalHandlerClassSteps(handlerInstances, compositeStepProvider);

        //Add a step provider for each subsystem which provides steps
        addSubsystemSteps(compositeStepProvider);

        return compositeStepProvider;
    }

    private void addSubsystemSteps(CompositeStepInvokerProvider compositeStepProvider) {
        List<StepInvokerProvider> stepProviderSubsystems = subsystemManager.getStepProviderSubsystems();
        for ( StepInvokerProvider s : stepProviderSubsystems ) {
            compositeStepProvider.addChild(s);
        }
    }

    private void addLocalHandlerClassSteps(List<Object> handlerInstances, CompositeStepInvokerProvider compositeStepProvider) {
        for ( Object handler : handlerInstances) {
            HandlerClassInvokerFactory f = new HandlerClassInvokerFactory(handler);
            compositeStepProvider.addChild(f);
        }
    }

    private void updateExecutionStats(ExecutionToken executionToken, ScenarioToken scenario) {
        if ( scenario.getEndState() == EndState.PASSED ) {
            executionToken.incrementScenariosPassed();
        } else if ( scenario.getEndState() == EndState.PENDING) {
            executionToken.incrementScenariosPending();
        } else {
            executionToken.incrementScenariosFailed();
        }
    }

    private void createTimeoutTasks(final Thread t, final FeatureToken feature, final ScenarioToken scenario) {
        hungStepGuard.scenarioStarted(feature, scenario);

        scenarioTimeoutInterrupt = timeoutExcecutor.schedule(new Runnable() {
            public void run() {
                timeoutIfStillRunning(t);
            }
        }, scenarioTimeoutMillis, TimeUnit.MILLISECONDS);

        scenarioTimeoutSecondInterrupt = timeoutExcecutor.schedule(new Runnable() {
            public void run() {
                timeoutIfStillRunning(t);
            }
        }, scenarioTimeoutMillis * 2, TimeUnit.MILLISECONDS);

        //the thread can only be abandoned while it is inside a step method, so keep trying until it is
        scenarioTimeoutAbandon = timeoutExcecutor.scheduleWithFixedDelay(new Runnable() {
            public void run() {
                abandonIfStillRunning(scenario);
            }
        }, scenarioTimeoutMillis * 3, HUNG_STEP_POLL_MILLIS, TimeUnit.MILLISECONDS);

        scenarioTimeoutKill = timeoutExcecutor.schedule(new Runnable() {
            public void run() {
                giveUpIfStillRunning(t);
            }
        }, scenarioTimeoutMillis * 3 + Math.max(scenarioTimeoutMillis, MIN_KILL_DELAY_MILLIS), TimeUnit.MILLISECONDS);
    }

    private void stopTimeoutTasks() {
        scenarioTimeoutInterrupt.cancel(true);
        scenarioTimeoutSecondInterrupt.cancel(true);
        scenarioTimeoutAbandon.cancel(true);
        scenarioTimeoutKill.cancel(true);
    }

    /**
     * If a step finished without noticing it was interrupted by a timeout, don't let the interrupt affect the next scenario
     */
    private void clearTimeoutInterrupt() {
        if ( stepProcessor.isInterruptingOnTimeout() ) {
            stepProcessor.setInterruptingOnTimeout(false);
            Thread.interrupted();
        }
    }

    private void abandonIfStillRunning(ScenarioToken scenario) {
        HungStep hungStep = hungStepGuard.abandon(scenario);
        if ( hungStep != null ) {
            runResult.complete(hungStep);
        }
    }

    private void timeoutIfStillRunning(Thread t) {
        if ( t.isAlive()) {
            log.warn("Scenario timed out after " + scenarioTimeoutMillis + " millis, will interrupt");
            stepProcessor.setInterruptingOnTimeout(true);
            t.interrupt(); //first try to interrupt to see if this can unblock/fail the scenario
        }
    }

    /**
     * The last resort, if something other than a step is stuck, most likely an ExecutionListener callback.
     *
     * We can't safely continue. If running from the command line then exit, but if embedded in another process that isn't our
     * decision to make, so we can only log an error
     */
    private void giveUpIfStillRunning(Thread interpreterThread) {
        //if a listener is stuck in testsAborted, the interpreter thread may already have ended
        Thread aborting = abortingThread;
        Thread stuckThread = aborting != null ? aborting : interpreterThread;
        if (stuckThread.isAlive()) {
            log.error("Could not abort the tests after scenario timeout, " +
                (exitJvmIfCannotAbort ? "will now exit" : "the thread which started the tests will remain blocked") +
                ". Thread '" + stuckThread.getName() + "' is stuck here:" + System.lineSeparator() +
                HungStepGuard.describeStackTrace(stuckThread)
            );
            if ( exitJvmIfCannotAbort ) {
                System.exit(1);
            }
        }
    }

    /**
     * @param exitJvmIfCannotAbort true to exit the JVM as a last resort, if the tests time out and can't be aborted
     */
    public void setExitJvmIfCannotAbort(boolean exitJvmIfCannotAbort) {
        this.exitJvmIfCannotAbort = exitJvmIfCannotAbort;
    }

    public void setHandlerClassBasePackages(List<String> handlerClassBasePackages) {
        this.handlerClassBasePackages = handlerClassBasePackages;
    }

    public void setDryRun(boolean dryRun) {
        this.stepProcessor.setDryRun(dryRun);
    }


    public void setScenarioTimeoutMillis(long scenarioTimeoutMillis) {
        this.scenarioTimeoutMillis = scenarioTimeoutMillis;
    }

    public void setSubsystemManager(SubsystemManager subsystemManager) {
        this.subsystemManager = subsystemManager;
    }


    public Set<CataloguedStep> getCataloguedSteps() {
        return stepCatalogue.getSteps();
    }

    public void setStepCatalogue(StepCatalogue stepCatalogue) {
        this.stepCatalogue = stepCatalogue;
    }
}
