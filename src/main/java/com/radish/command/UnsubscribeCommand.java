package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.pubsub.PubSubManager;

import java.util.ArrayList;
import java.util.List;

/**
 * UNSUBSCRIBE [channel ...]  → confirmation arrays
 */
public class UnsubscribeCommand implements CommandHandler {
    private final PubSubManager pubSub;
    public UnsubscribeCommand(PubSubManager pubSub) { this.pubSub = pubSub; }

    @Override
    public Object execute(List<String> args) {
        List<Object> responses = new ArrayList<>();
        for (String channel : args) {
            List<Object> entry = new ArrayList<>();
            entry.add("unsubscribe");
            entry.add(channel);
            entry.add(0);
            responses.add(entry);
        }
        return responses;
    }
}
