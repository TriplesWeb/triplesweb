package com.example.triplesweb.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Lexical checks for Java compilation units and the SQL they contain. */
final class MediaProtectionSourceScanner {
    private static final Pattern JAVA_LITERAL_OR_COMMENT = Pattern.compile(
            "(?s)(?<literal>\"\"\"(?:\\\\.|(?!\"\"\").)*\"\"\"|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*')"
                    + "|//[^\\n]*|/\\*.*?\\*/");
    private static final Pattern SQL_LITERAL_OR_COMMENT = Pattern.compile(
            "(?s)(?<identifier>`(?:``|[^`])*`)|'(?:''|\\\\.|[^'\\\\])*'|\"(?:\"\"|\\\\.|[^\"\\\\])*\""
                    + "|--[^\\n]*|#[^\\n]*|/\\*.*?\\*/");
    // Keep MySQL executable comments visible to the SQL checks.
    private static final Pattern EXECUTABLE_SQL = Pattern.compile("(?is)/\\*(?:M)?!\\d*\\s*(.*?)\\*/");
    private static final String IDENTIFIER = "(?:`[^`]+`|[\\w$]+)";
    private static final String TABLE = "(?:" + IDENTIFIER + "\\s*\\.\\s*)?"
            + "(?<table>`(?:media|media_artist)`|media(?:_artist)?)(?![\\w$`]|\\s*\\.)";
    private static final Pattern SQL_TABLE_REFERENCE = Pattern.compile(
            "(?i)\\b(?:from|join|using|into|update|table|truncate)\\s+" + TABLE);
    private static final Pattern DIRECT_SQL_WRITE = Pattern.compile(
            "(?i)\\b(?<action>insert|replace|delete|truncate)"
                    + "(?:\\s+(?:low_priority|high_priority|delayed|quick|ignore))*\\s+"
                    + "(?:into\\s+|from\\s+|table\\s+)?" + TABLE);
    private static final Pattern DELETE_ALIAS_WRITE = Pattern.compile(
            "(?i)\\bdelete(?:\\s+(?:low_priority|quick|ignore))*\\s+"
                    + IDENTIFIER + "(?:\\s*\\.\\s*" + IDENTIFIER + ")?\\s+from\\s+" + TABLE);
    private static final Pattern UPDATE_TARGETS = Pattern.compile(
            "(?i)\\bupdate(?:\\s+(?:low_priority|ignore))*\\s+(?<targets>[^;]+?)\\s+set\\b");
    private static final Pattern TABLE_IN_TARGETS = Pattern.compile("(?i)(?:^|\\bjoin\\s+|,\\s*)" + TABLE);
    private static final Pattern DESTRUCTIVE_ALTER = Pattern.compile(
            "(?i)\\balter\\s+table\\s+" + TABLE
                    + "[^;]*\\b(?:drop|modify|change|rename)\\b");
    private static final Pattern DROP_TABLE = Pattern.compile(
            "(?i)\\bdrop\\s+table(?:\\s+if\\s+exists)?\\s+" + TABLE);
    private static final Pattern RENAME_TABLE = Pattern.compile(
            "(?i)\\brename\\s+table\\s+(?:" + IDENTIFIER + "\\s*\\.\\s*)?(?:`media(?:_artist)?`|media(?:_artist)?)\\b"
                    + "|\\brename\\s+table\\s+[^;]+\\bto\\s+" + TABLE);
    private static final Pattern DYNAMIC_OR_ROUTINE = Pattern.compile(
            "(?i)\\b(?:create\\s+(?:definer\\s*=\\s*\\S+\\s+)?(?:trigger|procedure|function|event)"
                    + "|prepare\\b|execute\\s+immediate)\\b");

    private MediaProtectionSourceScanner() {}

    record JavaSource(String code, List<String> literals) {}

    record SqlWrite(String action, String table) {
        @Override public String toString() {
            return action + " " + table;
        }
    }

    static JavaSource javaSource(String source) {
        source = normalize(source);
        var matches = JAVA_LITERAL_OR_COMMENT.matcher(source);
        var code = new StringBuilder(source);
        List<String> literals = new ArrayList<>();
        while (matches.find()) {
            String literal = matches.group("literal");
            if (literal != null && literal.startsWith("\"")) {
                literals.add(unwrapJavaString(literal));
            }
            mask(code, matches.start(), matches.end());
        }
        literals.addAll(concatenatedStrings(source));
        return new JavaSource(code.toString(), List.copyOf(literals));
    }

    static boolean referencesMediaTable(String sql) {
        return SQL_TABLE_REFERENCE.matcher(sqlCode(sql)).find() || !sqlWrites(sql).isEmpty();
    }

    static List<SqlWrite> sqlWrites(String sql) {
        String code = sqlCode(sql);
        List<SqlWrite> writes = new ArrayList<>();
        var direct = DIRECT_SQL_WRITE.matcher(code);
        while (direct.find()) {
            writes.add(new SqlWrite(lower(direct.group("action")), tableName(direct.group("table"))));
        }
        var aliased = DELETE_ALIAS_WRITE.matcher(code);
        while (aliased.find()) {
            writes.add(new SqlWrite("delete", tableName(aliased.group("table"))));
        }
        var updates = UPDATE_TARGETS.matcher(code);
        while (updates.find()) {
            var tables = TABLE_IN_TARGETS.matcher(updates.group("targets"));
            while (tables.find()) {
                writes.add(new SqlWrite("update", tableName(tables.group("table"))));
            }
        }
        return writes;
    }

    static List<String> migrationRisks(String sql) {
        String code = sqlCode(sql);
        List<String> risks = new ArrayList<>();
        sqlWrites(sql).stream().map(Object::toString).forEach(risks::add);
        var alter = DESTRUCTIVE_ALTER.matcher(code);
        while (alter.find()) risks.add("alter " + tableName(alter.group("table")));
        var drop = DROP_TABLE.matcher(code);
        while (drop.find()) risks.add("drop " + tableName(drop.group("table")));
        var rename = RENAME_TABLE.matcher(code);
        while (rename.find()) {
            String table = rename.group("table");
            risks.add("rename " + (table == null ? "media" : tableName(table)));
        }
        var dynamic = DYNAMIC_OR_ROUTINE.matcher(code);
        while (dynamic.find()) risks.add(dynamic.group().toLowerCase(Locale.ROOT).replaceAll("\\s+", " "));
        return risks.stream().distinct().toList();
    }

    static boolean guardedMigration(String fileName, long guardedFrom) {
        var matcher = Pattern.compile("^V(\\d+)__.*\\.sql$").matcher(fileName);
        return matcher.matches() && Long.parseLong(matcher.group(1)) >= guardedFrom;
    }

    private static List<String> concatenatedStrings(String source) {
        List<int[]> spans = new ArrayList<>();
        var matches = JAVA_LITERAL_OR_COMMENT.matcher(source);
        while (matches.find()) {
            String literal = matches.group("literal");
            if (literal != null && literal.startsWith("\"")) {
                spans.add(new int[] {matches.start(), matches.end()});
            }
        }
        List<String> joined = new ArrayList<>();
        int i = 0;
        while (i < spans.size()) {
            int j = i;
            StringBuilder text = new StringBuilder(unwrapJavaString(source.substring(spans.get(i)[0], spans.get(i)[1])));
            while (j + 1 < spans.size() && onlyPlus(source, spans.get(j)[1], spans.get(j + 1)[0])) {
                j++;
                text.append(unwrapJavaString(source.substring(spans.get(j)[0], spans.get(j)[1])));
            }
            if (j > i) joined.add(text.toString());
            i = j + 1;
        }
        return joined;
    }

    private static boolean onlyPlus(String source, int from, int to) {
        boolean plus = false;
        for (int i = from; i < to; i++) {
            char ch = source.charAt(i);
            if (ch == '+') plus = true;
            else if (!Character.isWhitespace(ch)) return false;
        }
        return plus;
    }

    private static String unwrapJavaString(String literal) {
        int quoteLength = literal.startsWith("\"\"\"") ? 3 : 1;
        return literal.substring(quoteLength, literal.length() - quoteLength);
    }

    private static String sqlCode(String sql) {
        String source = EXECUTABLE_SQL.matcher(normalize(sql)).replaceAll("$1");
        var code = new StringBuilder(source);
        var matches = SQL_LITERAL_OR_COMMENT.matcher(source);
        while (matches.find()) {
            if (matches.group("identifier") == null) mask(code, matches.start(), matches.end());
        }
        return code.toString();
    }

    private static String tableName(String identifier) {
        return lower(identifier.replace("`", ""));
    }

    private static String lower(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    static String normalize(String source) {
        return source.replace("\r\n", "\n").replace('\r', '\n');
    }

    private static void mask(StringBuilder code, int start, int end) {
        for (int i = start; i < end; i++) {
            if (code.charAt(i) != '\n') code.setCharAt(i, ' ');
        }
    }
}
