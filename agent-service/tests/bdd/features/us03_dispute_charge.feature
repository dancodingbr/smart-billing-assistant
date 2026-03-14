Feature: US-03 — Dispute a Charge
  As a telecom customer
  I want to flag a specific charge on my bill that I believe is incorrect
  So that it gets registered for review and I receive a reference number

  Scenario: S1 Customer disputes a charge and receives a reference number
    Given an authenticated customer session exists
    And the billing service accepts a new dispute and returns reference DISP-001
    When the customer asks "I want to dispute a charge on my bill"
    Then the chat response status is 200
    And the agent response mentions the dispute reference DISP-001
