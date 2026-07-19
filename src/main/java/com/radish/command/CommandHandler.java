package com.radish.command;

import java.util.List;

/**
 * Interface for all command handlers.
 * Exactly like a Spring controller method — takes args, returns a result.
 */
public interface CommandHandler {

    /**
     * Executes the command with the given arguments.
     *
     * @param args the arguments (everything after the command name).
     * @return a result object that the RESP encoder knows how to serialize.
     */
    Object execute(List<String> args);
}
