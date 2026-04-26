package org.mvplugins.multiverse.core.command;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.NotNull;
import org.jvnet.hk2.annotations.Service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks command senders that already have a Multiverse async operation in progress.
 */
@Service
public final class CommandActivityLock {

    private final Map<String, String> activeOperations = new ConcurrentHashMap<>();

    public boolean tryLock(@NotNull MVCommandIssuer issuer, @NotNull String operationName) {
        String existing = activeOperations.putIfAbsent(senderKey(issuer.getIssuer()), operationName);
        if (existing == null) {
            return true;
        }
        issuer.sendError("A Multiverse operation is still running for you: " + existing);
        return false;
    }

    public void unlock(@NotNull MVCommandIssuer issuer) {
        activeOperations.remove(senderKey(issuer.getIssuer()));
    }

    public boolean isLocked(@NotNull CommandSender sender) {
        return activeOperations.containsKey(senderKey(sender));
    }

    public String getOperationName(@NotNull CommandSender sender) {
        return activeOperations.get(senderKey(sender));
    }

    private String senderKey(@NotNull CommandSender sender) {
        if (sender instanceof Entity entity) {
            UUID uniqueId = entity.getUniqueId();
            return "entity:" + uniqueId;
        }
        return "sender:" + sender.getName();
    }
}
