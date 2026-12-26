Uses: Processes
Uses: Remoting
Uses: Web Sockets
Uses: SQL

Feature: Abort Cleanup

  Test that all the resources used by the built in handlers are released, if the tests are aborted because a step hangs

  Feature-Start:
    Given I start a sleeping process
    And I connect to the sleeping process
    And I start the web socket server
    And I connect to the memorydb database

  Scenario: Use the resources and maybe hang
    Given I can call a remote step
    And I execute the statement 'values 1' on the memorydb database
    When I may hang
    Then sleeping is running
