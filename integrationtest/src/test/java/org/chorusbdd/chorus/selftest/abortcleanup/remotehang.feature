Uses: Processes
Uses: Remoting
Uses: Web Sockets
Uses: SQL
Uses: Abort Cleanup

Feature: Remote Hang

  Test that all the resources used by the built in handlers are released, if the tests are aborted because a remote step hangs
  Here the remote process also ignores a request to stop

  Feature-Start:
    Given I start a sleeping process
    And I connect to the sleeping process
    And I start the web socket server
    And I connect to the memorydb database

  Scenario: Use the resources and hang
    Given I can call a remote step
    And I execute the statement 'values 1' on the memorydb database
    And I may hang
    When I call a remote step which hangs
    Then sleeping is running
