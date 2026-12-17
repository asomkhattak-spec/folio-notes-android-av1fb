package dev.folio.notes;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Shared data shapes for the tool-calling agent loop. */
public final class AgentData {
    private AgentData() {}

    public static class ToolDef {
        public final String name;
        public final String description;
        public final JSONObject schema;

        public ToolDef(String name, String description, JSONObject schema) {
            this.name = name;
            this.description = description;
            this.schema = schema;
        }
    }

    public static class ToolUse {
        public String id = "";
        public String name = "";
        public String arguments = "{}";

        public ToolUse() {}

        public ToolUse(String id, String name, String arguments) {
            this.id = id;
            this.name = name;
            this.arguments = arguments == null ? "{}" : arguments;
        }
    }

    public static class Turn {
        public String role = "user"; // user | assistant | tool
        public String text = "";
        public List<ToolUse> toolUses = new ArrayList<>();
        // Tool result fields (role == "tool")
        public String toolUseId = "";
        public String toolName = "";
        public String toolOutput = "";

        public static Turn user(String text) {
            Turn turn = new Turn();
            turn.role = "user";
            turn.text = text;
            return turn;
        }

        public static Turn assistant(String text, List<ToolUse> toolUses) {
            Turn turn = new Turn();
            turn.role = "assistant";
            turn.text = text == null ? "" : text;
            if (toolUses != null) turn.toolUses = new ArrayList<>(toolUses);
            return turn;
        }

        public static Turn tool(String toolUseId, String toolName, String output) {
            Turn turn = new Turn();
            turn.role = "tool";
            turn.toolUseId = toolUseId;
            turn.toolName = toolName;
            turn.toolOutput = output;
            return turn;
        }
    }

    public static class Completion {
        public String text = "";
        public List<ToolUse> toolUses = new ArrayList<>();
    }
}
