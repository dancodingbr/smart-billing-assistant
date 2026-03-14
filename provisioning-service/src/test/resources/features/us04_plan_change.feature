Feature: US-04 — Request a Plan Change
  As a telecom customer
  I want to request an upgrade or downgrade of my current service plan
  So that I can adjust my service level without calling the support hotline

  Scenario: S1 Upgrade approved and provisioned immediately
    Given a non-delinquent customer is on the Basic plan
    When the customer requests an upgrade to the Standard plan
    Then the response status is 200
    And the plan change type is "UPGRADE"
    And the plan change status is "APPLIED"

  Scenario: S2 Downgrade scheduled for next billing cycle
    Given a non-delinquent customer is on the Standard plan
    When the customer requests a downgrade to the Basic plan
    Then the response status is 200
    And the plan change type is "DOWNGRADE"
    And the plan change status is "SCHEDULED"

  Scenario: S3 Requested plan not available for the customer line
    Given a non-delinquent customer is on the Basic plan
    When the customer requests a plan requiring 5G capability their line lacks
    Then the response status is 422

  Scenario: S4 Delinquent account — plan change blocked
    Given a delinquent customer is on the Basic plan
    When the customer requests an upgrade to the Standard plan
    Then the response status is 422
