Feature: US-05 — Check Payment Status
  As a telecom customer
  I want to know whether my last payment was received and applied to my account
  So that I can confirm my account is in good standing

  Scenario: S1 Customer asks if payment was received and gets confirmation
    Given an authenticated customer session exists
    And the billing service returns a PAID payment status
    When the customer asks "Did you receive my payment?"
    Then the chat response status is 200
    And the agent response confirms the payment was received
