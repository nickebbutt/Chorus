Uses: Single Thread Feature Scoped
Uses: Single Thread Scenario Scoped

Feature: Single Thread 1

  Test that one thread is used for all the features in a suite

  Scenario: First Scenario
    Given I call a feature scoped step
    And I call a scenario scoped step
    And I call a feature scoped step which is retried
    And I call a scenario scoped step which is retried

  Scenario: Second Scenario
    Given I call a feature scoped step
    And I call a scenario scoped step
