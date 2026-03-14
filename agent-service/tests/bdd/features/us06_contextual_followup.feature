Feature: US-06 — Contextual Follow-Up Questions
  As a telecom customer
  I want the assistant to remember what I discussed earlier in the conversation
  So that I do not have to repeat my account context when asking follow-up questions

  Scenario: S1 Customer asks a follow-up without repeating context
    Given an authenticated customer session exists with a pre-loaded invoice
    When the customer first asks "What is my current bill?"
    And the customer then asks "Why was it so high?"
    Then the chat response status is 200
    And the second response references the invoice without re-fetching it
