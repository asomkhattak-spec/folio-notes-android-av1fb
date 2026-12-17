package dev.folio.notes;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

public class Note {
    public String id = "";
    public String title = "";
    public String body = "";
    public long createdAt = 0;
    public long updatedAt = 0;
    public boolean pinned = false;
    public String tint = "accent";
    public String kind = "text";
    public boolean archived = false;
    public long trashedAt = 0;

    public static Note createNew() {
        Note note = new Note();
        note.id = UUID.randomUUID().toString();
        note.createdAt = System.currentTimeMillis();
        note.updatedAt = note.createdAt;
        return note;
    }

    public Note copy() {
        Note copy = new Note();
        copy.id = id;
        copy.title = title;
        copy.body = body;
        copy.createdAt = createdAt;
        copy.updatedAt = updatedAt;
        copy.pinned = pinned;
        copy.tint = tint;
        copy.kind = kind;
        copy.archived = archived;
        copy.trashedAt = trashedAt;
        return copy;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject object = new JSONObject();
        object.put("id", id);
        object.put("title", title);
        object.put("body", body);
        object.put("createdAt", createdAt);
        object.put("updatedAt", updatedAt);
        object.put("pinned", pinned);
        object.put("tint", tint);
        object.put("kind", kind == null ? "text" : kind);
        object.put("archived", archived);
        object.put("trashedAt", trashedAt);
        return object;
    }

    public static Note fromJson(JSONObject object) {
        Note note = new Note();
        note.id = object.optString("id", "");
        note.title = object.optString("title", "");
        note.body = object.optString("body", "");
        note.createdAt = object.optLong("createdAt", 0);
        note.updatedAt = object.optLong("updatedAt", note.createdAt);
        note.pinned = object.optBoolean("pinned", false);
        String tint = object.optString("tint", "accent");
        if (!isValidTint(tint)) tint = "accent";
        note.tint = tint;
        String kind = object.optString("kind", "text");
        if (!"code".equals(kind) && !"checklist".equals(kind)) kind = "text";
        note.kind = kind;
        note.archived = object.optBoolean("archived", false);
        note.trashedAt = object.optLong("trashedAt", 0);
        return note;
    }

    public static boolean isValidTint(String tint) {
        return "accent".equals(tint) || "pink".equals(tint) || "orange".equals(tint)
                || "yellow".equals(tint) || "green".equals(tint) || "blue".equals(tint)
                || "purple".equals(tint);
    }
}
