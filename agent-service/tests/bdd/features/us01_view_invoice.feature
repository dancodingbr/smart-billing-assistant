Feature: US-01 — View Current Invoice
  As a telecom customer
  I want to ask the assistant for my latest invoice summary
  So that I can quickly see the total amount due, due date, and key charges

  Scenario: S1 Customer asks for current bill and receives invoice summary
    Given an authenticated customer session exists
    And the billing service returns an invoice totalling 89.99
    When the customer asks "What is my current bill?"
    Then the chat response status is 200
    And the agent response mentions the amount 89.99
