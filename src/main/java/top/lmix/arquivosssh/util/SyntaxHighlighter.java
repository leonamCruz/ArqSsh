package top.lmix.arquivosssh.util;

import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;

import java.util.Collection;
import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SyntaxHighlighter {

    private static final String[] JAVA_KEYWORDS = {
            "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class",
            "const", "continue", "default", "do", "double", "else", "enum", "extends", "final",
            "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int",
            "interface", "long", "native", "new", "package", "private", "protected", "public",
            "record", "return", "sealed", "short", "static", "strictfp", "super", "switch",
            "synchronized", "this", "throw", "throws", "transient", "try", "var", "void",
            "volatile", "while", "yield"
    };
    private static final String[] PYTHON_KEYWORDS = {
            "and", "as", "assert", "break", "class", "continue", "def", "del", "elif", "else",
            "except", "False", "finally", "for", "from", "global", "if", "import", "in", "is",
            "lambda", "None", "nonlocal", "not", "or", "pass", "raise", "return", "True", "try",
            "while", "with", "yield"
    };
    private static final String[] CONF_DIRECTIVES = {
            "server", "location", "listen", "root", "proxy_pass", "upstream", "include", "user",
            "worker_processes", "events", "http", "ssl_certificate", "ssl_certificate_key",
            "ExecStart", "ExecReload", "Description", "After", "WantedBy"
    };

    private static final Pattern JAVA_PATTERN = Pattern.compile(
            "(?<KEYWORD>\\b(" + String.join("|", JAVA_KEYWORDS) + ")\\b)"
                    + "|(?<PAREN>[()])"
                    + "|(?<BRACE>[{}])"
                    + "|(?<BRACKET>[\\[\\]])"
                    + "|(?<SEMICOLON>;)"
                    + "|(?<STRING>\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*')"
                    + "|(?<COMMENT>//[^\\n]*|/\\*(.|\\R)*?\\*/)"
                    + "|(?<NUMBER>\\b\\d+(?:\\.\\d+)?\\b)"
    );

    private static final Pattern PYTHON_PATTERN = Pattern.compile(
            "(?<KEYWORD>\\b(" + String.join("|", PYTHON_KEYWORDS) + ")\\b)"
                    + "|(?<STRING>'''(.|\\R)*?'''|\"\"\"(.|\\R)*?\"\"\"|\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*')"
                    + "|(?<COMMENT>#[^\\n]*)"
                    + "|(?<NUMBER>\\b\\d+(?:\\.\\d+)?\\b)"
    );

    private static final Pattern CONF_PATTERN = Pattern.compile(
            "(?<DIRECTIVE>\\b(" + String.join("|", CONF_DIRECTIVES) + ")\\b)"
                    + "|(?<STRING>\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*')"
                    + "|(?<COMMENT>#[^\\n]*|;[^\\n]*)"
                    + "|(?<NUMBER>\\b\\d+(?:\\.\\d+)?\\b)"
    );

    private SyntaxHighlighter() {
    }

    public static StyleSpans<Collection<String>> computeHighlighting(String text, String remotePath) {
        if (text == null) {
            return empty();
        }

        Pattern pattern = patternFor(remotePath);
        if (pattern == null) {
            return empty(text.length());
        }

        Matcher matcher = pattern.matcher(text);
        int lastKwEnd = 0;
        StyleSpansBuilder<Collection<String>> spansBuilder = new StyleSpansBuilder<>();
        while (matcher.find()) {
            String styleClass =
                    hasGroup(matcher, "KEYWORD") ? "keyword" :
                            hasGroup(matcher, "PAREN") ? "paren" :
                                    hasGroup(matcher, "BRACE") ? "brace" :
                                            hasGroup(matcher, "BRACKET") ? "bracket" :
                                                    hasGroup(matcher, "SEMICOLON") ? "semicolon" :
                                                            hasGroup(matcher, "STRING") ? "string" :
                                                                    hasGroup(matcher, "COMMENT") ? "comment" :
                                                                            hasGroup(matcher, "NUMBER") ? "number" :
                                                                                    hasGroup(matcher, "DIRECTIVE") ? "directive" :
                                                                                            null;
            spansBuilder.add(Collections.emptyList(), matcher.start() - lastKwEnd);
            spansBuilder.add(Collections.singleton(styleClass), matcher.end() - matcher.start());
            lastKwEnd = matcher.end();
        }
        spansBuilder.add(Collections.emptyList(), text.length() - lastKwEnd);
        return spansBuilder.create();
    }

    private static Pattern patternFor(String remotePath) {
        String lowerPath = remotePath == null ? "" : remotePath.toLowerCase();
        if (lowerPath.endsWith(".java")) {
            return JAVA_PATTERN;
        }
        if (lowerPath.endsWith(".py")) {
            return PYTHON_PATTERN;
        }
        if (lowerPath.endsWith(".conf") || lowerPath.endsWith(".cfg") || lowerPath.endsWith(".service")) {
            return CONF_PATTERN;
        }
        return null;
    }

    private static boolean hasGroup(Matcher matcher, String groupName) {
        try {
            return matcher.group(groupName) != null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static StyleSpans<Collection<String>> empty() {
        return empty(0);
    }

    private static StyleSpans<Collection<String>> empty(int length) {
        StyleSpansBuilder<Collection<String>> spansBuilder = new StyleSpansBuilder<>();
        spansBuilder.add(Collections.emptyList(), Math.max(length, 0));
        return spansBuilder.create();
    }
}
