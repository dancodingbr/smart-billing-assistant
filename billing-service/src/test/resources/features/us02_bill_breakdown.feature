Feature: US-02 — Understand Bill Breakdown
  As a telecom customer
  I want to ask the assistant why my bill is higher than usual
  So that I can understand which charges drove the increase

  Scenario: S1 Data usage overage detected in the current cycle
    Given an active customer has a data overage in the current billing cycle
    When the customer queries the invoice comparison endpoint
    Then the response status is 200
    And the comparison flags an overage

  Scenario: S2 One-time charge detected on the current invoice
    Given an active customer has a one-time charge in the current billing cycle
    When the customer queries the invoice comparison endpoint
    Then the response status is 200
    And the comparison flags a one-time charge

  Scenario: S3 No significant anomaly between billing cycles
    Given an active customer has consistent plan fee charges across two billing cycles
    When the customer queries the invoice comparison endpoint
    Then the response status is 200
    And the comparison shows no overage and no one-time charge
