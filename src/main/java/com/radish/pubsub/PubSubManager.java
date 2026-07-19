package com.radish.pubsub;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages Pub/Sub subscriptions and message delivery.
 *
 * <p>Subscribers are represented as {@link MessageListener} callbacks registered
 * per channel. When a message is published to a channel, all registered listeners
 * are notified.
 *
 * <p>Thread-safe: uses ConcurrentHashMap with synchronized per-channel subscriber sets.
 */
public class PubSubManager {

    /**
     * Functional interface for message delivery to a subscriber.
     */
    public interface MessageListener {
        void onMessage(String channel, String message);
    }

    // channel -> set of listeners
    private final ConcurrentHashMap<String, Set<MessageListener>> subscriptions = new ConcurrentHashMap<>();

    /**
     * Subscribes a listener to a channel.
     *
     * @return number of subscriptions this listener now has (across all channels).
     */
    public int subscribe(String channel, MessageListener listener) {
        subscriptions.computeIfAbsent(channel, k -> Collections.synchronizedSet(new HashSet<>()))
                     .add(listener);
        return countSubscriptions(listener);
    }

    /**
     * Unsubscribes a listener from a channel.
     *
     * @return number of subscriptions this listener still has.
     */
    public int unsubscribe(String channel, MessageListener listener) {
        Set<MessageListener> listeners = subscriptions.get(channel);
        if (listeners != null) {
            listeners.remove(listener);
            if (listeners.isEmpty()) {
                subscriptions.remove(channel);
            }
        }
        return countSubscriptions(listener);
    }

    /**
     * Publishes a message to all subscribers of a channel.
     *
     * @return number of subscribers that received the message.
     */
    public int publish(String channel, String message) {
        Set<MessageListener> listeners = subscriptions.get(channel);
        if (listeners == null || listeners.isEmpty()) return 0;

        int count = 0;
        for (MessageListener listener : new HashSet<>(listeners)) { // snapshot to avoid CME
            try {
                listener.onMessage(channel, message);
                count++;
            } catch (Exception e) {
                // Subscriber went away (e.g. socket closed) — remove them
                listeners.remove(listener);
            }
        }
        return count;
    }

    /**
     * Unsubscribes a listener from all channels.
     *
     * @return list of channels it was removed from.
     */
    public List<String> unsubscribeAll(MessageListener listener) {
        List<String> removed = new ArrayList<>();
        for (Map.Entry<String, Set<MessageListener>> entry : subscriptions.entrySet()) {
            if (entry.getValue().remove(listener)) {
                removed.add(entry.getKey());
                if (entry.getValue().isEmpty()) {
                    subscriptions.remove(entry.getKey());
                }
            }
        }
        return removed;
    }

    private int countSubscriptions(MessageListener listener) {
        return (int) subscriptions.values().stream()
                .filter(s -> s.contains(listener))
                .count();
    }

    public Set<String> getActiveChannels() {
        return Collections.unmodifiableSet(subscriptions.keySet());
    }

    public int getSubscriberCount(String channel) {
        Set<MessageListener> s = subscriptions.get(channel);
        return s == null ? 0 : s.size();
    }
}
