# Unit Test Report — Freefall Android

Executed via `./gradlew :app:testDebugUnitTest`.

## Summary
- **Total Suites**: 3
- **Total Tests**: 12
- **Passed**: 12
- **Failed**: 0
- **Errors**: 0
- **Skipped**: 0

## Suite Breakdown
| Suite | Tests | Duration | Coverage |
|---|---|---|---|
| `com.example.FreefallCoreTests` | 10 | 0.278s | CommandParser (all 15 verbs + invalid syntax), SafetyGate (all mandatory risk categories), multilingual StopPhraseDetector (6 languages), FrameChangeDetector (identical skip + diff transmit), PrivacyRedactor (passwords & secrets), EndpointSecurityValidator (HTTPS & LAN HTTP rules), SimulatedScreenEnvironment & ActionExecutor (Guide/Dry Run/Drive/password block), DemoOfflineProvider & DecisionEngine, McpRegistry |
| `com.example.ExampleRobolectricTest` | 1 | 9.814s | Robolectric app launch & context sanity check |
| `com.example.ExampleUnitTest` | 1 | 0.000s | Baseline JUnit check |
