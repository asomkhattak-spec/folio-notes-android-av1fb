package dev.folio.notes;

import java.util.UUID;

/** One saved provider key. The plaintext key only lives in memory; storage encrypts it. */
public class ApiKey {
    public String id = "";
    public String label = "";
    public String provider = "openai";
    public String key = "";
    public String baseUrl = "";
    public String model = "";
    public long createdAt = 0;
    public String lastStatus = "";
    public String lastMessage = "";
    public long lastTestedAt = 0;

    public static ApiKey createNew() {
        ApiKey item = new ApiKey();
        item.id = UUID.randomUUID().toString();
        item.createdAt = System.currentTimeMillis();
        return item;
    }

    public ApiKey copy() {
        ApiKey copy = new ApiKey();
        copy.id = id;
        copy.label = label;
        copy.provider = provider;
        copy.key = key;
        copy.baseUrl = baseUrl;
        copy.model = model;
        copy.createdAt = createdAt;
        copy.lastStatus = lastStatus;
        copy.lastMessage = lastMessage;
        copy.lastTestedAt = lastTestedAt;
        return copy;
    }
}
