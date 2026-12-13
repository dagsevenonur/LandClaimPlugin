package org.ayosynk.landClaimPlugin.models;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class Role {
    private final UUID id;
    private final UUID ownerId;
    private String name;
    private int priority;
    private final Set<String> flags = ConcurrentHashMap.newKeySet();

    public Role(UUID id, UUID ownerId, String name, int priority) {
        this.id = id;
        this.ownerId = ownerId;
        this.name = name;
        this.priority = priority;
    }

    public UUID getId() {
        return id;
    }

    public UUID getProfileId() {
        return ownerId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        this.priority = priority;
    }

    public Set<String> getFlags() {
        return flags;
    }

    public void addFlag(String flag) {
        if (flag != null && !flag.isBlank()) {
            flags.add(flag.toLowerCase(Locale.ROOT));
        }
    }

    public void removeFlag(String flag) {
        if (flag != null) {
            flags.remove(flag.toLowerCase(Locale.ROOT));
        }
    }

    public boolean hasFlag(String flag) {
        return flag != null && flags.contains(flag.toLowerCase(Locale.ROOT));
    }
}
