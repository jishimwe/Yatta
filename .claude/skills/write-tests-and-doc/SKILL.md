---
name: write-tests-and-doc
description: Write unit tests from a plan document and create a design doc for the implementation
---

# Write Tests and Design Doc
1. Read the specified plan document
2. Write unit tests based on the plan's requirements (JUnit 5 + Turbine + MockK; test `FooScreenContent`, repositories, and every `ComicSource`)
3. Run `.\gradlew.bat assembleDebug` and `.\gradlew.bat test` to verify
4. Create a design doc in `docs/features/<feature-name>/<feature-name>-design.md` describing the implementation
5. Update the project plan to reflect completion
