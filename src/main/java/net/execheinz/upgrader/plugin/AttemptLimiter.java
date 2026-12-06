package net.execheinz.upgrader.plugin;

import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Лимит попыток: не больше N за окно в секундах. */
final class AttemptLimiter {
    private final UpgraderPlugin plugin;
    private final Map<UUID, Deque<Long>> attempts = new HashMap<>();

    AttemptLimiter(UpgraderPlugin plugin) {
        this.plugin = plugin;
    }

    /** Сколько секунд ждать до следующей попытки (0 — можно). */
    int cooldownRemaining(Player player) {
        int limit = plugin.getConfig().getInt("attempt-limit", 10);
        long windowMs = plugin.getConfig().getInt("attempt-window-seconds", 60) * 1000L;
        Deque<Long> recent = attempts.get(player.getUniqueId());
        if (recent == null) return 0;
        prune(recent, System.currentTimeMillis() - windowMs);
        if (recent.isEmpty()) {
            attempts.remove(player.getUniqueId());
            return 0;
        }
        if (recent.size() < limit) return 0;
        long freeAt = recent.peekFirst() + windowMs;
        return (int) Math.max(1L, (freeAt - System.currentTimeMillis() + 999L) / 1000L);
    }

    void record(Player player) {
        attempts.computeIfAbsent(player.getUniqueId(), id -> new ArrayDeque<>()).addLast(System.currentTimeMillis());
    }

    void forget(UUID id) {
        attempts.remove(id);
    }

    private static void prune(Deque<Long> recent, long cutoff) {
        while (!recent.isEmpty() && recent.peekFirst() < cutoff) recent.removeFirst();
    }
}
