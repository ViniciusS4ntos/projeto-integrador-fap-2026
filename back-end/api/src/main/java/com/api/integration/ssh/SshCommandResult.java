package com.api.integration.ssh;

public record SshCommandResult(

        int exitCode,
        String stdout,
        String stderr

) {

    public boolean isSuccessful() {
        return exitCode == 0;
    }

    @Override
    public String toString() {
        return "SshCommandResult[exitCode=" + exitCode + "]";
    }
}