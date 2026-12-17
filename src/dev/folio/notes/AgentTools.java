package dev.folio.notes;

import android.content.Context;
import android.text.Html;
import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tools exposed to Folio Agent: workspace files, websites, questions, news, search, and pages. */
public final class AgentTools {
    public static final String ASK_USER = "ask_user";

    public static class Outcome {
        public boolean ok;
        public String output = "";
        public String summary = "";
    }

    private AgentTools() {}

    public static File workspaceDir(Context context) {
        File dir = new File(context.getFilesDir(), "agent_workspace");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File resolve(File root, String relativePath) throws IOException {
        if (relativePath == null) relativePath = "";
        String cleaned = relativePath.trim();
        while (cleaned.startsWith("/")) cleaned = cleaned.substring(1);
        if (cleaned.isEmpty() || cleaned.contains("..")) throw new IOException("Invalid workspace path");
        File file = new File(root, cleaned);
        String rootPath = root.getCanonicalPath();
        String filePath = file.getCanonicalPath();
        if (!filePath.equals(rootPath) && !filePath.startsWith(rootPath + File.separator))
            throw new IOException("Path escapes the workspace");
        return file;
    }

    public static List<AgentData.ToolDef> definitions() {
        List<AgentData.ToolDef> defs = new ArrayList<>();
        try {
            JSONObject writeSchema = schema(
                    new String[]{"path", "content"},
                    new JSONObject[]{
                            strProp("path", "Relative path inside the workspace, e.g. notes/todo.md or app.js"),
                            strProp("content", "Complete UTF-8 text content of the file to write")},
                    new String[]{"path", "content"});
            defs.add(new AgentData.ToolDef("write_file",
                    "Create or overwrite a text file in the user's persistent Folio workspace. Use for code, configs, markdown, scripts, or data.", writeSchema));

            JSONObject readSchema = schema(
                    new String[]{"path"},
                    new JSONObject[]{strProp("path", "Relative workspace path to read")},
                    new String[]{"path"});
            defs.add(new AgentData.ToolDef("read_file",
                    "Read a UTF-8 text file from the user's workspace. Returns up to 12,000 characters.", readSchema));

            JSONObject listSchema = schema(new String[0], new JSONObject[0], new String[0]);
            defs.add(new AgentData.ToolDef("list_files",
                    "List every file currently in the user's Folio workspace with sizes.", listSchema));

            JSONObject websiteSchema = schema(
                    new String[]{"title", "html", "css", "js", "slug"},
                    new JSONObject[]{
                            strProp("title", "Website title / project name"),
                            strProp("html", "HTML body or a complete HTML document"),
                            strProp("css", "Optional CSS, inlined into the page"),
                            strProp("js", "Optional JavaScript, inlined into the page"),
                            strProp("slug", "Optional folder name slug (letters, numbers, dashes)")},
                    new String[]{"title", "html"});
            defs.add(new AgentData.ToolDef("create_website",
                    "Create a complete website in the workspace and prepare a live preview. Provide full HTML, plus optional CSS and JS. The user gets an 'Open preview' button that renders the site in a native browser view.",
                    websiteSchema));

            JSONObject askSchema = schema(
                    new String[]{"question", "options"},
                    new JSONObject[]{
                            strProp("question", "Clear, concise question for the user"),
                            arrayProp("options", "Optional multiple-choice answers for the user to pick from")},
                    new String[]{"question"});
            defs.add(new AgentData.ToolDef(ASK_USER,
                    "Ask the user a clarifying question in a native Question Box inside the chat. Include 2-4 short options when appropriate; the user can also type a custom answer. The tool pauses until they reply.",
                    askSchema));

            JSONObject newsSchema = schema(
                    new String[]{"query", "limit"},
                    new JSONObject[]{
                            strProp("query", "Focused news query, e.g. 'AI model releases', 'Linux kernel', 'Nvidia earnings'"),
                            intProp("limit", "How many curated top stories to return (default 6, max 10)")},
                    new String[]{"query"});
            defs.add(new AgentData.ToolDef("search_news",
                    "Search the latest news and return a SHORT CURATED list (default 6, max 10) of the most relevant, authoritative, and recent stories. Sources are ranked (Reuters, AP, BBC, Bloomberg, NYT, Nature, Ars Technica, The Verge, HN and others), duplicates are removed, and low-quality clickbait is filtered out. Use one focused query when the user asks about current events, releases, or latest news; then summarize only the best few stories.",
                    newsSchema));

            JSONObject searchSchema = schema(
                    new String[]{"query", "limit"},
                    new JSONObject[]{
                            strProp("query", "Web search query"),
                            intProp("limit", "Number of results (default 6, max 12)")},
                    new String[]{"query"});
            defs.add(new AgentData.ToolDef("web_search",
                    "Search the public web with DuckDuckGo and return result titles, URLs, and snippets. Use it to find pages, docs, or websites.",
                    searchSchema));

            JSONObject fetchSchema = schema(
                    new String[]{"url"},
                    new JSONObject[]{strProp("url", "Full http(s) URL to fetch")},
                    new String[]{"url"});
            defs.add(new AgentData.ToolDef("fetch_url",
                    "Fetch a web page and return its title and readable text (scripts/styles removed). Use after web_search or search_news to read an article or documentation page.",
                    fetchSchema));
        } catch (Exception e) {
            // Schemas are static; this should never happen.
        }
        return defs;
    }

    private static JSONObject strProp(String name, String description) throws Exception {
        JSONObject prop = new JSONObject();
        prop.put("type", "string");
        prop.put("description", description);
        return prop;
    }

    private static JSONObject intProp(String name, String description) throws Exception {
        JSONObject prop = new JSONObject();
        prop.put("type", "integer");
        prop.put("description", description);
        return prop;
    }

    private static JSONObject arrayProp(String name, String description) throws Exception {
        JSONObject prop = new JSONObject();
        prop.put("type", "array");
        prop.put("description", description);
        JSONObject items = new JSONObject();
        items.put("type", "string");
        prop.put("items", items);
        return prop;
    }

    private static JSONObject schema(String[] names, JSONObject[] props, String[] required) throws Exception {
        JSONObject properties = new JSONObject();
        for (int i = 0; i < names.length && i < props.length; i++) {
            properties.put(names[i], props[i]);
        }
        JSONObject schema = new JSONObject();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (required != null && required.length > 0) {
            JSONArray req = new JSONArray();
            for (String r : required) req.put(r);
            schema.put("required", req);
        }
        return schema;
    }

    public static Outcome execute(String name, String argumentsJson, File workspaceRoot) {
        Outcome outcome = new Outcome();
        try {
            JSONObject args = new JSONObject(argumentsJson == null || argumentsJson.trim().isEmpty() ? "{}" : argumentsJson);
            if ("write_file".equals(name)) return writeFile(args, workspaceRoot);
            if ("read_file".equals(name)) return readFile(args, workspaceRoot);
            if ("list_files".equals(name)) return listFiles(workspaceRoot);
            if ("create_website".equals(name)) return createWebsite(args, workspaceRoot);
            if ("search_news".equals(name)) return searchNews(args);
            if ("web_search".equals(name)) return webSearch(args);
            if ("fetch_url".equals(name)) return fetchUrl(args);
            if (ASK_USER.equals(name)) {
                outcome.ok = false;
                outcome.output = errorJson("ask_user is handled by the agent UI");
                outcome.summary = "Question failed";
                return outcome;
            }
            outcome.ok = false;
            outcome.output = errorJson("Unknown tool: " + name);
            outcome.summary = "Unknown tool";
            return outcome;
        } catch (Exception e) {
            outcome.ok = false;
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            outcome.output = errorJson(message);
            outcome.summary = "Failed: " + message;
            return outcome;
        }
    }

    private static Outcome writeFile(JSONObject args, File root) throws Exception {
        String path = args.optString("path", "").trim();
        String content = args.optString("content", "");
        if (path.isEmpty()) throw new IllegalArgumentException("path is required");
        File file = resolve(root, path);
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        writeTextAtomic(file, content);
        int bytes = content.getBytes(StandardCharsets.UTF_8).length;
        Outcome outcome = new Outcome();
        outcome.ok = true;
        outcome.summary = "Saved " + relative(root, file) + "  ·  " + formatSize(bytes);
        JSONObject out = new JSONObject();
        out.put("ok", true);
        out.put("path", relative(root, file));
        out.put("bytes", bytes);
        outcome.output = out.toString();
        return outcome;
    }

    private static Outcome readFile(JSONObject args, File root) throws Exception {
        String path = args.optString("path", "").trim();
        if (path.isEmpty()) throw new IllegalArgumentException("path is required");
        File file = resolve(root, path);
        if (!file.exists() || !file.isFile()) throw new IllegalArgumentException("File not found: " + path);
        String content = new String(readAll(file, 256 * 1024), StandardCharsets.UTF_8);
        if (content.length() > 12000) content = content.substring(0, 12000) + "\n…[truncated]";
        Outcome outcome = new Outcome();
        outcome.ok = true;
        outcome.summary = "Read " + relative(root, file);
        JSONObject out = new JSONObject();
        out.put("ok", true);
        out.put("path", relative(root, file));
        out.put("content", content);
        outcome.output = out.toString();
        return outcome;
    }

    private static Outcome listFiles(File root) throws Exception {
        JSONArray files = new JSONArray();
        collectFiles(root, root, files, 200);
        Outcome outcome = new Outcome();
        outcome.ok = true;
        outcome.summary = files.length() + (files.length() == 1 ? " file in workspace" : " files in workspace");
        JSONObject out = new JSONObject();
        out.put("ok", true);
        out.put("files", files);
        outcome.output = out.toString();
        return outcome;
    }

    private static void collectFiles(File root, File dir, JSONArray out, int limit) {
        if (out.length() >= limit) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (out.length() >= limit) return;
            if (child.isDirectory()) {
                collectFiles(root, child, out, limit);
            } else {
                try {
                    JSONObject item = new JSONObject();
                    item.put("path", relative(root, child));
                    item.put("size", child.length());
                    out.put(item);
                } catch (Exception ignored) {}
            }
        }
    }

    private static Outcome createWebsite(JSONObject args, File root) throws Exception {
        String title = args.optString("title", "Untitled site").trim();
        if (title.isEmpty()) title = "Untitled site";
        String html = args.optString("html", "");
        String css = args.optString("css", "");
        String js = args.optString("js", "");
        String slug = args.optString("slug", "").trim();
        if (slug.isEmpty()) slug = slugify(title);
        if (slug.isEmpty()) slug = "site";
        if (!slug.matches("[a-zA-Z0-9._-]+")) slug = slugify(slug);
        if (slug.isEmpty()) slug = "site";
        if (html.trim().isEmpty()) throw new IllegalArgumentException("html is required");

        String doc = html;
        String lower = doc.toLowerCase(Locale.US);
        boolean fullDocument = lower.contains("<html");
        if (fullDocument) {
            if (!css.trim().isEmpty()) {
                String style = "\n<style>\n" + css + "\n</style>\n";
                int idx = lower.indexOf("</head>");
                if (idx >= 0) doc = doc.substring(0, idx) + style + doc.substring(idx);
                else doc = style + doc;
            }
            if (!js.trim().isEmpty()) {
                String script = "\n<script>\n" + js + "\n</script>\n";
                int idx = doc.toLowerCase(Locale.US).lastIndexOf("</body>");
                if (idx >= 0) doc = doc.substring(0, idx) + script + doc.substring(idx);
                else doc = doc + script;
            }
        } else {
            StringBuilder builder = new StringBuilder();
            builder.append("<!doctype html>\n<html lang=\"en\">\n<head>\n")
                    .append("<meta charset=\"utf-8\">\n")
                    .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
                    .append("<title>").append(escapeHtml(title)).append("</title>\n");
            if (!css.trim().isEmpty()) builder.append("<style>\n").append(css).append("\n</style>\n");
            builder.append("</head>\n<body>\n").append(html).append("\n");
            if (!js.trim().isEmpty()) builder.append("<script>\n").append(js).append("\n</script>\n");
            builder.append("</body>\n</html>\n");
            doc = builder.toString();
        }
        String relativePath = "websites/" + slug + "/index.html";
        File file = resolve(root, relativePath);
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        writeTextAtomic(file, doc);
        int bytes = doc.getBytes(StandardCharsets.UTF_8).length;

        Outcome outcome = new Outcome();
        outcome.ok = true;
        outcome.summary = "Built website · " + relativePath + "  ·  " + formatSize(bytes);
        JSONObject out = new JSONObject();
        out.put("ok", true);
        out.put("title", title);
        out.put("slug", slug);
        out.put("path", relativePath);
        out.put("previewPath", relativePath);
        out.put("bytes", bytes);
        outcome.output = out.toString();
        return outcome;
    }

    private static final Map<String, Integer> SOURCE_QUALITY = new HashMap<>();
    static {
        String[] top = {"reuters", "associated press", "ap", "afp", "bloomberg", "financial times", "ft"};
        for (String name : top) SOURCE_QUALITY.put(name, 26);
        String[] great = {"bbc", "bbc news", "the new york times", "new york times", "nyt", "the wall street journal",
                "wall street journal", "wsj", "the guardian", "guardian", "nature", "science", "the washington post",
                "washington post", "npr", "al jazeera", "cnbc", "axios", "politico", "the economist", "economist"};
        for (String name : great) SOURCE_QUALITY.put(name, 22);
        String[] tech = {"ars technica", "the verge", "techcrunch", "wired", "mit technology review", "the information",
                "github blog", "hacker news", "the register", "engadget", "zdnet", "venturebeat", "platformer",
                "openai", "anthropic", "google deepmind", "deepmind", "meta ai", "microsoft", "apple newsroom"};
        for (String name : tech) SOURCE_QUALITY.put(name, 18);
        String[] good = {"cnn", "the bbc", "sky news", "cbs news", "nbc news", "abc news", "usa today", "time",
                "forbes", "fortune", "business insider", "the atlantic", "new scientist", "scientific american",
                "ieee spectrum", "techmeme", "9to5mac", "9to5google", "android authority", "phoronix", "lwn",
                "the hacker news", "krebs on security", "bleepingcomputer", "tom's hardware", "tom's guide"};
        for (String name : good) SOURCE_QUALITY.put(name, 13);
    }
    private static final Set<String> STOP_WORDS = new HashSet<>();
    static {
        Collections.addAll(STOP_WORDS, "the", "a", "an", "of", "on", "in", "for", "and", "or", "to", "with", "about",
                "latest", "news", "today", "now", "new", "top", "best", "most", "good", "what", "is", "are", "how",
                "this", "that", "from", "at", "by", "as", "it", "its", "be", "will", "has", "have", "more");
    }

    private static Outcome searchNews(JSONObject args) throws Exception {
        String query = args.optString("query", "").trim();
        if (query.isEmpty()) query = "top stories";
        // A short curated briefing beats a dump of hundreds of links.
        int limit = Math.max(1, Math.min(10, args.optInt("limit", 6)));
        List<JSONObject> candidates = new ArrayList<>();
        String errors = "";

        // Google News RSS (broad coverage across thousands of outlets).
        try {
            String q = query.toLowerCase(Locale.US).contains("when:") ? query : query + " when:7d";
            String url = "https://news.google.com/rss/search?q=" + URLEncoder.encode(q, "UTF-8")
                    + "&hl=en-US&gl=US&ceid=US:en";
            HttpResult rss = httpGet(url, "application/rss+xml,*/*");
            if (rss.error == null && rss.code >= 200 && rss.code < 300) {
                List<JSONObject> items = parseNewsRss(rss.body);
                int take = Math.min(items.size(), 40);
                for (int i = 0; i < take; i++) candidates.add(items.get(i));
            } else {
                errors = rss.error != null ? rss.error : ("Google News HTTP " + rss.code);
            }
        } catch (Exception e) {
            errors = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        }

        // Hacker News latest stories — valuable signal for developer/tech topics.
        try {
            String hnUrl = "https://hn.algolia.com/api/v1/search_by_date?query="
                    + URLEncoder.encode(query, "UTF-8") + "&tags=story&hitsPerPage=10";
            HttpResult hn = httpGet(hnUrl, "application/json");
            if (hn.error == null && hn.code >= 200 && hn.code < 300) {
                JSONArray hits = new JSONObject(hn.body).optJSONArray("hits");
                if (hits != null) {
                    for (int i = 0; i < hits.length(); i++) {
                        JSONObject hit = hits.optJSONObject(i);
                        if (hit == null) continue;
                        String title = hit.optString("title", "");
                        if (title.isEmpty()) continue;
                        JSONObject item = new JSONObject();
                        item.put("title", title);
                        item.put("source", "Hacker News");
                        String link = hit.optString("url", "");
                        if (link.isEmpty()) link = "https://news.ycombinator.com/item?id=" + hit.optString("objectID", "");
                        item.put("link", link);
                        item.put("published", hit.optString("created_at", ""));
                        item.put("summary", hit.optInt("points", 0) + " points · "
                                + hit.optInt("num_comments", 0) + " comments");
                        item.put("_points", hit.optInt("points", 0));
                        candidates.add(item);
                    }
                }
            }
        } catch (Exception ignored) {}

        if (candidates.isEmpty()) {
            Outcome outcome = new Outcome();
            outcome.ok = false;
            outcome.output = errorJson(errors.isEmpty() ? "No recent news found for that query" : errors);
            outcome.summary = "No news found";
            return outcome;
        }

        // Rank for relevance + recency + source authority, then dedupe and diversify.
        List<String> queryTokens = tokens(query);
        final Map<JSONObject, Double> scores = new HashMap<>();
        for (JSONObject item : candidates) scores.put(item, scoreNews(item, queryTokens));
        Collections.sort(candidates, new Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) {
                return Double.compare(scores.get(b), scores.get(a));
            }
        });

        JSONArray results = new JSONArray();
        List<String> chosenTitles = new ArrayList<>();
        Map<String, Integer> sourceCounts = new HashMap<>();
        for (JSONObject item : candidates) {
            if (results.length() >= limit) break;
            String title = item.optString("title", "");
            if (title.isEmpty()) continue;
            String source = item.optString("source", "");
            Integer count = sourceCounts.get(source.toLowerCase(Locale.US));
            // Allow at most 2 stories per source for a varied briefing.
            if (count != null && count >= 2) continue;
            if (isNearDuplicate(title, chosenTitles)) continue;
            // Drop obvious clickbait unless nothing better exists.
            String lowerTitle = title.toLowerCase(Locale.US);
            if (results.length() >= Math.min(2, limit) && isClickbait(lowerTitle)) continue;
            JSONObject clean = new JSONObject();
            clean.put("title", title);
            clean.put("source", source);
            clean.put("published", item.optString("published", ""));
            clean.put("link", item.optString("link", ""));
            String summary = item.optString("summary", "");
            if (!summary.isEmpty()) clean.put("summary", summary);
            results.put(clean);
            chosenTitles.add(title);
            sourceCounts.put(source.toLowerCase(Locale.US), count == null ? 1 : count + 1);
        }

        Outcome outcome = new Outcome();
        if (results.length() == 0) {
            outcome.ok = false;
            outcome.output = errorJson("No relevant recent news found for that query");
            outcome.summary = "No news found";
            return outcome;
        }
        outcome.ok = true;
        int n = results.length();
        outcome.summary = n + (n == 1 ? " top story curated" : " top stories curated for relevance & freshness");
        JSONObject out = new JSONObject();
        out.put("ok", true);
        out.put("query", query);
        out.put("curated", true);
        out.put("count", n);
        out.put("results", results);
        outcome.output = out.toString();
        return outcome;
    }

    private static double scoreNews(JSONObject item, List<String> queryTokens) {
        double score = 0;
        String source = item.optString("source", "").toLowerCase(Locale.US);
        Integer quality = SOURCE_QUALITY.get(source);
        if (quality == null) {
            for (Map.Entry<String, Integer> entry : SOURCE_QUALITY.entrySet()) {
                if (source.contains(entry.getKey())) { quality = entry.getValue(); break; }
            }
        }
        score += quality == null ? 4 : quality;

        String title = item.optString("title", "").toLowerCase(Locale.US);
        String summary = item.optString("summary", "").toLowerCase(Locale.US);
        String haystack = title + " " + summary;
        int matched = 0;
        if (!queryTokens.isEmpty()) {
            for (String token : queryTokens) {
                if (token.length() < 2) continue;
                if (title.contains(token)) { score += 8; matched++; }
                else if (haystack.contains(token)) { score += 3; matched++; }
            }
            double coverage = (double) matched / queryTokens.size();
            score += coverage * 18;
            if (matched == 0) score -= 12;
        }

        double ageHours = ageHours(item.optString("published", ""));
        if (ageHours >= 0) {
            if (ageHours <= 12) score += 18;
            else if (ageHours <= 36) score += 13;
            else if (ageHours <= 72) score += 8;
            else if (ageHours <= 168) score += 3;
            else score -= 8;
        } else {
            score -= 2;
        }
        if ("Hacker News".equals(item.optString("source", ""))) {
            int points = item.optInt("_points", 0);
            score += Math.min(10, Math.sqrt(Math.max(0, points)) * 1.3);
        }
        if (title.startsWith("opinion") || title.contains("opinion:") || title.contains("| opinion")) score -= 6;
        if (title.contains("live:") || title.contains("live updates") || title.contains("live blog")) score -= 4;
        if (isClickbait(title)) score -= 12;
        return score;
    }

    private static boolean isClickbait(String title) {
        return title.contains("you won't believe") || title.contains("you wont believe")
                || title.contains("shocking") || title.contains("goes viral")
                || title.contains("viral video") || title.contains("top 10") || title.contains("top 5")
                || title.contains("must see") || title.contains("this one trick");
    }

    private static List<String> tokens(String text) {
        List<String> result = new ArrayList<>();
        if (text == null) return result;
        Matcher matcher = Pattern.compile("[a-z0-9]{2,}").matcher(text.toLowerCase(Locale.US));
        while (matcher.find()) {
            String token = matcher.group();
            if (!STOP_WORDS.contains(token)) result.add(token);
        }
        return result;
    }

    private static boolean isNearDuplicate(String title, List<String> chosen) {
        List<String> titleTokens = tokens(title);
        if (titleTokens.isEmpty()) return false;
        for (String other : chosen) {
            List<String> otherTokens = tokens(other);
            if (otherTokens.isEmpty()) continue;
            Set<String> a = new HashSet<>(titleTokens);
            Set<String> b = new HashSet<>(otherTokens);
            int intersection = 0;
            for (String t : a) if (b.contains(t)) intersection++;
            int union = a.size() + b.size() - intersection;
            if (union > 0 && (intersection / (double) union) >= 0.55) return true;
        }
        return false;
    }

    private static double ageHours(String dateText) {
        if (dateText == null || dateText.trim().isEmpty()) return -1;
        String text = dateText.trim();
        String[] patterns = {
                "EEE, dd MMM yyyy HH:mm:ss zzz",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX"
        };
        for (String pattern : patterns) {
            try {
                SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
                if (pattern.contains("'Z'")) format.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date date = format.parse(text);
                if (date != null) return (System.currentTimeMillis() - date.getTime()) / 3600000.0;
            } catch (Exception ignored) {}
        }
        return -1;
    }

    private static List<JSONObject> parseNewsRss(String xml) {
        List<JSONObject> items = new ArrayList<>();
        try {
            XmlPullParser parser = Xml.newPullParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
            parser.setInput(new StringReader(xml));
            int event = parser.getEventType();
            boolean inItem = false;
            String title = null, link = null, pub = null, source = null;
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    String name = parser.getName();
                    if ("item".equalsIgnoreCase(name)) {
                        inItem = true;
                        title = null; link = null; pub = null; source = null;
                    } else if (inItem) {
                        if ("title".equalsIgnoreCase(name)) title = cleanText(parser.nextText());
                        else if ("link".equalsIgnoreCase(name)) link = parser.nextText().trim();
                        else if ("pubDate".equalsIgnoreCase(name)) pub = parser.nextText().trim();
                        else if ("source".equalsIgnoreCase(name)) source = cleanText(parser.nextText());
                    }
                } else if (event == XmlPullParser.END_TAG && "item".equalsIgnoreCase(parser.getName()) && inItem) {
                    inItem = false;
                    if (title != null && !title.isEmpty()) {
                        try {
                            JSONObject item = new JSONObject();
                            String cleanTitle = title;
                            String src = source == null ? "" : source;
                            if (!src.isEmpty() && cleanTitle.endsWith(" - " + src))
                                cleanTitle = cleanTitle.substring(0, cleanTitle.length() - src.length() - 3).trim();
                            item.put("title", cleanTitle);
                            item.put("source", src.isEmpty() ? "Google News" : src);
                            item.put("published", pub == null ? "" : pub);
                            item.put("link", link == null ? "" : link);
                            items.add(item);
                        } catch (Exception ignored) {}
                    }
                }
                event = parser.next();
            }
        } catch (Exception e) {
            // Fallback parser for slightly broken feeds.
            Pattern pattern = Pattern.compile("<item>(.*?)</item>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
            Matcher matcher = pattern.matcher(xml);
            while (matcher.find()) {
                String block = matcher.group(1);
                String title = extractTag(block, "title");
                String link = extractTag(block, "link");
                String pub = extractTag(block, "pubDate");
                String source = extractTag(block, "source");
                if (title.isEmpty()) continue;
                try {
                    JSONObject item = new JSONObject();
                    item.put("title", title);
                    item.put("source", source.isEmpty() ? "Google News" : source);
                    item.put("published", pub);
                    item.put("link", link);
                    items.add(item);
                } catch (Exception ignored) {}
            }
        }
        return items;
    }

    private static String extractTag(String block, String tag) {
        Matcher m = Pattern.compile("<" + tag + "[^>]*>(.*?)</" + tag + ">", Pattern.DOTALL | Pattern.CASE_INSENSITIVE).matcher(block);
        if (m.find()) return cleanText(m.group(1));
        return "";
    }

    private static Outcome webSearch(JSONObject args) throws Exception {
        String query = args.optString("query", "").trim();
        if (query.isEmpty()) throw new IllegalArgumentException("query is required");
        int limit = Math.max(1, Math.min(12, args.optInt("limit", 6)));
        String url = "https://html.duckduckgo.com/html/?q=" + URLEncoder.encode(query, "UTF-8");
        HttpResult response = httpGet(url, "text/html");
        if (response.error != null) throw new IllegalStateException(response.error);
        if (response.code < 200 || response.code >= 300)
            throw new IllegalStateException("Search returned HTTP " + response.code);
        String body = response.body;
        JSONArray results = new JSONArray();
        Pattern resultPattern = Pattern.compile(
                "<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>",
                Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
        Matcher matcher = resultPattern.matcher(body);
        while (matcher.find() && results.length() < limit) {
            String rawLink = decodeHtml(matcher.group(1));
            String decoded = decodeDuckLink(rawLink);
            String title = cleanText(matcher.group(2));
            String snippet = "";
            int after = Math.min(body.length(), matcher.end() + 900);
            String tail = body.substring(matcher.end(), after);
            Matcher snip = Pattern.compile("class=\"result__snippet\"[^>]*>(.*?)</a>", Pattern.DOTALL).matcher(tail);
            if (snip.find()) snippet = cleanText(snip.group(1));
            if (title.isEmpty() || decoded.isEmpty()) continue;
            JSONObject item = new JSONObject();
            item.put("title", title);
            item.put("url", decoded);
            item.put("snippet", snippet);
            results.put(item);
        }
        if (results.length() == 0) {
            String liteUrl = "https://lite.duckduckgo.com/lite/?q=" + URLEncoder.encode(query, "UTF-8");
            HttpResult lite = httpGet(liteUrl, "text/html");
            if (lite.error == null && lite.code >= 200 && lite.code < 300) {
                Pattern litePattern = Pattern.compile(
                        "<a[^>]*class=\"result-link\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>",
                        Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
                Matcher lm = litePattern.matcher(lite.body);
                while (lm.find() && results.length() < limit) {
                    String link = decodeDuckLink(decodeHtml(lm.group(1)));
                    String title = cleanText(lm.group(2));
                    if (title.isEmpty() || link.isEmpty()) continue;
                    JSONObject item = new JSONObject();
                    item.put("title", title);
                    item.put("url", link);
                    item.put("snippet", "");
                    results.put(item);
                }
            }
        }
        Outcome outcome = new Outcome();
        outcome.ok = results.length() > 0;
        if (outcome.ok) {
            outcome.summary = results.length() + (results.length() == 1 ? " web result" : " web results");
            JSONObject out = new JSONObject();
            out.put("ok", true);
            out.put("query", query);
            out.put("results", results);
            outcome.output = out.toString();
        } else {
            outcome.summary = "No web results";
            outcome.output = errorJson("No web results for that query");
        }
        return outcome;
    }

    private static Outcome fetchUrl(JSONObject args) throws Exception {
        String url = args.optString("url", "").trim();
        if (!url.startsWith("http://") && !url.startsWith("https://"))
            throw new IllegalArgumentException("url must start with http:// or https://");
        HttpResult response = httpGet(url, "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8");
        if (response.error != null) throw new IllegalStateException(response.error);
        if (response.code < 200 || response.code >= 400)
            throw new IllegalStateException("Page returned HTTP " + response.code);
        String body = response.body;
        if (body.length() > 600000) body = body.substring(0, 600000);
        String title = extractTag(body, "title");
        String text = htmlToText(body);
        if (text.length() > 12000) text = text.substring(0, 12000) + "\n…[truncated]";
        Outcome outcome = new Outcome();
        outcome.ok = true;
        outcome.summary = "Read " + (title.isEmpty() ? url : title);
        JSONObject out = new JSONObject();
        out.put("ok", true);
        out.put("url", url);
        out.put("title", title);
        out.put("text", text);
        outcome.output = out.toString();
        return outcome;
    }

    private static String htmlToText(String html) {
        String s = html;
        s = s.replaceAll("(?is)<(script|style|noscript|svg)[^>]*>.*?</\\1>", " ");
        s = s.replaceAll("(?is)<br\\s*/?>", "\n");
        s = s.replaceAll("(?is)</(p|div|section|article|h[1-6]|li|tr|blockquote|pre)>", "\n");
        s = s.replaceAll("(?s)<[^>]+>", " ");
        s = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString();
        s = s.replace('\u00A0', ' ');
        s = s.replaceAll("[ \\t]+", " ");
        s = s.replaceAll(" *\\n *", "\n");
        s = s.replaceAll("\\n{3,}", "\n\n");
        return s.trim();
    }

    private static String decodeDuckLink(String url) {
        if (url == null) return "";
        String result = url;
        if (result.startsWith("//")) result = "https:" + result;
        int idx = result.indexOf("uddg=");
        if (idx >= 0) {
            String encoded = result.substring(idx + 5);
            int amp = encoded.indexOf('&');
            if (amp >= 0) encoded = encoded.substring(0, amp);
            try {
                return URLDecoder.decode(encoded, "UTF-8");
            } catch (Exception ignored) {}
        }
        return result;
    }

    private static String cleanText(String html) {
        if (html == null) return "";
        String decoded = decodeHtml(html);
        decoded = decoded.replaceAll("(?s)<[^>]+>", " ");
        return decoded.replaceAll("\\s+", " ").trim();
    }

    private static String decodeHtml(String html) {
        if (html == null) return "";
        String s = html.replace("<![CDATA[", "").replace("]]>", "");
        return Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString().replace('\u00A0', ' ').trim();
    }

    private static String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static String slugify(String text) {
        if (text == null) return "";
        String s = text.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (s.length() > 40) s = s.substring(0, 40).replaceAll("-+$", "");
        return s;
    }

    private static String relative(File root, File file) throws IOException {
        String rootPath = root.getCanonicalPath();
        String path = file.getCanonicalPath();
        if (path.startsWith(rootPath + File.separator)) return path.substring(rootPath.length() + 1);
        return file.getName();
    }

    private static String formatSize(int bytes) {
        if (bytes < 1024) return bytes + " B";
        return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
    }

    private static String errorJson(String message) {
        try {
            JSONObject out = new JSONObject();
            out.put("ok", false);
            out.put("error", message);
            return out.toString();
        } catch (Exception e) {
            return "{\"ok\":false}";
        }
    }

    private static void writeTextAtomic(File target, String text) throws IOException {
        File temp = new File(target.getParentFile(), target.getName() + ".tmp");
        FileOutputStream out = new FileOutputStream(temp);
        try {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        } finally {
            out.close();
        }
        if (!temp.renameTo(target)) {
            if (target.exists()) target.delete();
            if (!temp.renameTo(target)) {
                FileOutputStream direct = new FileOutputStream(target);
                try {
                    direct.write(text.getBytes(StandardCharsets.UTF_8));
                } finally {
                    direct.close();
                }
                temp.delete();
            }
        }
    }

    private static byte[] readAll(File file, int maxBytes) throws IOException {
        FileInputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            int total = 0;
            while ((read = in.read(buffer)) != -1 && total < maxBytes) {
                int allowed = Math.min(read, maxBytes - total);
                out.write(buffer, 0, allowed);
                total += allowed;
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static class HttpResult {
        int code = -1;
        String body = "";
        String error = null;
    }

    private static HttpResult httpGet(String url, String accept) {
        HttpResult result = new HttpResult();
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(25000);
            connection.setRequestMethod("GET");
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Accept", accept);
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) FolioNotes/2.2");
            result.code = connection.getResponseCode();
            InputStream in = result.code >= 200 && result.code < 400
                    ? connection.getInputStream() : connection.getErrorStream();
            if (in != null) {
                try {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int read;
                    int total = 0;
                    while ((read = in.read(buffer)) != -1 && total < 1024 * 1024) {
                        out.write(buffer, 0, read);
                        total += read;
                    }
                    result.body = new String(out.toByteArray(), StandardCharsets.UTF_8);
                } finally {
                    in.close();
                }
            }
        } catch (Exception e) {
            result.error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        } finally {
            if (connection != null) connection.disconnect();
        }
        return result;
    }
}
