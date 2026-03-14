Feature: US-02 — Understand Bill Breakdown
  As a telecom customer
  I want to ask the assistant why my bill is higher than usual
  So that I can understand which charges drove the increase

  Scenario: S1 Customer asks why bill is high and receives overage explanation
    Given an authenticated customer session exists
    And the billing service returns a comparison with a data overage
    When the customer asks "Why is my bill so high this month?"
    Then the chat response status is 200
    And the agent response mentions overage
