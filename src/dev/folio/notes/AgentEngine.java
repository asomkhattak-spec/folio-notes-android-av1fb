package dev.folio.notes;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

/** Runs the provider tool-calling loop off the UI thread and streams events back to AgentActivity. */
public class AgentEngine {
    public interface QuestionResponder {
        void answer(String answer);
    }

    public interface Listener {
        void onThinking(boolean thinking);
        void onAssistantText(String text);
        void onToolStart(String name, String argumentsJson);
        void onToolDone(String name, String output, boolean ok);
        void onQuestion(String question, List<String> options, QuestionResponder responder);
        void onError(String message);
        void onFinished();
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private ApiKey key;
    private final File workspace;
    private final Listener listener;
    private final List<AgentData.Turn> history = new ArrayList<>();
    private volatile boolean running = false;
    private volatile boolean cancelled = false;
    private String systemPrompt;

    public AgentEngine(ApiKey key, String systemPrompt, File workspace, Listener listener) {
        this.key = key;
        this.systemPrompt = systemPrompt == null ? "" : systemPrompt;
        this.workspace = workspace;
        this.listener = listener;
    }

    public void setKey(ApiKey key) {
        this.key = key;
    }

    public void setSystemPrompt(String prompt) {
        this.systemPrompt = prompt == null ? "" : prompt;
    }

    public boolean isRunning() {
        return running;
    }

    public void clearHistory() {
        if (running) return;
        history.clear();
    }

    public boolean send(String userMessage) {
        if (running) return false;
        running = true;
        cancelled = false;
        history.add(AgentData.Turn.user(userMessage));
        Thread thread = new Thread(new Runnable() {
            @Override public void run() { runLoop(); }
        }, "folio-agent-engine");
        thread.start();
        return true;
    }

    public void cancel() {
        cancelled = true;
    }

    private void runLoop() {
        try {
            final int maxSteps = 14;
            for (int step = 0; step < maxSteps; step++) {
                if (cancelled) break;
                main.post(new Runnable() {
                    @Override public void run() { listener.onThinking(true); }
                });
                AgentData.Completion completion;
                try {
                    completion = ProviderClient.completeSync(key, systemPrompt, history, AgentTools.definitions());
                } finally {
                    main.post(new Runnable() {
                        @Override public void run() { listener.onThinking(false); }
                    });
                }
                if (cancelled) break;
                final String text = completion.text == null ? "" : completion.text.trim();
                if (!text.isEmpty()) {
                    main.post(new Runnable() {
                        @Override public void run() { listener.onAssistantText(text); }
                    });
                }
                history.add(AgentData.Turn.assistant(text, completion.toolUses));
                if (completion.toolUses == null || completion.toolUses.isEmpty()) {
                    finish();
                    return;
                }
                for (final AgentData.ToolUse use : completion.toolUses) {
                    if (cancelled) break;
                    final String toolName = use.name;
                    final String argsJson = use.arguments == null || use.arguments.isEmpty() ? "{}" : use.arguments;
                    main.post(new Runnable() {
                        @Override public void run() { listener.onToolStart(toolName, argsJson); }
                    });

                    final boolean[] ok = {false};
                    final String[] output = {""};
                    if (AgentTools.ASK_USER.equals(toolName)) {
                        JSONObject args = safeObject(argsJson);
                        final String question = args.optString("question", "Could you clarify?");
                        List<String> options = new ArrayList<>();
                        JSONArray arr = args.optJSONArray("options");
                        if (arr != null) {
                            for (int i = 0; i < arr.length(); i++) {
                                String option = arr.optString(i, "").trim();
                                if (!option.isEmpty()) options.add(option);
                            }
                        }
                        final CountDownLatch latch = new CountDownLatch(1);
                        final String[] answer = {""};
                        final AtomicBoolean answered = new AtomicBoolean(false);
                        main.post(new Runnable() {
                            @Override public void run() {
                                listener.onQuestion(question, options, new QuestionResponder() {
                                    @Override public void answer(String value) {
                                        if (!answered.compareAndSet(false, true)) return;
                                        answer[0] = value == null ? "" : value;
                                        latch.countDown();
                                    }
                                });
                            }
                        });
                        latch.await();
                        try {
                            JSONObject out = new JSONObject();
                            out.put("ok", true);
                            out.put("question", question);
                            out.put("answer", answer[0]);
                            output[0] = out.toString();
                            ok[0] = true;
                        } catch (Exception e) {
                            output[0] = "{\"ok\":false,\"error\":\"Couldn't encode answer\"}";
                        }
                    } else {
                        AgentTools.Outcome outcome = AgentTools.execute(toolName, argsJson, workspace);
                        ok[0] = outcome.ok;
                        output[0] = outcome.output;
                    }

                    String turnOutput = output[0];
                    if (turnOutput.length() > 20000) turnOutput = turnOutput.substring(0, 20000) + "…[truncated]";
                    history.add(AgentData.Turn.tool(use.id, toolName, turnOutput));
                    final boolean finalOk = ok[0];
                    final String finalOutput = output[0];
                    main.post(new Runnable() {
                        @Override public void run() { listener.onToolDone(toolName, finalOutput, finalOk); }
                    });
                }
            }
            if (!cancelled) {
                main.post(new Runnable() {
                    @Override public void run() {
                        listener.onError("Agent paused after reaching the tool-step limit. Ask a narrower follow-up to continue.");
                    }
                });
            }
            finish();
        } catch (final Exception e) {
            running = false;
            final String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            main.post(new Runnable() {
                @Override public void run() {
                    listener.onThinking(false);
                    listener.onError(message);
                    listener.onFinished();
                }
            });
        }
    }

    private void finish() {
        running = false;
        main.post(new Runnable() {
            @Override public void run() {
                listener.onThinking(false);
                listener.onFinished();
            }
        });
    }

    private static JSONObject safeObject(String json) {
        try {
            return new JSONObject(json);
        } catch (Exception e) {
            return new JSONObject();
        }
    }
}
