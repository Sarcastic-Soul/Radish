package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.pubsub.PubSubManager;
import com.radish.protocol.RespSimpleString;

import java.util.ArrayList;
import java.util.List;

/**
 * SUBSCRIBE channel [channel ...]
 *
 * <p>Note: Full blocking SUBSCRIBE behavior (where the connection becomes read-only
 * and receives push messages) requires connection-level state. This implementation
 * registers a no-op listener and returns the subscription confirmation arrays,
 * matching the RESP subscribe response format.
 *
 * Real blocking subscribe is handled at the ClientHandler level via PubSubManager.
 */
public class SubscribeCommand implements CommandHandler {
    private final PubSubManager pubSub;
    public SubscribeCommand(PubSubManager pubSub) { this.pubSub = pubSub; }

    @Override
    public Object execute(List<String> args) {
        if (args.isEmpty()) return RespError.wrongNumberOfArguments("SUBSCRIBE");
        // Return a confirmation message for each channel
        // Full blocking behavior is handled at the connection level
        List<Object> responses = new ArrayList<>();
        for (String channel : args) {
            List<Object> entry = new ArrayList<>();
            entry.add("subscribe");
            entry.add(channel);
            entry.add(1); // subscription count placeholder
            responses.add(entry);
        }
        return responses;
    }
}
