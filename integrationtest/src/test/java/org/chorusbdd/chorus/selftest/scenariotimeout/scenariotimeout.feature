Feature: Scenario Timeout

  Test that a scenario will timeout once the scenario timeout period is elapsed

  First an attempt should be made to interrupt the interpreter thread
  This may or may not succeed in waking the blocked thread
  If it does succeed then the steps which was interrupted should be marked with TIMEOUT state and subsequent threads are skipped

  If the first interrupt fails to make the interpreter proceed then we try again. See the hungstep tests for what happens if that fails too
  While running this test we set the timeout value to 1 second

  We are not counting TIMEOUT separately from FAILED in the summary stats since timeout should be rare and we wish to be succinct
  - here a TIMEOUT step counts as a FAILED step

  Scenario: This scenario thread is interrupted due to scenario timeout
    Given Chorus is working properly
    And I try to sleep for 10 seconds
    Then the previous step ends in state TIMEOUT
    And the final steps end in state SKIPPED


  Scenario: The scenario should continue to run
    Given Chorus is working properly


  Scenario: This scenario ignores the first interrupt but not the second
    Given I enter a perpetually blocked step

