package com.radish.command;

import com.radish.protocol.RespError;
import com.radish.pubsub.PubSubManager;

import java.util.ArrayList;
import java.util.List;

/**
 * PUBLISH channel message  → (integer) number of subscribers that received the message
 */
public class PublishCommand implements CommandHandler {
    private final PubSubManager pubSub;
    public PublishCommand(PubSubManager pubSub) { this.pubSub = pubSub; }

    @Override
    public Object execute(List<String> args) {
        if (args.size() != 2) return RespError.wrongNumberOfArguments("PUBLISH");
        return pubSub.publish(args.get(0), args.get(1));
    }
}
