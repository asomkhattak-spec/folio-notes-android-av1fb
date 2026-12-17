package dev.folio.notes;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small dependency-free HTTP client for testing keys and chatting with providers. */
public final class ProviderClient {
    public static final String[] PROVIDERS = {"openai", "anthropic", "gemini", "groq", "openrouter", "custom"};
    public static final String[] DISPLAY_NAMES = {
            "OpenAI", "Anthropic", "Google Gemini", "Groq", "OpenRouter", "Custom (OpenAI-compatible)"
    };
    public static final String[] DEFAULT_MODELS = {
            "gpt-4o-mini", "claude-3-5-haiku-latest", "gemini-1.5-flash",
            "llama-3.1-8b-instant", "openai/gpt-4o-mini", "gpt-4o-mini"
    };
    public static final String[] DEFAULT_BASES = {
            "https://api.openai.com/v1",
            "https://api.anthropic.com/v1",
            "https://generativelanguage.googleapis.com/v1beta",
            "https://api.groq.com/openai/v1",
            "https://openrouter.ai/api/v1",
            ""
    };

    public interface TestCallback {
        void done(boolean ok, String message);
    }

    public interface ChatCallback {
        void done(boolean ok, String text, String error);
    }

    public static class Message {
        public final String role;
        public final String content;

        public Message(String role, String content) {
            this.role = role;
            this.content = content;
        }
    }

    private static final class HttpResponse {
        int code = -1;
        String body = "";
        String error = null;
    }

    private ProviderClient() {}

    public static int providerIndex(String id) {
        for (int i = 0; i < PROVIDERS.length; i++) if (PROVIDERS[i].equals(id)) return i;
        return 0;
    }

    public static String displayName(String id) {
        return DISPLAY_NAMES[providerIndex(id)];
    }

    public static String defaultModel(String id) {
        return DEFAULT_MODELS[providerIndex(id)];
    }

    public static String defaultBase(String id) {
        return DEFAULT_BASES[providerIndex(id)];
    }

    public static String effectiveBase(ApiKey key) {
        String base = key.baseUrl == null ? "" : key.baseUrl.trim();
        if (base.isEmpty()) base = defaultBase(key.provider);
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return base;
    }

    public static String effectiveModel(ApiKey key) {
        String model = key.model == null ? "" : key.model.trim();
        if (model.isEmpty()) model = defaultModel(key.provider);
        if (model.startsWith("models/")) model = model.substring(7);
        return model;
    }

    public static void testKey(final ApiKey key, final TestCallback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override public void run() {
                final long start = System.currentTimeMillis();
                final boolean[] ok = {false};
                final String[] message = {""};
                try {
                    if (key.key == null || key.key.trim().isEmpty()) {
                        message[0] = "Key is empty";
                    } else {
                        String base = effectiveBase(key);
                        if (base.isEmpty()) throw new IllegalArgumentException("Base URL is required for custom providers");
                        String provider = key.provider == null ? "openai" : key.provider;
                        HttpResponse response;
                        Map<String, String> headers = baseHeaders();
                        if ("anthropic".equals(provider)) {
                            headers.put("x-api-key", key.key.trim());
                            headers.put("anthropic-version", "2023-06-01");
                            response = http(base + "/models?limit=5", "GET", headers, null);
                            if (response.error == null && (response.code < 200 || response.code >= 300)) {
                                message[0] = "HTTP " + response.code + ": " + extractError(response.body, response.code);
                            } else if (response.error != null) {
                                message[0] = response.error;
                            } else {
                                JSONArray data = new JSONObject(response.body).optJSONArray("data");
                                int count = data == null ? 0 : data.length();
                                ok[0] = true;
                                message[0] = "Connected · " + (count > 0 ? count + " models" : "Anthropic ready");
                            }
                        } else if ("gemini".equals(provider)) {
                            String url = base + "/models?key=" + URLEncoder.encode(key.key.trim(), "UTF-8");
                            response = http(url, "GET", headers, null);
                            if (response.error != null) {
                                message[0] = response.error;
                            } else if (response.code < 200 || response.code >= 300) {
                                message[0] = "HTTP " + response.code + ": " + extractError(response.body, response.code);
                            } else {
                                JSONArray models = new JSONObject(response.body).optJSONArray("models");
                                int count = models == null ? 0 : models.length();
                                ok[0] = true;
                                message[0] = "Connected · " + (count > 0 ? count + " models" : "Gemini ready");
                            }
                        } else if ("openrouter".equals(provider)) {
                            headers.put("Authorization", "Bearer " + key.key.trim());
                            response = http(base + "/key", "GET", headers, null);
                            if (response.error != null) {
                                message[0] = response.error;
                            } else if (response.code < 200 || response.code >= 300) {
                                message[0] = "HTTP " + response.code + ": " + extractError(response.body, response.code);
                            } else {
                                String label = "";
                                try {
                                    JSONObject data = new JSONObject(response.body).optJSONObject("data");
                                    if (data != null) label = data.optString("label", "");
                                } catch (Exception ignored) {}
                                ok[0] = true;
                                message[0] = "Connected" + (label.isEmpty() ? "" : " · " + label);
                            }
                        } else {
                            headers.put("Authorization", "Bearer " + key.key.trim());
                            response = http(base + "/models", "GET", headers, null);
                            if (response.error != null) {
                                message[0] = response.error;
                            } else if (response.code < 200 || response.code >= 300) {
                                message[0] = "HTTP " + response.code + ": " + extractError(response.body, response.code);
                            } else {
                                int count = 0;
                                try {
                                    JSONArray data = new JSONObject(response.body).optJSONArray("data");
                                    if (data != null) count = data.length();
                                } catch (Exception ignored) {}
                                ok[0] = true;
                                message[0] = "Connected" + (count > 0 ? " · " + count + " models" : "");
                            }
                        }
                    }
                } catch (Exception e) {
                    message[0] = friendlyError(e);
                }
                long elapsed = System.currentTimeMillis() - start;
                if (ok[0]) message[0] = message[0] + " · " + elapsed + " ms";
                final boolean finalOk = ok[0];
                final String finalMessage = message[0];
                main.post(new Runnable() {
                    @Override public void run() { callback.done(finalOk, finalMessage); }
                });
            }
        }, "folio-key-test").start();
    }

    public static void chat(final ApiKey key, final String systemPrompt,
                            final List<Message> history, final ChatCallback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                String text = null;
                String error = null;
                try {
                    if (key == null) throw new IllegalArgumentException("No API key selected");
                    if (key.key == null || key.key.trim().isEmpty()) throw new IllegalArgumentException("The selected key is empty");
                    String base = effectiveBase(key);
                    if (base.isEmpty()) throw new IllegalArgumentException("Base URL is required for custom providers");
                    String provider = key.provider == null ? "openai" : key.provider;
                    String model = effectiveModel(key);
                    if ("anthropic".equals(provider)) {
                        text = chatAnthropic(key, base, model, systemPrompt, history);
                    } else if ("gemini".equals(provider)) {
                        text = chatGemini(key, base, model, systemPrompt, history);
                    } else {
                        text = chatOpenAiCompatible(key, base, model, systemPrompt, history, provider);
                    }
                    if (text == null || text.trim().isEmpty()) {
                        error = "The provider returned an empty response";
                    } else {
                        ok = true;
                    }
                } catch (Exception e) {
                    error = friendlyError(e);
                }
                final boolean finalOk = ok;
                final String finalText = text;
                final String finalError = error;
                main.post(new Runnable() {
                    @Override public void run() { callback.done(finalOk, finalText, finalError); }
                });
            }
        }, "folio-agent").start();
    }

    private static String chatOpenAiCompatible(ApiKey key, String base, String model, String systemPrompt,
                                               List<Message> history, String provider) throws Exception {
        Map<String, String> headers = baseHeaders();
        headers.put("Authorization", "Bearer " + key.key.trim());
        headers.put("Content-Type", "application/json");
        if ("openrouter".equals(provider)) {
            headers.put("HTTP-Referer", "https://folio.dev");
            headers.put("X-Title", "Folio Developer Notes");
        }
        JSONArray messages = new JSONArray();
        JSONObject system = new JSONObject();
        system.put("role", "system");
        system.put("content", systemPrompt);
        messages.put(system);
        for (Message message : history) {
            JSONObject item = new JSONObject();
            item.put("role", message.role);
            item.put("content", message.content);
            messages.put(item);
        }
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", 0.4);
        body.put("max_tokens", 1000);
        HttpResponse response = http(base + "/chat/completions", "POST", headers, body.toString());
        if (response.error != null) throw new IllegalStateException(response.error);
        if (response.code < 200 || response.code >= 300)
            throw new IllegalStateException("HTTP " + response.code + ": " + extractError(response.body, response.code));
        JSONObject root = new JSONObject(response.body);
        JSONArray choices = root.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            String message = extractError(response.body, response.code);
            throw new IllegalStateException(message.isEmpty() ? "No choices in response" : message);
        }
        JSONObject first = choices.getJSONObject(0);
        JSONObject message = first.optJSONObject("message");
        if (message == null) throw new IllegalStateException("Response has no message");
        Object content = message.opt("content");
        if (content instanceof JSONArray) {
            StringBuilder builder = new StringBuilder();
            JSONArray parts = (JSONArray) content;
            for (int i = 0; i < parts.length(); i++) {
                JSONObject part = parts.optJSONObject(i);
                if (part != null) builder.append(part.optString("text", ""));
            }
            return builder.toString();
        }
        return message.optString("content", "");
    }

    private static String chatAnthropic(ApiKey key, String base, String model, String systemPrompt,
                                        List<Message> history) throws Exception {
        Map<String, String> headers = baseHeaders();
        headers.put("x-api-key", key.key.trim());
        headers.put("anthropic-version", "2023-06-01");
        headers.put("Content-Type", "application/json");
        JSONArray messages = new JSONArray();
        for (Message message : history) {
            JSONObject item = new JSONObject();
            item.put("role", "user".equals(message.role) ? "user" : "assistant");
            item.put("content", message.content);
            messages.put(item);
        }
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 1000);
        body.put("system", systemPrompt);
        body.put("messages", messages);
        HttpResponse response = http(base + "/messages", "POST", headers, body.toString());
        if (response.error != null) throw new IllegalStateException(response.error);
        if (response.code < 200 || response.code >= 300)
            throw new IllegalStateException("HTTP " + response.code + ": " + extractError(response.body, response.code));
        JSONObject root = new JSONObject(response.body);
        JSONArray parts = root.optJSONArray("content");
        if (parts == null) throw new IllegalStateException("Response has no content");
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) {
            JSONObject part = parts.optJSONObject(i);
            if (part != null && "text".equals(part.optString("type", ""))) builder.append(part.optString("text", ""));
        }
        return builder.toString();
    }

    private static String chatGemini(ApiKey key, String base, String model, String systemPrompt,
                                     List<Message> history) throws Exception {
        Map<String, String> headers = baseHeaders();
        headers.put("Content-Type", "application/json");
        String url = base + "/models/" + URLEncoder.encode(model, "UTF-8").replace("+", "%20")
                + ":generateContent?key=" + URLEncoder.encode(key.key.trim(), "UTF-8");
        JSONArray contents = new JSONArray();
        for (Message message : history) {
            JSONObject item = new JSONObject();
            item.put("role", "user".equals(message.role) ? "user" : "model");
            JSONArray parts = new JSONArray();
            JSONObject part = new JSONObject();
            part.put("text", message.content);
            parts.put(part);
            item.put("parts", parts);
            contents.put(item);
        }
        JSONObject body = new JSONObject();
        JSONObject systemInstruction = new JSONObject();
        JSONArray systemParts = new JSONArray();
        JSONObject systemPart = new JSONObject();
        systemPart.put("text", systemPrompt);
        systemParts.put(systemPart);
        systemInstruction.put("parts", systemParts);
        body.put("systemInstruction", systemInstruction);
        body.put("contents", contents);
        JSONObject config = new JSONObject();
        config.put("temperature", 0.4);
        config.put("maxOutputTokens", 1000);
        body.put("generationConfig", config);
        HttpResponse response = http(url, "POST", headers, body.toString());
        if (response.error != null) throw new IllegalStateException(response.error);
        if (response.code < 200 || response.code >= 300)
            throw new IllegalStateException("HTTP " + response.code + ": " + extractError(response.body, response.code));
        JSONObject root = new JSONObject(response.body);
        JSONArray candidates = root.optJSONArray("candidates");
        if (candidates == null || candidates.length() == 0) {
            JSONObject feedback = root.optJSONObject("promptFeedback");
            String reason = feedback == null ? "" : feedback.optString("blockReason", "");
            throw new IllegalStateException(reason.isEmpty() ? "Gemini returned no candidates" : "Blocked: " + reason);
        }
        JSONObject content = candidates.getJSONObject(0).optJSONObject("content");
        if (content == null) throw new IllegalStateException("Gemini returned no content");
        JSONArray parts = content.optJSONArray("parts");
        StringBuilder builder = new StringBuilder();
        if (parts != null) {
            for (int i = 0; i < parts.length(); i++) {
                JSONObject part = parts.optJSONObject(i);
                if (part != null) builder.append(part.optString("text", ""));
            }
        }
        return builder.toString();
    }

    // ------------------------------------------------- tool-calling completion

    /** Synchronous tool-aware completion used by the in-app agent engine. */
    public static AgentData.Completion completeSync(ApiKey key, String systemPrompt,
                                                    List<AgentData.Turn> history,
                                                    List<AgentData.ToolDef> tools) throws Exception {
        if (key == null) throw new IllegalArgumentException("No API key selected");
        if (key.key == null || key.key.trim().isEmpty())
            throw new IllegalArgumentException("The selected key is empty");
        String base = effectiveBase(key);
        if (base.isEmpty()) throw new IllegalArgumentException("Base URL is required for custom providers");
        String provider = key.provider == null ? "openai" : key.provider;
        String model = effectiveModel(key);
        if ("anthropic".equals(provider)) return anthropicComplete(key, base, model, systemPrompt, history, tools);
        if ("gemini".equals(provider)) return geminiComplete(key, base, model, systemPrompt, history, tools);
        return openAiComplete(key, base, model, systemPrompt, history, tools, provider);
    }

    private static JSONObject parseArgs(String arguments) {
        if (arguments != null) {
            try {
                JSONObject parsed = new JSONObject(arguments);
                return parsed;
            } catch (Exception ignored) {}
        }
        return new JSONObject();
    }

    private static AgentData.Completion openAiComplete(ApiKey key, String base, String model, String systemPrompt,
                                                       List<AgentData.Turn> history, List<AgentData.ToolDef> tools,
                                                       String provider) throws Exception {
        Map<String, String> headers = baseHeaders();
        headers.put("Authorization", "Bearer " + key.key.trim());
        headers.put("Content-Type", "application/json");
        if ("openrouter".equals(provider)) {
            headers.put("HTTP-Referer", "https://folio.dev");
            headers.put("X-Title", "Folio Developer Notes");
        }
        JSONArray messages = new JSONArray();
        if (systemPrompt != null && !systemPrompt.isEmpty()) {
            JSONObject system = new JSONObject();
            system.put("role", "system");
            system.put("content", systemPrompt);
            messages.put(system);
        }
        for (AgentData.Turn turn : history) {
            if ("user".equals(turn.role)) {
                JSONObject msg = new JSONObject();
                msg.put("role", "user");
                msg.put("content", turn.text == null ? "" : turn.text);
                messages.put(msg);
            } else if ("assistant".equals(turn.role)) {
                JSONObject msg = new JSONObject();
                msg.put("role", "assistant");
                msg.put("content", turn.text == null || turn.text.isEmpty() ? JSONObject.NULL : turn.text);
                if (turn.toolUses != null && !turn.toolUses.isEmpty()) {
                    JSONArray calls = new JSONArray();
                    for (AgentData.ToolUse use : turn.toolUses) {
                        JSONObject call = new JSONObject();
                        call.put("id", use.id);
                        call.put("type", "function");
                        JSONObject fn = new JSONObject();
                        fn.put("name", use.name);
                        fn.put("arguments", use.arguments == null || use.arguments.isEmpty() ? "{}" : use.arguments);
                        call.put("function", fn);
                        calls.put(call);
                    }
                    msg.put("tool_calls", calls);
                }
                messages.put(msg);
            } else if ("tool".equals(turn.role)) {
                JSONObject msg = new JSONObject();
                msg.put("role", "tool");
                msg.put("tool_call_id", turn.toolUseId);
                msg.put("content", turn.toolOutput == null ? "" : turn.toolOutput);
                messages.put(msg);
            }
        }
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", 0.3);
        body.put("max_tokens", 1400);
        if (tools != null && !tools.isEmpty()) {
            JSONArray toolArray = new JSONArray();
            for (AgentData.ToolDef def : tools) {
                JSONObject tool = new JSONObject();
                tool.put("type", "function");
                JSONObject fn = new JSONObject();
                fn.put("name", def.name);
                fn.put("description", def.description);
                fn.put("parameters", def.schema);
                tool.put("function", fn);
                toolArray.put(tool);
            }
            body.put("tools", toolArray);
            body.put("tool_choice", "auto");
        }
        HttpResponse response = http(base + "/chat/completions", "POST", headers, body.toString());
        if (response.error != null) throw new IllegalStateException(response.error);
        if (response.code < 200 || response.code >= 300)
            throw new IllegalStateException("HTTP " + response.code + ": " + extractError(response.body, response.code));
        JSONObject root = new JSONObject(response.body);
        JSONArray choices = root.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            String err = extractError(response.body, response.code);
            throw new IllegalStateException(err.isEmpty() ? "The provider returned no choices" : err);
        }
        JSONObject message = choices.getJSONObject(0).optJSONObject("message");
        if (message == null) throw new IllegalStateException("The provider returned no message");
        AgentData.Completion completion = new AgentData.Completion();
        completion.text = openAiText(message.opt("content"));
        JSONArray calls = message.optJSONArray("tool_calls");
        if (calls != null) {
            for (int i = 0; i < calls.length(); i++) {
                JSONObject call = calls.optJSONObject(i);
                if (call == null) continue;
                JSONObject fn = call.optJSONObject("function");
                if (fn == null) continue;
                AgentData.ToolUse use = new AgentData.ToolUse();
                use.id = call.optString("id", "call_" + i);
                use.name = fn.optString("name", "");
                Object args = fn.opt("arguments");
                use.arguments = args instanceof JSONObject ? args.toString()
                        : (args instanceof String ? (String) args : "{}");
                if (!use.name.isEmpty()) completion.toolUses.add(use);
            }
        }
        return completion;
    }

    private static String openAiText(Object content) {
        if (content == null || content == JSONObject.NULL) return "";
        if (content instanceof String) return (String) content;
        if (content instanceof JSONArray) {
            StringBuilder builder = new StringBuilder();
            JSONArray parts = (JSONArray) content;
            for (int i = 0; i < parts.length(); i++) {
                JSONObject part = parts.optJSONObject(i);
                if (part != null) builder.append(part.optString("text", ""));
            }
            return builder.toString();
        }
        return String.valueOf(content);
    }

    private static AgentData.Completion anthropicComplete(ApiKey key, String base, String model,
                                                          String systemPrompt, List<AgentData.Turn> history,
                                                          List<AgentData.ToolDef> tools) throws Exception {
        Map<String, String> headers = baseHeaders();
        headers.put("x-api-key", key.key.trim());
        headers.put("anthropic-version", "2023-06-01");
        headers.put("Content-Type", "application/json");
        JSONArray messages = new JSONArray();
        for (int i = 0; i < history.size(); i++) {
            AgentData.Turn turn = history.get(i);
            if ("user".equals(turn.role)) {
                JSONObject msg = new JSONObject();
                msg.put("role", "user");
                msg.put("content", turn.text == null ? "" : turn.text);
                messages.put(msg);
            } else if ("assistant".equals(turn.role)) {
                JSONObject msg = new JSONObject();
                msg.put("role", "assistant");
                if (turn.toolUses != null && !turn.toolUses.isEmpty()) {
                    JSONArray blocks = new JSONArray();
                    if (turn.text != null && !turn.text.isEmpty()) {
                        JSONObject textBlock = new JSONObject();
                        textBlock.put("type", "text");
                        textBlock.put("text", turn.text);
                        blocks.put(textBlock);
                    }
                    for (AgentData.ToolUse use : turn.toolUses) {
                        JSONObject block = new JSONObject();
                        block.put("type", "tool_use");
                        block.put("id", use.id);
                        block.put("name", use.name);
                        block.put("input", parseArgs(use.arguments));
                        blocks.put(block);
                    }
                    msg.put("content", blocks);
                } else {
                    msg.put("content", turn.text == null ? "" : turn.text);
                }
                messages.put(msg);
            } else if ("tool".equals(turn.role)) {
                JSONArray blocks = new JSONArray();
                int j = i;
                while (j < history.size() && "tool".equals(history.get(j).role)) {
                    AgentData.Turn toolTurn = history.get(j);
                    JSONObject block = new JSONObject();
                    block.put("type", "tool_result");
                    block.put("tool_use_id", toolTurn.toolUseId);
                    String content = toolTurn.toolOutput == null ? "" : toolTurn.toolOutput;
                    if (content.length() > 16000) content = content.substring(0, 16000) + "…[truncated]";
                    block.put("content", content);
                    blocks.put(block);
                    j++;
                }
                JSONObject msg = new JSONObject();
                msg.put("role", "user");
                msg.put("content", blocks);
                messages.put(msg);
                i = j - 1;
            }
        }
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 1400);
        if (systemPrompt != null && !systemPrompt.isEmpty()) body.put("system", systemPrompt);
        body.put("messages", messages);
        if (tools != null && !tools.isEmpty()) {
            JSONArray toolArray = new JSONArray();
            for (AgentData.ToolDef def : tools) {
                JSONObject tool = new JSONObject();
                tool.put("name", def.name);
                tool.put("description", def.description);
                tool.put("input_schema", def.schema);
                toolArray.put(tool);
            }
            body.put("tools", toolArray);
        }
        HttpResponse response = http(base + "/messages", "POST", headers, body.toString());
        if (response.error != null) throw new IllegalStateException(response.error);
        if (response.code < 200 || response.code >= 300)
            throw new IllegalStateException("HTTP " + response.code + ": " + extractError(response.body, response.code));
        JSONObject root = new JSONObject(response.body);
        JSONArray content = root.optJSONArray("content");
        if (content == null) throw new IllegalStateException("The provider returned no content");
        AgentData.Completion completion = new AgentData.Completion();
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < content.length(); i++) {
            JSONObject block = content.optJSONObject(i);
            if (block == null) continue;
            String type = block.optString("type", "");
            if ("text".equals(type)) {
                text.append(block.optString("text", ""));
            } else if ("tool_use".equals(type)) {
                AgentData.ToolUse use = new AgentData.ToolUse();
                use.id = block.optString("id", "toolu_" + i);
                use.name = block.optString("name", "");
                Object input = block.opt("input");
                use.arguments = input == null || input == JSONObject.NULL ? "{}"
                        : (input instanceof JSONObject ? input.toString() : String.valueOf(input));
                if (!use.name.isEmpty()) completion.toolUses.add(use);
            }
        }
        completion.text = text.toString();
        return completion;
    }

    private static AgentData.Completion geminiComplete(ApiKey key, String base, String model, String systemPrompt,
                                                       List<AgentData.Turn> history,
                                                       List<AgentData.ToolDef> tools) throws Exception {
        Map<String, String> headers = baseHeaders();
        headers.put("Content-Type", "application/json");
        String url = base + "/models/" + URLEncoder.encode(model, "UTF-8").replace("+", "%20")
                + ":generateContent?key=" + URLEncoder.encode(key.key.trim(), "UTF-8");
        JSONArray contents = new JSONArray();
        for (int i = 0; i < history.size(); i++) {
            AgentData.Turn turn = history.get(i);
            if ("user".equals(turn.role)) {
                JSONObject item = new JSONObject();
                item.put("role", "user");
                JSONArray parts = new JSONArray();
                JSONObject part = new JSONObject();
                part.put("text", turn.text == null ? "" : turn.text);
                parts.put(part);
                item.put("parts", parts);
                contents.put(item);
            } else if ("assistant".equals(turn.role)) {
                JSONObject item = new JSONObject();
                item.put("role", "model");
                JSONArray parts = new JSONArray();
                if (turn.text != null && !turn.text.isEmpty()) {
                    JSONObject textPart = new JSONObject();
                    textPart.put("text", turn.text);
                    parts.put(textPart);
                }
                if (turn.toolUses != null) {
                    for (AgentData.ToolUse use : turn.toolUses) {
                        JSONObject callPart = new JSONObject();
                        JSONObject functionCall = new JSONObject();
                        functionCall.put("name", use.name);
                        functionCall.put("args", parseArgs(use.arguments));
                        callPart.put("functionCall", functionCall);
                        parts.put(callPart);
                    }
                }
                item.put("parts", parts);
                contents.put(item);
            } else if ("tool".equals(turn.role)) {
                JSONObject item = new JSONObject();
                item.put("role", "user");
                JSONArray parts = new JSONArray();
                int j = i;
                while (j < history.size() && "tool".equals(history.get(j).role)) {
                    AgentData.Turn toolTurn = history.get(j);
                    JSONObject responsePart = new JSONObject();
                    JSONObject functionResponse = new JSONObject();
                    functionResponse.put("name", toolTurn.toolName);
                    JSONObject responseObj = new JSONObject();
                    String output = toolTurn.toolOutput == null ? "" : toolTurn.toolOutput;
                    if (output.length() > 16000) output = output.substring(0, 16000) + "…[truncated]";
                    responseObj.put("result", output);
                    functionResponse.put("response", responseObj);
                    responsePart.put("functionResponse", functionResponse);
                    parts.put(responsePart);
                    j++;
                }
                item.put("parts", parts);
                contents.put(item);
                i = j - 1;
            }
        }
        JSONObject body = new JSONObject();
        if (systemPrompt != null && !systemPrompt.isEmpty()) {
            JSONObject systemInstruction = new JSONObject();
            JSONArray systemParts = new JSONArray();
            JSONObject systemPart = new JSONObject();
            systemPart.put("text", systemPrompt);
            systemParts.put(systemPart);
            systemInstruction.put("parts", systemParts);
            body.put("systemInstruction", systemInstruction);
        }
        body.put("contents", contents);
        if (tools != null && !tools.isEmpty()) {
            JSONArray declarations = new JSONArray();
            for (AgentData.ToolDef def : tools) {
                JSONObject fn = new JSONObject();
                fn.put("name", def.name);
                fn.put("description", def.description);
                fn.put("parameters", def.schema);
                declarations.put(fn);
            }
            JSONArray toolArray = new JSONArray();
            JSONObject toolEntry = new JSONObject();
            toolEntry.put("functionDeclarations", declarations);
            toolArray.put(toolEntry);
            body.put("tools", toolArray);
        }
        JSONObject config = new JSONObject();
        config.put("temperature", 0.3);
        config.put("maxOutputTokens", 1400);
        body.put("generationConfig", config);
        HttpResponse response = http(url, "POST", headers, body.toString());
        if (response.error != null) throw new IllegalStateException(response.error);
        if (response.code < 200 || response.code >= 300)
            throw new IllegalStateException("HTTP " + response.code + ": " + extractError(response.body, response.code));
        JSONObject root = new JSONObject(response.body);
        JSONArray candidates = root.optJSONArray("candidates");
        if (candidates == null || candidates.length() == 0) {
            JSONObject feedback = root.optJSONObject("promptFeedback");
            String reason = feedback == null ? "" : feedback.optString("blockReason", "");
            throw new IllegalStateException(reason.isEmpty() ? "Gemini returned no candidates" : "Blocked: " + reason);
        }
        JSONObject content = candidates.getJSONObject(0).optJSONObject("content");
        if (content == null) throw new IllegalStateException("Gemini returned no content");
        JSONArray parts = content.optJSONArray("parts");
        AgentData.Completion completion = new AgentData.Completion();
        StringBuilder text = new StringBuilder();
        int callIndex = 0;
        if (parts != null) {
            for (int i = 0; i < parts.length(); i++) {
                JSONObject part = parts.optJSONObject(i);
                if (part == null) continue;
                if (part.has("text")) text.append(part.optString("text", ""));
                JSONObject functionCall = part.optJSONObject("functionCall");
                if (functionCall != null) {
                    AgentData.ToolUse use = new AgentData.ToolUse();
                    use.id = "call_" + (callIndex++) + "_" + System.currentTimeMillis();
                    use.name = functionCall.optString("name", "");
                    JSONObject args = functionCall.optJSONObject("args");
                    use.arguments = args == null ? "{}" : args.toString();
                    if (!use.name.isEmpty()) completion.toolUses.add(use);
                }
            }
        }
        completion.text = text.toString();
        return completion;
    }

    private static Map<String, String> baseHeaders() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/json");
        headers.put("User-Agent", "FolioNotes/2.0 (Android)");
        return headers;
    }

    private static HttpResponse http(String url, String method, Map<String, String> headers, String body) {
        HttpResponse response = new HttpResponse();
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(60000);
            connection.setRequestMethod(method);
            connection.setInstanceFollowRedirects(true);
            if (headers != null) {
                for (Map.Entry<String, String> entry : headers.entrySet()) {
                    connection.setRequestProperty(entry.getKey(), entry.getValue());
                }
            }
            if (body != null) {
                byte[] payload = body.getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(payload.length);
                OutputStream out = connection.getOutputStream();
                try {
                    out.write(payload);
                } finally {
                    out.close();
                }
            }
            response.code = connection.getResponseCode();
            InputStream in = response.code >= 200 && response.code < 400
                    ? connection.getInputStream() : connection.getErrorStream();
            response.body = in == null ? "" : readStream(in);
        } catch (Exception e) {
            response.error = friendlyError(e);
        } finally {
            if (connection != null) connection.disconnect();
        }
        return response;
    }

    private static String readStream(InputStream in) throws Exception {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }

    private static String extractError(String body, int code) {
        if (body != null) {
            try {
                JSONObject object = new JSONObject(body);
                Object error = object.opt("error");
                if (error instanceof JSONObject) {
                    String message = ((JSONObject) error).optString("message", "");
                    if (!message.isEmpty()) return message;
                } else if (error instanceof String && !((String) error).isEmpty()) {
                    return (String) error;
                }
                String message = object.optString("message", "");
                if (!message.isEmpty()) return message;
            } catch (Exception ignored) {}
            String trimmed = body.trim();
            if (!trimmed.isEmpty()) {
                if (trimmed.length() > 180) trimmed = trimmed.substring(0, 180) + "…";
                return trimmed;
            }
        }
        return "HTTP " + code;
    }

    private static String friendlyError(Exception e) {
        String message = e.getMessage();
        if (message == null || message.trim().isEmpty()) message = e.getClass().getSimpleName();
        return message;
    }
}
