package org.dblock.frontrun;

import java.util.BitSet;

/** Finds the lines of Java and Kotlin source that hold code, as opposed to blanks and comments. */
final class Comments {
  private enum State {
    NORMAL,
    LINE_COMMENT,
    BLOCK_COMMENT,
    STRING,
    CHAR,
    TEXT_BLOCK
  }

  private Comments() {}

  /**
   * Returns the 1-based numbers of the lines that hold code.
   *
   * <p>String and text block contents count as code, so that editing one is a change.
   *
   * @param nestedComments whether block comments nest, as they do in Kotlin
   */
  static BitSet codeLines(String text, boolean nestedComments) {
    BitSet code = new BitSet();
    State state = State.NORMAL;
    int line = 1;
    int depth = 0;
    int length = text.length();
    for (int i = 0; i < length; i++) {
      char c = text.charAt(i);
      char next = i + 1 < length ? text.charAt(i + 1) : '\0';
      if (c == '\n') {
        if (state == State.TEXT_BLOCK) {
          code.set(line);
        }
        if (state == State.LINE_COMMENT || state == State.STRING || state == State.CHAR) {
          state = State.NORMAL;
        }
        line++;
        continue;
      }
      switch (state) {
        case NORMAL -> {
          if (c == '/' && next == '/') {
            state = State.LINE_COMMENT;
            i++;
          } else if (c == '/' && next == '*') {
            state = State.BLOCK_COMMENT;
            depth = 1;
            i++;
          } else if (c == '"') {
            code.set(line);
            if (text.startsWith("\"\"\"", i)) {
              state = State.TEXT_BLOCK;
              i += 2;
            } else {
              state = State.STRING;
            }
          } else if (c == '\'') {
            code.set(line);
            state = State.CHAR;
          } else if (!Character.isWhitespace(c)) {
            code.set(line);
          }
        }
        case LINE_COMMENT -> {}
        case BLOCK_COMMENT -> {
          if (c == '*' && next == '/') {
            depth--;
            i++;
            if (depth == 0) {
              state = State.NORMAL;
            }
          } else if (nestedComments && c == '/' && next == '*') {
            depth++;
            i++;
          }
        }
        case STRING, CHAR -> {
          code.set(line);
          if (c == '\\' && next != '\n') {
            i++;
          } else if (c == (state == State.STRING ? '"' : '\'')) {
            state = State.NORMAL;
          }
        }
        case TEXT_BLOCK -> {
          code.set(line);
          if (c == '\\' && next != '\n') {
            i++;
          } else if (text.startsWith("\"\"\"", i)) {
            i += 2;
            state = State.NORMAL;
          }
        }
      }
    }
    return code;
  }

  /** Returns the number of lines in a text, counting a last line with no line ending. */
  static int lineCount(String text) {
    if (text.isEmpty()) {
      return 0;
    }
    int count = 0;
    for (int i = 0; i < text.length(); i++) {
      if (text.charAt(i) == '\n') {
        count++;
      }
    }
    return text.endsWith("\n") ? count : count + 1;
  }
}
