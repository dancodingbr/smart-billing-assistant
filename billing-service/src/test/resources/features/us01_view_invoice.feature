Feature: US-01 — View Current Invoice
  As a telecom customer
  I want to ask the assistant for my latest invoice summary
  So that I can quickly see the total amount due, due date, and key charges

  Scenario: S1 Invoice exists for the current billing cycle
    Given an active customer has an invoice for the current billing cycle totalling 89.99
    When the customer queries the current invoice endpoint
    Then the response status is 200
    And the invoice total amount is 89.99
    And the invoice status is "OPEN"

  Scenario: S2 No invoice generated yet for the current billing cycle
    Given an active customer has no invoice for the current billing cycle
    When the customer queries the current invoice endpoint
    Then the response status is 404
    And the error code is "NO_CURRENT_INVOICE"

  Scenario: S3 Account is suspended
    Given the customer account is suspended with an outstanding balance of 120.00
    When the customer queries the current invoice endpoint
    Then the response status is 422
    And the error code is "ACCOUNT_SUSPENDED"
    And the outstanding balance is 120.00
