# Records demo.gif and demo.mp4. Pack Frontrun as the README says, then run `vhs demo.tape` in this folder, on a clean checkout.
Output "demo.gif"
Output "demo.mp4"

Set Shell "bash"
Set FontSize 20
Set Width 1440
Set Height 900
Set Margin 30
Set MarginFill "#1e1e2e"
Set Padding 20
Set TypingSpeed 15ms
Set Theme "Catppuccin Mocha"

Hide
Type `export PS1='$ ' && mvn -B -q test-compile && rm -rf target/frontrun && mvn() { command mvn "$@" 2>&1 | grep -E '^(frontrun:|passed|failed) |^\[(INFO|ERROR)\] Tests run: [0-9]+, F[^-]*$'; } && clear`
Enter
Wait@300s /\$\s*$/
Show

Type "# A full passing run records which lines each test runs."
Enter
Type "mvn -B test"
Enter
Wait@120s /\$\s*$/
Sleep 2s

Hide
Type "clear"
Enter
Sleep 500ms
Show

Type "# Break the discount: 20% instead of 10%."
Enter
Type "sed -i '' 's|valueOf(10))|valueOf(5))|' ../shop/src/main/java/shop/Discount.java"
Enter
Type "git diff --color -U0 .. | tail -2"
Enter
Wait /\$\s*$/
Type "# Run only the likely tests."
Enter
Type "FRONTRUN_ONLY=likely mvn -B test"
Enter
Wait@120s /\$\s*$/
Type "# Only the 4 tests that cover the changed line ran, and they failed."
Enter
Sleep 2s

Hide
Type "clear"
Enter
Sleep 500ms
Show

Type "# Run all the tests."
Enter
Type "mvn -B test"
Enter
Wait@120s /\$\s*$/
Type "# The failing tests run first: their classes first, and them first in each class."
Enter
Sleep 2s

Hide
Type "clear"
Enter
Sleep 500ms
Show

Type "# Undo it, and run all the tests."
Enter
Type "git checkout -- ../shop"
Enter
Type "mvn -B test"
Enter
Wait@120s /\$\s*$/
Type "# Fixed: all the tests pass."
Enter
Sleep 3s

Hide
Type "git checkout -- ../shop"
Enter
Sleep 1s
