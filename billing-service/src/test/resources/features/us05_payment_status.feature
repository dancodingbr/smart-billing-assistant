Feature: US-05 — Check Payment Status
  As a telecom customer
  I want to know whether my last payment was received and applied to my account
  So that I can confirm my account is in good standing

  Scenario: S1 Payment confirmed as paid
    Given an active customer has a PAID payment on record
    When the customer queries their payment status
    Then the response status is 200
    And the payment status is "PAID"
    And the payment is not overdue

  Scenario: S2 Payment is pending batch processing
    Given an active customer has a PENDING payment on record
    When the customer queries their payment status
    Then the response status is 200
    And the payment status is "PENDING"
    And the payment is not overdue

  Scenario: S3 No payment on record and account is overdue
    Given an active customer has an OUTSTANDING payment past its due date
    When the customer queries their payment status
    Then the response status is 200
    And the payment status is "OUTSTANDING"
    And the payment is overdue
