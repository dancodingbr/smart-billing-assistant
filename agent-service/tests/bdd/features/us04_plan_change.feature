Feature: US-04 — Request a Plan Change
  As a telecom customer
  I want to request an upgrade or downgrade of my current service plan
  So that I can adjust my service level without calling the support hotline

  Scenario: S1 Customer requests a plan upgrade and it is applied immediately
    Given an authenticated customer session exists
    And the provisioning service applies an upgrade immediately
    When the customer asks "I want to upgrade my plan"
    Then the chat response status is 200
    And the agent response confirms the upgrade
