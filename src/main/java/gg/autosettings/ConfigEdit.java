package gg.autosettings;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Changes single values in another mod's config file and nothing else.
 *
 *  - The exact key in the exact section: a TOML path is "table.sub.key" (a top-level key is just "key"), a JSON path is
 *    "parent.key", a properties path is the key. A path starting with "?" means "this key in any section, but only if
 *    the file has it exactly once"; when it is there more than once nothing is changed and a problem is reported, so
 *    a key that two sections share is never changed by accident.
 *  - The value keeps the type the file already uses: a whole number stays whole, 1.0 stays a decimal, a quoted text
 *    stays quoted, true/false stays a boolean. A mod that checks its config never sees a value of the wrong kind.
 *  - A key that is not in the file is left alone and nothing is added (another version of that mod, or a setting it
 *    does not have). Comments, order and formatting stay as they are; the file is only written when its text changes.
 */
final class ConfigEdit {
  private ConfigEdit() {}

  enum Fmt { TOML, JSON, PROPERTIES }

  /** One wanted value. */
  record Change(String path, Object value) {}

  static Change set(String path, Object value) { return new Change(path, value); }

  /** Applies the changes to the file if it exists. Returns true if the file was written. */
  static boolean apply(Path file, Fmt fmt, List<Change> changes, List<String> problems) {
    if (file == null || !Files.isRegularFile(file) || changes.isEmpty()) return false;
    try {
      String before = Files.readString(file, StandardCharsets.UTF_8);
      String after = switch (fmt) {
        case TOML -> editToml(before, changes, file, problems);
        case JSON -> editJson(before, changes, file, problems);
        case PROPERTIES -> editProperties(before, changes, file, problems);
      };
      if (after.equals(before)) return false;
      writeAtomic(file, after);
      return true;
    } catch (Exception e) {
      problems.add(file.getFileName() + ": " + e.getMessage());
      return false;
    }
  }

  /**
   * Writes a file so that nobody ever reads half of it: the new text goes to a file next to it, which then takes
   * the old one's place in one step. Mods read their configs while the game starts, at the same time as Auto may
   * write them, and a game closed mid-write must not leave a broken config behind. Where the system refuses the
   * one-step swap, the file is written directly.
   */
  static void writeAtomic(Path file, String text) throws java.io.IOException {
    Path tmp = file.resolveSibling(file.getFileName() + ".asa-tmp");
    try {
      Files.writeString(tmp, text, StandardCharsets.UTF_8);
      try {
        Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
      } catch (java.io.IOException notAtomic) {
        Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (java.io.IOException e) {
      Files.writeString(file, text, StandardCharsets.UTF_8);
    } finally {
      try { Files.deleteIfExists(tmp); } catch (java.io.IOException ignored) {}
    }
  }

  /** The current text of a value in the file (without quotes), or null if the file or the key is not there. */
  static String read(Path file, Fmt fmt, String path) {
    if (file == null || !Files.isRegularFile(file)) return null;
    try {
      String text = Files.readString(file, StandardCharsets.UTF_8);
      Map<String, List<int[]>> spans = switch (fmt) {
        case TOML -> tomlSpans(text);
        case JSON -> jsonSpans(text);
        case PROPERTIES -> propertySpans(text);
      };
      int[] at = find(spans, path);
      if (at == null) return null;
      String lit = text.substring(at[0], at[1]).trim();
      return lit.length() >= 2 && (lit.startsWith("\"") || lit.startsWith("'")) ? lit.substring(1, lit.length() - 1) : lit;
    } catch (Exception e) {
      return null;
    }
  }

  /** A config file read once: its values, their exact text and the comments the mod wrote above them. */
  static final class Doc {
    final Path file;
    final Fmt fmt;
    final String text;
    private final Map<String, List<int[]>> spans;

    private Doc(Path file, Fmt fmt, String text) {
      this.file = file; this.fmt = fmt; this.text = text;
      this.spans = switch (fmt) {
        case TOML -> tomlSpans(text);
        case JSON -> jsonSpans(text);
        case PROPERTIES -> propertySpans(text);
      };
    }

    /** Where the value is, or null if the key is missing or in the file more than once. */
    int[] span(String path) {
      try { return find(spans, path); } catch (IllegalStateException ambiguous) { return null; }
    }

    /** Is the key in the file more than once (so Auto leaves it alone)? */
    boolean twice(String path) {
      try { find(spans, path); return false; } catch (IllegalStateException ambiguous) { return true; }
    }

    /** The value as written (quotes kept), or null. */
    String raw(String path) {
      int[] s = span(path);
      return s == null ? null : text.substring(s[0], s[1]).trim();
    }

    /** The value without quotes, or null. */
    String value(String path) {
      String r = raw(path);
      return r == null ? null : unquote(r);
    }

    /** The comment lines directly above the key (what the mod says about the setting), or "". */
    String comment(String path) {
      int[] s = span(path);
      if (s == null) return "";
      int lineStart = text.lastIndexOf('\n', Math.max(0, s[0] - 1)) + 1;
      List<String> lines = new ArrayList<>();
      int end = lineStart - 1; // the newline before the key's line
      while (end > 0) {
        int start = text.lastIndexOf('\n', end - 1) + 1;
        String line = text.substring(start, end).trim();
        boolean isComment = fmt == Fmt.JSON ? line.startsWith("//") : (line.startsWith("#") || line.startsWith("!"));
        if (!isComment) break;
        lines.add(0, line.replaceFirst("^(//|#|!)\\s*", ""));
        end = start - 1;
      }
      return String.join("\n", lines);
    }
  }

  /** Reads a config file, or null if it is not there or cannot be read. */
  static Doc load(Path file, Fmt fmt) {
    if (file == null || !Files.isRegularFile(file)) return null;
    try { return new Doc(file, fmt, Files.readString(file, StandardCharsets.UTF_8)); }
    catch (Exception e) { return null; }
  }

  /** The format of a config file by its name (.toml, .json / .json5, anything else key = value). */
  static Fmt fmtOf(String fileName) {
    String n = fileName.toLowerCase(java.util.Locale.ROOT);
    return n.endsWith(".toml") ? Fmt.TOML : (n.endsWith(".json") || n.endsWith(".json5")) ? Fmt.JSON : Fmt.PROPERTIES;
  }

  private static final Pattern NUM = Pattern.compile("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?");
  // "Range: 0 ~ 64" (NeoForge's own configs) or "Range: 16 - 64" (some mods' JSON comments)
  private static final Pattern RANGE = Pattern.compile("Range:\\s*(" + NUM.pattern() + ")\\s*[~-]\\s*(" + NUM.pattern() + ")");
  private static final Pattern RANGE_MIN = Pattern.compile("Range:\\s*>\\s*(" + NUM.pattern() + ")");
  private static final Pattern RANGE_MAX = Pattern.compile("Range:\\s*<\\s*(" + NUM.pattern() + ")");
  // "Allowed Values: OFF, FAST, FANCY" or "Values: FAST, FANCY, default: "FANCY"" (the default is not a value)
  private static final Pattern ALLOWED = Pattern.compile("(?:Allowed )?Values:\\s*([^\\n]+)");

  /** The range a mod states in its comment ("Range: 0 ~ 64", "Range: 16 - 64", "Range: > 0"), as {min, max}, or null. */
  static double[] range(String comment) {
    if (comment == null || comment.isEmpty()) return null;
    try {
      Matcher m = RANGE.matcher(comment);
      if (m.find()) return new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))};
      m = RANGE_MIN.matcher(comment);
      if (m.find()) return new double[]{Double.parseDouble(m.group(1)), Double.POSITIVE_INFINITY};
      m = RANGE_MAX.matcher(comment);
      if (m.find()) return new double[]{Double.NEGATIVE_INFINITY, Double.parseDouble(m.group(1))};
    } catch (NumberFormatException ignored) {}
    return null;
  }

  /** The values a mod lists as allowed in its comment ("Allowed Values: OFF, FAST, FANCY"), or null. */
  static List<String> allowed(String comment) {
    if (comment == null || comment.isEmpty()) return null;
    Matcher m = ALLOWED.matcher(comment);
    if (!m.find()) return null;
    List<String> out = new ArrayList<>();
    for (String v : m.group(1).split(",")) {
      String t = v.trim();
      if (t.isEmpty() || t.toLowerCase(java.util.Locale.ROOT).startsWith("default")) continue;
      out.add(t.replace("\"", ""));
    }
    return out.isEmpty() ? null : out;
  }

  // ------------------------------------------------------------------ the three formats

  private static String editToml(String text, List<Change> changes, Path file, List<String> problems) {
    return replace(text, tomlSpans(text), changes, file, problems);
  }

  private static String editJson(String text, List<Change> changes, Path file, List<String> problems) {
    return replace(text, jsonSpans(text), changes, file, problems);
  }

  private static String editProperties(String text, List<Change> changes, Path file, List<String> problems) {
    return replace(text, propertySpans(text), changes, file, problems);
  }

  /** Replaces the value of every change whose key was found exactly once, from the end of the text backwards. */
  private static String replace(String text, Map<String, List<int[]>> spans, List<Change> changes, Path file, List<String> problems) {
    List<int[]> at = new ArrayList<>();
    List<String> lits = new ArrayList<>();
    for (Change c : changes) {
      int[] span;
      try { span = find(spans, c.path()); }
      catch (IllegalStateException ambiguous) { problems.add(file.getFileName() + ": " + ambiguous.getMessage()); continue; }
      if (span == null) continue;
      String old = text.substring(span[0], span[1]);
      String lit = literal(old, c.value());
      if (lit == null) { problems.add(file.getFileName() + ": " + c.path() + " has a value Auto does not change (" + old.trim() + ")"); continue; }
      if (lit.equals(old.trim())) continue;
      at.add(span);
      lits.add(lit);
    }
    if (at.isEmpty()) return text;
    Integer[] order = new Integer[at.size()];
    for (int i = 0; i < order.length; i++) order[i] = i;
    java.util.Arrays.sort(order, (a, b) -> Integer.compare(at.get(b)[0], at.get(a)[0]));
    StringBuilder sb = new StringBuilder(text);
    for (int i : order) {
      int[] s = at.get(i);
      String old = text.substring(s[0], s[1]);
      int lead = 0, trail = 0;
      while (lead < old.length() && Character.isWhitespace(old.charAt(lead))) lead++;
      while (trail < old.length() - lead && Character.isWhitespace(old.charAt(old.length() - 1 - trail))) trail++;
      sb.replace(s[0] + lead, s[1] - trail, lits.get(i));
    }
    return sb.toString();
  }

  /**
   * The span of a path: exact, or "?key" = that key in any section if it is there exactly once. "a|?b" tries a first,
   * then b (for a mod version that moved the key to another section).
   */
  private static int[] find(Map<String, List<int[]>> spans, String path) {
    if (path.contains("|")) {
      IllegalStateException ambiguous = null;
      for (String alt : path.split("\\|")) {
        try {
          int[] hit = find(spans, alt);
          if (hit != null) return hit;
        } catch (IllegalStateException e) { if (ambiguous == null) ambiguous = e; }
      }
      if (ambiguous != null) throw ambiguous;
      return null;
    }
    if (path.startsWith("?")) {
      String key = path.substring(1);
      List<int[]> hits = new ArrayList<>();
      for (Map.Entry<String, List<int[]>> e : spans.entrySet()) {
        String p = e.getKey();
        if (p.equals(key) || p.endsWith("." + key)) hits.addAll(e.getValue());
      }
      if (hits.size() > 1) throw new IllegalStateException(key + " is in the file " + hits.size() + " times, left alone");
      return hits.isEmpty() ? null : hits.get(0);
    }
    List<int[]> hits = spans.get(path);
    if (hits == null || hits.isEmpty()) return null;
    if (hits.size() > 1) throw new IllegalStateException(path + " is in the file " + hits.size() + " times, left alone");
    return hits.get(0);
  }

  // ------------------------------------------------------------------ value literals

  /** The new value written in the same kind of literal as the old one, or null if that kind is not supported. */
  static String literal(String oldRaw, Object value) {
    String old = oldRaw.trim();
    if (old.startsWith("\"") || old.startsWith("'")) {
      char q = old.charAt(0);
      String v = String.valueOf(value);
      return q + v.replace("\\", "\\\\").replace(String.valueOf(q), "\\" + q) + q;
    }
    if (old.equals("true") || old.equals("false")) {
      if (value instanceof Boolean b) return b.toString();
      String v = String.valueOf(value);
      return v.equals("true") || v.equals("false") ? v : null;
    }
    if (old.matches("[-+]?\\d[\\d_]*")) { // whole number
      double d;
      if (value instanceof Number n) d = n.doubleValue();
      else try { d = Double.parseDouble(String.valueOf(value)); } catch (NumberFormatException e) { return null; }
      long r = Math.round(d);
      if (r == 0 && d > 0) r = 1; // a count Auto lowers never drops to nothing
      return Long.toString(r);
    }
    if (old.matches("[-+]?(\\d[\\d_]*)?\\.\\d+([eE][-+]?\\d+)?|[-+]?\\d+[eE][-+]?\\d+|[-+]?\\d+\\.")) { // decimal
      double d;
      if (value instanceof Number n) d = n.doubleValue();
      else try { d = Double.parseDouble(String.valueOf(value)); } catch (NumberFormatException e) { return null; }
      // 6 significant digits: 0.7 x 0.75 is written as 0.525, not 0.5249999999999999
      String s = new BigDecimal(d).round(new java.math.MathContext(6)).stripTrailingZeros().toPlainString();
      return s.contains(".") ? s : s + ".0";
    }
    if (old.startsWith("[") || old.startsWith("{")) return null; // lists and tables are never changed
    // a bare word (an enum in a properties file)
    String v = String.valueOf(value);
    return v.matches("[A-Za-z0-9_.\\-]+") ? v : null;
  }

  // ------------------------------------------------------------------ TOML: path -> value spans

  private static final Pattern TABLE = Pattern.compile("^[\\s\\uFEFF]*\\[(\\[)?\\s*([^\\]]+?)\\s*\\]\\]?\\s*(#.*)?$");
  private static final Pattern TOML_KEY = Pattern.compile("^[\\s\\uFEFF]*(\"[^\"]*\"|'[^']*'|[A-Za-z0-9_\\-]+)\\s*=");

  static Map<String, List<int[]>> tomlSpans(String text) {
    Map<String, List<int[]>> out = new LinkedHashMap<>();
    String table = "";
    int pos = 0;
    while (pos < text.length()) {
      int eol = text.indexOf('\n', pos);
      int end = eol < 0 ? text.length() : eol;
      String line = text.substring(pos, end);
      if (line.endsWith("\r")) line = line.substring(0, line.length() - 1);
      Matcher t = TABLE.matcher(line);
      if (t.matches()) {
        table = normalizeTable(t.group(2));
      } else {
        Matcher k = TOML_KEY.matcher(line);
        if (k.find()) {
          String key = unquote(k.group(1));
          int vStart = pos + k.end();
          int vEnd = pos + tomlValueEnd(line, k.end());
          if (vEnd > vStart) out.computeIfAbsent(table.isEmpty() ? key : table + "." + key, x -> new ArrayList<>()).add(new int[]{vStart, vEnd});
        }
      }
      pos = eol < 0 ? text.length() : eol + 1;
    }
    return out;
  }

  private static String normalizeTable(String raw) {
    StringBuilder sb = new StringBuilder();
    for (String part : raw.split("\\.")) {
      if (sb.length() > 0) sb.append('.');
      sb.append(unquote(part.trim()));
    }
    return sb.toString();
  }

  /** Where a TOML value on this line ends (before a trailing comment), as an index into the line. */
  private static int tomlValueEnd(String line, int from) {
    int i = from;
    while (i < line.length() && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) i++;
    if (i < line.length() && (line.charAt(i) == '"' || line.charAt(i) == '\'')) {
      char q = line.charAt(i);
      int j = i + 1;
      while (j < line.length() && line.charAt(j) != q) { if (q == '"' && line.charAt(j) == '\\') j++; j++; }
      return Math.min(line.length(), j + 1);
    }
    int hash = line.indexOf('#', i);
    int end = hash < 0 ? line.length() : hash;
    while (end > i && Character.isWhitespace(line.charAt(end - 1))) end--;
    return end;
  }

  private static String unquote(String s) {
    return s.length() >= 2 && ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'"))) ? s.substring(1, s.length() - 1) : s;
  }

  // ------------------------------------------------------------------ properties: key -> value span

  static Map<String, List<int[]>> propertySpans(String text) {
    Map<String, List<int[]>> out = new LinkedHashMap<>();
    int pos = 0;
    while (pos < text.length()) {
      int eol = text.indexOf('\n', pos);
      int end = eol < 0 ? text.length() : eol;
      String line = text.substring(pos, end);
      if (line.endsWith("\r")) line = line.substring(0, line.length() - 1);
      String trimmed = line.replace("﻿", "").trim(); // (a byte-order mark before the first line)
      if (!trimmed.isEmpty() && !trimmed.startsWith("#") && !trimmed.startsWith("!")) {
        int sep = -1;
        for (int i = 0; i < line.length(); i++) if (line.charAt(i) == '=' || line.charAt(i) == ':') { sep = i; break; }
        if (sep > 0) {
          String key = line.substring(0, sep).replace("﻿", "").trim();
          out.computeIfAbsent(key, x -> new ArrayList<>()).add(new int[]{pos + sep + 1, pos + line.length()});
        }
      }
      pos = eol < 0 ? text.length() : eol + 1;
    }
    return out;
  }

  // ------------------------------------------------------------------ JSON / JSON5: path -> value spans

  static Map<String, List<int[]>> jsonSpans(String text) {
    Map<String, List<int[]>> out = new LinkedHashMap<>();
    int[] p = {0};
    skip(text, p);
    if (p[0] < text.length() && text.charAt(p[0]) == '{') object(text, p, "", out);
    return out;
  }

  private static void object(String s, int[] p, String prefix, Map<String, List<int[]>> out) {
    p[0]++; // {
    while (true) {
      skip(s, p);
      if (p[0] >= s.length()) return;
      char c = s.charAt(p[0]);
      if (c == '}') { p[0]++; return; }
      if (c == ',') { p[0]++; continue; }
      String key = key(s, p);
      skip(s, p);
      if (p[0] < s.length() && s.charAt(p[0]) == ':') p[0]++;
      skip(s, p);
      if (p[0] >= s.length()) return;
      String path = prefix.isEmpty() ? key : prefix + "." + key;
      char v = s.charAt(p[0]);
      if (v == '{') object(s, p, path, out);
      else if (v == '[') skipArray(s, p);
      else {
        int start = p[0];
        primitive(s, p);
        out.computeIfAbsent(path, x -> new ArrayList<>()).add(new int[]{start, p[0]});
      }
    }
  }

  private static String key(String s, int[] p) {
    char c = s.charAt(p[0]);
    if (c == '"' || c == '\'') {
      int start = ++p[0];
      while (p[0] < s.length() && s.charAt(p[0]) != c) { if (s.charAt(p[0]) == '\\') p[0]++; p[0]++; }
      String k = s.substring(start, Math.min(p[0], s.length()));
      p[0]++;
      return k;
    }
    int start = p[0];
    while (p[0] < s.length() && (Character.isLetterOrDigit(s.charAt(p[0])) || s.charAt(p[0]) == '_' || s.charAt(p[0]) == '$' || s.charAt(p[0]) == '-')) p[0]++;
    if (p[0] == start) p[0]++; // unexpected character: step over it
    return s.substring(start, p[0]);
  }

  private static void primitive(String s, int[] p) {
    char c = s.charAt(p[0]);
    if (c == '"' || c == '\'') {
      p[0]++;
      while (p[0] < s.length() && s.charAt(p[0]) != c) { if (s.charAt(p[0]) == '\\') p[0]++; p[0]++; }
      p[0]++;
      return;
    }
    while (p[0] < s.length()) {
      char d = s.charAt(p[0]);
      if (d == ',' || d == '}' || d == ']' || Character.isWhitespace(d) || (d == '/' && p[0] + 1 < s.length() && (s.charAt(p[0] + 1) == '/' || s.charAt(p[0] + 1) == '*'))) break;
      p[0]++;
    }
  }

  private static void skipArray(String s, int[] p) {
    int depth = 0;
    while (p[0] < s.length()) {
      char c = s.charAt(p[0]);
      if (c == '"' || c == '\'') { primitive(s, p); continue; }
      if (c == '/' && p[0] + 1 < s.length() && (s.charAt(p[0] + 1) == '/' || s.charAt(p[0] + 1) == '*')) { skip(s, p); continue; }
      if (c == '[' || c == '{') depth++;
      if (c == ']' || c == '}') { depth--; if (depth == 0) { p[0]++; return; } }
      p[0]++;
    }
  }

  /** Skips whitespace and // or block comments (JSON5). */
  private static void skip(String s, int[] p) {
    while (p[0] < s.length()) {
      char c = s.charAt(p[0]);
      if (Character.isWhitespace(c) || c == '﻿') { p[0]++; continue; }
      if (c == '/' && p[0] + 1 < s.length()) {
        if (s.charAt(p[0] + 1) == '/') { int e = s.indexOf('\n', p[0]); p[0] = e < 0 ? s.length() : e + 1; continue; }
        if (s.charAt(p[0] + 1) == '*') { int e = s.indexOf("*/", p[0] + 2); p[0] = e < 0 ? s.length() : e + 2; continue; }
      }
      return;
    }
  }
}
