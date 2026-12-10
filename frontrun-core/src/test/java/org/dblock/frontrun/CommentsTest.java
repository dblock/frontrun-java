package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.BitSet;
import org.junit.jupiter.api.Test;

class CommentsTest {
  private static String lines(String source, boolean nested) {
    BitSet code = Comments.codeLines(source, nested);
    return code.stream().boxed().toList().toString();
  }

  @Test
  void ignoresBlankLinesAndLineComments() {
    assertEquals("[2]", lines("// one\nint a = 1; // two\n\n  // three\n", false));
  }

  @Test
  void ignoresBlockAndJavadocComments() {
    assertEquals("[1, 6]", lines("int a;\n/**\n * Doc.\n */\n/* x */\nint b; /* y */\n", false));
  }

  @Test
  void countsCodeAroundABlockCommentOnTheSameLine() {
    assertEquals("[1, 2, 3]", lines("int a; /* start\nstill comment */ int b;\nint c;\n", false));
  }

  @Test
  void countsCommentMarkersInsideStringsAndCharsAsCode() {
    assertEquals(
        "[1, 2, 3]", lines("String s = \"//\";\nchar c = '\"';\nString t = \"/*\";\n", false));
  }

  @Test
  void countsEscapedQuotesInsideStrings() {
    assertEquals("[1]", lines("String s = \"a\\\"//b\"; // c\n", false));
  }

  @Test
  void countsEveryLineOfATextBlock() {
    String source = "String s = \"\"\"\n  // not a comment\n\n  \"\"\";\n// done\n";
    assertEquals("[1, 2, 3, 4]", lines(source, false));
  }

  @Test
  void skipsEscapesInsideATextBlock() {
    assertEquals("[1, 2]", lines("String s = \"\"\"\n  \\\"\"\" x\"\"\";\n", false));
  }

  @Test
  void nestsBlockCommentsInKotlinOnly() {
    String source = "/* a /* b */ still\ncomment */ val x = 1\n";
    assertEquals("[2]", lines(source, true));
    assertEquals("[1, 2]", lines(source, false));
  }

  @Test
  void handlesWindowsLineEndings() {
    assertEquals("[2]", lines("// a\r\nint b;\r\n", false));
  }

  @Test
  void countsLines() {
    assertEquals(0, Comments.lineCount(""));
    assertEquals(2, Comments.lineCount("a\nb\n"));
    assertEquals(2, Comments.lineCount("a\nb"));
  }
}
