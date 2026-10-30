package com.zhishiku.module.knowledge.service;

import com.zhishiku.common.exception.BizException;
import com.zhishiku.module.knowledge.entity.KnowledgeEntry;
import com.zhishiku.module.knowledge.vo.KnowledgeDocument;
import com.zhishiku.module.knowledge.vo.KnowledgeFolder;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Pattern;

/** Path identities and Markdown links are independent from the business ownership of a Skill. */
public final class KnowledgePaths {
    private KnowledgePaths() { }
    private static final Pattern LINKS = Pattern.compile("(?<!!)\\[\\[([^]\\n]+)]]|(?<!!)\\[([^]\\n]*)]\\((<[^>\\n]+>|[^\\s()]+(?:\\([^\\n()]*\\)[^\\s()]*)*)(\\s+\"[^\"\\n]*\")?\\)");
    private static final Pattern INLINE_CODE = Pattern.compile("(`+).*?\\1");
    private static final Pattern FENCE = Pattern.compile("^ {0,3}(`{3,}|~{3,}).*$");

    public record Layout(Map<String, String> documentPaths, List<KnowledgeFolder> folders) { }

    public static String parent(String path) { int p = path.lastIndexOf('/'); return p < 0 ? "" : path.substring(0, p); }
    public static String basename(String path) { return path.substring(path.lastIndexOf('/') + 1); }
    public static String join(String parent, String name) { return parent.isEmpty() ? name : parent + "/" + name; }
    public static boolean within(String path, String folder) { return path.equals(folder) || path.startsWith(folder + "/"); }
    public static String identity(String path) { return path.toLowerCase(Locale.ROOT); }

    public static String name(String input, boolean markdown) {
        String name = Objects.requireNonNullElse(input, "").strip();
        if (markdown && name.toLowerCase(Locale.ROOT).endsWith(".md")) name = name.substring(0, name.length() - 3);
        BizException.isTrue(!name.isBlank() && name.length() <= 120, "名称需为 1–120 个字符");
        BizException.isTrue(!name.matches(".*[\\x00-\\x1f\\\\/:*?\"<>|].*") && !name.equals(".") && !name.equals("..")
                && !name.endsWith(".") && !name.endsWith(" ") && !name.startsWith(".knowledge-"), "名称不能包含路径分隔符、控制字符或文件系统保留字符");
        BizException.isTrue(!name.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(?:\\..*)?"), "该名称是系统保留名称，请换一个名称");
        return markdown ? name + ".md" : name;
    }

    public static String folderKey(String canonicalPath) {
        String stable = canonicalPath.replaceAll("[^/]*--([tc]\\d+)(?=/|$)", "--$1");
        return "dir-" + hash(stable);
    }

    public static String hash(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))).substring(0, 24); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    public static Layout layout(Map<String, String> canonicalDocuments, List<KnowledgeEntry> entries) {
        Map<String, KnowledgeEntry> saved = new HashMap<>(); entries.forEach(e -> saved.put(e.getKey(), e));
        Set<String> canonicalFolders = new TreeSet<>(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()));
        for (var doc : canonicalDocuments.entrySet()) {
            if (doc.getKey().startsWith("note-")) continue;
            for (String p = parent(doc.getValue()); !p.isEmpty(); p = parent(p)) canonicalFolders.add(p);
        }
        Map<String, String> folders = new HashMap<>(); folders.put("", "");
        Map<String, KnowledgeFolder> byPath = new LinkedHashMap<>();
        for (String canonical : canonicalFolders) {
            String key = folderKey(canonical);
            KnowledgeEntry override = saved.get(key);
            String path = override != null && override.getPath() != null ? override.getPath() : join(folders.get(parent(canonical)), basename(canonical));
            folders.put(canonical, path);
            String title = override != null && override.getTitle() != null ? override.getTitle() : basename(path).replaceAll("--[tc]\\d+$", "");
            byPath.putIfAbsent(identity(path), new KnowledgeFolder(key, path, title));
        }
        for (KnowledgeEntry e : entries) if (e.getKind().equals("folder") && !byPath.containsKey(identity(e.getPath()))) {
            // Retain empty folders, including an auto-created folder whose source was later removed.
            byPath.put(identity(e.getPath()), new KnowledgeFolder(e.getKey(), e.getPath(), Objects.requireNonNullElse(e.getTitle(), basename(e.getPath()))));
        }
        Map<String, String> paths = new LinkedHashMap<>();
        canonicalDocuments.forEach((key, canonical) -> {
            KnowledgeEntry e = saved.get(key);
            paths.put(key, e != null && e.getPath() != null ? e.getPath() : join(folders.getOrDefault(parent(canonical), parent(canonical)), basename(canonical)));
        });
        // Ensure a pinned path always has navigable parents, even after its business source changes.
        for (String path : paths.values()) for (String p = parent(path); !p.isEmpty(); p = parent(p))
            byPath.putIfAbsent(identity(p), new KnowledgeFolder(folderKey(p), p, basename(p).replaceAll("--[tc]\\d+$", "")));
        for (KnowledgeEntry e : entries) if (e.getKind().equals("folder")) for (String p = parent(e.getPath()); !p.isEmpty(); p = parent(p))
            byPath.putIfAbsent(identity(p), new KnowledgeFolder(folderKey(p), p, basename(p).replaceAll("--[tc]\\d+$", "")));
        return new Layout(paths, List.copyOf(byPath.values()));
    }

    public static KnowledgeDocument resolve(String reference, String from, Collection<KnowledgeDocument> documents) {
        String name = reference.split("#", 2)[0].strip();
        if (name.startsWith("<") && name.endsWith(">")) name = name.substring(1, name.length() - 1);
        try { name = URLDecoder.decode(name.replace("+", "%2B"), StandardCharsets.UTF_8); } catch (IllegalArgumentException e) { return null; }
        if (name.isBlank() || name.matches("(?i)^[a-z][a-z0-9+.-]*:.*") || name.startsWith("//")) return null;
        String relative;
        try { relative = Path.of(parent(from)).resolve(name).normalize().toString().replace('\\', '/'); }
        catch (RuntimeException e) { return null; }
        final String lookup = name;
        for (String candidate : List.of(relative, relative + ".md", name, name + ".md"))
            for (KnowledgeDocument d : documents) if (d.path().equals(candidate) || d.key().equals(candidate)) return d;
        List<KnowledgeDocument> matches = documents.stream().filter(d -> d.title().equals(lookup) || d.aliases().contains(lookup) || basename(d.path()).equals(lookup)).toList();
        return matches.size() == 1 ? matches.getFirst() : null;
    }

    public static String destination(String from, String to) {
        String relative = Path.of(parent(from)).relativize(Path.of(to)).toString().replace('\\', '/');
        return relative.replace("%", "%25").replace(" ", "%20").replace("(", "%28").replace(")", "%29").replace("#", "%23").replace("[", "%5B").replace("]", "%5D");
    }

    /** Rewrite only resolved links, preserving code, external URLs, headings and aliases. */
    public static String rewrite(String content, String oldSource, String newSource, Collection<KnowledgeDocument> before, Map<String, String> after) {
        return plainSegments(content, text -> rewriteText(text, oldSource, newSource, before, after));
    }

    public static Set<String> targetKeys(String content, String from, Collection<KnowledgeDocument> documents) {
        Set<String> keys = new LinkedHashSet<>();
        plainSegments(content, text -> {
            var matcher = LINKS.matcher(text);
            while (matcher.find()) { String reference = matcher.group(1) != null ? matcher.group(1).split("\\|", 2)[0] : matcher.group(3); KnowledgeDocument target = resolve(reference, from, documents); if (target != null) keys.add(target.key()); }
            return text;
        });
        return keys;
    }

    private static String plainSegments(String content, java.util.function.UnaryOperator<String> transform) {
        StringBuilder result = new StringBuilder();
        char fence = 0; int fenceLength = 0;
        for (String line : content.split("(?<=\\n)", -1)) {
            var marker = FENCE.matcher(line.stripTrailing());
            if (marker.matches()) {
                String run = marker.group(1);
                if (fence == 0) { fence = run.charAt(0); fenceLength = run.length(); }
                else if (fence == run.charAt(0) && run.length() >= fenceLength) fence = 0;
                result.append(line); continue;
            }
            if (fence != 0) { result.append(line); continue; }
            var codes = INLINE_CODE.matcher(line); int cursor = 0;
            while (codes.find()) { result.append(transform.apply(line.substring(cursor, codes.start()))); result.append(codes.group()); cursor = codes.end(); }
            result.append(transform.apply(line.substring(cursor)));
        }
        return result.toString();
    }

    private static String rewriteText(String text, String oldSource, String newSource, Collection<KnowledgeDocument> before, Map<String, String> after) {
        var matcher = LINKS.matcher(text); StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            boolean wiki = matcher.group(1) != null;
            String raw = wiki ? matcher.group(1).split("\\|", 2)[0] : matcher.group(3);
            KnowledgeDocument target = resolve(raw, oldSource, before);
            String replacement = matcher.group();
            if (target != null && after.containsKey(target.key())) {
                String path = after.get(target.key());
                if (!path.equals(target.path()) || !oldSource.equals(newSource)) {
                    String fragment = raw.contains("#") ? raw.substring(raw.indexOf('#')) : "";
                    if (wiki) {
                        String alias = matcher.group(1).contains("|") ? matcher.group(1).substring(matcher.group(1).indexOf('|') + 1) : target.title();
                        replacement = path.matches(".*[\\[\\]#].*") ? "[" + alias + "](" + destination(newSource, path) + fragment + ")"
                                : "[[" + path.replaceFirst("(?i)\\.md$", "") + fragment + "|" + alias + "]]";
                    } else replacement = "[" + matcher.group(2) + "](" + destination(newSource, path) + fragment + Objects.requireNonNullElse(matcher.group(4), "") + ")";
                }
            }
            matcher.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out); return out.toString();
    }
}
