---
paths:
  - "src/test/**"
---

# Tests

- MockK can't mock functions that return `kotlin.Result`, which is most of `TimewCli`. Use `StubTimewCli` to answer `export`, or `ScriptedTimew` to check which commands are sent. `ScriptedTimew` skips its test on Windows.
- Use `DirectDispatcher` as main dispatcher in view model tests. `Dispatchers.Unconfined` makes the next test fail when a command outlives its own.
- Gradle gives tests their own `Preferences`, but not their own home directory: a test that stores tasks sets `user.home` to a temporary one, as `TaskRepositoryTest` does.
- Behaviour of the real `timew` belongs in `RealTimewTest`, tagged `integration`.
