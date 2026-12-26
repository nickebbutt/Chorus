Feature: Hung Step

  Test that when a step hangs and does not respond to interrupts the results so far are still written

  The tests are aborted and fail, without running any remaining steps, scenarios or features
  While running this test we set the timeout value to 1 second

  Step-Macro: I run a step macro which hangs
    Given Chorus is working properly
    When I hang and ignore interrupts
    Then Chorus is working properly

  Scenario: This scenario completes before the step hangs
    Given Chorus is working properly

  Scenario: A step hangs
    Given Chorus is working properly
    When I run a step macro which hangs
    Then Chorus is working properly

  Scenario: This scenario is not run
    Given Chorus is working properly
