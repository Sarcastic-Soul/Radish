package com.radish.protocol;

import java.util.List;

/**
 * A parsed RESP command.
 *
 * Simple DTO — no behaviour, just the command name and its arguments.
 *
 * Example: for {@code SET name Anish}
 * <pre>
 *   command   = "SET"
 *   arguments = ["name", "Anish"]
 * </pre>
 */
public class RespCommand {

    private final String command;
    private final List<String> arguments;

    public RespCommand(String command, List<String> arguments) {
        this.command = command.toUpperCase();
        this.arguments = arguments;
    }

    public String getCommand() {
        return command;
    }

    public List<String> getArguments() {
        return arguments;
    }

    @Override
    public String toString() {
        return command + " " + arguments;
    }
}
