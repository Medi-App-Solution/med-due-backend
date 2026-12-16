Feature: Authentication

  Scenario: User registers

    Given I use the credentials "alice@example.com" and "secret-password"

    When I register

    Then I receive HTTP status 201 and an access token

  Scenario: Registered user logs in

    Given a user with the credentials "bob@example.com" and "secret-password" is registered

    When I log in

    Then I receive HTTP status 200 and an access token
