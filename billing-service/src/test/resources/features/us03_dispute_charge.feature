Feature: US-03 — Dispute a Charge
  As a telecom customer
  I want to flag a specific charge on my bill that I believe is incorrect
  So that it gets registered for review and I receive a reference number

  Scenario: S1 Valid dispute filed successfully
    Given an active customer has an invoice with a recent line item
    When the customer files a dispute for that line item with reason "Incorrect charge"
    Then the response status is 201
    And the dispute reference number is returned

  Scenario: S2 Charge already under an open dispute
    Given an active customer has an open dispute for a line item
    When the customer attempts to file another dispute for the same line item
    Then the response status is 409
    And the error code is "DUPLICATE_DISPUTE"

  Scenario: S3 Charge outside the 90-day dispute window
    Given an active customer has an invoice with a line item aged 91 days
    When the customer files a dispute for that aged line item with reason "Old charge"
    Then the response status is 422
    And the error code is "DISPUTE_WINDOW_EXPIRED"
