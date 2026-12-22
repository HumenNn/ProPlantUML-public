ProPlantUML 0.10.0 for Windows ARM64 and x64

Extract this folder. Use an approved, up-to-date Windows OpenJDK 21+.
Either set JAVA_HOME, add the JDK to PATH or place it in jdk\ next to Start.cmd.
The JDK must contain bin\java.exe, bin\javaw.exe and bin\jpackage.exe.

Start.cmd opens the editor. Ctrl+Shift+L toggles the theme.
Test-Windows.cmd runs tests with synthetic files in a temporary local folder,
builds the standalone app, tests its runtime and opens the editor.
Check Windows-results.txt and Windows.zip next to the script.
A successful automated test does not verify the interactive window.
If creating symbolic links is unavailable, the report records a skip.
Build-Standalone.cmd builds a local ProPlantUML folder without running tests.
Move this whole folder with its runtime to another PC of the same architecture.

The scripts make no downloads. No Java installation is required on a target
machine using the standalone build. Use only synthetic data until approved.
