package com.radish.command;

import com.radish.protocol.RespCommand;
import com.radish.protocol.RespError;
import com.radish.protocol.RespSimpleString;
import com.radish.storage.StorageEngine;

import java.util.ArrayList;
import java.util.List;

/**
 * Handles the SET command.
 *
 * SET key value [NX | XX] [EX seconds | PX milliseconds] → OK, or nil if NX/XX is not met
 */
public class SetCommand implements CommandHandler {

    private final StorageEngine storage;

    public SetCommand(StorageEngine storage) {
        this.storage = storage;
    }

    @Override
    public Object execute(List<String> args) {
        if (args.size() < 2) {
            return RespError.wrongNumberOfArguments("SET");
        }

        String key = args.get(0);
        String value = args.get(1);

        boolean nx = false;
        boolean xx = false;
        String unit = null;   // "EX" or "PX"
        String expiry = null;

        for (int i = 2; i < args.size(); i++) {
            String option = args.get(i);
            if (option.equalsIgnoreCase("NX") && !xx) {
                nx = true;
            } else if (option.equalsIgnoreCase("XX") && !nx) {
                xx = true;
            } else if (option.equalsIgnoreCase("EX") && !"PX".equals(unit) && i + 1 < args.size()) {
                unit = "EX";
                expiry = args.get(++i);
            } else if (option.equalsIgnoreCase("PX") && !"EX".equals(unit) && i + 1 < args.size()) {
                unit = "PX";
                expiry = args.get(++i);
            } else {
                return RespError.err("syntax error");
            }
        }

        long millis = 0;
        if (expiry != null) {
            long amount;
            try {
                amount = Long.parseLong(expiry);
            } catch (NumberFormatException e) {
                return RespError.err("value is not an integer or out of range");
            }
            long multiplier = unit.equals("EX") ? 1000 : 1;
            // The absolute expiry time must still fit in a long
            if (amount <= 0 || amount > (Long.MAX_VALUE - System.currentTimeMillis()) / multiplier) {
                return RespError.err("invalid expire time in 'set' command");
            }
            millis = amount * multiplier;
        }

        if ((nx && storage.exists(key)) || (xx && !storage.exists(key))) {
            return null;
        }

        if (expiry != null) {
            storage.psetex(key, millis, value);
        } else {
            storage.set(key, value);
        }

        return RespSimpleString.OK;
    }

    /**
     * Returns a successful SET without NX/XX, for the AOF and replicas. The condition
     * was already checked, and checking it again later could give a different answer.
     */
    static RespCommand withoutCondition(RespCommand command) {
        List<String> args = command.getArguments();
        List<String> kept = new ArrayList<>(args.subList(0, 2));
        for (String arg : args.subList(2, args.size())) {
            if (!arg.equalsIgnoreCase("NX") && !arg.equalsIgnoreCase("XX")) {
                kept.add(arg);
            }
        }
        return new RespCommand(command.getCommand(), kept);
    }
}
