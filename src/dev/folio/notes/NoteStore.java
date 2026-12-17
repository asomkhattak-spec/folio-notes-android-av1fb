package dev.folio.notes;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Owns the notes list and the JSON file in the app's private storage. Saves go
 * to a temporary file beside the target and are renamed, so a crash mid-write
 * never leaves a half-written notebook.
 */
public class NoteStore {
    private final File directory;
    private final File file;
    private final File temp;
    private final List<Note> notes = new ArrayList<>();
    private boolean loadFailed = false;
    private boolean backedUpCorrupt = false;
    private String error = null;
    private String sortMode = "edited";

    public NoteStore(File directory, boolean seedWelcome) {
        this.directory = directory;
        this.file = new File(directory, "notes.json");
        this.temp = new File(directory, "notes.json.tmp");
        boolean existed = file.exists();
        load();
        if (!existed && seedWelcome && notes.isEmpty()) {
            seedWelcome();
            saveNow();
        }
        if (purgeTrash()) saveNow();
    }

    public void setSortMode(String mode) {
        sortMode = ("created".equals(mode) || "title".equals(mode) || "edited".equals(mode)) ? mode : "edited";
    }

    public String getSortMode() { return sortMode; }

    /** Removes notes that have been in the trash for more than 30 days. */
    public boolean purgeTrash() {
        long now = System.currentTimeMillis();
        long maxAge = 30L * 24L * 60L * 60L * 1000L;
        boolean changed = false;
        for (int i = notes.size() - 1; i >= 0; i--) {
            Note note = notes.get(i);
            if (note.trashedAt > 0 && now - note.trashedAt > maxAge) {
                notes.remove(i);
                changed = true;
            }
        }
        return changed;
    }

    /** Re-reads the notes file, for when another screen edited it while we were paused. */
    public void reload() {
        notes.clear();
        loadFailed = false;
        backedUpCorrupt = false;
        error = null;
        load();
        if (purgeTrash()) saveNow();
    }

    private void load() {
        if (!file.exists()) return;
        try {
            byte[] data = readFile(file);
            String text = new String(data, StandardCharsets.UTF_8);
            JSONObject root = new JSONObject(text);
            JSONArray array = root.optJSONArray("notes");
            if (array == null) throw new IOException("the notes array is missing");
            notes.clear();
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object == null) continue;
                Note note = Note.fromJson(object);
                if (note.id.isEmpty()) continue;
                notes.add(note);
            }
            sortNotes();
            error = null;
            loadFailed = false;
        } catch (Exception e) {
            loadFailed = true;
            notes.clear();
            error = "Couldn't read notes: " + e.getMessage();
        }
    }

    private void seedWelcome() {
        Note note = Note.createNew();
        note.title = "Welcome to Folio";
        note.tint = "accent";
        note.body = "Folio keeps your notes simple and fast. Everything saves as you type.\n\n"
                + "Quick start:\n"
                + "• Tap + to write a new note\n"
                + "• Tap ⋯ for templates, daily note, sort, Archive, Recycle Bin and tools\n"
                + "• Inside a note, ⋯ has duplicate, undo/redo, preview, share and Focus mode\n"
                + "• Switch Note / Code / List with the pill in the editor footer\n\n"
                + "Deleted a note? Tap Undo right away, or restore it from the Recycle Bin for 30 days.";
        notes.add(note);
        sortNotes();
    }

    public List<Note> getNotes() {
        return notes;
    }

    public List<Note> visible(String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.getDefault());
        List<Note> result = new ArrayList<>();
        for (Note note : notes) {
            if (note.archived || note.trashedAt > 0) continue;
            if (needle.isEmpty()
                    || note.title.toLowerCase(Locale.getDefault()).contains(needle)
                    || note.body.toLowerCase(Locale.getDefault()).contains(needle)) {
                result.add(note);
            }
        }
        return result;
    }

    public List<Note> archivedNotes() {
        List<Note> result = new ArrayList<>();
        for (Note note : notes) if (note.archived && note.trashedAt == 0) result.add(note);
        Collections.sort(result, new Comparator<Note>() {
            @Override public int compare(Note a, Note b) {
                return a.updatedAt == b.updatedAt ? 0 : (a.updatedAt > b.updatedAt ? -1 : 1);
            }
        });
        return result;
    }

    public List<Note> trashedNotes() {
        List<Note> result = new ArrayList<>();
        for (Note note : notes) if (note.trashedAt > 0) result.add(note);
        Collections.sort(result, new Comparator<Note>() {
            @Override public int compare(Note a, Note b) {
                return a.trashedAt == b.trashedAt ? 0 : (a.trashedAt > b.trashedAt ? -1 : 1);
            }
        });
        return result;
    }

    public Note duplicate(Note source) {
        Note copy = source.copy();
        copy.id = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        copy.createdAt = now;
        copy.updatedAt = now;
        copy.pinned = false;
        copy.archived = false;
        copy.trashedAt = 0;
        String title = source.title == null ? "" : source.title.trim();
        copy.title = title.isEmpty() ? "Untitled copy" : title + " copy";
        copy.body = source.body == null ? "" : source.body;
        notes.add(copy);
        sortNotes();
        return copy;
    }

    public boolean deletePermanently(String id) {
        Note note = find(id);
        if (note == null) return false;
        notes.remove(note);
        return true;
    }

    public Note find(String id) {
        if (id == null) return null;
        for (Note note : notes) {
            if (id.equals(note.id)) return note;
        }
        return null;
    }

    public Note createNote() {
        Note note = Note.createNew();
        long newest = 0;
        for (Note other : notes) newest = Math.max(newest, other.createdAt);
        if (note.createdAt <= newest) note.createdAt = newest + 1;
        note.updatedAt = note.createdAt;
        notes.add(note);
        sortNotes();
        return note;
    }

    public boolean delete(String id) {
        Note note = find(id);
        if (note == null) return false;
        notes.remove(note);
        return true;
    }

    public void restore(Note note) {
        if (note == null || find(note.id) != null) return;
        notes.add(note.copy());
        sortNotes();
    }

    public void sortNotes() {
        Collections.sort(notes, new Comparator<Note>() {
            @Override
            public int compare(Note a, Note b) {
                if (a.pinned != b.pinned) return a.pinned ? -1 : 1;
                if ("created".equals(sortMode)) {
                    if (a.createdAt != b.createdAt) return a.createdAt > b.createdAt ? -1 : 1;
                } else if ("title".equals(sortMode)) {
                    String ta = a.title == null ? "" : a.title.trim();
                    String tb = b.title == null ? "" : b.title.trim();
                    int c = ta.compareToIgnoreCase(tb);
                    if (c != 0) return c;
                }
                if (a.updatedAt != b.updatedAt) return a.updatedAt > b.updatedAt ? -1 : 1;
                if (a.createdAt != b.createdAt) return a.createdAt > b.createdAt ? -1 : 1;
                return a.id.compareTo(b.id);
            }
        });
    }

    public String getError() {
        return error;
    }

    public void setError(String message) {
        error = message;
    }

    public boolean saveNow() {
        try {
            if (!directory.exists() && !directory.mkdirs())
                throw new IOException("cannot create " + directory.getAbsolutePath());
            if (loadFailed && !backedUpCorrupt && file.exists()) {
                File backup = new File(directory, "notes.json.corrupt");
                if (backup.exists()) backup.delete();
                copyFile(file, backup);
                backedUpCorrupt = true;
            }
            JSONObject root = new JSONObject();
            root.put("version", 1);
            JSONArray array = new JSONArray();
            for (Note note : notes) array.put(note.toJson());
            root.put("notes", array);
            byte[] payload = root.toString(2).getBytes(StandardCharsets.UTF_8);
            FileOutputStream out = new FileOutputStream(temp);
            try {
                out.write(payload);
                out.getFD().sync();
            } finally {
                out.close();
            }
            if (!temp.renameTo(file)) {
                // rename() normally replaces the target on Android; if this
                // filesystem refuses, fall back to delete + rename + copy.
                if (file.exists()) file.delete();
                if (!temp.renameTo(file)) {
                    copyFile(temp, file);
                    temp.delete();
                }
            }
            error = null;
            loadFailed = false;
            return true;
        } catch (Exception e) {
            error = "Couldn't save notes: " + e.getMessage();
            return false;
        }
    }

    private static byte[] readFile(File source) throws IOException {
        FileInputStream in = new FileInputStream(source);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static void copyFile(File source, File target) throws IOException {
        FileInputStream in = new FileInputStream(source);
        try {
            FileOutputStream out = new FileOutputStream(target);
            try {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
    }
}
